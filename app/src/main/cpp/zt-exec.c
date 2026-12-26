/* ZeroTermux system-linker exec interceptor (LD_PRELOAD).
 *
 * Android 10+ (targetSdk >= 29) SELinux W^X policy forbids execve() of files
 * in the app private data directory (PREFIX/bin). Following the approach
 * proven by the Termux Google Play build (termux-play-store/termux-exec),
 * ELF files under the app data dir are executed indirectly through the
 * system dynamic linker: execve("/system/bin/linker64", ["linker64",
 * "/abs/path/to/elf", args...]). NOTE: bionic linker has no argv0-option
 * option (glibc ld.so does); it treats argv[1] as the program path and
 * fails with 'error: expected absolute path: "argv0-option"' on real devices.
 * Program argv0 therefore becomes the ELF path; a login-shell argv0
 * ("-bash") is mapped to -l/--login for known shells. The kernel/SELinux only
 * sees the system linker being executed; the linker maps the ELF (dlopen-
 * style mapping of app data files remains allowed).
 *
 * Scripts are handled by parsing the shebang, mapping /bin, /usr/bin and
 * /usr/local/bin interpreters to $PREFIX/bin, and running the interpreter
 * through the linker with the script as its argument.
 *
 * Environment:
 *   ZT_EXEC__FILES_DIR  app files dir (default /data/data/com.termux/files)
 *   ZT_EXEC__PREFIX     Termux prefix (default $FILES_DIR/usr)
 *   ZT_EXEC__PRELOAD    absolute path of this library (for env injection)
 *   ZT_EXEC__PROC_SELF_EXE  set for children; readlink("/proc/self/exe")
 *                           returns it instead of the linker path
 *   ZT_EXEC__DISABLE=1  disable interception in this process (proot/guest)
 *   ZT_EXEC__DISABLE_CHILD=1  wrap this exec, but child runs disabled
 *
 * Known boundaries: direct execve syscalls bypassing libc wrappers,
 * statically linked binaries (no PT_INTERP for the linker to load),
 * setuid binaries (LD_PRELOAD ignored by the linker), and programs that
 * drop LD_PRELOAD from their environment before spawning children.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <spawn.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#include "zt-exec-logic.h"

extern char **environ;

typedef int (*execve_fn)(const char *, char *const *, char *const *);
typedef int (*posix_spawn_fn)(pid_t *, const char *,
                              const posix_spawn_file_actions_t *,
                              const posix_spawnattr_t *,
                              char *const *, char *const *);

static execve_fn real_execve_fn(void) {
    static execve_fn fn;
    if (!fn) fn = (execve_fn)dlsym(RTLD_NEXT, "execve");
    return fn;
}

static const char *files_dir(void) {
    const char *d = getenv("ZT_EXEC__FILES_DIR");
    return (d && *d) ? d : "/data/data/com.termux/files";
}

static void prefix_dir(char *out, size_t size) {
    const char *p = getenv("PREFIX");
    if (!p || !*p) p = getenv("ZT_EXEC__PREFIX");
    if (p && *p) {
        snprintf(out, size, "%s", p);
    } else {
        snprintf(out, size, "%s/usr", files_dir());
    }
}

static int interception_disabled(void) {
    const char *d = getenv("ZT_EXEC__DISABLE");
    return d && strcmp(d, "1") == 0;
}

static int is_app_data_path(const char *abs_path) {
    char prefix[PATH_MAX];
    prefix_dir(prefix, sizeof(prefix));
    if (zt_is_under_dir(abs_path, files_dir())) return 1;
    if (zt_is_under_dir(abs_path, prefix)) return 1;
    /* Multi-user /data/user/<id>/com.termux/... */
    if (strncmp(abs_path, "/data/user/", 11) == 0 &&
        strstr(abs_path, "/com.termux/") != NULL) return 1;
    if (strncmp(abs_path, "/data/data/com.termux/", 22) == 0) return 1;
    return 0;
}

