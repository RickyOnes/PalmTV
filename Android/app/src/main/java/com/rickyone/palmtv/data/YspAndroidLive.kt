package com.rickyone.palmtv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

object YspAndroidLive {

    private const val TAG = "YspAndroidLive"
    private const val HOST = "https://liveinfo.ysp.cctv.cn/"

    

    private const val REQ_MIN_GAP_MS = 900L
    @Volatile
    private var lastReqAtMs = 0L

    

    private const val MAX_ATTEMPTS = 3

    



    private const val REJECT_TTL_MS = 60 * 1000L
    private val rejectedUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    
    fun isRejected(cnlid: String): Boolean =
        (rejectedUntil[cnlid] ?: 0L) > System.currentTimeMillis()

    
    
    
    
    
    
    

    
    @Volatile
    var lastError: String? = null
        private set

    
    @Volatile
    var lastIretcode: Int = 0
        private set

    
    @Volatile
    private var lastDrmHit = false

    










    private fun unsupportedKeyMethod(playlist: String): String? {
        val ok = setOf("NONE", "AES-128", "SAMPLE-AES", "SAMPLE-AES-CENC", "SAMPLE-AES-CTR")
        for (line in playlist.lineSequence()) {
            if (!line.startsWith("#EXT-X-KEY", ignoreCase = true)) continue
            val m = Regex("METHOD=([^,\\s]+)", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)
                ?: continue
            if (m.uppercase() !in ok) return m
        }
        return null
    }

    
    private const val UA = "qqlive"

    

    private const val SPVCODE =
        "MSgzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MHwzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MCk7" +
            "MigzMDoxNDQwLDYwOjEwODAsOTA6NzIwLDEyMDo3MjB8MzA6MTQ0MCw2MDoxMDgwLDkwOjcyMCwxMjA6NzIwKQ=="

    
    private const val ESTID =
        "zg+Ym3rNTnD6DWvhotJfotqgIWJ4Ihv5ouS3Ht1hDVeVyxYbTsD6Htm5HtDjIhAjHai="

    private const val LIVE_SHIFT_SEC = 10L

    

    private const val DRM_RETRY_MAX = 2

    




    












    private val BASE = linkedMapOf(
        "spacode" to "23", "app_version" to "305030", "spwm" to "2", "hevclv" to "26",
        "platform" to YspAndroidCKey.PLATFORM, "sdtfrom" to "v5028", "stream" to "3",
        "sphttps" to "0", "spdynamicrange" to "1", "refer_pageId" to "page_tv_500102",
        "wxopenid" to "", "spdemuxer" to "14", "spvcode" to SPVCODE, "sphdrfps" to "60",
        "qq" to "", "defnsrc" to "3", "estid" to ESTID,
        
        
        
        
        
        "appVer" to YspAndroidCKey.CKEY_VER, "defn" to "auto", "encryptVer" to "4.2",
        "spdrm" to "2", "pageId" to "page_tv_500102", "newnettype" to "1",
        "spflvaudio" to "1", "adjust" to "1", "vip_status" to "0", "spflv" to "1",
        "uhd_flag" to "4", "cmd" to "2", "otype" to "json", "caplv" to "1"
    )

    data class Result(
        val playUrl: String,
        val iretcode: Int,
        val defn: String,
        
        val playbackStart: Long
    )

    





