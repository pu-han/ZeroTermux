package com.termux.zerocore.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.aidebug.ZtAiDebugManager
import com.termux.zerocore.aidebug.ZtAiDebugMatchCodeHelper
import com.termux.zerocore.aidebug.ZtAiDebugPermissionHelper
import com.termux.zerocore.crashhistory.ZtCrashHistoryActivity
import com.termux.zerocore.dialog.KeyWordFunDialog
import com.termux.zerocore.ftp.new_ftp.utils.NetworkEnvironmentUtil
import com.termux.zerocore.ftp.utils.UserSetManage
import com.termux.zerocore.guide.TermuxGuideActivity
import com.termux.zerocore.guide.TermuxGuideActivity.Companion.GUIDE_CREATE_FOLDER
import com.termux.zerocore.guide.TermuxGuideActivity.Companion.GUIDE_EXTRA
import com.termux.zerocore.guide.TermuxGuideActivity.Companion.GUIDE_EXTRA_JUMP_OTHER
import com.termux.zerocore.permissions.ZtPermissions
import com.termux.zerocore.utils.FileHttpUtils
import com.termux.zerocore.workstation.ZtWorkstationSettingsActivity
import com.zp.z_file.util.LogUtils
import java.security.SecureRandom

class ZeroTermuxSettingsActivity : BaseTitleActivity() {

    private val inputMethodTriggerCloseSwitch by lazy { findViewById<SwitchCompat>(R.id.input_method_trigger_close_switch) }
    private val inputMethodTriggerCloseLl by lazy { findViewById<LinearLayout>(R.id.input_method_trigger_close_ll) }

    private val styleTriggerOffSwitch by lazy { findViewById<SwitchCompat>(R.id.style_trigger_off_switch) }
    private val styleTriggerOffLl by lazy { findViewById<LinearLayout>(R.id.style_trigger_off_ll) }

    private val isToolShowSwitch by lazy { findViewById<SwitchCompat>(R.id.is_tool_show_switch) }
    private val isToolShowLl by lazy { findViewById<LinearLayout>(R.id.is_tool_show_ll) }

    private val volumeFunctionSwitch by lazy { findViewById<SwitchCompat>(R.id.volume_function_switch) }
    private val volumeFunctionLl by lazy { findViewById<LinearLayout>(R.id.volume_function_ll) }

    private val editorWordWrapSwitch by lazy { findViewById<SwitchCompat>(R.id.editor_word_wrap_switch) }
    private val editorWordWrapLl by lazy { findViewById<LinearLayout>(R.id.editor_word_wrap_ll) }

