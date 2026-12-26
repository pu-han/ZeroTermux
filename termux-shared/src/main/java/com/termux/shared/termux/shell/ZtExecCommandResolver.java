package com.termux.shared.termux.shell;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves a Java-side initial process command for Android 10+ W^X.
 *
 * <p>ELF files under the app files directory must be loaded through the
 * system linker. Scripts must never be handed to the linker directly:
 * the linker only accepts ELF and fails with "bad ELF magic" for a
 * shebang script such as $PREFIX/bin/login. This resolver therefore
 * mirrors the native libzt-exec child-process rules:</p>
 *
 * <ul>
 *   <li>ELF -&gt; linker64/linker &lt;elf&gt; [args] when under app files</li>
 *   <li>shebang script -&gt; resolve its interpreter recursively, then
 *       linker &lt;interpreter-elf&gt; [interpreter-arg] &lt;script&gt; [args]</li>
 *   <li>#!/usr/bin/env [-S] prog [args] -&gt; resolve prog the same way;
 *       complex env options/assignments keep the real env program</li>
 *   <li>text script without shebang -&gt; $PREFIX/bin/sh &lt;script&gt;</li>
 *   <li>binary non-ELF -&gt; readable error command, exit 126</li>
 * </ul>
 *
 * <p>Pure Java (no Android APIs) so it is host-unit-testable.</p>
 */
public final class ZtExecCommandResolver {

    static final int MAX_INTERPRETER_DEPTH = 8;
    private static final int HEAD_BYTES = 8192;

    private final String filesDir;
    private final String prefixDir;
    private final String binDir;

    public ZtExecCommandResolver(String filesDir, String prefixDir) {
        this.filesDir = stripTrailingSlash(filesDir);
        this.prefixDir = stripTrailingSlash(prefixDir);
        this.binDir = this.prefixDir + "/bin";
    }

    public String[] resolve(String executable, String[] arguments) {
        List<String> trailing = new ArrayList<>();
        if (arguments != null) Collections.addAll(trailing, arguments);
        List<String> resolved = resolveTarget(normalizeExecutable(executable), trailing,
            0, new HashSet<>());
        return resolved.toArray(new String[0]);
    }

    /**
     * Insert a login-shell flag into a linker-wrapped command, but only
     * when the original executable itself is the shell ELF. For a script
     * such as $PREFIX/bin/login (shebang #!.../bin/sh) the resolved
     * program is sh with the script as argument; adding -l there would
     * make sh read profile files before running login, changing the
     * original login behaviour, so it must not be added.
     */
    public static String[] withLoginFlag(String[] commandArgs, String originalExecutable,
                                         boolean isLoginShell) {
        if (!isLoginShell || commandArgs == null || commandArgs.length < 2
            || !isLinker(commandArgs[0])) {
            return commandArgs;
        }
        String programPath = commandArgs[1];
        String programBase = basename(programPath);
        String originalBase = basename(originalExecutable);
        if (programBase == null || !programBase.equals(originalBase)) return commandArgs;
        String loginFlag = loginFlagForShell(programBase);
        if (loginFlag == null) return commandArgs;
        for (int i = 2; i < commandArgs.length; i++) {
            String arg = commandArgs[i];
            if ("-l".equals(arg) || "--login".equals(arg)
                || "-c".equals(arg) || "--command".equals(arg)) {
                return commandArgs;
            }
            // Combined short options such as -lc / -cl already request
            // login or command mode.
            if (arg != null && arg.length() > 2 && arg.charAt(0) == '-'
                && arg.charAt(1) != '-'
                && (arg.indexOf('l') >= 0 || arg.indexOf('c') >= 0)) {
                return commandArgs;
            }
        }
        String[] result = new String[commandArgs.length + 1];
        result[0] = commandArgs[0];
        result[1] = commandArgs[1];
        result[2] = loginFlag;
        System.arraycopy(commandArgs, 2, result, 3, commandArgs.length - 2);
        return result;
    }

