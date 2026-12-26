package com.termux.zerocore.bosybox

import com.example.xh_lib.utils.LogUtils
import com.example.xh_lib.utils.UUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.shell.TermuxShellUtils
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment
import java.io.File
import java.nio.charset.Charset

object RunShell {
    var TAG = "RunShell"

    /**
     * Run a command through the unified exec resolver with the Termux
     * environment. [command] is an argv list whose first element is the
     * executable (absolute path under files/ or $PREFIX, or a bare name);
     * app-data ELF/scripts are routed through the system linker /
     * interpreter resolution instead of being exec'd directly (W^X).
     * Returns the process exit code, or -1 if it could not be started.
     */
    public fun shell(redirect: Boolean, command: List<String>): Int {
        if (command.isEmpty()) return -1
        val context = UUtils.getContext()
        val resolved = TermuxShellUtils.setupShellCommandArguments(
            command[0], command.drop(1).toTypedArray()).toList()
        val processBuilder = ProcessBuilder(resolved)
            .directory(TermuxConstants.TERMUX_HOME_DIR.takeIf { it.isDirectory } ?: context.filesDir)
            .apply {
                redirectErrorStream(true)
                environment().putAll(TermuxShellEnvironment().getEnvironment(context, false))
                val path = environment()["PATH"].orEmpty()
                if (!path.contains("/system/bin")) {
                    environment()["PATH"] = "$path:/system/bin:/system/xbin"
                }
            }
        return try {
            val process = processBuilder.start()
            val data = ByteArray(1024)
            var len = 0
            while (-1 != process.inputStream.read(data).also { len = it }) {
                val str = String(data, 0, len, Charset.forName("UTF-8"))
                LogUtils.d(TAG, "shell $str")
            }
            process.waitFor()
        } catch (e: Exception) {
            LogUtils.d(TAG, "shell failed: ${e.message}")
            -1
        }
    }
}
