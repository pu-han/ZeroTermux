package com.termux.zerocore.utils

import android.system.Os
import com.example.xh_lib.utils.SaveData
import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.code.CodeString
import com.termux.zerocore.url.FileUrl
import java.io.File

/**
 * Boot/start command toggle.
 *
 * The toggle owns exactly one marked line in bash.bashrc. Turning it off
 * removes only that line — it must never rewrite the whole bashrc from
 * assets (the old endRun() wiped every user alias/PATH/prompt customisation
 * with no backup and no warning). State is read from the bashrc content
 * itself, not from a separate flag that can desync when the user edits
 * the file by hand.
 */
object StartRunCommandUtils {
    private const val MARKER = "# ZeroTermux start_command (managed line, safe to delete)"
    private const val START_LINE = "cd ~ > /dev/null && ./.xinhao_history/start_command.sh"

    private fun bashrcFile() = File(FileUrl.smsBashrcFile)

    private fun readBashrc(): String? {
        val file = bashrcFile()
        if (!file.exists()) return null
        return try {
            file.readText()
        } catch (e: Exception) {
            null
        }
    }

    private fun writeBashrc(content: String): Boolean {
        val file = bashrcFile()
        return try {
            val tmp = File(file.parentFile, file.name + ".tmp-" + System.nanoTime())
            tmp.writeText(content)
            if (!tmp.renameTo(file)) {
                tmp.delete()
                file.writeText(content)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    public fun isRun(): Boolean {
        val content = readBashrc() ?: return false
        return content.lineSequence().any { it.contains("start_command.sh") }
    }

    public fun startRun() {
        val content = readBashrc()
        if (content == null) {
            UUtils.showMsg(UUtils.getString(R.string.install_def_bash_msg_error))
            return
        }
        val scriptDir = File(FileUrl.smsZeroBashrcFileD)
        if (!scriptDir.exists()) scriptDir.mkdirs()
        val scriptFile = File(FileUrl.smsZeroBashrcFile)
        try {
            UUtils.getContext().assets.open("runcommand/start_command.sh").use { input ->
                scriptFile.outputStream().use { output -> input.copyTo(output) }
            }
            Os.chmod(scriptFile.absolutePath, 448) // 0700
        } catch (e: Exception) {
            e.printStackTrace()
            UUtils.showMsg(UUtils.getString(R.string.install_def_bash_msg_error))
            return
        }
        if (!isRun()) {
            val separator = if (content.isEmpty() || content.endsWith("\n")) "" else "\n"
            if (!writeBashrc(content + separator + MARKER + "\n" + START_LINE + "\n")) {
                UUtils.showMsg(UUtils.getString(R.string.install_def_bash_msg_error))
                return
            }
        }
        SaveData.saveStringOther("start_command", "true")
        try {
            SingletonCommunicationUtils.getInstance().getmSingletonCommunicationListener()
                .sendTextToTerminal(CodeString.runstartSh)
        } catch (e: Exception) {
            // No terminal yet; the bashrc line takes effect on next shell.
        }
        UUtils.showMsg(UUtils.getString(R.string.已打开开机启动命令))
    }

    public fun endRun() {
        val content = readBashrc()
        if (content == null) {
            SaveData.saveStringOther("start_command", "def")
            return
        }
        // Remove only our managed lines; every other user line stays.
        val kept = content.lineSequence()
            .filter { !it.contains("start_command.sh") && it.trim() != MARKER }
            .joinToString("\n")
        val result = if (kept.isEmpty() || kept.endsWith("\n")) kept else kept + "\n"
        if (writeBashrc(result)) {
            SaveData.saveStringOther("start_command", "def")
            UUtils.showMsg(UUtils.getString(R.string.install_def_bash_msg_ok))
        } else {
            UUtils.showMsg(UUtils.getString(R.string.install_def_bash_msg_error))
        }
    }
}