/* Resolve path to an absolute path. Handles PATH search for bare names and
 * /bin, /usr/bin mapping to $PREFIX/bin. Returns malloc'd string or NULL. */
static char *resolve_path(const char *path, char *const envp[]) {
    if (!path || !*path) return NULL;
    char prefix[PATH_MAX];
    prefix_dir(prefix, sizeof(prefix));
    char mapped[PATH_MAX];
    if (zt_map_interpreter(path, prefix, mapped, sizeof(mapped)) &&
        access(mapped, F_OK) == 0) {
        return strdup(mapped);
    }
    if (strchr(path, '/')) {
        if (path[0] == '/') return strdup(path);
        char cwd[PATH_MAX];
        if (!getcwd(cwd, sizeof(cwd))) return strdup(path);
        char *out = NULL;
        if (asprintf(&out, "%s/%s", cwd, path) < 0) return NULL;
        return out;
    }
    /* Bare name: search PATH from envp, then environ, then $PREFIX/bin. */
    const char *path_env = NULL;
    if (envp) {
        for (int i = 0; envp[i]; i++) {
            if (strncmp(envp[i], "PATH=", 5) == 0) { path_env = envp[i] + 5; break; }
        }
    }
    if (!path_env) path_env = getenv("PATH");
    char search[PATH_MAX * 2];
    snprintf(search, sizeof(search), "%s/bin:%s", prefix, path_env ? path_env : "");
    char *save = NULL;
    for (char *dir = strtok_r(search, ":", &save); dir;
         dir = strtok_r(NULL, ":", &save)) {
        if (!*dir) continue;
        char cand[PATH_MAX];
        snprintf(cand, sizeof(cand), "%s/%s", dir, path);
        if (access(cand, X_OK) == 0 || access(cand, F_OK) == 0)
            return strdup(cand);
    }
    /* Not found: return $PREFIX/bin/<name> so error paths stay meaningful. */
    char *out = NULL;
    if (asprintf(&out, "%s/bin/%s", prefix, path) < 0) return NULL;
    return out;
}

static int count_argv(char *const argv[]) {
    int n = 0;
    if (argv) while (argv[n]) n++;
    return n;
}

/* Build envp copy ensuring LD_PRELOAD contains this library and
 * ZT_EXEC__PROC_SELF_EXE is set. Returns malloc'd array (strings borrowed
 * except the two we allocate, leaked intentionally: exec replaces image). */
