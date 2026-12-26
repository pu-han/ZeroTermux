package com.termux.zerocore.settings

import android.os.Bundle
import android.os.Environment
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.example.xh_lib.utils.LogUtils
import com.example.xh_lib.utils.UUtils
import com.termux.zerocore.permissions.ZtPermissions
import com.termux.R
import com.termux.zerocore.dialog.LoadingDialog
import com.termux.zerocore.dialog.SwitchDialog
import com.termux.zerocore.utils.XinhaoStoragePath
import java.io.File
import java.io.IOException
import java.io.InputStream

class ZTInstallActivity : BaseTitleActivity(), View.OnClickListener {
    private val TAG = "ZTInstallActivity"
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ztinstall)
        setBaseTitle(UUtils.getString(R.string.zt_install))
        findViewById<CardView>(R.id.api).setOnClickListener(this)
        findViewById<CardView>(R.id.boot).setOnClickListener(this)
        findViewById<CardView>(R.id.styling).setOnClickListener(this)
        findViewById<CardView>(R.id.tasker).setOnClickListener(this)
        findViewById<CardView>(R.id.file).setOnClickListener(this)
        findViewById<CardView>(R.id.web).setOnClickListener(this)
        findViewById<CardView>(R.id.float_card_view).setOnClickListener(this)
        findViewById<CardView>(R.id.widget_card_view).setOnClickListener(this)

    }

    override fun onClick(v: View?) {
       when (v?.id) {
           R.id.api -> {
               try {
                   installApk("apk/termux_api.ip", "termux_api")
               } catch (e: IOException) {
                   e.printStackTrace()
                   LogUtils.e(TAG, "installApk termux_api error! $e")
               }
           }
           R.id.boot -> {
               try {
                   installApk("apk/termux_boot.ip", "termux_boot")
               } catch (e: IOException) {
                   e.printStackTrace()
                   LogUtils.e(TAG, "installApk termux_boot error! $e")
               }
           }
           R.id.styling -> {
               try {
                   installApk("apk/termux_styling.ip", "termux_styling")
               } catch (e: IOException) {
                   e.printStackTrace()
                   LogUtils.e(TAG, "installApk termux_styling error! $e")
               }
           }
           R.id.tasker -> {
               try {
                   installApk("apk/termux_tasker.ip", "termux_tasker")
               } catch (e: IOException) {
                   e.printStackTrace()
                   LogUtils.e(TAG, "installApk termux_tasker error! $e")
               }
           }
           R.id.file -> {
               try{
                   installApk("apk/utermux_file_plug.ip", "files")
               } catch (e: IOException) {
                   e.printStackTrace();
                   LogUtils.e(TAG, "installApk utermux_file_plug error! $e")
               }
           }
           R.id.web -> {
               try{
                   installApk("apk/WebStart.ip", "WebStart")
               } catch (e: IOException) {
                   e.printStackTrace();
                   LogUtils.e(TAG, "installApk WebStart error! $e")
               }
           }
           R.id.widget_card_view -> {
               try{
                   installApk("apk/termux-widge.ip", "termux-widge")
               } catch (e: IOException) {
                   e.printStackTrace();
                   LogUtils.e(TAG, "installApk WebStart error! $e")
               }
           }
           R.id.float_card_view -> {
               try {
                   installApk("apk/zero_float.ip", "zeroFloat");
               } catch (e: IOException) {
                   e.printStackTrace()
                   LogUtils.e(TAG, "installApk zero_float error! $e")
               }
           }
       }
    }

    private fun installApk(assetPath: String, fileName: String) {
        val switchDialog1: SwitchDialog = switchDialogShow(
            UUtils.getString(R.string.警告),
            UUtils.getString(R.string.您未安装该插件)
        )
        switchDialog1.cancel!!.setOnClickListener { switchDialog1.dismiss() }
        switchDialog1.ok!!.setOnClickListener {
            switchDialog1.dismiss()
            ZtPermissions.with(this@ZTInstallActivity)
                .permission(ZtPermissions.WRITE_EXTERNAL_STORAGE)
                .permission(ZtPermissions.READ_EXTERNAL_STORAGE)
                .permission(ZtPermissions.REQUEST_INSTALL_PACKAGES)
                .request(object : ZtPermissions.Callback {
                    override fun onGranted(
                        permissions: List<String>,
                        all: Boolean
                    ) {
                        if (all) {
                            val apkDir = XinhaoStoragePath.getApkDir(this@ZTInstallActivity)
                            if (!apkDir.exists()) {
                                apkDir.mkdirs()
                            }
                            val file1 = File(apkDir, "$fileName.apk")
                            val loadingDialog =
                                LoadingDialog(this@ZTInstallActivity)
                            loadingDialog.show()
                            // Open/copy only after confirmation, off the main
                            // thread, with the stream always closed. A missing
                            // bundled plugin (e.g. termux_styling.ip) tells the
                            // user instead of silently doing nothing.
                            Thread {
                                var ok = false
                                try {
                                    assets.open(assetPath).use { input ->
                                        file1.outputStream().use { output -> input.copyTo(output) }
                                    }
                                    ok = file1.length() > 0
                                } catch (e: Exception) {
                                    LogUtils.e(TAG, "installApk $assetPath error! $e")
                                }
                                runOnUiThread {
                                    loadingDialog.dismiss()
                                    if (ok) {
                                        UUtils.installApk(UUtils.getContext(), file1.absolutePath)
                                    } else {
                                        UUtils.showMsg(UUtils.getString(R.string.permission_denied_toast))
                                    }
                                }
                            }.start()
                        } else {
                            UUtils.showMsg(UUtils.getString(R.string.permission_denied_toast))
                        }
                    }

                    override fun onDenied(
                        permissions: List<String>,
                        never: Boolean
                    ) {
                        if (never) {
                            UUtils.showMsg(UUtils.getString(R.string.permission_denied_toast))
                            // 如果是被永久拒绝就跳转到应用权限系统设置页面
                            ZtPermissions.startPermissionActivity(this@ZTInstallActivity, permissions)
                        } else {
                            UUtils.showMsg(UUtils.getString(R.string.permission_denied_toast))
                        }
                    }
                })
        }
    }

    private fun switchDialogShow(title: String, msg: String): SwitchDialog {
        val switchDialog = SwitchDialog(this)
        switchDialog.title!!.text = title
        switchDialog.msg!!.text = msg
        switchDialog.other!!.visibility = View.GONE
        switchDialog.ok!!.text = UUtils.getString(R.string.确定)
        switchDialog.cancel!!.text = UUtils.getString(R.string.取消)
        switchDialog.show()
        return switchDialog
    }


}
