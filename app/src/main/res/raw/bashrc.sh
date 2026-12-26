#!/system/bin/sh
#################ZeroTermux###########
#    ZeroTermux Shell 增加会话脚本     #
######################################
pid=$$
# Discover the exec interceptor shipped in the APK native library dir.
# The LibSu parent shell has no LD_PRELOAD, so termux ELF binaries must be
# started through the system linker and children need the preload exported.
zt_find_exec_lib() {
    for d in /data/app/*/com.termux*/lib/arm64 /data/app/*/*/com.termux*/lib/arm64; do
        if [ -f "$d/libzt-exec.so" ]; then
            echo "$d/libzt-exec.so"
            return 0
        fi
    done
    return 1
}
shell_ZeroTermux() {
echo ">>>>>>>>>>>>>>>>>shell_ZeroTermux"
export PREFIX='/data/data/com.termux/files/usr'
export HOME='/data/data/com.termux/files/home'
export TMPDIR="$PREFIX/tmp"
unset LD_LIBRARY_PATH
export PATH="$PREFIX/bin:/system/bin:/system/xbin:$PATH"
export LANG='en_US.UTF-8'
export SHELL="$PREFIX/bin/bash"
ZT_LIB="$(zt_find_exec_lib)"
if [ -n "$ZT_LIB" ]; then
    export LD_PRELOAD="$ZT_LIB"
    export ZT_EXEC__PRELOAD="$ZT_LIB"
    export ZT_EXEC__FILES_DIR='/data/data/com.termux/files'
    export ZT_EXEC__PREFIX="$PREFIX"
else
    echo "warning: libzt-exec.so not found, timer child processes may fail" >&2
fi
cd "$HOME" || return 1
# 不要用 exec / login shell：会卡住 LibSu 或替换进程，导致定时任务无法结束
# bash 本体是 app-data ELF，必须经系统 linker 启动（targetSdk 37 W^X）
/system/bin/linker64 "$SHELL" "./.timerdir/termux_timer.sh"
}
shell_Android() {
echo ">>>>>>>>>>>>>>>>>shell_Android"
chmod 700 /data/data/com.termux/files/home/.timerdir/shell_timer.sh
/system/bin/sh /data/data/com.termux/files/home/.timerdir/shell_timer.sh
}

shell_kill() {
echo ">>>>>>>>>>>>>>>>>shell_kill"
kill -9 "$pid"
}
shell_chmod() {
    chmod 700 /data/data/com.termux/files/execTermuxEnv.sh
}