static char **build_env(char *const envp[], const char *proc_self_exe) {
    const char *preload = getenv("ZT_EXEC__PRELOAD");
    if (!preload || !*preload) {
        Dl_info info;
        if (dladdr((void *)build_env, &info) && info.dli_fname && info.dli_fname[0] == '/')
            preload = info.dli_fname;
    }
    int n = count_argv(envp);
    char **out = calloc(n + 7, sizeof(char *));
    if (!out) return (char **)envp;
    int o = 0, have_preload = 0;
    int have_files = 0, have_prefix = 0, have_zt_preload = 0, disable_child = 0;
    for (int i = 0; i < n; i++) {
        if (strncmp(envp[i], "ZT_EXEC__PROC_SELF_EXE=", 23) == 0) continue;
        if (strncmp(envp[i], "ZT_EXEC__IN_LINKER=", 19) == 0) continue;
        if (strncmp(envp[i], "ZT_EXEC__DISABLE_CHILD=", 23) == 0) {
            /* Wrap THIS exec (proot本体仍需 linker), but the child image
             * runs with interception disabled so guest execs go direct.
             * Plain DISABLE=1 exported by a shell would skip wrapping the
             * proot binary itself and hit W^X. */
            if (strcmp(envp[i] + 23, "1") == 0) disable_child = 1;
            continue;
        }
        if (strncmp(envp[i], "ZT_EXEC__DISABLE=", 17) == 0) {
            /* Passed via envp (not inherited): wrap this exec, disable child. */
            if (strcmp(envp[i] + 17, "1") == 0) disable_child = 1;
            continue;
        }
        if (strncmp(envp[i], "ZT_EXEC__FILES_DIR=", 19) == 0) have_files = 1;
        if (strncmp(envp[i], "ZT_EXEC__PREFIX=", 16) == 0) have_prefix = 1;
        if (strncmp(envp[i], "ZT_EXEC__PRELOAD=", 17) == 0) have_zt_preload = 1;
        if (strncmp(envp[i], "LD_PRELOAD=", 11) == 0) {
            have_preload = 1;
            if (preload && !strstr(envp[i], preload)) {
                char *merged = NULL;
                if (asprintf(&merged, "LD_PRELOAD=%s:%s", preload, envp[i] + 11) >= 0) {
                    out[o++] = merged;
                    continue;
                }
            }
        }
        out[o++] = envp[i];
    }
    if (!have_preload && preload) {
        char *kv = NULL;
        if (asprintf(&kv, "LD_PRELOAD=%s", preload) >= 0) out[o++] = kv;
    }
    if (proc_self_exe) {
        char *kv = NULL;
        if (asprintf(&kv, "ZT_EXEC__PROC_SELF_EXE=%s", proc_self_exe) >= 0)
            out[o++] = kv;
    }
    /* A child that cleared its environment (env -i, execle with a fresh
     * envp) must not lose the interceptor coordinates: without them the
     * multi-user files dir would be guessed wrong. Reinject from the
     * current process values. */
    if (!have_files) {
        char *kv = NULL;
        if (asprintf(&kv, "ZT_EXEC__FILES_DIR=%s", files_dir()) >= 0) out[o++] = kv;
    }
    if (!have_prefix) {
        char prefix[PATH_MAX];
        prefix_dir(prefix, sizeof(prefix));
        char *kv = NULL;
        if (asprintf(&kv, "ZT_EXEC__PREFIX=%s", prefix) >= 0) out[o++] = kv;
    }
    if (!have_zt_preload && preload) {
        char *kv = NULL;
        if (asprintf(&kv, "ZT_EXEC__PRELOAD=%s", preload) >= 0) out[o++] = kv;
    }
    if (disable_child) out[o++] = "ZT_EXEC__DISABLE=1";
    out[o] = NULL;
    return out;
}

/* Core transform. Given resolved absolute target and original argv/envp,
 * either call real execve directly (system files) or via system linker.
 * Never returns on success; returns -1 with errno set on failure. */
static int zt_execve_resolved_inner(const char *abs_path, char *const argv[],
                              char *const envp[]);
