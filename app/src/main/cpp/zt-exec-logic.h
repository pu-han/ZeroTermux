/* ZeroTermux system-linker exec: pure logic helpers (host-testable).
 * SPDX-License-Identifier: GPL-3.0-only
 */
#ifndef ZT_EXEC_LOGIC_H
#define ZT_EXEC_LOGIC_H

#include <string.h>
#include <stddef.h>

/* True if path is dir itself or under dir/. Both must be absolute. */
static inline int zt_is_under_dir(const char *path, const char *dir) {
    if (!path || !dir || path[0] != '/' || dir[0] != '/') return 0;
    size_t n = strlen(dir);
    while (n > 1 && dir[n - 1] == '/') n--;
    if (strncmp(path, dir, n) != 0) return 0;
    return path[n] == '\0' || path[n] == '/';
}

/* Map a shebang interpreter like /bin/sh, /usr/bin/python3,
 * /usr/local/bin/perl to <prefix>/bin/<basename>.
 * Returns 1 and writes to out if mapped, else 0. */
static inline int zt_map_interpreter(const char *interp, const char *prefix,
                                     char *out, size_t out_size) {
    if (!interp || !prefix) return 0;
    const char *base = strrchr(interp, '/');
    base = base ? base + 1 : interp;
    if (!*base) return 0;
    int mappable = strncmp(interp, "/bin/", 5) == 0 ||
                   strncmp(interp, "/usr/bin/", 9) == 0 ||
                   strncmp(interp, "/usr/local/bin/", 15) == 0 ||
                   strcmp(interp, "/bin") == 0;
    if (!mappable) return 0;
    size_t need = strlen(prefix) + 5 + strlen(base) + 1;
    if (need > out_size) return 0;
    strcpy(out, prefix);
    strcat(out, "/bin/");
    strcat(out, base);
    return 1;
}

/* Parse a shebang line (without trailing newline handling requirements).
 * buf/len: first bytes of file. On success returns 1 and fills interp
 * (NUL-terminated) and optarg (empty string if none; the rest of the line
 * after the interpreter, trimmed, as a single argument like the kernel). */
static inline int zt_parse_shebang(const char *buf, size_t len,
                                   char *interp, size_t interp_size,
                                   char *optarg, size_t optarg_size) {
    if (len < 3 || buf[0] != '#' || buf[1] != '!') return 0;
    /* Reject binary files that merely start with "#!" followed by
     * NUL/control bytes (bad-magic blobs), they are not scripts. */
    for (size_t j = 2; j < len && buf[j] != '\n'; j++) {
        unsigned char c = (unsigned char)buf[j];
        if (c == 0 || (c < 0x20 && c != '\t' && c != '\r') || c == 0x7f)
            return 0;
    }
    size_t i = 2;
    while (i < len && (buf[i] == ' ' || buf[i] == '\t')) i++;
    size_t start = i;
    while (i < len && buf[i] != ' ' && buf[i] != '\t' && buf[i] != '\n' && buf[i] != '\r') i++;
    size_t n = i - start;
    if (n == 0 || n + 1 > interp_size) return 0;
    memcpy(interp, buf + start, n);
    interp[n] = '\0';
    while (i < len && (buf[i] == ' ' || buf[i] == '\t')) i++;
    size_t ostart = i;
    while (i < len && buf[i] != '\n' && buf[i] != '\r') i++;
    while (i > ostart && (buf[i - 1] == ' ' || buf[i - 1] == '\t')) i--;
    size_t on = i - ostart;
    if (on + 1 > optarg_size) return 0;
    memcpy(optarg, buf + ostart, on);
    optarg[on] = '\0';
    return 1;
}

static inline int zt_is_elf(const unsigned char *buf, size_t len) {
    return len >= 4 && buf[0] == 0x7f && buf[1] == 'E' && buf[2] == 'L' && buf[3] == 'F';
}

/* ELF class: 1 = 32-bit, 2 = 64-bit, 0 = unknown. */
static inline int zt_elf_class(const unsigned char *buf, size_t len) {
    if (!zt_is_elf(buf, len) || len < 5) return 0;
    return buf[4];
}

#endif
