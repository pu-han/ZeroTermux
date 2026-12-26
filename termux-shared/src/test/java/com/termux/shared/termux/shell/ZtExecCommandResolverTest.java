package com.termux.shared.termux.shell;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Regression tests for the two real-device exec failures:
 * 0.120.0 linker "--argv0" option (bionic linker has no such option) and
 * 0.120.1 $PREFIX/bin/login shebang script handed to the linker directly
 * ("bad ELF magic: 23212f64" = "#!/d").
 */
public class ZtExecCommandResolverTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File filesDir;
    private File prefixDir;
    private File binDir;
    private ZtExecCommandResolver resolver;

    @Before
    public void setUp() throws IOException {
        filesDir = tmp.newFolder("files");
        prefixDir = new File(filesDir, "usr");
        binDir = new File(prefixDir, "bin");
        assertTrue(binDir.mkdirs());
        writeElf(new File(binDir, "sh"));
        writeElf(new File(binDir, "bash"));
        writeElf(new File(binDir, "python3"));
        writeElf(new File(binDir, "env"));
        writeElf(new File(binDir, "nu"));
        resolver = new ZtExecCommandResolver(filesDir.getAbsolutePath(),
            prefixDir.getAbsolutePath());
    }

    private static void writeElf(File file) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{0x7F, 'E', 'L', 'F', 2, 1, 1, 0});
            out.write(new byte[64]);
        }
        file.setExecutable(true);
    }

    private File writeScript(String name, String content) throws IOException {
        File file = new File(binDir, name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        file.setExecutable(true);
        return file;
    }

    private String bin(String name) {
        return new File(binDir, name).getAbsolutePath();
    }

    private static void assertNoArgv0Option(String[] command) {
        for (String arg : command) assertFalse("--argv0".equals(arg));
    }

    @Test
    public void elfDirectThroughLinker() {
        String[] command = resolver.resolve(bin("bash"), new String[]{"-c", "ls"});
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("bash"), "-c", "ls"}, command);
        assertNoArgv0Option(command);
    }

    @Test
    public void loginScriptWithTermuxAbsoluteShebang() throws IOException {
        // Exact real-device case: #!/data/data/com.termux/files/usr/bin/sh
        File login = writeScript("login",
            "#!/data/data/com.termux/files/usr/bin/sh\nexec \"$SHELL\" -l\n");
        String[] command = resolver.resolve(login.getAbsolutePath(), null);
        assertArrayEquals(new String[]{"/system/bin/linker64",
            "/data/data/com.termux/files/usr/bin/sh", login.getAbsolutePath()}, command);
        assertNoArgv0Option(command);
    }

    @Test
    public void loginScriptWithPrefixShebang() throws IOException {
        File login = writeScript("login", "#!" + bin("sh") + "\necho motd\n");
        String[] command = resolver.resolve(login.getAbsolutePath(), new String[]{"arg"});
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("sh"),
            login.getAbsolutePath(), "arg"}, command);
    }

    @Test
    public void binShShebangMappedToPrefix() throws IOException {
        File script = writeScript("tool", "#!/bin/sh\necho hi\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("sh"),
            script.getAbsolutePath()}, resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void interpreterWithSingleArgument() throws IOException {
        File script = writeScript("tool", "#!/bin/sh -e\necho hi\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("sh"), "-e",
            script.getAbsolutePath()}, resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void envShebang() throws IOException {
        File script = writeScript("tool.py", "#!/usr/bin/env python3\nprint(1)\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("python3"),
            script.getAbsolutePath(), "x"},
            resolver.resolve(script.getAbsolutePath(), new String[]{"x"}));
    }

    @Test
    public void envSplitStringShebang() throws IOException {
        File script = writeScript("tool.py", "#!/usr/bin/env -S python3 -u\nprint(1)\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("python3"), "-u",
            script.getAbsolutePath()}, resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void envAssignmentKeepsRealEnv() throws IOException {
        File script = writeScript("tool.py", "#!/usr/bin/env FOO=bar python3\nprint(1)\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("env"), "FOO=bar",
            "python3", script.getAbsolutePath()},
            resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void nestedInterpreterScript() throws IOException {
        File interp = writeScript("myinterp", "#!/usr/bin/env python3\n# interpreter\n");
        File script = writeScript("tool", "#!" + interp.getAbsolutePath() + "\ndata\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("python3"),
            interp.getAbsolutePath(), script.getAbsolutePath()},
            resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void interpreterLoopIsReadableError() throws IOException {
        File a = writeScript("a", "#!" + bin("b") + "\n");
        writeScript("b", "#!" + bin("a") + "\n");
        String[] command = resolver.resolve(a.getAbsolutePath(), null);
        assertEquals("/system/bin/sh", command[0]);
        assertTrue(command[command.length - 1].contains("loop"));
    }

    @Test
    public void noShebangTextScriptUsesPrefixSh() throws IOException {
        File script = writeScript("tool", "echo hi\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("sh"),
            script.getAbsolutePath()}, resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void binaryNonElfIsReadableError() throws IOException {
        File file = new File(binDir, "blob");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{0x23, 0x21, 0x00, 0x01, 0x02, 0x00});
        }
        String[] command = resolver.resolve(file.getAbsolutePath(), null);
        assertEquals("/system/bin/sh", command[0]);
        assertTrue(command[2].contains("exit 126"));
        assertTrue(command[command.length - 1].contains("cannot execute binary file"));
    }

    @Test
    public void systemInterpreterNotLinkerWrapped() throws IOException {
        File script = writeScript("tool", "#!/system/bin/sh\necho hi\n");
        assertArrayEquals(new String[]{"/system/bin/sh", script.getAbsolutePath()},
            resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void crlfShebang() throws IOException {
        File script = writeScript("tool", "#!" + bin("sh") + "\r\necho hi\r\n");
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("sh"),
            script.getAbsolutePath()}, resolver.resolve(script.getAbsolutePath(), null));
    }

    @Test
    public void loginFlagOnlyForShellElfNotLoginScript() {
        String[] bash = {"/system/bin/linker64", bin("bash")};
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("bash"), "-l"},
            ZtExecCommandResolver.withLoginFlag(bash, bin("bash"), true));

        String[] login = {"/system/bin/linker64", bin("sh"), bin("login")};
        assertArrayEquals(login,
            ZtExecCommandResolver.withLoginFlag(login, bin("login"), true));
    }

    @Test
    public void loginFlagNotDuplicated() {
        String[] alreadyL = {"/system/bin/linker64", bin("bash"), "-l"};
        assertArrayEquals(alreadyL,
            ZtExecCommandResolver.withLoginFlag(alreadyL, bin("bash"), true));
        String[] commandC = {"/system/bin/linker64", bin("bash"), "-c", "ls"};
        assertArrayEquals(commandC,
            ZtExecCommandResolver.withLoginFlag(commandC, bin("bash"), true));
        String[] combined = {"/system/bin/linker64", bin("bash"), "-lc", "ls"};
        assertArrayEquals(combined,
            ZtExecCommandResolver.withLoginFlag(combined, bin("bash"), true));
        String[] nu = {"/system/bin/linker64", bin("nu")};
        assertArrayEquals(new String[]{"/system/bin/linker64", bin("nu"), "--login"},
            ZtExecCommandResolver.withLoginFlag(nu, bin("nu"), true));
    }

    @Test
    public void appDataRootExecutableIsLinkerWrapped() {
        // Legacy busybox copies live at /data/data/com.termux/busybox,
        // outside files/. Native is_app_data_path covers the whole app
        // data dir; the Java resolver must match or direct exec is denied.
        assertArrayEquals(
            new String[]{"/system/bin/linker64", "/data/data/com.termux/busybox", "tar", "-xvf", "a.tar"},
            resolver.resolve("/data/data/com.termux/busybox",
                new String[]{"tar", "-xvf", "a.tar"}));
        assertArrayEquals(
            new String[]{"/system/bin/linker64", "/data/user/10/com.termux/cache/tool"},
            resolver.resolve("/data/user/10/com.termux/cache/tool", null));
    }

    @Test
    public void noArgv0Anywhere() throws IOException {
        writeScript("login", "#!/data/data/com.termux/files/usr/bin/sh\nexec bash -l\n");
        for (String target : new String[]{bin("bash"), bin("login")}) {
            for (String part : resolver.resolve(target, new String[]{"-c", "ls"})) {
                assertFalse(part.contains("--argv0"));
            }
        }
    }
}