    private val mSettingsKeywordFunCardViewLayout by lazy { findViewById<CardView>(R.id.settings_keyword_fun_card) }
    private val mSettingsKeywordFunTextView by lazy { findViewById<TextView>(R.id.settings_keyword_fun_text_summary) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_zero_termux_settings)
        setBaseTitle(UUtils.getString(R.string.zt_settings))
        initView()
        initStatus()
        buildServiceSections()
    }

    override fun onResume() {
        super.onResume()
        refreshMigratedStatus()
    }

    private fun initView() {
        setSwitchStatus(inputMethodTriggerCloseSwitch, inputMethodTriggerCloseLl)
        setSwitchStatus(styleTriggerOffSwitch, styleTriggerOffLl)
        setSwitchStatus(isToolShowSwitch, isToolShowLl)
        setSwitchStatus(volumeFunctionSwitch, volumeFunctionLl)
        setSwitchStatus(editorWordWrapSwitch, editorWordWrapLl)
        findViewById<CardView>(R.id.save_path).setOnClickListener {
            val intent = Intent(this, TermuxGuideActivity::class.java)
            intent.putExtra(GUIDE_EXTRA, GUIDE_CREATE_FOLDER)
            intent.putExtra(GUIDE_EXTRA_JUMP_OTHER, true)
            startActivity(intent)
        }
    }

    private fun initStatus() {
        val ztUserBean = UserSetManage.get().getZTUserBean()
        inputMethodTriggerCloseSwitch.isChecked = ztUserBean.isInputMethodTriggerClose
        styleTriggerOffSwitch.isChecked = ztUserBean.isStyleTriggerOff
        isToolShowSwitch.isChecked = ztUserBean.isToolShow
        volumeFunctionSwitch.isChecked = ztUserBean.isResetVolume
        editorWordWrapSwitch.isChecked = ztUserBean.isEditorWordWrap
        mSettingsKeywordFunTextView.text =
            "${UUtils.getString(R.string.settings_keyword_summary1)}: " +
                "${KeyWordFunDialog.getDoubleClickString(ztUserBean.doubleClickFun)}\n" +
                "${UUtils.getString(R.string.settings_keyword_summary)}"
        mSettingsKeywordFunCardViewLayout.setOnClickListener {
            val keyWordFunDialog = KeyWordFunDialog(this)
            keyWordFunDialog.show()
            keyWordFunDialog.setOnDismissListener {
                val ztUserBean1 = UserSetManage.get().getZTUserBean()
                mSettingsKeywordFunTextView.text =
                    "${UUtils.getString(R.string.settings_keyword_summary1)}: " +
                        "${KeyWordFunDialog.getDoubleClickString(ztUserBean1.doubleClickFun)}\n" +
                        "${UUtils.getString(R.string.settings_keyword_summary)}"
            }
        }
    }

    private fun setSwitchStatus(switchCompat: SwitchCompat, linearLayout: LinearLayout) {
        linearLayout.setOnClickListener {
            switchCompat.isChecked = !(switchCompat.isChecked)
        }
        switchCompat.setOnCheckedChangeListener { _, _ ->
            val ztUserBean = UserSetManage.get().getZTUserBean()
            when (switchCompat) {
                inputMethodTriggerCloseSwitch -> {
                    ztUserBean.isInputMethodTriggerClose = switchCompat.isChecked
                }
                styleTriggerOffSwitch -> {
                    ztUserBean.isStyleTriggerOff = switchCompat.isChecked
                }
                isToolShowSwitch -> {
                    ztUserBean.isToolShow = switchCompat.isChecked
                }
                volumeFunctionSwitch -> {
                    ztUserBean.isResetVolume = switchCompat.isChecked
                }
                editorWordWrapSwitch -> {
                    ztUserBean.isEditorWordWrap = switchCompat.isChecked
                }
            }
            UserSetManage.get().setZTUserBean(ztUserBean)
        }
    }

    private var workstationStatusView: TextView? = null
    private var aiDebugSummaryView: TextView? = null
    private var aiDebugDetailView: LinearLayout? = null
    private var aiDebugCodeView: TextView? = null
    private var aiDebugSwitchView: SwitchCompat? = null
    private var aiDebugRootSwitchView: SwitchCompat? = null
    private var aiDebugUpdating = false
    private var aiDebugRootUpdating = false
    private var aiDebugCodeRevealed = false
    private val lanSummaryViews = mutableMapOf<String, TextView>()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun label(text: String, sp: Float, color: String, bold: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = sp
        tv.setTextColor(Color.parseColor(color))
        if (bold) tv.typeface = Typeface.DEFAULT_BOLD
        return tv
    }

    private fun sectionCard(root: LinearLayout, title: String): LinearLayout {
        val head = label(title, 16f, "#ffffff", true)
        head.setPadding(dp(2), dp(18), 0, dp(2))
        root.addView(head)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(12), dp(6), dp(12), dp(10))
        card.setBackgroundColor(Color.parseColor("#3a3a3a"))
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6)
        card.layoutParams = lp
        root.addView(card)
        return card
    }

    private fun switchRow(card: LinearLayout, title: String, summary: String,
                          checked: Boolean, onChange: (Boolean) -> Unit): SwitchCompat {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(8))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.layoutParams = LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        texts.addView(label(title, 15f, "#ffffff", true))
        val summaryView = label(summary, 12f, "#bbbbbb", false)
        summaryView.setPadding(0, dp(3), dp(8), 0)
        texts.addView(summaryView)
        row.addView(texts)
        val sw = SwitchCompat(this)
        sw.isChecked = checked
        row.addView(sw)
        row.setOnClickListener { sw.isChecked = !sw.isChecked }
        sw.setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        card.addView(row)
        lanSummaryViews[title] = summaryView
        return sw
    }

    private fun entryRow(card: LinearLayout, title: String, summary: String,
                         onClick: () -> Unit): TextView {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(8))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.layoutParams = LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        texts.addView(label(title, 15f, "#ffffff", true))
        val summaryView = label(summary, 12f, "#bbbbbb", false)
        summaryView.setPadding(0, dp(3), dp(8), 0)
        texts.addView(summaryView)
        row.addView(texts)
        row.addView(label("›", 20f, "#bbbbbb", false))
        row.setOnClickListener { onClick() }
        card.addView(row)
        return summaryView
    }

    private fun buildServiceSections() {
        val root = findViewById<LinearLayout>(R.id.zt_settings_root) ?: return
        val bean = UserSetManage.get().getZTUserBean()

        val services = sectionCard(root, "服务与调试")
        switchRow(services, UUtils.getString(R.string.zt_download_service),
            UUtils.getString(R.string.zt_download_service_note),
            bean.isOpenDownloadFileServices) { checked ->
            val b = UserSetManage.get().getZTUserBean()
            b.isOpenDownloadFileServices = checked
            UserSetManage.get().setZTUserBean(b)
            Thread {
                if (checked) {
                    if (!FileHttpUtils.get().isServicesRun()) FileHttpUtils.get().bootHttp()
                } else {
                    FileHttpUtils.get().stopServer()
                }
            }.start()
        }
        workstationStatusView = entryRow(services, UUtils.getString(R.string.zt_workstation),
            UUtils.getString(R.string.zt_workstation_note)) {
            startActivity(Intent(this, ZtWorkstationSettingsActivity::class.java))
        }
        switchRow(services, UUtils.getString(R.string.log_output),
            UUtils.getString(R.string.log_output_note), bean.isOutputLOG) { checked ->
            val b = UserSetManage.get().getZTUserBean()
            b.isOutputLOG = checked
            LogUtils.isShow = checked
            UserSetManage.get().setZTUserBean(b)
        }
        entryRow(services, UUtils.getString(R.string.zt_crash_history_title),
            UUtils.getString(R.string.zt_crash_history_settings_summary)) {
            startActivity(Intent(this, ZtCrashHistoryActivity::class.java))
        }
        buildAiDebugRows(services)

        val lan = sectionCard(root, "局域网能力（默认仅本机，开启后强制鉴权）")
        val note = label("以下服务默认只监听本机 127.0.0.1。开启局域网后同一 Wi-Fi 下其他设备可访问，"
            + "必须用自动生成的访问口令/token 登录；修改后重新启动对应服务生效。", 12f, "#bbbbbb", false)
        note.setPadding(0, dp(6), 0, dp(2))
        lan.addView(note)
        switchRow(lan, "VS Code Server (code-server) 局域网访问", "",
            bean.isZtCodeServerLanEnabled) { checked ->
            UserSetManage.get().updateZTUserBean { b ->
                b.isZtCodeServerLanEnabled = checked
                if (checked && b.ztCodeServerPassword.isNullOrEmpty()) {
                    b.ztCodeServerPassword = generateLanPassword()
                }
            }
            lanToast(checked)
            refreshLanSummaries()
        }
        switchRow(lan, "ttyd 网页终端局域网访问", "",
            bean.isZtTtydLanEnabled) { checked ->
            UserSetManage.get().updateZTUserBean { b ->
                b.isZtTtydLanEnabled = checked
                if (checked && b.ztTtydPassword.isNullOrEmpty()) {
                    b.ztTtydPassword = generateLanPassword()
                }
            }
            lanToast(checked)
            refreshLanSummaries()
        }
        val ftpPrefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        switchRow(lan, "FTP 匿名登录",
            "开启后局域网任何人可免密登录 FTP（默认关），只在可信网络临时开启；重启 FTP 服务生效。",
            ftpPrefs.getBoolean("anonymous_mode", false)) { checked ->
            ftpPrefs.edit().putBoolean("anonymous_mode", checked).apply()
            lanToast(checked)
        }
        switchRow(lan, "FTP 匿名可写",
            "匿名登录时允许上传/删除（默认关=只读）；重启 FTP 服务生效。",
            ftpPrefs.getBoolean("anonymous_mode_writable", false)) { checked ->
            ftpPrefs.edit().putBoolean("anonymous_mode_writable", checked).apply()
            lanToast(checked)
        }
        switchRow(lan, "zt 命令 socket 局域网访问（端口 19951）",
            "开启后监听 0.0.0.0，仍强制每台设备独立 token（\$HOME/.zerotermux/zt-token）；关闭时仅 127.0.0.1。修改后重启应用生效。",
            bean.isZtSocketLanEnabled) { checked ->
            UserSetManage.get().updateZTUserBean { b -> b.isZtSocketLanEnabled = checked }
            lanToast(checked)
        }
        refreshMigratedStatus()
    }

    private fun lanToast(enabled: Boolean) {
        Toast.makeText(this, if (enabled)
            "已开启局域网访问（强制口令/token），重新启动对应服务生效"
            else "已恢复仅本机访问，重新启动对应服务生效", Toast.LENGTH_LONG).show()
    }

    private fun generateLanPassword(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString { repeat(16) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    private fun refreshLanSummaries() {
        val bean = UserSetManage.get().getZTUserBean()
        lanSummaryViews["VS Code Server (code-server) 局域网访问"]?.let { view ->
            view.text = if (bean.isZtCodeServerLanEnabled)
                "bind 0.0.0.0 并启用密码登录，电脑浏览器打开 http://手机IP:13337。访问口令：${bean.ztCodeServerPassword}（点按复制）"
                else "仅本机 127.0.0.1:13337。开启后自动生成访问口令。"
            view.setOnClickListener {
                if (bean.isZtCodeServerLanEnabled) copyText(bean.ztCodeServerPassword)
            }
        }
        lanSummaryViews["ttyd 网页终端局域网访问"]?.let { view ->
            view.text = if (bean.isZtTtydLanEnabled)
                "终端启动 ttyd 时执行 ttyd -i 0.0.0.0 -c zt:口令 bash。访问口令：${bean.ztTtydPassword}（点按复制）"
                else "终端启动 ttyd 时执行 ttyd -i 127.0.0.1 bash（仅本机）。开启后自动生成口令。"
            view.setOnClickListener {
                if (bean.isZtTtydLanEnabled) copyText(bean.ztTtydPassword)
            }
        }
    }

    private fun copyText(text: String?) {
        if (text.isNullOrEmpty()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("password", text))
        Toast.makeText(this, "口令已复制", Toast.LENGTH_SHORT).show()
    }

    private fun buildAiDebugRows(card: LinearLayout) {
        val bean = UserSetManage.get().getZTUserBean()
        aiDebugSwitchView = switchRow(card, UUtils.getString(R.string.zt_ai_debug_title),
            UUtils.getString(R.string.zt_ai_debug_summary), bean.isZtAiDebugEnabled) { checked ->
            if (aiDebugUpdating) return@switchRow
            if (checked) {
                AlertDialog.Builder(this)
                    .setTitle(R.string.zt_ai_debug_disclaimer_title)
                    .setMessage(R.string.zt_ai_debug_disclaimer_message)
                    .setPositiveButton(R.string.zt_workstation_confirm_enable) { _, _ ->
                        setAiDebugEnabled(true)
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> resetAiDebugSwitch() }
                    .setOnCancelListener { resetAiDebugSwitch() }
                    .show()
            } else {
                setAiDebugEnabled(false)
            }
        }
        aiDebugSummaryView = lanSummaryViews[UUtils.getString(R.string.zt_ai_debug_title)]

        val detail = LinearLayout(this)
        detail.orientation = LinearLayout.VERTICAL
        detail.setPadding(dp(4), dp(4), dp(4), dp(6))
        detail.addView(label(UUtils.getString(R.string.zt_ai_debug_match_code_warning),
            12f, "#e57373", false))
        detail.addView(label(UUtils.getString(R.string.zt_ai_debug_port_note),
            12f, "#bbbbbb", false))
        val codeRow = LinearLayout(this)
        codeRow.orientation = LinearLayout.HORIZONTAL
        codeRow.gravity = Gravity.CENTER_VERTICAL
        codeRow.setPadding(0, dp(8), 0, dp(4))
        codeRow.addView(label(UUtils.getString(R.string.zt_ai_debug_match_code_label),
            14f, "#ffffff", true))
        val code = label(UUtils.getString(R.string.zt_ai_debug_match_code_hidden),
            14f, "#ffd54f", true)
        code.setPadding(dp(10), 0, dp(10), 0)
        codeRow.addView(code)
        aiDebugCodeView = code
        val reveal = label("显示/隐藏", 13f, "#81c784", true)
        reveal.setOnClickListener {
            if (aiDebugCodeRevealed) {
                aiDebugCodeRevealed = false
                refreshAiDebugCode()
            } else {
                AlertDialog.Builder(this)
                    .setTitle(R.string.zt_ai_debug_match_code_dialog_title)
                    .setMessage(R.string.zt_ai_debug_match_code_dialog_message)
                    .setPositiveButton(R.string.confirm) { _, _ ->
                        aiDebugCodeRevealed = true
                        refreshAiDebugCode()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
        codeRow.addView(reveal)
        detail.addView(codeRow)
        aiDebugRootSwitchView = switchRow(detail,
            UUtils.getString(R.string.zt_ai_debug_root_title),
            UUtils.getString(R.string.zt_ai_debug_root_summary),
            bean.isZtAiDebugRootEnabled) { checked ->
            if (aiDebugRootUpdating) return@switchRow
            if (checked) {
                AlertDialog.Builder(this)
                    .setTitle(R.string.zt_ai_debug_root_disclaimer_title)
                    .setMessage(R.string.zt_ai_debug_root_disclaimer_message)
                    .setPositiveButton(R.string.zt_workstation_confirm_enable) { _, _ ->
                        setAiDebugRootEnabled(true)
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> resetAiDebugRootSwitch() }
                    .setOnCancelListener { resetAiDebugRootSwitch() }
                    .show()
            } else {
                setAiDebugRootEnabled(false)
            }
        }
        detail.addView(label(UUtils.getString(R.string.zt_ai_debug_root_warning),
            12f, "#e57373", false))
        card.addView(detail)
        aiDebugDetailView = detail
    }

    private fun resetAiDebugSwitch() {
        aiDebugUpdating = true
        aiDebugSwitchView?.isChecked = false
        aiDebugUpdating = false
    }

    private fun resetAiDebugRootSwitch() {
        aiDebugRootUpdating = true
        aiDebugRootSwitchView?.isChecked = false
        aiDebugRootUpdating = false
    }

    private fun setAiDebugEnabled(enabled: Boolean) {
        val bean = UserSetManage.get().getZTUserBean()
        bean.isZtAiDebugEnabled = enabled
        UserSetManage.get().setZTUserBean(bean)
        aiDebugUpdating = true
        aiDebugSwitchView?.isChecked = enabled
        aiDebugUpdating = false
        if (enabled) {
            ZtAiDebugMatchCodeHelper.rotateCode()
            aiDebugCodeRevealed = false
            refreshMigratedStatus()
            ZtPermissions.with(this)
                .permissions(ZtAiDebugPermissionHelper.allPermissions().toList())
                .request(object : ZtPermissions.Callback {
                    override fun onGranted(permissions: MutableList<String>, allGranted: Boolean) {
                        ZtAiDebugManager.start(this@ZeroTermuxSettingsActivity)
                    }
                    override fun onDenied(permissions: MutableList<String>, doNotAskAgain: Boolean) {
                        ZtAiDebugManager.start(this@ZeroTermuxSettingsActivity)
                    }
                })
        } else {
            ZtAiDebugMatchCodeHelper.clearCode()
            aiDebugCodeRevealed = false
            setAiDebugRootEnabled(false)
            refreshMigratedStatus()
            ZtAiDebugManager.stop(this)
        }
    }

    private fun setAiDebugRootEnabled(enabled: Boolean) {
        val bean = UserSetManage.get().getZTUserBean()
        bean.isZtAiDebugRootEnabled = enabled
        UserSetManage.get().setZTUserBean(bean)
        aiDebugRootUpdating = true
        aiDebugRootSwitchView?.isChecked = enabled
        aiDebugRootUpdating = false
    }

    private fun refreshAiDebugCode() {
        val view = aiDebugCodeView ?: return
        if (!UserSetManage.get().getZTUserBean().isZtAiDebugEnabled) {
            view.text = getString(R.string.zt_ai_debug_match_code_hidden)
            return
        }
        ZtAiDebugMatchCodeHelper.ensureCode()
        view.text = if (aiDebugCodeRevealed)
            ZtAiDebugMatchCodeHelper.getStoredCode() ?: ZtAiDebugMatchCodeHelper.MASKED_DISPLAY
            else ZtAiDebugMatchCodeHelper.MASKED_DISPLAY
    }

    private fun refreshMigratedStatus() {
        val bean = UserSetManage.get().getZTUserBean()
        workstationStatusView?.text = UUtils.getString(R.string.zt_workstation_note) + " · " +
            UUtils.getString(if (bean.isZtWorkstationEnabled)
                R.string.zt_workstation_status_on else R.string.zt_workstation_status_off)
        aiDebugDetailView?.visibility = if (bean.isZtAiDebugEnabled) View.VISIBLE else View.GONE
        if (!bean.isZtAiDebugEnabled) aiDebugCodeRevealed = false
        val ips = NetworkEnvironmentUtil.getLocalIpv4Addresses()
        val endpoint = if (ips.isNotEmpty())
            ips.joinToString(" / ") { "$it:${ZtAiDebugManager.PORT}" }
            else "<ip>:${ZtAiDebugManager.PORT}"
        aiDebugSummaryView?.text = getString(R.string.zt_ai_debug_summary_with_endpoint, endpoint)
        refreshAiDebugCode()
        refreshLanSummaries()
    }
}
