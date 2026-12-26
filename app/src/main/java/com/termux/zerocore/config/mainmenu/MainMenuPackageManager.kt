package com.termux.zerocore.config.mainmenu

import android.content.Context
import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.utils.FileIOUtils
import com.termux.zerocore.utils.XinhaoStoragePath
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * 左侧栏菜单来源状态：程序菜单 / assets 默认菜单。
 */
object MainMenuPackageManager {

    private const val MENU_XML_FILE = "zt_menu_config.xml"
    private const val ID_PROGRAM = "program_config"
    private const val ID_DEFAULT_XML = "default_xml"
    private const val ACTIVE_PACKAGE_FILE = "active_package.txt"
    private const val ACTIVE_LABEL_FILE = "active_label.txt"
    private const val PROGRAM_DEFAULT_MIGRATION_FILE = "program_default_v1.done"
    /** 默认菜单独立存档（不参与列表展示，切换默认菜单时恢复）。 */
    private const val DEFAULT_MENU_STORE_DIR = "_default_menu"

    private fun ensureMenuInstallDir(context: Context): File =
        XinhaoStoragePath.getMenuInstallDir(context)

    private fun ensureMenuStateDir(context: Context): File =
        XinhaoStoragePath.getMenuStateDir(context)

    @JvmStatic
    fun ensureDefaultActiveMenu(context: Context) {
        val stateDir = ensureMenuStateDir(context)
        val migrationFile = File(stateDir, PROGRAM_DEFAULT_MIGRATION_FILE)
        try {
            if (!migrationFile.exists()) {
                val activeId = getActivePackageId(context)
                if (!isUserInstalledPackageId(activeId)) {
                    applyProgramMenu(context)
                }
                migrationFile.writeText("1")
                return
            }
            val activeFile = File(stateDir, ACTIVE_PACKAGE_FILE)
            if (!activeFile.exists() || activeFile.readText().trim().isEmpty()) {
                applyProgramMenu(context)
            }
            ensureDefaultMenuStore(context)
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "ensureDefaultActiveMenu failed", e)
        }
    }

    /** 构建列表：程序菜单 + 默认菜单 + 可配置包 + 安装。 */
    private fun isLocalizablePackageId(packageId: String): Boolean {
        return packageId == ID_PROGRAM
            || packageId == ID_DEFAULT_XML
            || packageId.startsWith("assets_default")
    }

    private fun getDefaultMenuStoreDir(context: Context): File {
        return File(ensureMenuInstallDir(context), DEFAULT_MENU_STORE_DIR)
    }

    /** 将当前 main_menu_path 快照到默认菜单独立存档。 */
    @JvmStatic
    fun snapshotDefaultMenuStore(context: Context) {
        try {
            val activeXml = FileIOUtils.getMainMenuXmlPathFile()
            if (!activeXml.exists()) {
                return
            }
            val storeDir = getDefaultMenuStoreDir(context)
            storeDir.mkdirs()
            copyFile(activeXml, File(storeDir, MENU_XML_FILE))
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "snapshotDefaultMenuStore failed", e)
        }
    }

    private fun ensureDefaultMenuStore(context: Context) {
        val storeXml = File(getDefaultMenuStoreDir(context), MENU_XML_FILE)
        if (storeXml.exists()) {
            return
        }
        val activeXml = FileIOUtils.getMainMenuXmlPathFile()
        if (activeXml.exists()) {
            getDefaultMenuStoreDir(context).mkdirs()
            copyFile(activeXml, storeXml)
        }
    }

    @JvmStatic
    fun applyProgramMenu(context: Context): Boolean {
        saveActivePackageId(context, ID_PROGRAM)
        saveActivePackageLabel(context, context.getString(R.string.menu_package_program_label))
        return true
    }

    @JvmStatic
    fun isProgramMenuActive(context: Context): Boolean {
        return isProgramMenuActive(getActivePackageId(context))
    }

    @JvmStatic
    fun isDefaultMenuActive(context: Context): Boolean {
        return isDefaultMenuActive(getActivePackageId(context))
    }

    @JvmStatic
    fun applyDefaultFromAssets(context: Context): Boolean {
        val lang = com.termux.zerocore.utils.ZtMenuLocale.assetSubdir(context)
        val assetPath = "mainmenu/$lang/$MENU_XML_FILE"
        val activeXml = FileIOUtils.getMainMenuXmlPathFile()
        activeXml.parentFile?.mkdirs()
        UUtils.writerFile(assetPath, activeXml)
        saveActivePackageId(context, "assets_default_$lang")
        saveActivePackageLabel(context, context.getString(R.string.menu_package_default_label))
        snapshotDefaultMenuStore(context)
        return activeXml.exists()
    }

    /** 当前生效的菜单来源 id：程序菜单 / assets 默认菜单 / 用户安装的菜单。 */
    @JvmStatic
    fun getActivePackageId(context: Context): String {
        return try {
            val file = File(ensureMenuStateDir(context), ACTIVE_PACKAGE_FILE)
            if (!file.exists()) {
                return ""
            }
            file.readText().trim()
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "getActivePackageId failed", e)
            ""
        }
    }

    private fun saveActivePackageId(context: Context, packageId: String) {
        try {
            val dir = ensureMenuStateDir(context)
            if (dir.exists()) {
                File(dir, ACTIVE_PACKAGE_FILE).writeText(packageId)
            }
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "saveActivePackageId failed", e)
        }
    }

    private fun saveActivePackageLabel(context: Context, label: String) {
        try {
            val dir = ensureMenuStateDir(context)
            if (dir.exists()) {
                File(dir, ACTIVE_LABEL_FILE).writeText(label)
            }
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "saveActivePackageLabel failed", e)
        }
    }

    /** Rewrite active_label.txt for built-in menus after UI language changes. */
    @JvmStatic
    fun refreshLocalizableActiveLabel(context: Context) {
        try {
            val packageId = getActivePackageId(context)
            if (packageId.isEmpty()) {
                return
            }
            if (!isLocalizablePackageId(packageId)) {
                return
            }
            val label = resolveLabelFromPackageId(context, packageId)
            saveActivePackageLabel(context, label)
        } catch (e: Exception) {
            android.util.Log.e("MainMenuPackageManager", "refreshLocalizableActiveLabel failed", e)
        }
    }

    private fun resolveLabelFromPackageId(context: Context, packageId: String): String {
        if (packageId == ID_PROGRAM) {
            return context.getString(R.string.menu_package_program_label)
        }
        if (packageId == ID_DEFAULT_XML) {
            return context.getString(R.string.menu_package_default_label)
        }
        if (packageId.startsWith("assets_default")) {
            return context.getString(R.string.menu_package_default_label)
        }
        if (packageId.startsWith("local_")) {
            return context.getString(R.string.menu_package_local_label)
        }
        if (packageId.startsWith("zip_")) {
            val parts = packageId.removePrefix("zip_").split("_")
            if (parts.size >= 2) {
                return parts.dropLast(1).joinToString("_")
            }
        }
        return packageId
    }

    private fun isUserInstalledPackageId(activeId: String): Boolean {
        if (activeId.isEmpty()) {
            return false
        }
        if (activeId == ID_PROGRAM) {
            return false
        }
        if (activeId == ID_DEFAULT_XML) {
            return false
        }
        if (activeId.startsWith("assets_default")) {
            return false
        }
        return true
    }

    private fun isProgramMenuActive(activeId: String): Boolean {
        return activeId.isEmpty() || activeId == ID_PROGRAM
    }

    private fun isDefaultMenuActive(activeId: String): Boolean {
        if (isProgramMenuActive(activeId)) {
            return false
        }
        return activeId == ID_DEFAULT_XML
            || activeId.startsWith("assets_default")
    }

    private fun copyFile(source: File, dest: File) {
        dest.parentFile?.mkdirs()
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
    }

}
