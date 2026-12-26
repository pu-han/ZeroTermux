package com.termux.zerocore.filetype

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.termux.zerocore.activity.EditTextActivity
import com.zp.z_file.listener.ZFileOpenListener
import androidx.core.content.FileProvider
import java.io.File

class MyZFileOpenListener : ZFileOpenListener() {

    override fun openTXT(filePath: String, view: View) {
        showOptions(filePath, view, other = false)
    }

    override fun openOther(filePath: String, view: View) {
        showOptions(filePath, view, other = true)
    }

    private fun showOptions(filePath: String, view: View, other: Boolean) {
        val context = view.context
        val apk = other && isApkFile(filePath)
        val items = if (apk) {
            arrayOf("安装", "编辑", "用 VIM 打开", "尝试在终端运行", "设置此文件可执行权限", "用其他应用打开")
        } else {
            arrayOf(
                "编辑",
                "用 VIM 打开",
                if (other) "尝试在终端运行" else "在终端运行",
                "设置此文件可执行权限",
                "用其他应用打开"
            )
        }
        AlertDialog.Builder(context)
            .setItems(items) { dialog, which ->
                val action = if (apk) which - 1 else which
                if (apk && which == 0) {
                    installApk(context, filePath)
                } else when (action) {
                    0 -> openEditor(context, filePath)
                    1 -> sendTerminalCommand(context, vimCommand(filePath))
                    2 -> sendTerminalCommand(
                        context,
                        if (other) runOtherCommand(filePath) else runTextCommand(filePath)
                    )
                    3 -> sendTerminalCommand(context, chmodCommand(filePath))
                    4 -> openWithOtherApp(context, filePath)
                }
                dialog.dismiss()
            }
            .show()
    }

    private fun installApk(context: Context, filePath: String) {
        try {
            val uri = FileProvider.getUriForFile(
                context, context.packageName + ".fileProvider", File(filePath))
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "未找到系统安装器", Toast.LENGTH_LONG).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(context, "该路径无法共享给系统安装器，请移到共享存储后重试", Toast.LENGTH_LONG).show()
        }
    }

    private fun openEditor(context: Context, filePath: String) {
        try {
            val intent = Intent(context, EditTextActivity::class.java).apply {
                putExtra(EXTRA_EDIT_PATH, filePath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "无法打开编辑器：${File(filePath).name}", Toast.LENGTH_LONG).show()
        }
    }

    private fun openWithOtherApp(context: Context, filePath: String) {
        try {
            val uri = FileProvider.getUriForFile(
                context, context.packageName + ".fileProvider", File(filePath))
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/plain")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "未找到可打开该文件的应用，可改用编辑或 VIM", Toast.LENGTH_LONG).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(context, "该路径无法共享给其他应用，可改用编辑或 VIM", Toast.LENGTH_LONG).show()
        }
    }

    private fun sendTerminalCommand(context: Context, command: String) {
        val intent = Intent(ACTION_LOCAL_BROADCAST).putExtra(EXTRA_BROADCAST_STRING, command)
        LocalBroadcastManager.getInstance(context).sendBroadcast(intent)
    }

    companion object {
        const val EXTRA_EDIT_PATH = "edit_path"
        private const val ACTION_LOCAL_BROADCAST = "localbroadcast"
        private const val EXTRA_BROADCAST_STRING = "broadcastString"

        @JvmStatic
        fun isApkFile(filePath: String): Boolean =
            filePath.substringAfterLast('.', "").equals("apk", ignoreCase = true)

        @JvmStatic
        fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

        @JvmStatic
        fun vimCommand(filePath: String): String =
            "pkg install vim -y && vim ${shellQuote(filePath)}"

        @JvmStatic
        fun runTextCommand(filePath: String): String = "bash ${shellQuote(filePath)}"

        @JvmStatic
        fun runOtherCommand(filePath: String): String {
            val file = File(filePath)
            val parent = file.parentFile?.absolutePath ?: "."
            return "cd ${shellQuote(parent)} && ./${shellQuote(file.name)}"
        }

        @JvmStatic
        fun chmodCommand(filePath: String): String {
            val file = File(filePath)
            val parent = file.parentFile?.absolutePath ?: "."
            return "cd ${shellQuote(parent)} && chmod +x -- ${shellQuote(file.name)}"
        }
    }
}
