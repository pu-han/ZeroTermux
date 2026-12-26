package com.termux.zerocore.activity.utils;

import android.content.Context;

import com.example.xh_lib.utils.LogUtils;
import com.example.xh_lib.utils.UUtils;
import com.google.gson.Gson;
import com.termux.R;
import com.termux.shared.termux.TermuxConstants;
import com.termux.zerocore.bean.CreateSystemBean;
import com.termux.zerocore.bean.ReadSystemBean;
import com.termux.zerocore.url.FileUrl;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 容器（多 Termux 环境）的创建、列表、切换、删除等核心逻辑。
 */
public final class CreateSystemUtils {

    private static final String TAG = CreateSystemUtils.class.getSimpleName();
    private static final String CONTAINER_DIR_PREFIX = "files";
    private static final String INFO_JSON_FILE = "xinhao_system.infoJson";
    private static final SimpleDateFormat DATE_FORMAT =
        new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private static final Gson GSON = new Gson();

    private CreateSystemUtils() {
    }

    /** 加载容器列表的结果 */
    public static final class LoadResult {
        public final List<ReadSystemBean> containers;
        public final boolean configError;

        private LoadResult(List<ReadSystemBean> containers, boolean configError) {
            this.containers = containers;
            this.configError = configError;
        }

        public static LoadResult success(List<ReadSystemBean> containers) {
            return new LoadResult(containers, false);
        }

        public static LoadResult configError() {
            return new LoadResult(new ArrayList<>(), true);
        }
    }

    /** 删除容器的结果 */
    public static final class DeleteResult {
        public final boolean blockedAsMain;
        public final boolean deleted;
        public final boolean needsFallbackCleanup;

        private DeleteResult(boolean blockedAsMain, boolean deleted, boolean needsFallbackCleanup) {
            this.blockedAsMain = blockedAsMain;
            this.deleted = deleted;
            this.needsFallbackCleanup = needsFallbackCleanup;
        }

        public static DeleteResult blockedAsMain() {
            return new DeleteResult(true, false, false);
        }

        public static DeleteResult deleted() {
            return new DeleteResult(false, true, false);
        }

        public static DeleteResult needsFallbackCleanup() {
            return new DeleteResult(false, false, true);
        }
    }

    // -------------------------------------------------------------------------
    // 公开 API
    // -------------------------------------------------------------------------

    /** 若当前活跃容器配置文件不存在，则写入默认主系统配置。 */
    public static void ensureDefaultActiveConfig() {
        File configFile = getActiveConfigFile();
        if (configFile.exists() && configFile.length() > 0 && readActiveConfig() != null
            && readActiveConfig().systemName != null) {
            return;
        }
        try {
            configFile.getParentFile().mkdirs();
            CreateSystemBean bean = new CreateSystemBean();
            bean.systemName = UUtils.getString(R.string.item_containers_main_name);
            bean.dir = TermuxConstants.TERMUX_FILES_DIR_PATH;
            bean.time = DATE_FORMAT.format(new Date());
            writeJson(configFile, bean);
        } catch (IOException e) {
            LogUtils.e(TAG, "ensureDefaultActiveConfig failed: " + e.getMessage());
        }
    }

    /** 扫描并加载所有容器目录。 */
    public static LoadResult loadContainers() {
        recoverInterruptedSwitch();
        File[] entries = listAppDataEntries();
        List<ReadSystemBean> containers = new ArrayList<>();
        for (File entry : entries) {
            if (!isContainerDir(entry)) {
                continue;
            }
            CreateSystemBean info = readContainerInfo(entry);
            if (info.systemName == null) {
                // Isolate a single damaged container: keep its info file as
                // evidence and list it under a fallback name instead of
                // making every container unreachable.
                info.systemName = entry.getName() + " (info damaged)";
            }
            ReadSystemBean item = new ReadSystemBean();
            item.dir = entry.getAbsolutePath();
            item.name = info.systemName;
            item.time = info.time;
            containers.add(item);
        }
        return LoadResult.success(containers);
    }

    /** 根据活跃配置标记列表中当前选中的容器。 */
    public static void markActiveContainer(List<ReadSystemBean> containers) {
        // The active container's content always lives in files/ after a
        // switch; matching by name mis-marks duplicates.
        for (ReadSystemBean container : containers) {
            container.isCkeck = TermuxConstants.TERMUX_FILES_DIR_PATH.equals(container.dir);
        }
    }

    /** 创建新容器目录及其元数据文件。 */
    public static boolean createContainer(String name) {
        return createContainerReturningDir(name) != null;
    }

