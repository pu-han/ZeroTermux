package com.termux.zerocore.bosybox

import android.content.Context
import android.system.Os
import android.util.Log
import com.example.xh_lib.utils.LogUtils
import com.example.xh_lib.utils.UUtils
import com.termux.app.TermuxInstaller
import com.termux.zerocore.shell.ExeCommand
import com.termux.zerocore.url.FileUrl
import com.termux.zerocore.utils.Z7ExtracatUtils
import com.zp.z_file.zerotermux.StartTarGzListener
import com.zp.z_file.zerotermux.ZTConfig
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader

object BusyBoxManager : StartTarGzListener{
    private const val TAG = "BusyBoxManager"
    private const val AARCH64 = 0
    private const val ARM = 1
    private var ARCHITECTURE = 0
    private var busyboxRunPath = ""
    fun init() {
        installBusyBox()
    }

    private fun installBusyBox() {
        val pathFile = File(getBusyBoxRootPath())
        if (!pathFile.exists()) {
            pathFile.mkdirs()
        }
        val assetsBusyBoxPath = getAssetsBusyBoxPath()
        if (assetsBusyBoxPath.isEmpty()) {
            LogUtils.d(TAG, "installBusyBox architecture not support!")
            return
        }
        when (ARCHITECTURE) {
            AARCH64 -> {
                val file = File(pathFile, "/ztbusybox_arm64.7z")
                val fileBusybox = File(pathFile, "/busybox_arm64")
                busyboxRunPath = "busybox_arm64"
                if (!file.exists()) {
                    UUtils.writerFileRawInput(
                        file,
                        UUtils.getContext().assets.open(assetsBusyBoxPath)
                    )
                    Z7ExtracatUtils.unZipFile(file, pathFile)
                }
                Os.chmod(fileBusybox.absolutePath, 511)
                file.delete()
            }
            ARM -> {
                val file = File(pathFile, "/ztbusybox_arm.7z")
                val fileBusybox = File(pathFile, "/busybox_arm")
                busyboxRunPath = "busybox_arm"
                if (!file.exists()) {
                    UUtils.writerFileRawInput(file, UUtils.getContext().assets.open(assetsBusyBoxPath))
                    Z7ExtracatUtils.unZipFile(file, pathFile)
                }
                Os.chmod(fileBusybox.absolutePath, 511)
                file.delete()
            }
            else -> {
                LogUtils.d(TAG, "installBusyBox architecture not support!")
            }
        }


    }

    private fun getBusyBoxRootPath(): String {
        return FileUrl.mainFilesUrl + "/ztbusybox"
    }

    private fun getAssetsBusyBoxPath(): String {
        return when (TermuxInstaller.determineTermuxArchName()) {
            "aarch64" -> {
                 ARCHITECTURE = AARCH64
                "zipcommand/busybox_arm64.7z"
            }
            "arm" -> {
                 ARCHITECTURE = ARM
                "zipcommand/busybox_arm.7z"
            }
            else -> {
                ARCHITECTURE = -1
                ""
            }
        }

    }
    public fun un7Z(mInputFile: String, mOutputPath: String) {
        // Extract mInputFile into mOutputPath. Prefer the bootstrap tar
        // (dynamic ELF, runs via the unified exec resolver); fall back to
        // the bundled busybox through the same resolver. The old
        // "/bin/sh -c" form never ran the tar command (Android has no
        // /bin/sh and -c only consumed the cd argument).
        File(mOutputPath).mkdirs()
        val prefixTar = File(com.termux.shared.termux.TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "tar")
        val busybox = File(getBusyBoxRootPath(), busyboxRunPath)
        val command = when {
            prefixTar.exists() -> listOf(prefixTar.absolutePath, "-xvf", mInputFile, "-C", mOutputPath)
            busybox.exists() -> listOf(busybox.absolutePath, "tar", "-xvf", mInputFile, "-C", mOutputPath)
            else -> {
                LogUtils.d(TAG, "un7Z: no tar available (bootstrap and busybox missing)")
                return
            }
        }
        val exitCode = RunShell.shell(true, command)
        LogUtils.d(TAG, "un7Z tar exit=$exitCode input=$mInputFile output=$mOutputPath")
    }
    override fun start(inputString: String, outputString: String) {
        un7Z(inputString, outputString)
        ZTConfig.getCallBackListener()?.call()
    }
}
