package com.termux.zerocore.command

import com.google.gson.Gson
import com.termux.zerocore.bean.MinLBean
import com.termux.zerocore.utils.FileIOUtils
import com.termux.zerocore.utils.SaveData

/**
 * 左侧菜单「命令定义」(CommandDefinitionCLickConfig / BoomCommandDialog) 与终端「添加命令」共用存储。
 * 数据保存在 SaveData [FileIOUtils.COMMEND_KEY]（MinLBean JSON）。
 */
object ZtCommandDefStore {

    private val gson = Gson()

    /** 终端选区「添加命令」与 MingLShowDialog 添加。 */
    fun addCommandSimple(name: String, command: String, appendNewline: Boolean) {
        val list = loadMutableList()
        list.add(0, newDataNum(name, command, appendNewline))
        saveList(list)
    }

    private fun loadBean(): MinLBean? {
        val raw = SaveData.getData(FileIOUtils.COMMEND_KEY)
        if (raw.isNullOrEmpty() || raw == FileIOUtils.COMMEND_DEF) return null
        return try {
            gson.fromJson(raw, MinLBean::class.java)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadMutableList(): MutableList<MinLBean.DataNum> {
        val bean = loadBean()
        if (bean?.data?.list == null) {
            return ArrayList()
        }
        return ArrayList(bean.data.list)
    }

    private fun saveList(list: List<MinLBean.DataNum>) {
        if (list.isEmpty()) {
            SaveData.saveData(FileIOUtils.COMMEND_KEY, FileIOUtils.COMMEND_DEF)
            return
        }
        val bean = MinLBean()
        val data = MinLBean.Data()
        data.list = list
        bean.data = data
        SaveData.saveData(FileIOUtils.COMMEND_KEY, gson.toJson(bean))
    }

    private fun newDataNum(name: String, command: String, appendNewline: Boolean): MinLBean.DataNum {
        return MinLBean.DataNum().apply {
            id = System.currentTimeMillis()
            this.name = name
            value = command
            isChecked = appendNewline
            isPinTop = false
        }
    }
}
