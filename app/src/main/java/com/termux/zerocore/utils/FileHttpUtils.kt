package com.termux.zerocore.utils

import com.example.xh_lib.utils.UUtils
import com.termux.zerocore.http_service.HttpServer
import com.termux.zerocore.url.FileUrl
import com.zp.z_file.util.LogUtils
import java.io.File
import java.io.IOException

class FileHttpUtils private constructor() {
    @Volatile
    private var mHttpServer: HttpServer? = null
    private val port: Int = 19956
    @Volatile
    private var isServicesRun = false
    @Volatile
    private var isStarting = false
    private val TAG = "FileHttpUtils"
    private val TAGFileHttpUtils = "file_http_utils"
    companion object {
        private var instance: FileHttpUtils? = null
            get() {
                if (field == null) {
                    field = FileHttpUtils()
                }
                return field
            }

        @Synchronized
        fun get(): FileHttpUtils {
            return instance!!
        }
    }

    public fun startServer() {
        // Guard against two concurrent starts both passing the null check
        // and leaking one listening server.
        synchronized(this) {
            if (isStarting || mHttpServer?.isAlive == true) return
            isStarting = true
        }
        Thread {
            try {
                Thread.sleep(500)
                w()
                synchronized(this) {
                    if (mHttpServer == null) {
                        mHttpServer = HttpServer(port)
                    }
                }
                val server = mHttpServer ?: return@Thread
                if (server.isAlive) {
                    isServicesRun = true
                    return@Thread
                }
                try {
                    server.start()
                    isServicesRun = true
                } catch (e: IOException) {
                    // Port in use etc.: reflect reality in isServicesRun so
                    // UI does not show "on" for a dead server.
                    isServicesRun = false
                    LogUtils.d(TAG, "startServer failed: ${e.message}")
                    e.printStackTrace()
                }
            } finally {
                isStarting = false
            }
        }.start()
    }

    public fun stopServer() {
        if (mHttpServer == null) {
            LogUtils.d(TAG, "startServer server is not run return")
            return
        }

        mHttpServer?.let {
            if (!it.isAlive) {
                LogUtils.d(TAG, "startServer server is not run return")
                return@let
            }
            try {
                mHttpServer?.stop()
                isServicesRun = false
            } catch (e: IOException) {
                isServicesRun = true
                e.printStackTrace()
            }
        }
    }
    public fun bootHttp() {
        // Single state source: bootHttp means "should run". The legacy
        // boot flag no longer vetoes an explicit start (that made the
        // settings switch show ON while the server never started after a
        // zt-command close).
        setHttpBoot()
        startServer()
    }

    public fun isServicesRun(): Boolean {
        return isServicesRun
    }

    public fun setHttpBoot() {
        SaveData.saveData(TAGFileHttpUtils, "def")
    }
    public fun cancelHttpBoot() {
        SaveData.saveData(TAGFileHttpUtils, "boot")
    }

    public fun w() {
        Thread {
            val file = File(FileUrl.mainFilesUrl, "css1.css")
            UUtils.writerFile("css/css1.css", file)
        }.start()
    }
}
