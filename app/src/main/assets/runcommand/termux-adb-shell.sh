#!/system/bin/sh
# Enter the Termux environment from an adb/system shell.
# App-data ELF binaries cannot be exec'd directly on targetSdk 37 (W^X):
# start bash through the system linker and export the exec interceptor
# so child processes keep working. Do NOT point LD_PRELOAD at the old
# libtermux-exec.so; that would replace zt-exec and break the chain.
export PREFIX=/data/data/com.termux/files/usr
export HOME=/data/data/com.termux/files/home
export TMPDIR="$PREFIX/tmp"
export PATH="$PREFIX/bin:/system/bin:/system/xbin"
unset LD_LIBRARY_PATH
for d in /data/app/*/com.termux*/lib/arm64 /data/app/*/*/com.termux*/lib/arm64; do
    if [ -f "$d/libzt-exec.so" ]; then
        export LD_PRELOAD="$d/libzt-exec.so"
        export ZT_EXEC__PRELOAD="$d/libzt-exec.so"
        export ZT_EXEC__FILES_DIR=/data/data/com.termux/files
        export ZT_EXEC__PREFIX="$PREFIX"
        break
    fi
done
cd "$HOME" 2>/dev/null
exec /system/bin/linker64 "$PREFIX/bin/bash" -li
