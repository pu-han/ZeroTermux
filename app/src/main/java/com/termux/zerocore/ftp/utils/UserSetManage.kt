package com.termux.zerocore.ftp.utils

import android.text.TextUtils
import com.example.xh_lib.utils.LogUtils
import com.example.xh_lib.utils.SaveData
import com.google.gson.Gson
import com.termux.zerocore.bean.ZTUserBean
import com.zp.z_file.content.TAG

class UserSetManage private constructor() {
    companion object {
        private var instance: UserSetManage? = null
            get() {
                if (field == null) {
                    field = UserSetManage()
                }
                return field
            }
        fun get(): UserSetManage{
            return instance!!
        }
    }

    @Synchronized
    public fun getZTUserBean(): ZTUserBean {
        val zTUserBeanJson = SaveData.getStringOther(ZTConstant.ZT_USER_BEAN_KEY)
        val bean = if (zTUserBeanJson.isNullOrEmpty() || zTUserBeanJson == "def") {
            ZTUserBean()
        } else {
            try {
                // Gson returns null for the JSON literal "null".
                Gson().fromJson(zTUserBeanJson, ZTUserBean::class.java) ?: ZTUserBean()
            } catch (e: Exception) {
                // Preserve the damaged payload before any later set() would
                // overwrite every setting (access codes included) with
                // defaults. The backup lets the user/support recover it.
                try {
                    val backupKey = ZTConstant.ZT_USER_BEAN_KEY + "_corrupt_backup"
                    if (SaveData.getStringOther(backupKey).isNullOrEmpty()) {
                        SaveData.saveStringOther(backupKey, zTUserBeanJson)
                    }
                } catch (_: Exception) {
                }
                e.printStackTrace()
                ZTUserBean()
            }
        }
        return bean
    }

    @Synchronized
    public fun setZTUserBean(mZTUserBean: ZTUserBean) {
        val toJson = Gson().toJson(mZTUserBean)
        SaveData.saveStringOther(ZTConstant.ZT_USER_BEAN_KEY, toJson)
    }

    /**
     * Atomic read-modify-write under the same lock. Callers that did
     * get -> mutate -> set from different threads (UI, workstation remote
     * settings, background init) could silently overwrite each other's
     * changes because each step was synchronized but the sequence was not.
     */
    @Synchronized
    public fun updateZTUserBean(transform: (ZTUserBean) -> Unit): ZTUserBean {
        val bean = getZTUserBean()
        transform(bean)
        setZTUserBean(bean)
        return bean
    }

}

