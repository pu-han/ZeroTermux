package com.termux.zerocore.data

import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.ftp.utils.UserSetManage
import com.termux.zerocore.utils.XinhaoStoragePath
import java.security.SecureRandom
import java.io.File

object CommendShellData {

    public const val SHELL_DATA_WEB_LINUX = "cd ~ && pkg update -y && pkg install wget proot ttyd -y\n"
    public const val SHELL_DATA_RUN_WEB = "ttyd -i 127.0.0.1 bash&\n"

    /**
     * ttyd launch command honoring the LAN capability switch (0.120.3):
     * default loopback only; LAN on = bind all interfaces + basic auth
     * (user zt, generated password shown in the permission centre).
     */
    @JvmStatic
    fun runWebShell(): String {
        val bean = UserSetManage.get().getZTUserBean()
        if (!bean.isZtTtydLanEnabled) return SHELL_DATA_RUN_WEB
        var password = bean.ztTtydPassword?.trim().orEmpty()
        if (password.isEmpty()) {
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            password = buildString { repeat(16) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val generated = password
            UserSetManage.get().updateZTUserBean { it.ztTtydPassword = generated }
        }
        return "ttyd -i 0.0.0.0 -c zt:$password bash&\n"
    }

    public const val SHELL_TAR_GZ = "zcvf"
    public const val SHELL_TAR_BZ2 = "jcvf"
    public const val SHELL_TAR_XZ = "Jcvf"
    public const val SHELL_TAR_Z = "Zcvf"

    public const val SHELL_TAR_RESTORE_GZ = "xzvf"
    public const val SHELL_TAR_RESTORE_BZ2 = "xjf"
    public const val SHELL_TAR_RESTORE_XZ = "xvJf"
    public const val SHELL_TAR_RESTORE_Z = "xZf"

    public const val SHELL_WELCOME_MESSAGE = "echo \"+++++++++++++START+++++++++++++\" \n"

    @JvmStatic
    fun getShellBackup(systemName: String, tarOption: String): String {
        return XinhaoStoragePath.getShellBackup(systemName, tarOption)
    }

    @JvmStatic
    fun getShellRestore(command: String, tarFle: File, createFile: File): String {
        return XinhaoStoragePath.getShellRestore(
            command,
            tarFle.name,
            createFile.name
        )
    }
}
