package com.termux.zerocore.filetype;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class MyZFileOpenListenerTest {

    @Test
    public void shellCommandsQuotePathsWithSpacesAndQuotes() {
        assertEquals("'a b'\\''c'", MyZFileOpenListener.shellQuote("a b'c"));
        assertEquals("pkg install vim -y && vim '/sdcard/my file.txt'",
                MyZFileOpenListener.vimCommand("/sdcard/my file.txt"));
        assertEquals("bash '/sdcard/run me.sh'",
                MyZFileOpenListener.runTextCommand("/sdcard/run me.sh"));
        assertEquals("cd '/sdcard/my dir' && ./'run me'",
                MyZFileOpenListener.runOtherCommand("/sdcard/my dir/run me"));
        assertEquals("cd '/sdcard/my dir' && chmod +x -- 'run me'",
                MyZFileOpenListener.chmodCommand("/sdcard/my dir/run me"));
        assertEquals("cd '.' && ./'run'",
                MyZFileOpenListener.runOtherCommand("run"));
    }

    @Test
    public void apkDetectionIsCaseInsensitive() {
        assertTrue(MyZFileOpenListener.isApkFile("/sdcard/app.APK"));
        assertFalse(MyZFileOpenListener.isApkFile("/sdcard/app.apk.txt"));
        assertFalse(MyZFileOpenListener.isApkFile("/sdcard/apk"));
    }

    private static File repoFile(String relative) {
        for (String candidate : new String[]{relative, "app/" + relative}) {
            File f = new File(candidate);
            if (f.isFile()) return f;
        }
        fail("file not found: " + relative);
        return null;
    }

    private static String read(String relative) throws Exception {
        return new String(Files.readAllBytes(repoFile(relative).toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void editorIsDeclaredNonExportedWithoutImplicitActionFilter() throws Exception {
        String manifest = read("src/main/AndroidManifest.xml");
        assertTrue(manifest.contains("android:name=\".zerocore.activity.EditTextActivity\""));
        assertFalse("implicit edittextactivity filter must stay removed",
                manifest.contains("com.termux.zerocore.activity.edittextactivity"));
        int start = manifest.indexOf(".zerocore.activity.EditTextActivity");
        String block = manifest.substring(start, manifest.indexOf("</activity>", start));
        assertTrue(block.contains("android:exported=\"false\""));
    }

    @Test
    public void fileBrowserOpensEditorWithExplicitIntent() throws Exception {
        String listener = read(
                "src/main/java/com/termux/zerocore/filetype/MyZFileOpenListener.kt");
        assertTrue(listener.contains("Intent(context, EditTextActivity::class.java)"));
        assertTrue(listener.contains("putExtra(EXTRA_EDIT_PATH, filePath)"));
        assertFalse(listener.contains("edittextactivity"));
        String app = read("src/main/java/com/termux/app/TermuxApplication.java");
        assertTrue(app.contains("setFileOpenListener(new MyZFileOpenListener())"));
    }

    @Test
    public void noNewInternalImplicitCustomActions() throws Exception {
        Set<String> allowedExternalOrBroadcast = new HashSet<>(Arrays.asList(
                "localbroadcast",
                "com.zero_float.action.ENTER",
                "com.utermux.files.action",
                "com.alpine.action.ENTER",
                "com.start_server.action.ENTER",
                "com.stop_server.action.ENTER",
                "com.zero_join.action.ENTER",
                "com.termux.service_stop",
                "android.settings.APP_NOTIFICATION_SETTINGS"));
        File root = repoFile("src/main/java/com/termux/app/TermuxApplication.java")
                .getParentFile().getParentFile().getParentFile().getParentFile();
        Pattern pattern = Pattern.compile(
                "(?:setAction\\(|action\\s*=\\s*|Intent\\()\"([a-z][a-z0-9_]*(?:\\.[a-zA-Z0-9_]+){2,})\"");
        try (Stream<java.nio.file.Path> paths = Files.walk(root.toPath())) {
            for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".java") && !name.endsWith(".kt")) continue;
                String source = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                Matcher matcher = pattern.matcher(source);
                while (matcher.find()) {
                    String action = matcher.group(1);
                    assertTrue("unreviewed implicit custom action " + action + " in " + path
                                    + "; internal targets must use explicit intents",
                            allowedExternalOrBroadcast.contains(action));
                }
            }
        }
    }
}