    /** 创建新容器并返回目录；失败返回 null。 */
    public static File createContainerReturningDir(String name) {
        int nextIndex = getNextContainerIndex();
        File containerDir = new File(getAppDataDir(), CONTAINER_DIR_PREFIX + nextIndex);
        if (!containerDir.mkdirs() && !containerDir.exists()) {
            return null;
        }
        if (!writeContainerInfo(containerDir, name)) {
            return null;
        }
        return containerDir;
    }

    /**
     * 切换到目标容器：更新元数据并通过目录重命名交换 files 与目标目录的内容。
     *
     * @return 切换是否成功
     */
    public static boolean switchContainer(ReadSystemBean target) {
        if (target == null || target.dir == null) return false;
        File targetDir = new File(target.dir);
        File activeDir = new File(TermuxConstants.TERMUX_FILES_DIR_PATH);
        File tempDir = new File(FileUrl.INSTANCE.getMainHomeTemp());

        // Already the active container: rotating would swap it with itself
        // and rewrite metadata for nothing.
        if (targetDir.getAbsolutePath().equals(activeDir.getAbsolutePath())) {
            return true;
        }
        if (!targetDir.isDirectory() || !activeDir.isDirectory()) {
            LogUtils.e(TAG, "switchContainer: target or active dir missing");
            return false;
        }
        recoverInterruptedSwitch();
        if (tempDir.exists()) {
            // An orphan temp we could not attribute: refuse rather than
            // strand a whole environment.
            LogUtils.e(TAG, "switchContainer: orphan temp dir exists, refusing");
            return false;
        }

        CreateSystemBean activeConfig = readActiveConfig();
        String oldActiveName = activeConfig != null && activeConfig.systemName != null
            ? activeConfig.systemName
            : UUtils.getString(R.string.item_containers_main_name);

        // Journal first: if the process dies mid-rotation, the next
        // loadContainers()/switch can deterministically roll back or
        // complete based on which directories exist.
        File journal = getSwitchJournalFile();
        try {
            writeTextAtomically(journal,
                targetDir.getAbsolutePath() + "\n" + activeDir.getAbsolutePath() + "\n");
        } catch (IOException e) {
            LogUtils.e(TAG, "switchContainer journal failed: " + e.getMessage());
            return false;
        }

        // Three-directory rotation with rollback at every step:
        // target -> temp, active -> target, temp -> active.
        if (!targetDir.renameTo(tempDir)) {
            journal.delete();
            return false;
        }
        if (!activeDir.renameTo(targetDir)) {
            if (!tempDir.renameTo(targetDir)) {
                LogUtils.e(TAG, "switchContainer rollback failed; journal kept for recovery");
                return false;
            }
            journal.delete();
            return false;
        }
        if (!tempDir.renameTo(activeDir)) {
            // files/ is currently missing: put the old active content back
            // first, then the target content. Previously this returned
            // false with files/ gone and the environment stranded in temp.
            boolean restoredActive = targetDir.renameTo(activeDir);
            boolean restoredTarget = restoredActive && tempDir.renameTo(targetDir);
            if (restoredActive && restoredTarget) {
                journal.delete();
            } else {
                LogUtils.e(TAG, "switchContainer rollback incomplete; journal kept for recovery");
            }
            return false;
        }
        journal.delete();

        // Metadata last, into the post-rotation locations. A metadata
        // failure here must not undo a completed rotation; containers
        // fall back to placeholder names and stay usable.
        try {
            CreateSystemBean newActiveInfo = new CreateSystemBean();
            newActiveInfo.systemName = target.name;
            newActiveInfo.dir = TermuxConstants.TERMUX_FILES_DIR_PATH;
            newActiveInfo.time = DATE_FORMAT.format(new Date());
            writeJson(getContainerInfoFile(activeDir), newActiveInfo);

            CreateSystemBean swappedInfo = new CreateSystemBean();
            swappedInfo.systemName = oldActiveName;
            swappedInfo.dir = targetDir.getAbsolutePath();
            swappedInfo.time = DATE_FORMAT.format(new Date());
            writeJson(getContainerInfoFile(targetDir), swappedInfo);
        } catch (IOException e) {
            LogUtils.e(TAG, "switchContainer metadata write failed (rotation done): " + e.getMessage());
        }
        return true;
    }

    private static File getSwitchJournalFile() {
        return new File(getAppDataDir(), ".zt-container-switch.journal");
    }