    public static String loginFlagForShell(String basename) {
        if (basename == null) return null;
        switch (basename) {
            case "bash":
            case "zsh":
            case "fish":
            case "sh":
            case "dash":
            case "ash":
            case "ksh":
            case "mksh":
            case "tcsh":
            case "csh":
                return "-l";
            case "nu":
                return "--login";
            default:
                return null;
        }
    }

    private static boolean isLinker(String path) {
        return "/system/bin/linker64".equals(path) || "/system/bin/linker".equals(path);
    }

    private List<String> resolveTarget(String path, List<String> trailing, int depth,
                                       Set<String> visited) {
        if (depth > MAX_INTERPRETER_DEPTH) {
            return errorCommand("ZeroTermux: interpreter recursion too deep (possible loop) for: " + path);
        }
        String visitKey = canonicalKey(path);
        if (!visited.add(visitKey)) {
            return errorCommand("ZeroTermux: interpreter loop detected at: " + path);
        }
        try {
            File file = new File(path);
            if (file.isDirectory()) {
                return errorCommand("ZeroTermux: cannot execute directory: " + path);
            }
            byte[] head = readHead(file);
            if (head == null) {
                // Missing/unreadable: preserve previous behaviour and let
                // the linker / exec report the real error.
                return wrapIfNeeded(path, trailing, 2);
            }
            if (isElf(head)) {
                return wrapIfNeeded(path, trailing, elfClass(head));
            }
            Shebang shebang = parseShebang(head);
            if (shebang != null) {
                return resolveShebang(path, shebang, trailing, depth, visited);
            }
            if (isProbablyText(head)) {
                // No shebang: run with $PREFIX/bin/sh, resolved recursively
                // in case sh itself is a script/symlink to a script.
                List<String> nextTrailing = new ArrayList<>();
                nextTrailing.add(path);
                nextTrailing.addAll(trailing);
                return resolveTarget(binDir + "/sh", nextTrailing, depth + 1, visited);
            }
            return errorCommand("ZeroTermux: cannot execute binary file (not ELF, magic "
                + magicHex(head) + "): " + path);
        } finally {
            visited.remove(visitKey);
        }
    }

    private List<String> resolveShebang(String scriptPath, Shebang shebang,
                                        List<String> trailing, int depth,
                                        Set<String> visited) {
        String interpreter = mapInterpreter(shebang.interpreter, scriptPath);
        if ("env".equals(basename(interpreter))) {
            return resolveEnv(scriptPath, interpreter, shebang.rest, trailing, depth, visited);
        }
        List<String> nextTrailing = new ArrayList<>();
        if (!shebang.rest.isEmpty()) {
            // Kernel semantics: the rest of the shebang line is a single
            // optional argument to the interpreter.
            nextTrailing.add(shebang.rest);
        }
        nextTrailing.add(scriptPath);
        nextTrailing.addAll(trailing);
        return resolveTarget(interpreter, nextTrailing, depth + 1, visited);
    }

    private List<String> resolveEnv(String scriptPath, String envPath, String rest,
                                    List<String> trailing, int depth,
                                    Set<String> visited) {
        List<String> tokens = tokenize(rest);
        int i = 0;
        boolean complex = false;
        while (i < tokens.size()) {
            String token = tokens.get(i);
            if ("-S".equals(token) || "--split-string".equals(token)) {
                // Tokens are already split by tokenize(); keep parsing.
                i++;
            } else if (token.startsWith("-S") && token.length() > 2) {
                tokens.set(i, token.substring(2));
            } else if ("--".equals(token)) {
                i++;
                break;
            } else if (isAssignment(token)) {
                complex = true;
                i++;
            } else if (token.startsWith("-") && token.length() > 1) {
                // -i/-u/-C/--unset/... change the environment or cwd;
                // only the real env program can honour them.
                complex = true;
                if (("-u".equals(token) || "--unset".equals(token)
                    || "-C".equals(token) || "--chdir".equals(token))
                    && i + 1 < tokens.size()) {
                    i += 2;
                } else {
                    i++;
                }
            } else {
                break;
            }
        }
        if (i >= tokens.size()) {
            return errorCommand("ZeroTermux: env shebang without a program in: " + scriptPath);
        }
        if (complex) {
            List<String> nextTrailing = new ArrayList<>(tokens);
            nextTrailing.add(scriptPath);
            nextTrailing.addAll(trailing);
            return resolveTarget(envPath, nextTrailing, depth + 1, visited);
        }
        String program = resolveEnvProgram(tokens.get(i), scriptPath);
        List<String> nextTrailing = new ArrayList<>();
        nextTrailing.addAll(tokens.subList(i + 1, tokens.size()));
        nextTrailing.add(scriptPath);
        nextTrailing.addAll(trailing);
        return resolveTarget(program, nextTrailing, depth + 1, visited);
    }

