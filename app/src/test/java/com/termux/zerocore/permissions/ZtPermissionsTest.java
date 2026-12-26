package com.termux.zerocore.permissions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class ZtPermissionsTest {

    @Test
    public void mixedRequestSplitsRuntimeSpecialAndBackground() {
        List<List<String>> groups = ZtPermissions.groupForRequest(Arrays.asList(
                ZtPermissions.MANAGE_EXTERNAL_STORAGE,
                ZtPermissions.CAMERA,
                ZtPermissions.REQUEST_INSTALL_PACKAGES,
                ZtPermissions.READ_SMS,
                ZtPermissions.ACCESS_BACKGROUND_LOCATION,
                ZtPermissions.CAMERA));
        assertEquals(4, groups.size());
        assertEquals(Arrays.asList(ZtPermissions.CAMERA, ZtPermissions.READ_SMS), groups.get(0));
        assertEquals(Arrays.asList(ZtPermissions.MANAGE_EXTERNAL_STORAGE), groups.get(1));
        assertEquals(Arrays.asList(ZtPermissions.REQUEST_INSTALL_PACKAGES), groups.get(2));
        assertEquals(Arrays.asList(ZtPermissions.ACCESS_BACKGROUND_LOCATION), groups.get(3));
    }

    @Test
    public void specialClassificationCoversSettingsPagePermissions() {
        assertTrue(ZtPermissions.isSpecial(ZtPermissions.MANAGE_EXTERNAL_STORAGE));
        assertTrue(ZtPermissions.isSpecial(ZtPermissions.SYSTEM_ALERT_WINDOW));
        assertTrue(ZtPermissions.isSpecial(ZtPermissions.REQUEST_INSTALL_PACKAGES));
        assertTrue(ZtPermissions.isSpecial(ZtPermissions.SCHEDULE_EXACT_ALARM));
        assertTrue(!ZtPermissions.isSpecial(ZtPermissions.CAMERA));
        assertTrue(ZtPermissions.isBackgroundOnly(ZtPermissions.ACCESS_BACKGROUND_LOCATION));
    }

    @Test
    public void deniedDescriptionIsConcrete() {
        String msg = ZtPermissions.describeDenied(Arrays.asList(
                ZtPermissions.MANAGE_EXTERNAL_STORAGE, ZtPermissions.CAMERA));
        assertTrue(msg.contains("所有文件访问"));
        assertTrue(msg.contains("相机"));
        assertTrue(msg.contains("zt-permissions"));
        assertFalse(msg.contains("权限与能力中心"));
    }

    @Test
    public void everyCatalogPermissionIsDeclaredInManifest() throws Exception {
        File manifest = null;
        for (String candidate : new String[]{
                "src/main/AndroidManifest.xml",
                "app/src/main/AndroidManifest.xml"}) {
            File f = new File(candidate);
            if (f.isFile()) { manifest = f; break; }
        }
        if (manifest == null) fail("AndroidManifest.xml not found from " + new File(".").getAbsolutePath());
        String xml = new String(Files.readAllBytes(manifest.toPath()), StandardCharsets.UTF_8);
        for (ZtPermissionCatalog.Entry entry : ZtPermissionCatalog.entries()) {
            assertTrue("catalog permission not declared: " + entry.permission,
                    xml.contains("android:name=\"" + entry.permission + "\""));
        }
        assertTrue(!xml.contains("ZtPermissionCenterActivity"));
        assertTrue(!xml.contains("ZtDeveloperOptionsActivity"));
        assertTrue(!xml.contains(".zerocore.ftp.FsService"));
        assertTrue(xml.contains(".zerocore.ftp.new_ftp.services.FtpService"));
    }

    @Test
    public void runtimeBatchExcludesSpecialAndBackground() {
        List<String> runtime = ZtPermissionCatalog.runtimePermissions();
        assertTrue(runtime.contains(ZtPermissions.CAMERA));
        assertTrue(runtime.contains(ZtPermissions.READ_MEDIA_IMAGES));
        assertTrue(!runtime.contains(ZtPermissions.MANAGE_EXTERNAL_STORAGE));
        assertTrue(!runtime.contains(ZtPermissions.ACCESS_BACKGROUND_LOCATION));
    }

    private static String readRepoFile(String relative) throws Exception {
        for (String candidate : new String[]{relative, "app/" + relative}) {
            File f = new File(candidate);
            if (f.isFile()) {
                return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            }
        }
        fail("file not found: " + relative);
        return "";
    }

    @Test
    public void settingsPageHasNoRemovedEntries() throws Exception {
        String layout = readRepoFile("src/main/res/layout/activity_zt_settings.xml");
        assertFalse(layout.contains("permission_center_card"));
        assertFalse(layout.contains("developer_options_card"));
        String activity = readRepoFile(
                "src/main/java/com/termux/zerocore/settings/ZtSettingsActivity.kt");
        assertFalse(activity.contains("ZtPermissionCenterActivity"));
        assertFalse(activity.contains("ZtDeveloperOptionsActivity"));
    }

    @Test
    public void migratedCapabilitiesLiveInZtSettings() throws Exception {
        String settings = readRepoFile(
                "src/main/java/com/termux/zerocore/settings/ZeroTermuxSettingsActivity.kt");
        for (String marker : new String[]{
                "isOpenDownloadFileServices", "ZtWorkstationSettingsActivity",
                "isOutputLOG", "ZtCrashHistoryActivity", "isZtAiDebugEnabled",
                "isZtCodeServerLanEnabled", "isZtTtydLanEnabled",
                "anonymous_mode", "anonymous_mode_writable", "isZtSocketLanEnabled"}) {
            assertTrue("migrated capability missing: " + marker, settings.contains(marker));
        }
    }

    @Test
    public void ztPermissionsCommandCoversStatusAndSpecialPages() throws Exception {
        String script = readRepoFile("src/main/assets/runcommand/zt-permissions");
        for (String marker : new String[]{
                "status)", "open)", "permissions)", "files)", "overlay)",
                "install)", "notifications)", "alarm)", "usage)", "battery)",
                "APPLICATION_DETAILS_SETTINGS",
                "MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                "MANAGE_OVERLAY_PERMISSION", "MANAGE_UNKNOWN_APP_SOURCES",
                "APP_NOTIFICATION_SETTINGS"}) {
            assertTrue("zt-permissions missing: " + marker, script.contains(marker));
        }
        String termuxActivity = readRepoFile(
                "src/main/java/com/termux/app/TermuxActivity.java");
        assertTrue(termuxActivity.contains("runcommand/zt-permissions"));
    }

    @Test
    public void x11AlignmentRolledBackTo01203() throws Exception {
        String env = readRepoFile("src/main/java/com/termux/zerocore/config/mainmenu/"
                + "config/X11EnvironmentClickConfig.java");
        assertFalse(env.contains("DISPLAY=:5"));
        assertFalse(env.contains("X11Protocol"));
        String manifest = readRepoFile("src/main/AndroidManifest.xml");
        assertFalse(manifest.contains("X11Settings"));
    }
}