    /**
     * Recover from a process death mid-rotation using the journal:
     * temp+active exist, target missing  -> rotation had not swapped yet,
     *                                        roll back temp -> target.
     * temp+target exist, active missing  -> active already moved out,
     *                                        complete temp -> active.
     * Anything else is left untouched for manual inspection.
     */
    public static void recoverInterruptedSwitch() {
        File journal = getSwitchJournalFile();
        File tempDir = new File(FileUrl.INSTANCE.getMainHomeTemp());
        if (!journal.exists()) {
            // No journal but files/ missing while temp exists: the only
            // safe automatic move is restoring temp as files/.
            File activeDir = new File(TermuxConstants.TERMUX_FILES_DIR_PATH);
            if (!activeDir.exists() && tempDir.isDirectory()) {
                if (tempDir.renameTo(activeDir)) {
                    LogUtils.e(TAG, "recovered orphan temp as files/");
                }
            }
            return;
        }
        try {
            java.util.List<String> lines = java.nio.file.Files.readAllLines(journal.toPath());
            if (lines.size() < 2) return;
            File targetDir = new File(lines.get(0).trim());
            File activeDir = new File(lines.get(1).trim());
            if (tempDir.isDirectory() && activeDir.isDirectory() && !targetDir.exists()) {
                if (tempDir.renameTo(targetDir)) journal.delete();
            } else if (tempDir.isDirectory() && targetDir.isDirectory() && !activeDir.exists()) {
                if (tempDir.renameTo(activeDir)) journal.delete();
            } else if (!tempDir.exists()) {
                journal.delete();
            }
        } catch (IOException e) {
            LogUtils.e(TAG, "recoverInterruptedSwitch failed: " + e.getMessage());
        }
    }

    /** 删除非主容器目录。需在后台线程调用。 */
    public static DeleteResult deleteContainer(Context context, String containerDir) {
        if (isMainContainer(containerDir)) {
            return DeleteResult.blockedAsMain();
        }

        // In-process recursive delete. The old path exec'd a busybox copy
        // from assets that do not exist in this repo, through a bare shell
        // with no exec interceptor (W^X-denied even if the file existed),
        // and interpolated containerDir into a shell string.
        File target = new File(containerDir);
        try {
            String canonical = target.getCanonicalPath();
            String dataDir = new File(TermuxConstants.TERMUX_FILES_DIR_PATH)
                .getParentFile().getCanonicalPath();
            if (!canonical.startsWith(dataDir + File.separator)
                || canonical.equals(new File(TermuxConstants.TERMUX_FILES_DIR_PATH).getCanonicalPath())) {
                LogUtils.e(TAG, "deleteContainer refused outside app data: " + canonical);
                return DeleteResult.needsFallbackCleanup();
            }
        } catch (IOException e) {
            LogUtils.e(TAG, "deleteContainer canonical check failed: " + e.getMessage());
            return DeleteResult.needsFallbackCleanup();
        }
        deleteRecursively(target);
        if (target.exists()) {
            return DeleteResult.needsFallbackCleanup();
        }
        return DeleteResult.deleted();
    }

    /** Delete a tree without following symlinks (link itself is removed). */
    private static void deleteRecursively(File file) {
        try {
            if (java.nio.file.Files.isSymbolicLink(file.toPath())) {
                java.nio.file.Files.deleteIfExists(file.toPath());
                return;
            }
        } catch (IOException ignored) {
        }
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        // Best effort: read-only files in a container tree must not block.
        file.setWritable(true);
        file.delete();
    }

    public static boolean isMainContainer(String containerDir) {
        return TermuxConstants.TERMUX_FILES_DIR_PATH.equals(containerDir);
    }

    public static void clearActiveMarks(List<ReadSystemBean> containers) {
        for (ReadSystemBean container : containers) {
            container.isCkeck = false;
        }
    }

    // -------------------------------------------------------------------------
    // 内部实现
    // -------------------------------------------------------------------------

    private static File getAppDataDir() {
        return new File(TermuxConstants.TERMUX_INTERNAL_PRIVATE_APP_DATA_DIR_PATH);
    }

    private static File getActiveConfigFile() {
        return new File(FileUrl.INSTANCE.getXinhaoSystemPath());
    }

    private static File getContainerInfoFile(File containerDir) {
        return new File(containerDir, INFO_JSON_FILE);
    }

    private static File[] listAppDataEntries() {
        File[] entries = getAppDataDir().listFiles();
        return entries != null ? entries : new File[0];
    }

    private static boolean isContainerDir(File file) {
        return file.isDirectory() && isValidContainerDirName(file.getName());
    }

    /** 仅识别 files、files0、files1…；忽略 filesaaa 等非法目录名。 */
    private static boolean isValidContainerDirName(String name) {
        if (name == null || !name.startsWith(CONTAINER_DIR_PREFIX)) {
            return false;
        }
        String suffix = name.substring(CONTAINER_DIR_PREFIX.length());
        return suffix.isEmpty() || suffix.matches("\\d+");
    }