    private String resolveEnvProgram(String program, String scriptPath) {
        if (program.contains("/")) return mapInterpreter(program, scriptPath);
        File candidate = new File(binDir, program);
        if (candidate.exists()) return candidate.getAbsolutePath();
        // Not installed in prefix: leave the bare name for PATH lookup by
        // the eventual exec (system programs such as sh).
        return program;
    }

    private String mapInterpreter(String interpreter, String scriptPath) {
        if (interpreter.startsWith("/bin/") || interpreter.startsWith("/usr/bin/")
            || interpreter.startsWith("/usr/local/bin/")) {
            String base = basename(interpreter);
            File candidate = new File(binDir, base);
            if (candidate.exists()) return candidate.getAbsolutePath();
            if ("sh".equals(base)) return "/system/bin/sh";
            return candidate.getAbsolutePath();
        }
        if (interpreter.startsWith("/")) return interpreter;
        if (interpreter.contains("/")) {
            File parent = new File(scriptPath).getParentFile();
            if (parent != null) return new File(parent, interpreter).getAbsolutePath();
            return interpreter;
        }
        return binDir + "/" + interpreter;
    }

    private String normalizeExecutable(String executable) {
        if (executable == null || executable.isEmpty()) return executable;
        if (!executable.contains("/")) {
            File candidate = new File(binDir, executable);
            if (candidate.exists()) return candidate.getAbsolutePath();
            // Normal-session PATH contains only $PREFIX/bin, so a bare
            // system program (logcat, getprop, ...) would not be found by
            // execvp. Resolve it to an absolute system path instead.
            for (String dir : new String[]{"/system/bin", "/system/xbin"}) {
                File systemCandidate = new File(dir, executable);
                if (systemCandidate.exists()) return systemCandidate.getAbsolutePath();
            }
            return executable;
        }
        if (executable.startsWith("/bin/") || executable.startsWith("/usr/bin/")
            || executable.startsWith("/usr/local/bin/")) {
            return mapInterpreter(executable, executable);
        }
        return executable;
    }

    private List<String> wrapIfNeeded(String program, List<String> trailing, int elfClass) {
        List<String> result = new ArrayList<>();
        if (isUnderFilesDir(program)) {
            result.add(elfClass == 1 ? "/system/bin/linker" : "/system/bin/linker64");
        }
        result.add(program);
        result.addAll(trailing);
        return result;
    }

    public boolean isUnderFilesDir(String path) {
        if (path == null) return false;
        // Scope must match native is_app_data_path(): any executable under
        // the app private data dir (files/, cache/, or the data root where
        // legacy busybox copies live) is W^X-blocked for direct exec.
        return isUnderDir(path, filesDir) || isUnderDir(path, prefixDir)
            || path.startsWith("/data/user/0/com.termux/")
            || path.startsWith("/data/data/com.termux/")
            || (path.startsWith("/data/user/") && path.contains("/com.termux/"));
    }

    private static boolean isUnderDir(String path, String dir) {
        return dir != null && (path.equals(dir) || path.startsWith(dir + "/"));
    }

