package com.termux.zerocore.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import com.lzy.okgo.OkGo
import com.lzy.okgo.callback.StringCallback
import com.lzy.okgo.model.Response
import com.termux.BuildConfig
import com.termux.R
import org.json.JSONObject

object UpdateChecker {

    private const val API = "https://api.github.com/repos/HANPU5838/ZeroTermux/releases/latest"
    private const val PREFS = "zt_update_check"
    private const val KEY_LAST = "last_check"
    private const val KEY_SEEN = "seen_tag"
    private const val INTERVAL = 24L * 60 * 60 * 1000

    data class Release(
        val tag: String,
        val version: String,
        val htmlUrl: String,
        val apkUrl: String?,
        val notes: String,
    )

    fun checkNow(activity: Activity) {
        OkGo.get<String>(API)
            .headers("User-Agent", "ZeroTermux/${BuildConfig.VERSION_NAME}")
            .headers("Accept", "application/vnd.github+json")
            .execute(object : StringCallback() {
                override fun onSuccess(response: Response<String>) {
                    val release = parse(response.body()) ?: return
                    activity.runOnUiThread {
                        if (activity.isFinishing) return@runOnUiThread
                        if (isNewer(release.version, BuildConfig.VERSION_NAME ?: return@runOnUiThread)) {
                            show(activity, release)
                        } else {
                            android.widget.Toast.makeText(
                                activity, R.string.update_is_latest,
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                override fun onError(response: Response<String>) {
                    activity.runOnUiThread {
                        android.widget.Toast.makeText(
                            activity, R.string.update_check_failed,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            })
    }

    fun checkOnLaunch(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST, 0L) < INTERVAL) return
        prefs.edit().putLong(KEY_LAST, now).apply()
        OkGo.get<String>(API)
            .headers("User-Agent", "ZeroTermux/${BuildConfig.VERSION_NAME}")
            .headers("Accept", "application/vnd.github+json")
            .execute(object : StringCallback() {
                override fun onSuccess(response: Response<String>) {
                    val release = parse(response.body()) ?: return
                    if (!isNewer(release.version, BuildConfig.VERSION_NAME ?: return)) return
                    if (prefs.getString(KEY_SEEN, null) == release.tag) return
                    activity.runOnUiThread {
                        if (activity.isFinishing) return@runOnUiThread
                        show(activity, release)
                    }
                }

                override fun onError(response: Response<String>) {
                }
            })
    }

    private fun show(activity: Activity, release: Release) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEEN, release.tag).apply()
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_available_title, release.version))
            .setMessage(release.notes.ifBlank { activity.getString(R.string.update_available_message) })
            .setPositiveButton(R.string.update_download) { _, _ ->
                val target = release.apkUrl ?: release.htmlUrl
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun parse(body: String?): Release? = try {
        val root = JSONObject(body ?: return null)
        val tag = root.optString("tag_name")
        var apk: String? = null
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val item = assets.getJSONObject(i)
                val name = item.optString("name").lowercase()
                if (name.endsWith(".apk") && (apk == null || name.contains("shareduid"))) {
                    apk = item.optString("browser_download_url")
                }
            }
        }
        Release(
            tag = tag,
            version = tag.removePrefix("v").substringBefore('-'),
            htmlUrl = root.optString("html_url"),
            apkUrl = apk,
            notes = root.optString("body").take(800),
        )
    } catch (_: Exception) {
        null
    }

    internal fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').mapNotNull { it.toIntOrNull() }
        val b = current.split('.').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
