package com.termux.zerocore.beautify

import android.content.Intent
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.example.xh_lib.utils.UUtils
import com.termux.app.TermuxActivity
import com.termux.zerocore.config.ztcommand.ZTSocketService
import com.termux.zerocore.config.ztcommand.navigation.ZtForegroundActivityHolder

/**
 * 美化配置写入后的即时副作用。
 * 原 AI 配置副作用对象中的美化相关部分迁出。
 */
object ZtBeautifySideEffects {

    /** LocalBroadcast → TermuxActivity.messageReceiver → initColorConfig() */
    const val RELOAD_BEAUTIFY_MESSAGE = "reload_beautify"

    /** LocalBroadcast → TermuxActivity.messageReceiver → ZtBeautifyUiEffects.applyToActivity() */
    const val RELOAD_BEAUTIFY_UI_MESSAGE = "reload_beautify_ui"

    fun requestBeautifyUiReload() {
        UUtils.getHandler().post {
            val activity = ZtForegroundActivityHolder.getTermuxActivity()
            if (activity != null) {
                ZtBeautifyUiEffects.applyToActivity(activity)
                return@post
            }
            val intent = Intent(ZTSocketService.ZT_COMMAND_ACTIVITY_ACTION)
            intent.putExtra("message", RELOAD_BEAUTIFY_UI_MESSAGE)
            LocalBroadcastManager.getInstance(UUtils.getContext()).sendBroadcast(intent)
        }
    }

    fun applyBeautify(@Suppress("UNUSED_PARAMETER") key: String) {
        UUtils.getHandler().post {
            val activity = ZtForegroundActivityHolder.get()
            if (activity is TermuxActivity) {
                activity.initColorConfig()
                activity.getTerminalView()?.invalidate()
            }
            val intent = Intent(ZTSocketService.ZT_COMMAND_ACTIVITY_ACTION)
            intent.putExtra("message", RELOAD_BEAUTIFY_MESSAGE)
            LocalBroadcastManager.getInstance(UUtils.getContext()).sendBroadcast(intent)
        }
    }
}
