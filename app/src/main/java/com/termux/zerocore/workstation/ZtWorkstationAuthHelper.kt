package com.termux.zerocore.workstation

import com.termux.zerocore.ftp.utils.UserSetManage
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Workstation (LAN HTTP 19999) access code. The server exposes terminal,
 * files, SMS and camera, so every API and WebSocket request must carry
 * this 12-digit code (header X-Zt-Workstation-Code or ?code= for WS/img).
 * Shown in workstation settings; stored in ZTUserBean like the AiDebug code.
 */
object ZtWorkstationAuthHelper {

    const val HEADER_NAME = "X-Zt-Workstation-Code"
    private val CODE_PATTERN = Regex("^\\d{12}$")

    fun ensureCode(): String {
        val bean = UserSetManage.get().getZTUserBean()
        val existing = bean.ztWorkstationAccessCode?.trim().orEmpty()
        if (CODE_PATTERN.matches(existing)) return existing
        val random = SecureRandom()
        val code = buildString { repeat(12) { append(random.nextInt(10)) } }
        bean.ztWorkstationAccessCode = code
        UserSetManage.get().setZTUserBean(bean)
        return code
    }

    fun isValid(input: String?): Boolean {
        val stored = ensureCode()
        val candidate = input?.trim().orEmpty()
        return candidate.isNotEmpty() &&
            MessageDigest.isEqual(candidate.toByteArray(), stored.toByteArray())
    }
}