static int zt_execve_resolved(const char *abs_path, char *const argv[],
                              char *const envp[]) {
    static __thread int depth;
    if (depth > 8) { errno = ELOOP; return -1; }
    depth++;
    int rc = zt_execve_resolved_inner(abs_path, argv, envp);
    depth--;
    return rc;
}
static int zt_execve_resolved_inner(const char *abs_path, char *const argv[],
                              char *const envp[]) {
    execve_fn real_fn = real_execve_fn();
    if (!real_fn) { errno = ENOSYS; return -1; }
    /* Re-entry guard: a linker wrapper that execs the target itself must
     * not be intercepted again (would loop). The marker is stripped from
     * the child environment so nested execs are intercepted normally. */
    /* Check the marker in the envp being passed, not only getenv():
     * shells may construct envp for exec without updating their own
     * environ, and callers may pass a custom environment. */
    const char *in_linker = NULL;
    if (envp) {
        for (int i = 0; envp[i]; i++) {
            if (strncmp(envp[i], "ZT_EXEC__IN_LINKER=", 19) == 0) {
                in_linker = envp[i] + 19;
                break;
            }
        }
    }
    if (!in_linker) in_linker = getenv("ZT_EXEC__IN_LINKER");
    if (in_linker && strcmp(in_linker, "1") == 0) {
        return real_fn(abs_path, argv, build_env(envp, abs_path));
    }
    if (interception_disabled() || !is_app_data_path(abs_path)) {
        return real_fn(abs_path, argv, envp);
    }
    int fd = open(abs_path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return real_fn(abs_path, argv, envp);
    unsigned char head[512];
    ssize_t got = read(fd, head, sizeof(head) - 1);
    close(fd);
    if (got <= 0) return real_fn(abs_path, argv, envp);
    head[got] = '\0';

    char prefix[PATH_MAX];
    prefix_dir(prefix, sizeof(prefix));
    int argc = count_argv(argv);
    const char *argv0 = (argc > 0 && argv[0]) ? argv[0] : abs_path;

    const char *elf_path = NULL;      /* ELF to load via linker */
    const char *script_path = NULL;   /* script passed to interpreter */
    char interp_buf[PATH_MAX];
    char optarg_buf[256];
    optarg_buf[0] = '\0';
    /* Extra interpreter arguments (env tokens); strings live in
     * env_tokens_buf / optarg_buf for the duration of this call. */
    const char *interp_args[32];
    int interp_argc = 0;
    char env_tokens_buf[512];
    env_tokens_buf[0] = '\0';
    int elf_class = 2;

    if (zt_is_elf(head, (size_t)got)) {
        elf_path = abs_path;
        elf_class = zt_elf_class(head, (size_t)got);
    } else if (zt_parse_shebang((const char *)head, (size_t)got,
                                 interp_buf, sizeof(interp_buf),
                                 optarg_buf, sizeof(optarg_buf))) {
        char mapped[PATH_MAX];
        const char *interp = interp_buf;
        if (zt_map_interpreter(interp_buf, prefix, mapped, sizeof(mapped)))
            interp = mapped;
        const char *base = strrchr(interp, '/');
        base = base ? base + 1 : interp;
        if (strcmp(base, "env") == 0 && optarg_buf[0]) {
            /* Tokenize the env argument string. Simple form
             * "env [-S] prog [args...]" resolves prog directly and
             * preserves its arguments; complex options/assignments
             * (-i, -u, -C, VAR=val) keep the real env program so its
             * semantics are honoured. Mirrors ZtExecCommandResolver. */
            snprintf(env_tokens_buf, sizeof(env_tokens_buf), "%s", optarg_buf);
            char *tokens[32];
            int ntok = 0;
            char *save = NULL;
            for (char *tok = strtok_r(env_tokens_buf, " \t", &save);
                 tok && ntok < 32;
                 tok = strtok_r(NULL, " \t", &save)) {
                tokens[ntok++] = tok;
            }
            int i = 0, complex = 0;
            while (i < ntok) {
                char *tok = tokens[i];
                if (strcmp(tok, "-S") == 0 || strcmp(tok, "--split-string") == 0) {
                    i++;
                } else if (strncmp(tok, "-S", 2) == 0 && tok[2]) {
                    tokens[i] = tok + 2;
                } else if (strcmp(tok, "--") == 0) {
                    i++;
                    break;
                } else if (strchr(tok, '=') && tok[0] != '-' &&
                           strchr(tok, '=') > tok) {
                    complex = 1;
                    i++;
                } else if (tok[0] == '-' && tok[1]) {
                    complex = 1;
                    if ((strcmp(tok, "-u") == 0 || strcmp(tok, "--unset") == 0 ||
                         strcmp(tok, "-C") == 0 || strcmp(tok, "--chdir") == 0) &&
                        i + 1 < ntok)
                        i += 2;
                    else
                        i++;
                } else {
                    break;
                }
            }
            if (i >= ntok) { errno = ENOEXEC; return -1; }
            if (!complex) {
                char *resolved = resolve_path(tokens[i], envp);
                if (!resolved) { errno = ENOENT; return -1; }
                char **new_argv = calloc(argc + ntok + 2, sizeof(char *));
                if (!new_argv) { errno = ENOMEM; return -1; }
                int o = 0;
                new_argv[o++] = resolved;
                for (int j = i + 1; j < ntok; j++) new_argv[o++] = tokens[j];
                new_argv[o++] = (char *)abs_path;
                for (int j = 1; j < argc; j++) new_argv[o++] = argv[j];
                new_argv[o] = NULL;
                return zt_execve_resolved(resolved, new_argv, envp);
            }
            /* Complex env: run env itself with all tokens + script. */
            for (int j = 0; j < ntok && interp_argc < 32; j++)
                interp_args[interp_argc++] = tokens[j];
            optarg_buf[0] = '\0';
        } else if (optarg_buf[0]) {
            /* Kernel semantics: single optional interpreter argument. */
            interp_args[interp_argc++] = optarg_buf;
        }
        if (!is_app_data_path(interp)) {
            /* System interpreter (e.g. /system/bin/sh): exec it directly
             * with the script; kernel shebang handling is bypassed. */
            char **new_argv = calloc(argc + interp_argc + 3, sizeof(char *));
            if (!new_argv) { errno = ENOMEM; return -1; }
            int o = 0;
            new_argv[o++] = (char *)interp;
            for (int j = 0; j < interp_argc; j++) new_argv[o++] = (char *)interp_args[j];
            new_argv[o++] = (char *)abs_path;
            for (int j = 1; j < argc; j++) new_argv[o++] = argv[j];
            new_argv[o] = NULL;
            return real_fn(interp, new_argv, build_env(envp, abs_path));
        }
        /* Interpreter under app data may itself be a script (nested
         * shebang) or ELF: recurse through the same resolution so a
         * script interpreter is never handed to the linker directly.
         * Depth guard in zt_execve_resolved prevents loops. */
        {
            char interp_copy[PATH_MAX];
            snprintf(interp_copy, sizeof(interp_copy), "%s", interp);
            char **new_argv = calloc(argc + interp_argc + 3, sizeof(char *));
            if (!new_argv) { errno = ENOMEM; return -1; }
            int o = 0;
            new_argv[o++] = interp_copy;
            for (int j = 0; j < interp_argc; j++) new_argv[o++] = (char *)interp_args[j];
            new_argv[o++] = (char *)abs_path;
            for (int j = 1; j < argc; j++) new_argv[o++] = argv[j];
            new_argv[o] = NULL;
            return zt_execve_resolved(interp_copy, new_argv, envp);
        }
    } else {
        /* No shebang: binary non-ELF is ENOEXEC (shell reports it);
         * text runs with $PREFIX/bin/sh like Termux does. */
        int is_binary = 0;
        for (ssize_t j = 0; j < got; j++) {
            if (head[j] == '\0') { is_binary = 1; break; }
        }
        if (is_binary) { errno = ENOEXEC; return -1; }
        char sh_path[PATH_MAX];
        snprintf(sh_path, sizeof(sh_path), "%s/bin/sh", prefix);
        char **new_argv = calloc(argc + 2, sizeof(char *));
        if (!new_argv) { errno = ENOMEM; return -1; }
        int o = 0;
        new_argv[o++] = sh_path;
        new_argv[o++] = (char *)abs_path;
        for (int j = 1; j < argc; j++) new_argv[o++] = argv[j];
        new_argv[o] = NULL;
        return zt_execve_resolved(sh_path, new_argv, envp);
    }

    const char *linker_override = getenv("ZT_EXEC__LINKER");
    const char *linker = (linker_override && *linker_override) ? linker_override
                         : (elf_class == 1) ? "/system/bin/linker"
                                            : "/system/bin/linker64";
    /* argv: linker64 <elf> [-l] [optarg] [script] [orig args...]
     * Login shell: original argv0 like "-bash" cannot be preserved through
     * the linker, so pass -l/--login for known shells instead. */
    const char *login_flag = NULL;
    if (!script_path && argv0 && argv0[0] == '-' && argv0[1]) {
        const char *shell = strrchr(argv0, '/');
        shell = shell ? shell + 1 : argv0 + 1;
        int already = 0;
        for (int i = 1; i < argc; i++) {
            if (strcmp(argv[i], "-l") == 0 || strcmp(argv[i], "--login") == 0 ||
                strcmp(argv[i], "-c") == 0 || strcmp(argv[i], "--command") == 0)
                already = 1;
        }
        if (!already) {
            if (strcmp(shell, "bash") == 0 || strcmp(shell, "zsh") == 0 ||
                strcmp(shell, "fish") == 0 || strcmp(shell, "sh") == 0 ||
                strcmp(shell, "dash") == 0 || strcmp(shell, "ash") == 0 ||
                strcmp(shell, "ksh") == 0 || strcmp(shell, "mksh") == 0 ||
                strcmp(shell, "tcsh") == 0 || strcmp(shell, "csh") == 0)
                login_flag = "-l";
            else if (strcmp(shell, "nu") == 0)
                login_flag = "--login";
        }
    }
    char **new_argv = calloc(argc + interp_argc + 7, sizeof(char *));
    if (!new_argv) { errno = ENOMEM; return -1; }
    int o = 0;
    new_argv[o++] = (char *)linker;
    new_argv[o++] = (char *)elf_path;
    if (login_flag) new_argv[o++] = (char *)login_flag;
    if (script_path) {
        for (int j = 0; j < interp_argc; j++) new_argv[o++] = (char *)interp_args[j];
        new_argv[o++] = (char *)script_path;
        for (int i = 1; i < argc; i++) new_argv[o++] = argv[i];
    } else {
        for (int i = 1; i < argc; i++) new_argv[o++] = argv[i];
    }
    new_argv[o] = NULL;
    return real_fn(linker, new_argv, build_env(envp, abs_path));
}

int execve(const char *path, char *const argv[], char *const envp[]) {
    char *resolved = resolve_path(path, envp);
    if (!resolved) { errno = ENOENT; return -1; }
    int rc = zt_execve_resolved(resolved, argv, envp ? envp : environ);
    int saved = errno;
    free(resolved);
    errno = saved;
    return rc;
}

int execv(const char *path, char *const argv[]) {
    return execve(path, argv, environ);
}

int execvp(const char *file, char *const argv[]) {
    return execve(file, argv, environ);
}

int execvP(const char *file, const char *search_path, char *const argv[]) {
    (void)search_path;
    return execve(file, argv, environ);
}

static char **va_to_argv(const char *arg0, va_list ap, char ***envp_out) {
    int cap = 16, n = 0;
    char **argv = calloc(cap, sizeof(char *));
    if (!argv) return NULL;
    argv[n++] = (char *)arg0;
    for (;;) {
        char *a = va_arg(ap, char *);
        if (n + 2 >= cap) {
            cap *= 2;
            argv = realloc(argv, cap * sizeof(char *));
            if (!argv) return NULL;
        }
        argv[n++] = a;
        if (!a) break;
    }
    if (envp_out) *envp_out = va_arg(ap, char **);
    return argv;
}

int execl(const char *path, const char *arg0, ...) {
    va_list ap; va_start(ap, arg0);
    char **argv = va_to_argv(arg0, ap, NULL);
    va_end(ap);
    if (!argv) { errno = ENOMEM; return -1; }
    return execve(path, argv, environ);
}

int execlp(const char *file, const char *arg0, ...) {
    va_list ap; va_start(ap, arg0);
    char **argv = va_to_argv(arg0, ap, NULL);
    va_end(ap);
    if (!argv) { errno = ENOMEM; return -1; }
    return execve(file, argv, environ);
}

int execle(const char *path, const char *arg0, ...) {
    va_list ap; va_start(ap, arg0);
    char **envp = NULL;
    char **argv = va_to_argv(arg0, ap, &envp);
    va_end(ap);
    if (!argv) { errno = ENOMEM; return -1; }
    return execve(path, argv, envp);
}

int posix_spawn(pid_t *pid, const char *path,
                const posix_spawn_file_actions_t *file_actions,
                const posix_spawnattr_t *attrp,
                char *const argv[], char *const envp[]) {
    static posix_spawn_fn real_fn;
    if (!real_fn) real_fn = (posix_spawn_fn)dlsym(RTLD_NEXT, "posix_spawn");
    if (!real_fn) return ENOSYS;
    char *resolved = resolve_path(path, envp);
    if (!resolved) return ENOENT;
    if (interception_disabled() || !is_app_data_path(resolved)) {
        int rc = real_fn(pid, resolved, file_actions, attrp, argv,
                         envp ? envp : environ);
        free(resolved);
        return rc;
    }
    /* Reuse the execve transform in a forked child to keep one code path;
     * posix_spawn semantics (file actions/attrs) are approximated: file
     * actions are not applied. Most Termux workloads use fork+exec; spawn
     * with complex file actions is a documented boundary. */
    pid_t child = fork();
    if (child < 0) { int e = errno; free(resolved); return e; }
    if (child == 0) {
        zt_execve_resolved(resolved, argv, envp ? envp : environ);
        _exit(127);
    }
    if (pid) *pid = child;
    free(resolved);
    return 0;
}

int posix_spawnp(pid_t *pid, const char *file,
                 const posix_spawn_file_actions_t *file_actions,
                 const posix_spawnattr_t *attrp,
                 char *const argv[], char *const envp[]) {
    return posix_spawn(pid, file, file_actions, attrp, argv, envp);
}

int system(const char *command) {
    if (!command) return 1;
    char prefix[PATH_MAX];
    prefix_dir(prefix, sizeof(prefix));
    char sh[PATH_MAX];
    snprintf(sh, sizeof(sh), "%s/bin/sh", prefix);
    if (access(sh, F_OK) != 0) snprintf(sh, sizeof(sh), "/system/bin/sh");
    pid_t pid = fork();
    if (pid < 0) return -1;
    if (pid == 0) {
        char *argv[] = { sh, (char *)"-c", (char *)command, NULL };
        execve(sh, argv, environ);
        _exit(127);
    }
    int status = 0;
    while (waitpid(pid, &status, 0) < 0) {
        if (errno != EINTR) return -1;
    }
    return status;
}

FILE *popen(const char *command, const char *type) {
    if (!command || !type || (type[0] != 'r' && type[0] != 'w')) {
        errno = EINVAL;
        return NULL;
    }
    int fds[2];
    if (pipe(fds) != 0) return NULL;
    pid_t pid = fork();
    if (pid < 0) { close(fds[0]); close(fds[1]); return NULL; }
    if (pid == 0) {
        if (type[0] == 'r') {
            dup2(fds[1], STDOUT_FILENO);
        } else {
            dup2(fds[0], STDIN_FILENO);
        }
        close(fds[0]); close(fds[1]);
        char prefix[PATH_MAX];
        prefix_dir(prefix, sizeof(prefix));
        char sh[PATH_MAX];
        snprintf(sh, sizeof(sh), "%s/bin/sh", prefix);
        if (access(sh, F_OK) != 0) snprintf(sh, sizeof(sh), "/system/bin/sh");
        char *argv[] = { sh, (char *)"-c", (char *)command, NULL };
        execve(sh, argv, environ);
        _exit(127);
    }
    if (type[0] == 'r') {
        close(fds[1]);
        return fdopen(fds[0], "r");
    }
    close(fds[0]);
    return fdopen(fds[1], "w");
}

/* /proc/self/exe would point at linker64; report the real program. */
ssize_t readlink(const char *path, char *buf, size_t bufsiz) {
    typedef ssize_t (*readlink_fn)(const char *, char *, size_t);
    static readlink_fn real_fn;
    if (!real_fn) real_fn = (readlink_fn)dlsym(RTLD_NEXT, "readlink");
    const char *self_exe = getenv("ZT_EXEC__PROC_SELF_EXE");
    if (self_exe && *self_exe && path &&
        (strcmp(path, "/proc/self/exe") == 0)) {
        size_t n = strlen(self_exe);
        if (n > bufsiz) n = bufsiz;
        memcpy(buf, self_exe, n);
        return (ssize_t)n;
    }
    if (!real_fn) { errno = ENOSYS; return -1; }
    return real_fn(path, buf, bufsiz);
}
