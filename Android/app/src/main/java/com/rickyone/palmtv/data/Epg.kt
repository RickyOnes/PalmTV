package com.rickyone.palmtv.data






















object Epg {

    data class Item(
        val id: String,
        val title: String,
        
        val start: Long,
        val end: Long,
        val startHm: String,
        val endHm: String,
        
        val replayable: Boolean = true,
        
        val ymd: String = ""
    )

    
    suspend fun fetch(pid: String, ymd: String): List<Item> {
        val url = "${Config.HOST_CAPI}/api/yspepg/program/$pid/$ymd"
        val headers = mapOf(
            "User-Agent" to Config.UA,
            "yspappid" to Config.YSP_APP_ID,
            "Accept" to "*/*"
        )
        val bytes = Http.getBytes(url, headers, Config.TIMEOUT_EPG_MS)
        return decode(bytes, ymd)
    }

    

    suspend fun fetchRange(pid: String, pastDays: Int = 6, futureDays: Int = 3): List<Item> {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")
        val today = java.time.LocalDate.now()
        val all = ArrayList<Item>()
        for (d in -pastDays..futureDays) {
            val ymd = today.plusDays(d.toLong()).format(fmt)
            try {
                all.addAll(fetch(pid, ymd))
            } catch (_: Throwable) {
                
            }
        }
        return all.sortedBy { it.start }
    }

    
    fun groupByDay(items: List<Item>): List<Pair<String, List<Item>>> =
        items.filter { it.ymd.isNotEmpty() }.groupBy { it.ymd }.toSortedMap().map { (k, v) ->
            k to v.sortedBy { it.start }
        }

    
    
    

    
    private fun readVarint(b: ByteArray, start: Int): Pair<Long, Int> {
        var v = 0L
        var s = 0
        var i = start
        while (i < b.size) {
            val x = b[i].toInt() and 0xFF
            v += (x and 0x7F).toLong() * (1L shl s)
            if (x < 0x80) return v to (i - start + 1)
            s += 7
            if (s > 56) break
            i++
        }
        return 0L to 0
    }

    private fun decode(data: ByteArray, ymd: String = ""): List<Item> {
        val out = ArrayList<Item>()
        var off = 0
        while (off < data.size) {
            val (tag, tn) = readVarint(data, off)
            if (tn == 0) break
            off += tn
            val fnum = (tag shr 3).toInt()
            when ((tag and 0x7).toInt()) {
                0 -> { 
                    val (_, n) = readVarint(data, off); off += n
                }
                2 -> { 
                    val (lenL, ln) = readVarint(data, off); off += ln
                    val len = lenL.toInt()
                    if (len < 0 || off + len > data.size) break
                    val sub = data.copyOfRange(off, off + len)
                    off += len
                    if (fnum == 2) {
                        val item = parseProgram(sub, ymd)
                        if (item != null) out.add(item)
                    }
                }
                else -> break
            }
        }
        return out
    }

    private fun parseProgram(b: ByteArray, ymd: String = ""): Item? {
        var id = ""
        var title = ""
        var startSec = 0L
        var endSec = 0L
        var startHm = ""
        var endHm = ""
        var replayFlag = ""
        var off = 0
        while (off < b.size) {
            val (tag, tn) = readVarint(b, off)
            if (tn == 0) break
            off += tn
            val fnum = (tag shr 3).toInt()
            when ((tag and 0x7).toInt()) {
                0 -> {
                    val (v, n) = readVarint(b, off); off += n
                    when (fnum) {
                        3 -> startSec = v
                        4 -> endSec = v
                    }
                }
                2 -> {
                    val (lenL, ln) = readVarint(b, off); off += ln
                    val len = lenL.toInt()
                    if (len < 0 || off + len > b.size) break
                    val s = String(b, off, len, Charsets.UTF_8)
                    off += len
                    when (fnum) {
                        1 -> id = s
                        2 -> title = s
                        5 -> startHm = s
                        6 -> endHm = s
                        10 -> replayFlag = s   
                    }
                }
                1 -> off += 8    
                5 -> off += 4
                else -> return null
            }
        }
        if (title.isEmpty()) return null
        
        return Item(id, title, startSec, endSec, startHm, endHm,
            replayable = replayFlag != "2", ymd = ymd)
    }

    
    fun hhmm(it: Item, isStart: Boolean): String {
        val sec = if (isStart) it.start else it.end
        if (sec > 0) {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = sec * 1000
            val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
            val m = cal.get(java.util.Calendar.MINUTE)
            return (if (h < 10) "0$h" else "$h") + ":" + (if (m < 10) "0$m" else "$m")
        }
        val hm = if (isStart) it.startHm else it.endHm
        return if (hm.isNotEmpty()) hm else "--:--"
    }

    
    fun todayYmd(): String {
        val c = java.util.Calendar.getInstance()
        val y = c.get(java.util.Calendar.YEAR)
        val m = c.get(java.util.Calendar.MONTH) + 1
        val d = c.get(java.util.Calendar.DAY_OF_MONTH)
        return String.format("%04d%02d%02d", y, m, d)
    }

    
    fun indexOfNow(items: List<Item>, nowSec: Long): Int =
        items.indexOfFirst { it.start > 0 && it.end > 0 && nowSec in it.start until it.end }

    
    fun nativeTag(): String = "plain"   
}
