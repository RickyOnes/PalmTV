package com.rickyone.palmtv.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.rickyone.palmtv.data.Channel
import com.rickyone.palmtv.data.Config
import com.rickyone.palmtv.data.YspAndroidCKey
import com.rickyone.palmtv.data.JiangsuTv
import com.rickyone.palmtv.data.Log


class PalmPlayer(context: Context) {

    private val factory = CmgDataSource.Factory()

    private val forcedCodec: String = try {
        java.io.File("/data/data/com.rickyone.palmtv/cache/codec").readText().trim()
    } catch (_: Throwable) {
        ""
    }

    private val renderersFactory: androidx.media3.exoplayer.DefaultRenderersFactory =
        androidx.media3.exoplayer.DefaultRenderersFactory(context).apply {
            if (forcedCodec.isNotEmpty()) {
                setMediaCodecSelector { mimeType, secure, tunneling ->
                    val all = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                        .getDecoderInfos(mimeType, secure, tunneling)
                    val hit = all.filter { it.name.contains(forcedCodec, ignoreCase = true) }
                    Log.i(
                        "[player] 解码器A/B 强制=$forcedCodec 命中=${hit.map { it.name }}" +
                            " 可选=${all.map { it.name }}"
                    )
                    hit
                }
            }
        }


    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)

        .setLoadControl(
            androidx.media3.exoplayer.DefaultLoadControl.Builder()
  
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
             false
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    




    @Volatile
    var renderedFrameCount: Long = 0L
        private set

    





    val renderedOutputFrames: Long
        get() = try {
            (player.videoDecoderCounters?.renderedOutputBufferCount ?: 0).toLong()
        } catch (_: Throwable) {
            0L
        }


    init {
        


        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onRenderedFirstFrame(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                surface: Any,
                renderTimeMs: Long
            ) {
                renderedFrameCount++
                Log.i("[player] 首帧已渲染（surface=${surface.javaClass.simpleName} renderTime=$renderTimeMs）")
            }

            override fun onVideoDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                Log.i("[player] 视频解码器: $decoderName（初始化 ${initializationDurationMs}ms）")
            }

            override fun onDroppedVideoFrames(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long
            ) {
                Log.w("[player] 丢帧累计=$droppedFrames")
            }

        })
    }

    




    fun videoTrackInfo(): String {
        val tracks = player.currentTracks
        for (g in tracks.groups) {
            if (g.type != C.TRACK_TYPE_VIDEO || g.length == 0) continue
            val f = g.getTrackFormat(0)
            return "${f.sampleMimeType} codecs=${f.codecs} ${f.width}x${f.height}" +
                " color=${f.colorInfo} csd=${f.initializationData.size}"
        }
        return "（无视频轨）"
    }

    



    private val liveConfig: androidx.media3.common.MediaItem.LiveConfiguration =
        androidx.media3.common.MediaItem.LiveConfiguration.Builder()
            
            
            
            
            .setTargetOffsetMs(12_000)
            .setMinPlaybackSpeed(0.98f)
            .setMaxPlaybackSpeed(1.02f)
            .build()

    @Volatile
    var relaxedLive: Boolean = false

    private val SHORT_WINDOW_PIDS = setOf(
        "600002264",   
    )


    private val liveConfigNarrow: androidx.media3.common.MediaItem.LiveConfiguration =
        androidx.media3.common.MediaItem.LiveConfiguration.Builder()
            
            
            
            .setTargetOffsetMs(9_000)
            .setMinPlaybackSpeed(0.98f)
            .setMaxPlaybackSpeed(1.02f)
            .build()

    private fun liveConfigDynamic(isReplay: Boolean, ch: Channel): androidx.media3.common.MediaItem.LiveConfiguration {
        val win = PlaylistWindow.windowMs(ch.pid)
        val seg = PlaylistWindow.segMs(ch.pid)
        val offset = calcOffsetMs(win, seg, isReplay)
        




        val speedLo = if (relaxedLive) 1.0f else 0.98f
        val speedHi = if (relaxedLive) 1.0f else 1.02f
        return androidx.media3.common.MediaItem.LiveConfiguration.Builder()
            .setTargetOffsetMs(offset)
            .setMinPlaybackSpeed(speedLo)
            .setMaxPlaybackSpeed(speedHi)
            .build()
    }

    private fun calcOffsetMs(win: Long, seg: Long, isReplay: Boolean): Long {
        val fallback = when {
            isReplay -> 6_000L
            relaxedLive -> 10_000L
            else -> 8_000L
        }
        
        if (win <= 0 || seg <= 0 || win < seg * 2) return fallback
        val cap = (win - seg).coerceAtLeast(2_000L)
        return minOf(seg * 3 / 2, cap).coerceIn(2_000L, win * 8 / 10)
    }

    private val liveConfigReplay: androidx.media3.common.MediaItem.LiveConfiguration =
        androidx.media3.common.MediaItem.LiveConfiguration.Builder()
            .setTargetOffsetMs(6_000)
            .setMinPlaybackSpeed(1.0f)
            .setMaxPlaybackSpeed(1.0f)
            .build()

    private val liveConfigRelaxed: androidx.media3.common.MediaItem.LiveConfiguration =
        androidx.media3.common.MediaItem.LiveConfiguration.Builder()
            
            .setTargetOffsetMs(15_000)
            .setMinPlaybackSpeed(1.0f)
            .setMaxPlaybackSpeed(1.0f)
            .build()

    fun play(ch: Channel, url: String, plain: Boolean = false, isReplay: Boolean = false) {
        val headers: Map<String, String> = if (ch.isJstv) JiangsuTv.headers() else yspHeaders()

        factory.update(
            headers = headers,
            plainChannel = plain || !ch.needsCmg,
            pid = ch.pid,
            replayMode = isReplay,
        )
        
        
        factory.plainByPlaylist = false

        Log.i("[player] 起播 ${ch.name} url=${url.take(110)}")

        val md = MediaMetadata.Builder()
            .setTitle(ch.name)
            .setArtist(MEDIA_ARTIST)
            .apply {
                
                
                
                
                (Logos.artworkBytes(appContext, ch) ?: Logos.logoBytes(appContext, ch))?.let {
                    setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            .build()
        
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(url)

                .apply { if (url.contains("m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }

                .apply {

                    if (!FULL_AUTO_LIVE) setLiveConfiguration(liveConfigDynamic(isReplay, ch))
                }
                .setMediaMetadata(md)
                .build()
        )
        player.prepare()
        player.playWhenReady = true
    }

    fun stop() {
        player.stop()
    }


    fun probePlain(url: String, timeoutMs: Long = IPTV_PROBE_TIMEOUT_MS): Boolean {
        if (url.isEmpty()) {
            Log.w("[player] 源预检：URL 为空 ⇒ 判无信号")
            return false
        }
        return try {
            val (code, len) = com.rickyone.palmtv.data.Http.probeGet(url, iptvProbeHeaders(), timeoutMs)
            when {
                code !in 200..299 -> {
                    Log.w("[player] 源预检 HTTP $code（不拦，交播放器试播）")
                    true
                }
                len == 0 -> {
                    Log.w("[player] 源预检 HTTP $code 但响应体为空 ⇒ 判无信号")
                    false
                }
                else -> {
                    Log.i("[player] 源预检 OK：HTTP $code / ${len} B（不校验正文形态，与鸿蒙同）")
                    true
                }
            }
        } catch (e: Exception) {
            
            
            Log.w("[player] 源预检失败（${e.javaClass.name}）: ${e.message}\n" + android.util.Log.getStackTraceString(e))
            false
        }
    }

    
    private fun iptvProbeHeaders(): Map<String, String> = mapOf(
        "User-Agent" to Config.UA,
        "Accept" to "*/*"
    )


    fun setVolume(v: Float) {
        player.volume = v.coerceIn(0f, 1f)
    }

    fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    fun release() {
        try {
            player.release()
        } catch (e: Exception) {
            Log.w("[player] release 异常: ${e.message}")
        }
    }

    private fun yspHeaders(): Map<String, String> = mapOf(
        "User-Agent" to Config.UA,
        "Accept" to "*/*",
        "Origin" to Config.ORIGIN,
        "Referer" to Config.REFERER,
        "Accept-Language" to "zh-CN,zh;q=0.9,en-US;q=0.8,en;q=0.7",
        "UID" to YspAndroidCKey.GUID
    )

    companion object {

        const val MEDIA_ARTIST = "掌上电视"

        const val FULL_AUTO_LIVE = true

        const val IPTV_PROBE_TIMEOUT_MS = 6_000L

        
        fun onVideoSize(vs: VideoSize): Pair<Int, Int> = vs.width to vs.height

        
        fun stateName(s: Int): String = when (s) {
            Player.STATE_IDLE -> "idle"
            Player.STATE_BUFFERING -> "buffering"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> "?"
        }
    }
}
