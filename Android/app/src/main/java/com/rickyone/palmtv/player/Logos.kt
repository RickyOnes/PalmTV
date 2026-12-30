package com.rickyone.palmtv.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import com.rickyone.palmtv.data.Channel
import com.rickyone.palmtv.data.Log






















object Logos {

    
    const val FILE = "palmres.dat"

    private const val MAGIC = "PALMRES1\n"

    
    @Volatile
    private var pack: Map<String, ByteArray>? = null

    
    private val cache = LruCache<String, Bitmap>(64)

    private fun ensurePack(context: Context): Map<String, ByteArray> {
        pack?.let { return it }
        synchronized(this) {
            pack?.let { return it }
            val map = try {
                context.assets.open(FILE).use { parse(it.readBytes()) }
            } catch (e: Exception) {
                
                Log.w("[res] 打不开 $FILE: ${e.javaClass.simpleName}: ${e.message}")
                emptyMap()
            }
            Log.i("[res] $FILE 载入 ${map.size} 项")
            pack = map
            return map
        }
    }

    
    private fun parse(b: ByteArray): Map<String, ByteArray> {
        if (b.size < 13 || String(b, 0, MAGIC.length, Charsets.US_ASCII) != MAGIC) {
            Log.w("[res] $FILE 魔数/长度不对（${b.size} 字节）")
            return emptyMap()
        }
        val out = HashMap<String, ByteArray>()
        var p = MAGIC.length
        fun u16(): Int {
            val v = ((b[p].toInt() and 0xFF) shl 8) or (b[p + 1].toInt() and 0xFF); p += 2; return v
        }
        fun u32(): Int {
            val v = ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
                ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
            p += 4
            return v
        }
        try {
            val count = u32()
            repeat(count) {
                val n = u16()
                val name = String(b, p, n, Charsets.UTF_8); p += n
                val len = u32()
                out[name] = b.copyOfRange(p, p + len); p += len
            }
        } catch (e: Exception) {
            Log.w("[res] $FILE 解析中断（已读 ${out.size} 项）: ${e.message}")
        }
        return out
    }

    
    fun bytes(context: Context, name: String): ByteArray? = ensurePack(context)[name]

    

    fun load(context: Context, ch: Channel): Bitmap? {
        for (name in ch.logoNames) {
            val key = "logo/$name"
            cache.get(key)?.let { return it }
            val data = bytes(context, key) ?: continue
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size) ?: continue
            cache.put(key, bmp)
            return bmp
        }
        Log.i("[logo] 缺图: ${ch.id} / ${ch.name}")
        return null
    }

    
    fun logoBytes(context: Context, ch: Channel): ByteArray? {
        for (name in ch.logoNames) bytes(context, "logo/$name")?.let { return it }
        return null
    }

    

















    fun artworkBytes(context: Context, ch: Channel): ByteArray? {
        val logo = load(context, ch) ?: return null
        return try {
            val w = 960
            val h = 540
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            
            c.drawColor(0xFFFFFFFF.toInt())
            val side = (h * 0.38f).toInt()             
            val scale = side.toFloat() / maxOf(logo.width, logo.height)
            val dw = (logo.width * scale).toInt()
            val dh = (logo.height * scale).toInt()
            c.drawBitmap(
                logo, null,
                Rect((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2),
                Paint().apply {
                    isFilterBitmap = true
                    isAntiAlias = true
                }
            )
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            Log.w("[logo] 生成卡片背景图失败（回退原始台标）: ${e.message}")
            null
        }
    }

    
    fun ui(context: Context, name: String): Bitmap? = decodeCached(context, "ui/$name")

    



    fun app(context: Context, name: String): Bitmap? = decodeCached(context, "app/$name")

    

    fun appIcon(context: Context): Bitmap? = decodeCached(context, "app/icon")

    private fun decodeCached(context: Context, key: String): Bitmap? {
        cache.get(key)?.let { return it }
        val data = bytes(context, key) ?: return null
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
        cache.put(key, bmp)
        return bmp
    }
}