    private static int getNextContainerIndex() {
        int maxIndex = 0;
        boolean found = false;
        for (File entry : listAppDataEntries()) {
            if (!isContainerDir(entry)) {
                continue;
            }
            int index = parseContainerIndex(entry.getName());
            if (index < 0) {
                continue;
            }
            if (!found || index > maxIndex) {
                maxIndex = index;
                found = true;
            }
        }
        return found ? maxIndex + 1 : 1;
    }

    private static int parseContainerIndex(String dirName) {
        if (!isValidContainerDirName(dirName)) {
            return -1;
        }
        String suffix = dirName.substring(CONTAINER_DIR_PREFIX.length());
        if (suffix.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(suffix);
        } catch (NumberFormatException e) {
            LogUtils.d(TAG, "ignore invalid container dir: " + dirName);
            return -1;
        }
    }

    private static CreateSystemBean readActiveConfig() {
        File configFile = getActiveConfigFile();
        if (!configFile.exists()) {
            return null;
        }
        try {
            CreateSystemBean bean = readJson(configFile, CreateSystemBean.class);
            if (bean == null) {
                bean = defaultActiveConfig();
            }
            return bean;
        } catch (IOException | RuntimeException e) {
            // Gson JsonSyntaxException is unchecked; a damaged config must
            // not crash the container page.
            LogUtils.e(TAG, "readActiveConfig failed: " + e.getMessage());
            return null;
        }
    }

    private static CreateSystemBean defaultActiveConfig() {
        CreateSystemBean bean = new CreateSystemBean();
        bean.dir = TermuxConstants.TERMUX_FILES_DIR_PATH;
        bean.time = DATE_FORMAT.format(new Date());
        bean.systemName = UUtils.getString(R.string.item_containers_toast_def_system);
        return bean;
    }

    private static CreateSystemBean readContainerInfo(File containerDir) {
        File infoFile = getContainerInfoFile(containerDir);
        if (!infoFile.exists()) {
            CreateSystemBean fallback = new CreateSystemBean();
            fallback.systemName = UUtils.getString(R.string.item_containers_toast_def_system);
            return fallback;
        }
        try {
            CreateSystemBean bean = readJson(infoFile, CreateSystemBean.class);
            if (bean == null) {
                bean = new CreateSystemBean();
                bean.systemName = UUtils.getString(R.string.item_containers_error_system);
            }
            return bean;
        } catch (IOException | RuntimeException e) {
            LogUtils.e(TAG, "readContainerInfo failed: " + containerDir + ", " + e.getMessage());
            CreateSystemBean fallback = new CreateSystemBean();
            fallback.systemName = UUtils.getString(R.string.item_containers_toast_def_system);
            return fallback;
        }
    }

    private static boolean writeContainerInfo(File containerDir, String name) {
        CreateSystemBean bean = new CreateSystemBean();
        bean.dir = containerDir.getAbsolutePath();
        bean.systemName = name;
        bean.time = DATE_FORMAT.format(new Date());
        try {
            File infoFile = getContainerInfoFile(containerDir);
            infoFile.getParentFile().mkdirs();
            writeJson(infoFile, bean);
            return true;
        } catch (IOException e) {
            LogUtils.e(TAG, "writeContainerInfo failed: " + e.getMessage());
            return false;
        }
    }

    private static CreateSystemBean copyOf(CreateSystemBean source) {
        CreateSystemBean copy = new CreateSystemBean();
        copy.systemName = source.systemName;
        copy.dir = source.dir;
        copy.time = source.time;
        return copy;
    }

    private static <T> T readJson(File file, Class<T> clazz) throws IOException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(new FileInputStream(file)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                content.append(line);
            }
        }
        return GSON.fromJson(content.toString(), clazz);
    }

    private static void writeJson(File file, Object data) throws IOException {
        writeTextAtomically(file, GSON.toJson(data));
    }

    /** Write via a sibling temp file + rename so a kill mid-write cannot
     *  leave a truncated config behind. */
    private static void writeTextAtomically(File file, String content) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(parent, file.getName() + ".tmp-" + System.nanoTime());
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
        if (!tmp.renameTo(file)) {
            // rename over an existing file can fail on some filesystems
            if (file.exists() && !file.delete()) {
                tmp.delete();
                throw new IOException("cannot replace " + file);
            }
            if (!tmp.renameTo(file)) {
                tmp.delete();
                throw new IOException("cannot rename " + tmp + " to " + file);
            }
        }
    }

}