    suspend fun resolve(
        ctx: android.content.Context,
        cnlid: String,
        livepid: String,
        playbackTime: Long? = null,
        

        shiftFallback: Boolean = true,
        
        attempt: Int = 0,
        
        officialCkey: Boolean = false,
        
        drmRetry: Int = 0,
        


        needCmg: Boolean = false,
        




        endTime: Long? = null
    ): Result? = withContext(Dispatchers.IO) {
        try {
            
            lastError = null
            lastIretcode = 0
            lastDrmHit = false
            
            
            
            
            if (attempt == 0 && isRejected(cnlid)) {
                Log.i("[$TAG] $cnlid 刚失败过（冷却 ${REJECT_TTL_MS / 1000}s）⇒ 跳过本条链路")
                lastError = "该频道刚被服务端拒绝，请稍后再试"
                return@withContext null
            }
            
            if (attempt == 0) {
                val gap0 = REQ_MIN_GAP_MS - (System.currentTimeMillis() - lastReqAtMs)
                if (gap0 > 0) kotlinx.coroutines.delay(gap0)
            }
            lastReqAtMs = System.currentTimeMillis()
            val tStart = System.currentTimeMillis()
            val nowSec = System.currentTimeMillis() / 1000
            
            val ck = YspAndroidCKey.genCKey(ctx, nowSec, cnlid)
                ?: return@withContext null

            val q = LinkedHashMap<String, String>()
            q.putAll(BASE)
            q["cKey"] = ck
            q["fntick"] = nowSec.toString()
            q["guid"] = YspAndroidCKey.GUID
            q["cnlid"] = cnlid
            q["livepid"] = livepid
            q["randnum"] = "%.16f".format(kotlin.random.Random.nextDouble())
            q["flowid"] = UUID.randomUUID().toString() +
                System.currentTimeMillis() + "_" + YspAndroidCKey.PLATFORM
            
            
            
            if (playbackTime != null) q["playbacktime"] = playbackTime.toString()

            val url = HOST + "?" + q.entries.joinToString("&") {
                URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
            }
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = Config.TIMEOUT_FETCH_MS.toInt()
                readTimeout = Config.TIMEOUT_FETCH_MS.toInt()
                setRequestProperty("User-Agent", UA)
                setRequestProperty("UID", YspAndroidCKey.GUID)
            }
            val text = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                runCatching { conn.disconnect() }
            }
            val o = JSONObject(text)
            val code = o.optInt("iretcode", -1)
            val detail = o.optInt("iretdetailcode", 0)
            
            
            
            
            
            val data = o.optJSONObject("data") ?: o
            val playRaw = data.optString("playurl")
                .ifEmpty { o.optString("playurl") }
                .replace("\\u0026", "&")
            






            val play = if (playbackTime != null && endTime != null &&
                endTime > playbackTime + 5 && !playRaw.contains("endtime=", true)
            ) {
                playRaw + (if (playRaw.contains('?')) "&" else "?") + "endtime=$endTime"
            } else {
                playRaw
            }
            val defn = data.optString("defn").ifEmpty { o.optString("defn") }
            val pbStart = (o.optJSONObject("playback") ?: data.optJSONObject("playback"))
                ?.optLong("playbackstart", 0L) ?: 0L
            if (code != 0 || play.isEmpty()) {
                
                Log.w(
                    "[$TAG] 取流失败 iretcode=$code detail=$detail cnlid=$cnlid pb=$playbackTime" +
                        " bodyLen=${text.length} body=${text.take(320)}"
                )
                
                
                lastIretcode = code
                lastError = o.optString("errinfo").trim()
                    .ifEmpty { "取流失败（iretcode=$code）" }
                
                
                
                
                
                
                
                
                
                
                if (code == 32 || code == 12) {
                    
                    
                    
                    if (attempt < MAX_ATTEMPTS - 1) {
                        kotlinx.coroutines.delay(250)    
                        Log.i(
                            "[$TAG] iretcode=32（detail=$detail）⇒ 第 ${attempt + 2}/$MAX_ATTEMPTS 次尝试" +
                                " cnlid=$cnlid pb=$playbackTime"
                        )
                        return@withContext resolve(
                            ctx, cnlid, livepid, playbackTime, shiftFallback, attempt + 1,
                            endTime = endTime
                        )
                    }
                    rejectedUntil[cnlid] = System.currentTimeMillis() + REJECT_TTL_MS
                    Log.w("[$TAG] $cnlid 连续 ${MAX_ATTEMPTS} 次 32 ⇒ 冷却 ${REJECT_TTL_MS / 1000}s")
                }
                return@withContext null
            }