    private static List<String> errorCommand(String message) {
        return Arrays.asList("/system/bin/sh", "-c",
            "printf '%s\\n' \"$1\" >&2; exit 126", "sh", message);
    }

    private static byte[] readHead(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[HEAD_BYTES];
            int total = 0;
            int read;
            while (total < buffer.length
                && (read = in.read(buffer, total, buffer.length - total)) > 0) {
                total += read;
                if (total >= 4 && buffer[0] == 0x7F && buffer[1] == 'E') break;
                // For scripts only the first line matters; stop at newline
                // once we have a complete shebang line.
                boolean newline = false;
                for (int i = 0; i < total; i++) {
                    if (buffer[i] == '\n') { newline = true; break; }
                }
                if (newline && total >= 2 && buffer[0] == '#' && buffer[1] == '!') break;
            }
            if (total == 0) return new byte[0];
            return Arrays.copyOf(buffer, total);
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    private static boolean isElf(byte[] head) {
        return head.length >= 4 && head[0] == 0x7F && head[1] == 'E'
            && head[2] == 'L' && head[3] == 'F';
    }

    private static int elfClass(byte[] head) {
        return head.length >= 5 ? head[4] : 2;
    }

    private static Shebang parseShebang(byte[] head) {
        if (head.length < 3 || head[0] != '#' || head[1] != '!') return null;
        int end = 0;
        while (end < head.length && head[end] != '\n') end++;
        String line = new String(head, 0, end, StandardCharsets.UTF_8);
        if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
        String body = line.substring(2).trim();
        if (body.isEmpty()) return null;
        int split = -1;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == ' ' || c == '\t') { split = i; break; }
        }
        if (split < 0) return new Shebang(body, "");
        return new Shebang(body.substring(0, split), body.substring(split).trim());
    }

    private static boolean isProbablyText(byte[] head) {
        if (head.length == 0) return true;
        int control = 0;
        for (byte b : head) {
            int v = b & 0xFF;
            if (v == 0) return false;
            if (v < 0x09 || (v > 0x0D && v < 0x20) || v == 0x7F) control++;
        }
        return control * 10 <= head.length;
    }

    private static String magicHex(byte[] head) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(4, head.length); i++) {
            sb.append(String.format("%02x", head[i] & 0xFF));
        }
        return sb.toString();
    }

    private static boolean isAssignment(String token) {
        int eq = token.indexOf('=');
        if (eq <= 0) return false;
        for (int i = 0; i < eq; i++) {
            char c = token.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                || c == '_' || (i > 0 && c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    /** Split env -S style text honouring simple single/double quotes. */
    static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null) return tokens;
        StringBuilder current = new StringBuilder();
        char quote = 0;
        boolean hasCurrent = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                } else if (c == '\\' && quote == '"' && i + 1 < text.length()) {
                    current.append(text.charAt(++i));
                } else {
                    current.append(c);
                }
                hasCurrent = true;
            } else if (c == '\'' || c == '"') {
                quote = c;
                hasCurrent = true;
            } else if (c == '\\' && i + 1 < text.length()) {
                current.append(text.charAt(++i));
                hasCurrent = true;
            } else if (c == ' ' || c == '\t') {
                if (hasCurrent) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    hasCurrent = false;
                }
            } else {
                current.append(c);
                hasCurrent = true;
            }
        }
        if (hasCurrent) tokens.add(current.toString());
        return tokens;
    }

    private static String canonicalKey(String path) {
        try {
            return new File(path).getCanonicalPath();
        } catch (IOException e) {
            return path;
        }
    }

    static String basename(String path) {
        if (path == null) return null;
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String stripTrailingSlash(String path) {
        if (path == null) return null;
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static final class Shebang {
        final String interpreter;
        final String rest;

        Shebang(String interpreter, String rest) {
            this.interpreter = interpreter;
            this.rest = rest;
        }
    }
}
