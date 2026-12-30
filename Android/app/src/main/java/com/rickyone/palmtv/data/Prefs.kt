package com.rickyone.palmtv.data

import android.content.Context
import org.json.JSONArray
import java.io.File

class Prefs(context: Context) {

    private val appCtx = context.applicationContext
    private val sp = appCtx.getSharedPreferences("palmtv", Context.MODE_PRIVATE)

    
    private val iptvFile = File(appCtx.filesDir, "iptv-local.m3u")

    
    var discAgreed: String
        get() = sp.getString(KEY_DISC, "") ?: ""
        set(v) = sp.edit().putString(KEY_DISC, v).apply()

    
    var lastChannelId: String
        get() = sp.getString(KEY_LAST_CH, "") ?: ""
        set(v) = sp.edit().putString(KEY_LAST_CH, v).apply()

    

    
    var volume: Float
        get() = sp.getFloat(KEY_VOLUME, 1f)
        set(v) = sp.edit().putFloat(KEY_VOLUME, v).apply()

    
    fun iptvFilePath(): String = iptvFile.absolutePath

    
    fun loadCustomSources(): List<IptvSources.Entry> {
        if (!iptvFile.isFile) {
            
            val legacy = sp.getString(KEY_IPTV, "") ?: ""
            if (legacy.isNotBlank()) {
                val migrated = parseLegacyJson(legacy)
                if (migrated.isNotEmpty() && saveCustomSources(migrated)) {
                    Log.i("[iptv] 已把旧版 JSON 自定义源迁移为 m3u 文件（${migrated.size} 条）")
                    sp.edit().remove(KEY_IPTV).apply()
                }
                return migrated
            }
            return emptyList()
        }
        return try {
            IptvSources.parseM3u(iptvFile.readText())
        } catch (e: Exception) {
            Log.w("[iptv] 读自定义源文件失败（${iptvFile.name}）: ${e.message}")
            emptyList()
        }
    }

    
    fun saveCustomSources(list: List<IptvSources.Entry>): Boolean = try {
        val tmp = File(iptvFile.absolutePath + ".tmp")
        tmp.writeText(IptvSources.toM3u(list))
        if (iptvFile.exists() && !iptvFile.delete()) {
            Log.w("[iptv] 旧文件删除失败（继续尝试改名）")
        }
        val ok = tmp.renameTo(iptvFile)
        if (!ok) {
            Log.w("[iptv] 改名失败：${tmp.absolutePath} → ${iptvFile.absolutePath}")
        }
        ok
    } catch (e: Exception) {
        Log.w("[iptv] 写自定义源文件失败: ${e.message}")
        false
    }

    
    private fun parseLegacyJson(json: String): List<IptvSources.Entry> {
        val out = ArrayList<IptvSources.Entry>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                val url = o.optString("url", "").trim()
                if (url.isNotEmpty()) out.add(IptvSources.Entry(name, url))
            }
        } catch (e: Exception) {
            Log.w("[iptv] 旧版自定义源解析失败: ${e.message}")
        }
        return out
    }

    private companion object {
        const val KEY_DISC = "disc"
        const val KEY_LAST_CH = "lastCh"
        const val KEY_VOLUME = "volume"

        
        const val KEY_IPTV = "iptv"
    }
}