            if (!probePlayable(play, checkRate = false, pid = livepid)) {
                
                
                
                
                val userReplay = playbackTime != null && shiftFallback
                lastError = if (userReplay) "回看不可用（CDN 拒绝）" else "播放地址不可用（CDN 拒绝）"
                Log.w(
                    "[$TAG] 自检未通过（清单/首个分片不可播）pb=$playbackTime drmTag=$lastDrmHit" +
                        " userReplay=$userReplay ⇒ ${lastError}"
                )
                
                
                if (shiftFallback) {
                    Log.w("[$TAG] 真直播不可播 ⇒ 退时移 ${LIVE_SHIFT_SEC}s 再试（明文兜底）")
                    
                    
                    
                    val liveReason = lastError
                    val r = resolve(ctx, cnlid, livepid, nowSec - LIVE_SHIFT_SEC, false)
                    if (r == null) lastError = liveReason ?: lastError
                    return@withContext r
                }
                return@withContext null
            }
            






            if (false && lastDrmHit) {   
                if (drmRetry < DRM_RETRY_MAX) {
                    Log.w("[$TAG] 命中**受保护变体**（SM4 清单）⇒ 换节点重取 第 ${drmRetry + 2}/${DRM_RETRY_MAX + 1} 次")
                    kotlinx.coroutines.delay(300)
                    return@withContext resolve(
                        ctx, cnlid, livepid, playbackTime, shiftFallback, attempt, officialCkey,
                        drmRetry + 1, needCmg
                    )
                }
                
                
                
                
                if (!needCmg) {
                    Log.w("[$TAG] 连续 ${DRM_RETRY_MAX + 1} 次都拿到受保护变体 ⇒ 该台暂不可播")
                    lastError = "该频道暂时只下发加密流，请稍后再试"
                    return@withContext null
                }
                Log.i("[$TAG] $cnlid 属于 ChinaDRM 频道 ⇒ 收下加密流，交给 CMG 解密")
            }
            Log.i(
                "[$TAG] 取流 OK defn=$defn pb=$playbackTime start=$pbStart" +
                    " 耗时=${System.currentTimeMillis() - tStart}ms url=${play.take(110)}"
            )
            Result(play, code, defn, pbStart)
        } catch (t: Throwable) {
            Log.w("[$TAG] 取流异常: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    







    







    
    private const val PROBE_VARIANTS = false

    



    private const val MIN_LIVE_KBPS = 120

    
    private const val RATE_PROBE_BYTES = 192 * 1024L
    private const val RATE_PROBE_MS = 1_500L

    @Volatile
    private var variantsProbed = false

    private fun probeVariants(segUrl: String, base: Map<String, String>, playUrl: String) {
        Log.i("[$TAG] 变体探测开始 seg=${segUrl.take(90)}  清单=${playUrl.take(60)}")
        fun one(tag: String, hdrs: Map<String, String>) {
            Log.i("[$TAG] 变体 $tag ⇒ ${httpProbe(segUrl, hdrs)}")
        }
        one("① 现状（带 UID，无 Range）", base)
        one("② +Range: bytes=0-", base + ("Range" to "bytes=0-"))
        one("③ +Range: bytes=0-2047", base + ("Range" to "bytes=0-2047"))
        one("④ 去 UID", base - "UID")
        one("⑤ 仅 User-Agent", mapOf("User-Agent" to Config.UA))
        one("⑥ +Connection: close", base + ("Connection" to "close"))
        one("⑦ 去 UID + Range 0-2047", (base - "UID") + ("Range" to "bytes=0-2047"))
        
        runCatching {
            val u = java.net.URI(segUrl)
            val path = u.path.trimEnd('/')
            val name = path.substringAfterLast('/')
            val alt = u.scheme + "://" + u.host + "/" + name + (u.query?.let { "?" + it } ?: "")
            Log.i("[$TAG] 变体 ⑧ 去 token 段 ${alt.take(120)} ⇒ ${httpProbe(alt, base)}")
        }
    }

    










    private fun measureRateKbps(url: String, hdrs: Map<String, String>): Int {
        val t0 = System.currentTimeMillis()
        var kbps = 0
        try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                if (c.responseCode in 200..299) {
                    var n = 0L
                    val buf = ByteArray(64 * 1024)
                    c.inputStream.use { ins ->
                        while (n < RATE_PROBE_BYTES) {
                            val r = ins.read(buf)
                            if (r <= 0) break
                            n += r
                            if (System.currentTimeMillis() - t0 >= RATE_PROBE_MS) break
                        }
                    }
                    val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1)
                    kbps = ((n / 1024.0) / (ms / 1000.0)).toInt()
                }
            } finally {
                runCatching { c.disconnect() }
            }
        } catch (t: Throwable) {
            Log.i("[$TAG] 带宽闸异常（不判死）: ${t.javaClass.simpleName}: ${t.message}")
        }
        return kbps
    }

    





    private fun fullDownloadProbe(url: String, hdrs: Map<String, String>): String {
        val t0 = System.currentTimeMillis()
        return try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 60_000
                hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                val code = c.responseCode
                val cl = c.getHeaderField("Content-Length") ?: "-"
                var n = 0L
                val buf = ByteArray(64 * 1024)
                if (code in 200..299) {
                    c.inputStream.use { ins ->
                        while (true) {
                            val r = ins.read(buf)
                            if (r <= 0) break
                            n += r
                        }
                    }
                }
                "code=$code CL=$cl 实际读=$n 耗时=${System.currentTimeMillis() - t0}ms"
            } finally {
                runCatching { c.disconnect() }
            }
        } catch (t: Throwable) {
            "${t.javaClass.simpleName}: ${t.message} 耗时=${System.currentTimeMillis() - t0}ms"
        }
    }

    
    private fun httpProbe(url: String, hdrs: Map<String, String>): String = try {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = c.responseCode
            val cl = c.getHeaderField("Content-Length") ?: "-"
            val buf = ByteArray(64)
            var n = -1
            if (code in 200..299) {
                val ins = c.inputStream
                n = ins.read(buf)
            }
            val head = (0 until maxOf(n, 0)).take(8).joinToString("") { "%02x".format(buf[it]) }
            "code=$code CL=$cl 首读=$n head=$head"
        } finally {
            runCatching { c.disconnect() }
        }
    } catch (t: Throwable) {
        "${t.javaClass.simpleName}: ${t.message}"
    }

    





    private fun probePlayable(playUrl: String, checkRate: Boolean = true, pid: String = ""): Boolean {
        val h = mapOf(
            "User-Agent" to Config.UA,
            "Accept" to "*/*",
            "Origin" to Config.ORIGIN,
            "Referer" to Config.REFERER,
            "Accept-Language" to "zh-CN,zh;q=0.9,en-US;q=0.8,en;q=0.7",
            
            
            "UID" to YspAndroidCKey.GUID
        )
        return try {
            val (pc, pv, m3u8) = httpGet(playUrl, h)
            if (m3u8 == null || !m3u8.contains("#EXTM3U")) {
                Log.w("[$TAG] 自检：清单不可用 code=$pc server=$pv url=${playUrl.take(260)}")
                return false
            }
            
            
            
            if (pid.isNotEmpty()) {
                com.rickyone.palmtv.player.PlaylistWindow.rememberFromManifest(pid, m3u8)
            }
            
            
            
            
            
            
            val badMethod = unsupportedKeyMethod(m3u8)
            if (badMethod != null) {
                lastDrmHit = true
                Log.w(
                    "[$TAG] 自检：清单带非标准加密 METHOD=$badMethod ⇒ 播放端会剔掉该 tag（分片是明文）"
                )
            }
            val seg = m3u8.lineSequence()
                .firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("#") }
            if (seg == null) {
                Log.w("[$TAG] 自检：清单里没有分片；清单头=${m3u8.take(300)}")
                return false
            }
            val segUrl = java.net.URI(playUrl).resolve(seg.trim()).toString()
            
            
            if (PROBE_VARIANTS && !variantsProbed) {
                variantsProbed = true
                probeVariants(segUrl, h, playUrl)
            }
            val (sc, sv, sb) = httpGet(segUrl, h + ("Range" to "bytes=0-2047"))
            
            
            
            val kbps = if (checkRate) measureRateKbps(segUrl, h) else -1
            val rateOk = if (!checkRate) true else !(kbps in 1 until MIN_LIVE_KBPS)
            if (sb == null) {
                
                
                Log.w(
                    "[$TAG] 自检：**首个分片不可用** code=$sc server=$sv\n" +
                        "       分片 URL=${segUrl.take(260)}\n" +
                        "       清单头=${m3u8.take(420).replace("\n", " | ")}"
                )
                return false
            }
            if (!rateOk) {
                Log.w("[$TAG] 自检：**带宽不足**（实测 $kbps KB/s < $MIN_LIVE_KBPS KB/s）⇒ 本链路判不可用")
                return false
            }
            Log.i("[$TAG] 自检通过：清单 $pc/$pv，分片 $sc/$sv，带宽 $kbps KB/s")
            if (lastDrmHit) {
                
                Log.i("[$TAG] 清单全文=${m3u8.take(600).replace("\n", " | ")}")
            }
            dumpSegmentFingerprint(segUrl, h)
            true
        } catch (t: Throwable) {
            Log.w("[$TAG] 自检异常: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    









    private fun dumpSegmentFingerprint(url: String, hdrs: Map<String, String>) {
        try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
                setRequestProperty("Range", "bytes=0-2047")
            }
            try {
                val buf = ByteArray(2048)
                var n = 0
                c.inputStream.use { ins ->
                    while (n < buf.size) {
                        val r = ins.read(buf, n, buf.size - n)
                        if (r <= 0) break
                        n += r
                    }
                }
                if (n <= 0) return
                var sync = 0
                var pkts = 0
                var i = 0
                while (i < n) { pkts++; if (buf[i].toInt() and 0xff == 0x47) sync++; i += 188 }
                var start = 0
                val nals = StringBuilder()
                for (j in 0 until n - 4) {
                    if (buf[j].toInt() == 0 && buf[j + 1].toInt() == 0 && buf[j + 2].toInt() == 1) {
                        start++
                        if (nals.length < 24) {
                            nals.append((buf[j + 3].toInt() and 0x1f)).append(' ')
                        }
                    }
                }
                val head = (0 until minOf(8, n)).joinToString("") { "%02x".format(buf[it]) }
                
                
                var idrStart = -1
                for (j in 0 until n - 4) {
                    if (buf[j].toInt() == 0 && buf[j + 1].toInt() == 0 && buf[j + 2].toInt() == 1 &&
                        (buf[j + 3].toInt() and 0x1f) == 5
                    ) {
                        idrStart = j + 3
                        break
                    }
                }
                var emp = 0
                var zeros = 0
                var total = 0
                var entropy = 0.0
                if (idrStart >= 0) {
                    val end = minOf(n, idrStart + 1200)
                    val hist = IntArray(256)
                    var k = idrStart
                    while (k < end) {
                        val v = buf[k].toInt() and 0xff
                        hist[v]++
                        if (v == 0) zeros++
                        total++
                        if (k >= idrStart + 2 && buf[k - 2].toInt() == 0 &&
                            buf[k - 1].toInt() == 0 && v == 3
                        ) emp++
                        k++
                    }
                    if (total > 0) {
                        for (h in hist) {
                            if (h > 0) {
                                val p = h.toDouble() / total
                                entropy -= p * kotlin.math.log2(p)
                            }
                        }
                    }
                }
                Log.i(
                    "[$TAG] 分片指纹：head=$head len=$n ts包=$pkts sync=$sync 起始码=$start nal=[$nals] " +
                        "IDR载荷: 00_00_03=$emp 零字节=${if (total > 0) zeros * 100 / total else -1}% " +
                        "熵=${String.format("%.2f", entropy)}"
                )
            } finally {
                runCatching { c.disconnect() }
            }
        } catch (t: Throwable) {
            Log.w("[$TAG] 分片指纹失败: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    
    private fun httpGet(url: String, hdrs: Map<String, String>): Triple<Int, String, String?> = try {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = Config.TIMEOUT_FETCH_MS.toInt()
            readTimeout = Config.TIMEOUT_FETCH_MS.toInt()
            hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = c.responseCode
            val srv = c.getHeaderField("Server") ?: ""
            val body = if (code in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
            Triple(code, srv, body)
        } finally {
            runCatching { c.disconnect() }
        }
    } catch (t: Throwable) {
        Triple(-1, t.javaClass.simpleName, null)
    }
}
