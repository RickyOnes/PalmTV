package com.rickyone.palmtv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.rickyone.palmtv.data.AuthExpiredException
import com.rickyone.palmtv.data.Channel
import com.rickyone.palmtv.data.Channels
import com.rickyone.palmtv.data.Config
import com.rickyone.palmtv.data.Epg
import com.rickyone.palmtv.data.IptvSources
import com.rickyone.palmtv.data.JiangsuTv
import com.rickyone.palmtv.data.Log
import com.rickyone.palmtv.data.Prefs
import com.rickyone.palmtv.data.YspAndroidLive
import com.rickyone.palmtv.player.PalmPlayer
import com.rickyone.palmtv.player.PlayStats
import com.rickyone.palmtv.player.PlayerHolder
import com.rickyone.palmtv.ui.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext



private const val REVIVE_SAME_URL_MAX_MS = 30_000L


data class UiState(
    val bootMsg: String = Strings.BOOT_INIT,
    val currentName: String = Strings.NO_CHANNEL,
    val activeChannelId: String = "",
    





    val videoViewGen: Int = 0,
    val playing: Boolean = false,
    val playErr: Boolean = false,
    val videoNotice: String = "",
    val gestureHint: String = "",
    val activeGroup: Channel.Group = Channel.Group.CCTV,
    val aboutTab: Boolean = false,
    val channels: List<Channel> = Channels.all,
    val epgNow: String = Strings.EPG_DASH,
    val epgNext: String = Strings.EPG_DASH,
    val epg: List<Epg.Item> = emptyList(),
    

    val shiftOffsetSec: Int = 0,
    




    val replayRefSec: Long = 0,
    
    val shiftPendingSec: Long = 0,
    
    val epgDays: List<String> = emptyList(),
    val showEpg: Boolean = false,
    val showDisclaimer: Boolean = false,
    val disclaimerReadOnly: Boolean = false,
    val fullscreen: Boolean = false,
    val controlsVisible: Boolean = true,
    val locked: Boolean = false,
    val muted: Boolean = false,
    val volume: Float = 1f,
    val videoAr: Float = 0f,           
    




    val videoArFix: Float = 0f,
    val appVersion: String = "-",
    

    val replayStart: Long = 0L
)









class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    





    
    
    
    private val player = PlayerHolder.get(app)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    
    fun exoPlayer(): Player = player.player

    
    private var playRequestId = 0
    private var retried = false
    
    private var directRetries = 0
    private var directRetryAt = 0L
    private var playerRebuilds = 0
    private var lastPlayingId = ""

    



    private val recentPlaying = java.util.ArrayDeque<String>()
    private var netDownAt = 0L
    



    private var hideAt = 0L
    private var lastPlayUrl = ""
    private var needRecoverOnShow = false

    




    private var currentPlaybackTime: Long? = null

    









    private var replayIsProgram: Boolean = false
    private var lastPlayPlain = false

    
    private data class ResolvedPlay(val url: String, val plain: Boolean)
    
    private var lightReviving = false
    

    private var pendingArFix = 0f

    










    private var userPickedId = ""

    






    private var noticeFallbackAt = 0L
    private var netResumeCount = 0
    private var hideControlsJob: Job? = null
    private var epgJob: Job? = null
    
    private var shiftSettleJob: Job? = null
    
    private var hintClearJob: Job? = null

    





















    
    private var posBaseEpoch = 0L
    
    private var posBaseWallMs = 0L
    
    private var posPausedAccumMs = 0L
    
    private var posPauseStartMs = 0L

    
    private fun posNowEpoch(): Long {
        val now = System.currentTimeMillis()
        if (posBaseEpoch <= 0L) {
            
            return now / 1000 - 2
        }
        val paused = posPausedAccumMs +
            (if (posPauseStartMs > 0L) now - posPauseStartMs else 0L)
        return posBaseEpoch + (now - posBaseWallMs - paused) / 1000
    }

    
    private fun markPause(paused: Boolean) {
        val now = System.currentTimeMillis()
        if (paused) {
            if (posPauseStartMs == 0L) posPauseStartMs = now
        } else if (posPauseStartMs > 0L) {
            posPausedAccumMs += now - posPauseStartMs
            posPauseStartMs = 0L
        }
    }
    private var watchdogJob: Job? = null
    
    private var videoWatchdogJob: Job? = null


    private var lastEpgDay = ""
    private var epgPid = ""
    
    private var lastEpgFetchAt = 0L
    
    private var epgTodayRefreshing = false
    
    private val EPG_REFRESH_MS = 30_000L
    
    
    
    

    init {
        
        
        
        
        
        Config.defn = "fhd"   
        
        
        
        _ui.value = _ui.value.copy(
            volume = prefs.volume,
            appVersion = appVersionName(),
            
            
            bootMsg = if (com.rickyone.palmtv.native.SelfCKey.available) Strings.READY
            else Strings.nativeInitFailed(
                com.rickyone.palmtv.native.SelfCKey.error ?: "libpalmtv.so 未加载"
            )
        )
        
        reloadCustomSources()
        
        _ui.value = _ui.value.copy(
            showDisclaimer = prefs.discAgreed != Config.DISC_VERSION,
            disclaimerReadOnly = false
        )
        
        
        PlayerHolder.onSwitchChannel = { offset -> switchChannelBy(offset) }
        player.player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> setBoot(Strings.buffering(_ui.value.currentName))
                    Player.STATE_READY -> {
                        if (player.player.playWhenReady) onFirstFrame()
                    }
                    Player.STATE_ENDED -> {
                        Log.i("[player] ended")
                        
                        
                        
                        
                        
                        
                        when {
                            replayIsProgram -> autoNextReplay()
                            currentPlaybackTime != null -> {
                                Log.i("[replay] 时移流播完 ⇒ 按当前位置继续（不跳直播）")
                                playReplayFrom(posNowEpoch().coerceAtMost(System.currentTimeMillis() / 1000 - 2), newRef = false)
                            }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _ui.value = _ui.value.copy(playing = isPlaying)
                if (isPlaying) onFirstFrame()
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("[player] error: ${error.errorCodeName} ${error.message}")
                
                
                
                
                var c: Throwable? = error.cause
                var depth = 0
                while (c != null && depth < 4) {
                    Log.e("[player]   ↳ ${c.javaClass.name}: ${c.message}")
                    c = c.cause
                    depth++
                }
                _ui.value = _ui.value.copy(playErr = true)
                





                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    val chNow = Channels.byId(_ui.value.activeChannelId)
                    if (chNow != null) {
                        








                        Log.w(
                            "[player] 落出窗口（${if (currentPlaybackTime != null) "回看/时移" else "直播"}）" +
                                "⇒ 直接在现有清单上 seek 续播（不重新取流）"
                        )
                        try {
                            player.player.seekToDefaultPosition()
                            player.player.prepare()
                            _ui.value = _ui.value.copy(playErr = false)
                            armWatchdog(chNow, playRequestId)
                            return
                        } catch (e: Exception) {
                            Log.w("[player] seek 续播失败，回落到重新取流: ${e.javaClass.simpleName}: ${e.message}")
                        }
                    }
                }
                










                var definitive = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,          
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> true
                    else -> false
                }
                





                var cc: Throwable? = error.cause
                var dd = 0
                while (cc != null && dd < 4) {
                    if ((cc is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException &&
                            cc.responseCode in 400..499) ||
                        
                        false 
                    ) {
                        definitive = true
                        break
                    }
                    cc = cc.cause
                    dd++
                }
                if (definitive) {
                    Log.w("[player] 判为**确定性**失败（${error.errorCodeName}）⇒ 跳过硬重试、立即回退（与鸿蒙同速）")
                }
                



                recoverPlayer("state=error:${error.errorCodeName}", definitive)
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                Log.i("[player] videoSize=${videoSize.width}x${videoSize.height}")
                
                Log.i("[player] 视频格式: ${player.videoTrackInfo()}")
                
                
                
                
                val w = videoSize.width
                val h = videoSize.height
                val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                if (w > 0 && h > 0) {
                    
                    
                    _ui.value = _ui.value.copy(videoAr = w * par / h, videoArFix = pendingArFix)
                    
                    
                    
                    
                    
                    
                    
                    if (watchdogJob != null) {
                        cancelWatchdog()
                        Log.i("[watchdog] 已收到视频尺寸 ${w}x${h} ⇒ 撤销首次出画看门狗（避免打断即将上屏的画面）")
                    }
                }
            }
        })
    }

    
    
    

    fun agreeDisclaimer() {
        prefs.discAgreed = Config.DISC_VERSION
        _ui.value = _ui.value.copy(showDisclaimer = false, disclaimerReadOnly = false)
    }

    
    fun dismissDisclaimer() {
        _ui.value = _ui.value.copy(showDisclaimer = false)
    }

    fun openDisclaimerReadOnly() {
        _ui.value = _ui.value.copy(showDisclaimer = true, disclaimerReadOnly = true)
    }

    
    
    

    private fun reloadCustomSources() {
        
        
        
        
        
        val builtInUrls = Channels.all
            .filter { it.src == Channel.Src.IPTV }
            .map { it.streamId }
            .toSet()
        val raw = prefs.loadCustomSources()
        val custom = IptvSources.toChannels(raw, builtInUrls)
        _ui.value = _ui.value.copy(channels = Channels.all + custom)
        
        Log.i(
            "[iptv] 自定义源：文件读到 ${raw.size} 条 ⇒ 并表 ${custom.size} 条" +
                "（内置 ${builtInUrls.size} 条优先去重）｜文件=${prefs.iptvFilePath()}"
        )
    }

    
    fun saveCustomSources(list: List<IptvSources.Entry>): Boolean {
        val ok = prefs.saveCustomSources(list)
        reloadCustomSources()
        return ok
    }

    
    fun iptvFilePath(): String = prefs.iptvFilePath()

    fun loadCustomSources(): List<IptvSources.Entry> = prefs.loadCustomSources()

    fun switchGroup(group: Channel.Group) {
        _ui.value = _ui.value.copy(activeGroup = group, aboutTab = false)
    }

    fun switchAbout() {
        _ui.value = _ui.value.copy(aboutTab = true)
    }

    fun visibleChannels(): List<Channel> =
        _ui.value.channels.filter { it.group == _ui.value.activeGroup }

    
    
    

    





    fun switchChannelBy(offset: Int) {
        val u = _ui.value
        val list = u.channels.filter { it.group == u.activeGroup }
        if (list.isEmpty()) {
            Log.w("[play] 播控切台：当前分组没有频道（忽略）")
            return
        }
        val cur = list.indexOfFirst { it.id == u.activeChannelId }
        val next = if (cur < 0) (if (offset >= 0) 0 else list.size - 1)
        else (cur + offset + list.size) % list.size
        Log.i("[play] 播控切台 offset=$offset ⇒ ${list[next].name}")
        playChannel(list[next], userInitiated = false)
    }

    













    fun startDefaultChannel() {
        if (_ui.value.activeChannelId.isNotEmpty()) return
        val last = prefs.lastChannelId
        val ch = Channels.all.firstOrNull { it.id == last }
            ?: Channels.all.firstOrNull { it.id == "cctv1" }
            ?: return
        Log.i("[auto] 启动自动开播：${ch.name}（${if (ch.id == last && last.isNotEmpty()) "续播上次" else "默认 CCTV-1"}）")
        playChannel(ch, userInitiated = false)
    }

    



    






    fun playReplayFrom(startSec: Long, newRef: Boolean = false) {
        val ch = Channels.byId(_ui.value.activeChannelId) ?: return
        replayIsProgram = newRef      
        closeEpg()
        Log.i("[replay] ${ch.name} 回看：start=$startSec newRef=$newRef")
        
        
        
        if (newRef) {
            val prog = _ui.value.epg.firstOrNull {
                it.start > 0L && it.end > it.start && startSec >= it.start && startSec < it.end
            }
            val ref = prog?.start ?: startSec
            _ui.value = _ui.value.copy(replayRefSec = ref)
            Log.i("[timeshift] 基准节目：${prog?.title ?: "（不在节目单内）"} ref=$ref")
        }
        currentPlaybackTime = startSec
        
        if (_ui.value.epg.isNotEmpty()) applyEpg(_ui.value.epg)
        playChannel(ch, userInitiated = true, playbackTime = startSec)
    }
    









    fun shiftBy(deltaSec: Long) {
        val ch = Channels.byId(_ui.value.activeChannelId) ?: return
        val ui = _ui.value
        val now = System.currentTimeMillis() / 1000
        val liveEdge = now - 2                    
        val ref = ui.replayRefSec                 

        
        
        
        val base = if (ui.shiftPendingSec > 0L) ui.shiftPendingSec else posNowEpoch()

        
        val lo = now - 7L * 24 * 3600             
        var target = base + deltaSec
        if (target > liveEdge) target = liveEdge
        if (target < lo) target = lo

        
        
        
        val newOff = if (ref > 0L) 0
        else (ui.shiftOffsetSec - deltaSec).toInt().coerceIn(0, 7 * 24 * 3600)

        
        val hint = when {
            ref > 0L -> Strings.timeshiftSigned((target - ref).toInt())  
            newOff <= 0 -> Strings.timeshiftHint(0)                      
            else -> Strings.timeshiftSigned(-newOff)                     
        }

        if (target == base) {
            
            autoHint(hint)
            return
        }

        shiftSettleJob?.cancel()
        _ui.value = ui.copy(
            shiftPendingSec = target,
            shiftOffsetSec = newOff,
            gestureHint = hint
        )
        Log.i("[timeshift] ${ch.name} 目标 $base → $target（${if (ref > 0L) "基准内 ${target - ref}s" else "落后 ${newOff}s"}）")

        
        
        
        shiftSettleJob = viewModelScope.launch {
            delay(600)
            doSettle(target)
        }
    }

    
    private fun autoHint(text: String) {
        _ui.value = _ui.value.copy(gestureHint = text)
        hintClearJob?.cancel()
        hintClearJob = viewModelScope.launch {
            delay(1500)
            if (_ui.value.gestureHint == text) {
                _ui.value = _ui.value.copy(gestureHint = "")
            }
        }
    }

    


    fun settleTimeshift() {
        val ch = Channels.byId(_ui.value.activeChannelId) ?: return
        val target = _ui.value.shiftPendingSec
        if (target <= 0L) {
            Log.i("[timeshift] ${ch.name} 本次无位移（已在边界）⇒ 不处理")
            return
        }
        shiftSettleJob?.cancel()
        shiftSettleJob = viewModelScope.launch { doSettle(target) }
    }

    
    private suspend fun doSettle(target: Long) {
        val ch = Channels.byId(_ui.value.activeChannelId) ?: return
        _ui.value = _ui.value.copy(shiftPendingSec = 0L)
        if (target >= System.currentTimeMillis() / 1000 - 2) {
            Log.i("[timeshift] ${ch.name} 目标已到直播沿 ⇒ 回直播")
            backToLive()
        } else {
            Log.i("[timeshift] ${ch.name} 起播 playbacktime=$target")
            playReplayFrom(target)          
        }
        delay(1400)
        _ui.value = _ui.value.copy(gestureHint = "")
    }

    








    private fun autoNextReplay() {
        val cur = currentPlaybackTime ?: return
        val list = _ui.value.epg
        val now = System.currentTimeMillis() / 1000
        if (list.isEmpty()) {
            Log.i("[replay] 回看结束：节目单为空 ⇒ 回直播")
            backToLive()
            return
        }
        
        
        
        
        val idx = list.indexOfFirst { it.start > 0L && it.end > it.start && cur >= it.start && cur < it.end }
        val next = list.asSequence()
            .filter { it.start > cur && it.end > it.start && it.end <= now && it.replayable }
            .minByOrNull { it.start }
        Log.i(
            "[replay] 回看结束：epg=${list.size} cur=$cur idx=$idx" +
                " 当前=${if (idx >= 0) list[idx].title + "@" + list[idx].start + "~" + list[idx].end else "（无匹配）"}" +
                " 下一档=${next?.let { it.title + "@" + it.start + "~" + it.end } ?: "（无）"}"
        )
        if (next != null) {
            playReplayFrom(next.start, newRef = true)
        } else {
            Log.i("[replay] 没有下一档可回看 ⇒ 回直播")
            backToLive()
        }
    }

    
    fun backToLive() {
        val ch = Channels.byId(_ui.value.activeChannelId) ?: return
        Log.i("[replay] ${ch.name} 切回直播")
        currentPlaybackTime = null
        replayIsProgram = false
        _ui.value = _ui.value.copy(replayRefSec = 0L, shiftPendingSec = 0L)
        if (_ui.value.epg.isNotEmpty()) applyEpg(_ui.value.epg)
        playChannel(ch, userInitiated = true, playbackTime = null)
    }

    fun playChannel(ch: Channel, userInitiated: Boolean = true, playbackTime: Long? = null) {
        val req = ++playRequestId
        if (userInitiated || playbackTime != null) currentPlaybackTime = playbackTime
        
        
        if (playbackTime == null) replayIsProgram = false
        if (userInitiated) userPickedId = ch.id   
        retried = false
        directRetries = 0          
        directRetryAt = 0L
        playerRebuilds = 0
        cancelWatchdog()
        val replayNow = currentPlaybackTime ?: 0L
        
        val keepRef = _ui.value.replayRefSec
        
        posBaseEpoch = replayNow
        posBaseWallMs = System.currentTimeMillis()
        posPausedAccumMs = 0L
        posPauseStartMs = 0L
        _ui.value = _ui.value.copy(
            playErr = false,
            videoNotice = "",
            activeChannelId = ch.id,
            currentName = ch.name,
            controlsVisible = true,
            
            replayStart = replayNow,
            
            
            
            shiftOffsetSec = if (replayNow > 0L)
                ((System.currentTimeMillis() / 1000) - replayNow).toInt().coerceAtLeast(0) else 0,
            
            
            shiftPendingSec = 0L,
            
            
            replayRefSec = if (replayNow > 0L) keepRef else 0L
            
            
            
            
            
        )
        
        
        
        pendingArFix = Channels.aspectOverrides[ch.name] ?: 0f
        setBoot(Strings.gettingUrl(ch.name))
        
        
        Log.i("[player] ${ch.name} 宽高比修正=" +
            (Channels.aspectOverrides[ch.name]?.let { "16:9" } ?: "无（按流自身 SAR 自适应）"))

        viewModelScope.launch {
            var attempt = 1
            while (attempt <= 3) {
                try {
                    val (url, plain) = resolveUrl(ch, req)
                    if (req != playRequestId) return@launch
                    
                    
                    
                    
                    
                    
                    
                    val alive = if (ch.isIptv) withContext(Dispatchers.IO) { player.probePlain(url) } else true
                    if (ch.isIptv && !alive) {
                        Log.w("[play] IPTV 源无响应 ⇒ 不换播放器，退回原台: ${ch.name}")
                        
                        
                        if (!revertWithNotice(ch.name)) setBoot(Strings.noSignalClick(ch.name))
                        return@launch
                    }
                    setBoot(Strings.buffering(ch.name))
                    
                    PlayerHolder.ensureService(getApplication<Application>())
                    player.setVolume(if (_ui.value.muted) 0f else _ui.value.volume)
                    
                    lastPlayUrl = url
                    lastPlayPlain = plain
                    hideAt = 0L
                    needRecoverOnShow = false
                    lightReviving = false   
                    player.play(ch, url, plain, isReplay = currentPlaybackTime != null)
                    prefs.lastChannelId = ch.id
                    armWatchdog(ch, req)
                    
                    armVideoWatchdog(req)
                    
                    if (!ch.isLocalDirect) fetchEpg(ch)
                    else clearEpg()
                    return@launch
                } catch (e: Exception) {
                    if (req != playRequestId) return@launch
                    val auth = isAuthErr(e)
                    val net = isNetErr(e)
                    Log.w("[play] 第 $attempt 次失败: ${e.message}")
                    
                    
                    
                    
                    if (e.message?.contains("回看不可用") == true || e.message?.contains("版权") == true) {
                        onFetchFailed(ch, e, auth, net, userInitiated)
                        return@launch
                    }
                    if (attempt == 3) {
                        onFetchFailed(ch, e, auth, net, userInitiated)
                        return@launch
                    }
                    setBoot(
                        when {
                            auth -> Strings.retryAuth(ch.name, attempt + 1)
                            net -> Strings.retryNet(ch.name, attempt + 1)
                            else -> Strings.retryOther(ch.name, attempt + 1)
                        }
                    )
                    delay(if (auth) 300 else 1500)
                    attempt++
                }
            }
        }
    }

    















    private suspend fun resolveUrl(ch: Channel, req: Int): ResolvedPlay {
        if (ch.isJstv) {
            val u = JiangsuTv.upstreamUrl(ch)
            if (u.isEmpty()) throw IllegalStateException("江苏台签名失败")
            return ResolvedPlay(u, true)
        }
        if (ch.isIptv) return ResolvedPlay(ch.streamId, true)
        if (req == playRequestId) setBoot(Strings.phaseLive(ch.name))

        val t0 = System.currentTimeMillis()
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        val needDecrypt = ch.needsCmg
        
        
        
        
        
        val replayEnd: Long? = currentPlaybackTime?.takeIf { replayIsProgram }?.let { pb ->
            val item = _ui.value.epg.firstOrNull {
                it.start > 0L && it.end > it.start && pb >= it.start && pb < it.end
            }
            (item?.end ?: (pb + 3600L)).coerceAtMost(System.currentTimeMillis() / 1000)
        }
        val rp = YspAndroidLive.resolve(
            getApplication<Application>(), ch.cnlId, ch.pid, currentPlaybackTime,
            needCmg = needDecrypt, endTime = replayEnd
        )
        
        PlayStats.resolveMs = System.currentTimeMillis() - t0
        if (rp != null && rp.playUrl.isNotEmpty()) {
            Log.i(
                "[android-live] ${ch.name} 走安卓平台：defn=${rp.defn} pb=${currentPlaybackTime}" +
                    " start=${rp.playbackStart}（${if (needDecrypt) "sm4c/CMG 解密" else "明文，不解密"}）"
            )
            return ResolvedPlay(rp.playUrl, !needDecrypt)
        }
        
        
        
        
        val reason = YspAndroidLive.lastError?.takeIf { it.isNotBlank() }
        if (currentPlaybackTime != null) {
            Log.w("[replay] ${ch.name} 安卓平台回看失败 ⇒ 不再回落（明文链路是唯一链路）: $reason")
            
            throw IllegalStateException(
                if (reason != null && reason.contains("回看不可用")) reason else "回看不可用"
            )
        }
        
        
        val liveReason = reason?.takeIf { !it.contains("回看不可用") }
        Log.w("[android-live] ${ch.name} 明文链路没有给出 playUrl: $liveReason")
        throw IllegalStateException(liveReason ?: "取流失败（上游未返回播放地址）")
    }

    private fun onFetchFailed(ch: Channel, e: Exception, auth: Boolean, net: Boolean, userInitiated: Boolean) {
        val msg = e.message ?: ""
        when {
            
            msg.contains("回看不可用") -> {
                Log.w("[replay] ${ch.name} 回看不可用 ⇒ 提示并回到直播")
                notice(Strings.REPLAY_UNAVAILABLE)
                currentPlaybackTime = null
                backToLive()
            }
            msg.contains("版权") -> {
                
                
                
                
                Log.i("[play] ${ch.name} 版权停播 ⇒ 走统一回退提示")
                if (!revertWithNotice(ch.name)) setBoot(Strings.noSignalClick(ch.name))
            }
            auth -> {
                _ui.value = _ui.value.copy(playErr = false)
                setBoot(Strings.authLater(ch.name))
                scheduleNetResume(5)
            }
            net -> {
                netDownAt = System.currentTimeMillis()
                setBoot(Strings.netUnavailable(ch.name))
                scheduleNetResume(5)
            }
            





            else -> {
                Log.w("[play] ${ch.name} 取流失败（$msg）⇒ 回退原台并提示")
                if (!revertWithNotice(ch.name)) setBoot(Strings.noSignalClick(ch.name))
            }
        }
        if (userInitiated) Log.w("[play] ${ch.name} 取流失败: $msg")
    }

    
    private fun armWatchdog(ch: Channel, req: Int) {
        watchdogJob = viewModelScope.launch {
            delay(if (ch.isLocalDirect) LOCAL_DIRECT_NOPIC_MS else FIRST_FRAME_MS)
            if (req != playRequestId) return@launch
            
            
            if (hideAt > 0) {
                needRecoverOnShow = true
                Log.i("[watchdog] 触发时已在后台 ⇒ 跳过重取（回前台再处理）")
                return@launch
            }
            if (_ui.value.playing || lastPlayingId == ch.id) return@launch
            if (isNetDownRecently()) return@launch
            Log.w("[watchdog] ${ch.name} 超时未出画（retried=$retried）")
            



            if (!retried && !ch.isLocalDirect) {
                retried = true
                playChannel(ch, userInitiated = false)
            } else {
                _ui.value = _ui.value.copy(playErr = true)
                
                
                val ok = if (ch.isLocalDirect) fallbackToLastGood(ch.name, "看门狗超时未出画")
                else revertToLastGood()
                if (!ok) {
                    notifyNoSignal(ch)   
                    player.stop()
                }
            }
        }
    }

    private fun cancelWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    














    private fun armVideoWatchdog(req: Int) {
        videoWatchdogJob?.cancel()
        
        
        
        
        val framesBefore = player.renderedOutputFrames
        videoWatchdogJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1_000)
            if (req != playRequestId) return@launch
            if (!player.player.isPlaying) return@launch
            if (player.renderedOutputFrames != framesBefore) return@launch
            
            Log.w("[life] 1s 内无新画面（有声无画）⇒ 先重挂 Surface")
            reattachVideoSurface()
            kotlinx.coroutines.delay(500)
            if (req != playRequestId || !player.player.isPlaying) return@launch
            if (player.renderedOutputFrames != framesBefore) return@launch
            
            
            Log.w("[life] 重挂无效 ⇒ 整块重建画面层（等同切一次横屏）")
            _ui.value = _ui.value.copy(videoViewGen = _ui.value.videoViewGen + 1)
        }
    }

    private fun cancelVideoWatchdog() {
        videoWatchdogJob?.cancel()
        videoWatchdogJob = null
    }

    



    private fun onFirstFrame() {
        val u = _ui.value
        
        lastPlayingId = u.activeChannelId
        
        recentPlaying.remove(u.activeChannelId)
        recentPlaying.addFirst(u.activeChannelId)
        while (recentPlaying.size > 4) recentPlaying.removeLast()
        playerRebuilds = 0
        netResumeCount = 0
        netDownAt = 0
        _ui.value = u.copy(playErr = false, bootMsg = Strings.playingOf(u.currentName))
        showControls()
    }

    
    private fun revertTarget(): Channel? {
        val active = _ui.value.activeChannelId
        for (id in recentPlaying) {
            if (id == active) continue
            val ch = Channels.byId(id) ?: _ui.value.channels.firstOrNull { it.id == id }
            if (ch != null) return ch
        }
        
        val back = Channels.byId(lastPlayingId) ?: _ui.value.channels.firstOrNull { it.id == lastPlayingId }
        return back?.takeIf { it.id != active }
    }

    
    private fun revertTargetName(): String = revertTarget()?.name ?: ""

    






    private fun revertWithNotice(failedName: String): Boolean {
        val backName = revertTargetName()
        val ok = revertToLastGood()
        
        Log.w("[play] 取流失败 ⇒ 回退 UI：$failedName ⇒ ${if (ok) backName else "无可回退"}（ok=$ok）")
        if (ok) {
            notice(Strings.fallbackTo(failedName, backName))
            noticeFallbackAt = System.currentTimeMillis()   
        } else {
            _ui.value = _ui.value.copy(playErr = true)
            notice(Strings.noSignalClick(failedName))
        }
        return ok
    }

    






    private fun notifyNoSignal(failed: Channel) {
        if (failed.id.isNotEmpty() && failed.id != userPickedId) {
            _ui.value = _ui.value.copy(playErr = false)   
            setBoot("${failed.name} ${Strings.INTERRUPTED_RETRY}")
            


            if (System.currentTimeMillis() - noticeFallbackAt > 5_000L) {
                notice(Strings.INTERRUPTED_RETRY)
            }
        } else {
            _ui.value = _ui.value.copy(playErr = true)
            notice(Strings.noSignalClick(failed.name))
        }
    }

    

    private fun revertToLastGood(): Boolean {
        
        val back = revertTarget() ?: return false
        _ui.value = _ui.value.copy(
            activeChannelId = back.id,
            currentName = back.name,
            playErr = false,
            bootMsg = Strings.playingOf(back.name)
        )
        return true
    }

    












    private fun fallbackToLastGood(failedName: String, reason: String): Boolean {
        
        val back = revertTarget() ?: return false
        Log.w("[player] ★ $failedName 无信号（$reason）⇒ 自动切回原台 ${back.name}")
        playerRebuilds = 0      
        retried = false
        playChannel(back, userInitiated = false)   
        
        
        
        
        notice(Strings.fallbackTo(failedName, back.name))
        noticeFallbackAt = System.currentTimeMillis()   
        return true
    }

    
    
    

    


    private fun recoverPlayer(why: String, definitive: Boolean = false) {
        val ch = Channels.byId(_ui.value.activeChannelId)
            ?: _ui.value.channels.firstOrNull { it.id == _ui.value.activeChannelId }
            ?: return
        
        
        if (hideAt > 0) {
            needRecoverOnShow = true
            Log.w("[player] 已在后台 ⇒ 不重建/不重拉（回前台再恢复）: $why")
            return
        }
        if (isNetDownRecently()) {
            setBoot(Strings.waitingNet(ch.name))
            scheduleNetResume(5)
            return
        }
        
        
        
        if (lightReviving) {
            lightReviving = false
            Log.w("[player] 轻量恢复失败（$why）⇒ 退化为完整重新拉流")
            playChannel(ch, userInitiated = false)
            return
        }
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        





        if (definitive) {
            Log.w("[player] ${ch.name} 确定性失败（$why）⇒ 不重建，直接回退原台")
            if (!fallbackToLastGood(ch.name, why)) {
                notifyNoSignal(ch)
                player.stop()
            }
            return
        }
        if (ch.isLocalDirect) {
            




            val now = System.currentTimeMillis()
            if (directRetries == 0) directRetryAt = now
            if (directRetries < DIRECT_RETRY_MAX && now - directRetryAt <= DIRECT_RETRY_WINDOW_MS &&
                lastPlayUrl.isNotEmpty()
            ) {
                directRetries++
                _ui.value = _ui.value.copy(playErr = false)   
                setBoot(Strings.buffering(ch.name))
                Log.w(
                    "[player] ${ch.name} 直连源报错（$why）⇒ 轻量重试 $directRetries/$DIRECT_RETRY_MAX" +
                        "（同一 URL 重新 prepare，不重新取流）"
                )
                player.play(ch, lastPlayUrl, lastPlayPlain, isReplay = currentPlaybackTime != null)
                armWatchdog(ch, playRequestId)   
                return
            }
            Log.w(
                "[player] ${ch.name} 直连源连续报错（$why；" +
                    "已轻量重试 $directRetries 次）⇒ 回退原台"
            )
            if (!fallbackToLastGood(ch.name, why)) {
                notifyNoSignal(ch)   
                player.stop()
            }
            return
        }
        if (playerRebuilds >= 3) {
            
            
            if (!fallbackToLastGood(ch.name, "重建已达上限（$why）")) {
                notice(Strings.PLAYER_UNRECOVERABLE)
                player.stop()
            }
            return
        }
        playerRebuilds++
        Log.w("[player] 重建（$why, 第 $playerRebuilds/3 次）")
        setBoot(Strings.recovering(ch.name, playerRebuilds))
        viewModelScope.launch {
            player.stop()
            delay(300)          
            playChannel(ch, userInitiated = false)
        }
    }

    private fun scheduleNetResume(sec: Int) {
        viewModelScope.launch {
            while (netResumeCount < NET_RESUME_MAX) {
                netResumeCount++
                var left = sec
                while (left > 0) {
                    setBoot(Strings.netResume(_ui.value.currentName, left, netResumeCount))
                    delay(1000)
                    left--
                    if (netDownAt == 0L) return@launch   
                }
                val ch = Channels.byId(_ui.value.activeChannelId)
                    ?: _ui.value.channels.firstOrNull { it.id == _ui.value.activeChannelId }
                    ?: return@launch
                
                playChannel(ch, userInitiated = false)
                return@launch
            }
        }
    }

    private fun isNetDownRecently(): Boolean =
        netDownAt > 0 && System.currentTimeMillis() - netDownAt < 15_000

    private fun isAuthErr(e: Exception): Boolean =
        e is AuthExpiredException || (e.message ?: "").contains("鉴权失效")

    private fun isNetErr(e: Exception): Boolean {
        val m = (e.message ?: "").lowercase()
        return m.contains("网络") || m.contains("timeout") || m.contains("timed out") ||
            m.contains("unable to resolve") || m.contains("failed to connect") ||
            m.contains("connection") || m.contains("socket")
    }

    
    
    

    private fun clearEpg() {
        epgJob?.cancel()
        


        _ui.value = _ui.value.copy(
            epg = emptyList(),
            epgNow = Strings.EPG_NONE,
            epgNext = Strings.EPG_DASH
        )
    }

    private fun fetchEpg(ch: Channel) {
        epgJob?.cancel()
        epgPid = ch.pid
        epgJob = viewModelScope.launch {
            var attempt = 1
            while (attempt <= 3) {
                try {
                    
                    
                    
                    val list = withContext(Dispatchers.IO) {
                        Epg.fetchRange(ch.pid, pastDays = 6, futureDays = 3)
                    }
                    if (epgPid != ch.pid) return@launch
                    lastEpgDay = Epg.todayYmd()
                    lastEpgFetchAt = System.currentTimeMillis()   
                    applyEpg(list)
                    startEpgTicker(ch)
                    
                    
                    
                    restoreBootAfterEpg(ch)
                    return@launch
                } catch (e: Exception) {
                    if (attempt == 3) {
                        setBoot(Strings.EPG_FAILED)
                        
                        _ui.value = _ui.value.copy(epgNow = Strings.EPG_NONE, epgNext = Strings.EPG_DASH)
                        delay(4000)          
                        restoreBootAfterEpg(ch)
                        return@launch
                    }
                    setBoot(Strings.EPG_RETRYING)
                    delay(2000L * attempt)
                    attempt++
                }
            }
        }
    }

    


    private fun restoreBootAfterEpg(ch: Channel) {
        val cur = _ui.value.bootMsg
        if (cur != Strings.EPG_RETRYING && cur != Strings.EPG_FAILED) return
        setBoot(if (_ui.value.playing) Strings.playingOf(ch.name) else Strings.buffering(ch.name))
    }

    private fun applyEpg(list: List<Epg.Item>) {
        val now = System.currentTimeMillis() / 1000
        
        val ref = _ui.value.replayStart.takeIf { it > 0L } ?: now
        val idx = Epg.indexOfNow(list, ref)
        val cur = if (idx >= 0) list[idx] else null
        val nxt = if (idx >= 0 && idx + 1 < list.size) list[idx + 1] else null
        _ui.value = _ui.value.copy(
            epg = list,
            epgDays = Epg.groupByDay(list).map { it.first },
            epgNow = cur?.let { "${Epg.hhmm(it, true)} ${it.title}" } ?: Strings.EPG_NONE,
            epgNext = nxt?.let { "${Epg.hhmm(it, true)} ${it.title}" } ?: Strings.EPG_NO_NEXT
        )
    }

    





    private fun startEpgTicker(ch: Channel) {
        viewModelScope.launch {
            while (true) {
                delay(10_000)
                if (epgPid != ch.pid) return@launch
                val list = _ui.value.epg
                if (list.isNotEmpty()) applyEpg(list)
                val day = Epg.todayYmd()
                if (day != lastEpgDay) {
                    fetchEpg(ch)
                    continue
                }
                if (System.currentTimeMillis() - lastEpgFetchAt >= EPG_REFRESH_MS) refreshEpgToday(ch)
            }
        }
    }

    



    private fun refreshEpgToday(ch: Channel) {
        if (epgTodayRefreshing) return
        epgTodayRefreshing = true
        viewModelScope.launch {
            try {
                val ymd = Epg.todayYmd()
                val one = withContext(Dispatchers.IO) { Epg.fetch(ch.pid, ymd) }
                if (epgPid != ch.pid || one.isEmpty()) return@launch
                val kept = _ui.value.epg.filter { it.ymd != ymd }
                lastEpgFetchAt = System.currentTimeMillis()
                
                applyEpg((kept + one).sortedBy { it.start })
            } catch (_: Exception) {
                
            } finally {
                epgTodayRefreshing = false
            }
        }
    }

    fun openEpg() {
        _ui.value = _ui.value.copy(showEpg = true)
    }

    fun closeEpg() {
        _ui.value = _ui.value.copy(showEpg = false)
    }

    
    
    

    fun showControls() {
        _ui.value = _ui.value.copy(controlsVisible = true)
        hideControlsJob?.cancel()
        hideControlsJob = viewModelScope.launch {
            delay(3000)
            _ui.value = _ui.value.copy(controlsVisible = false)
        }
    }

    fun toggleControls() {
        if (_ui.value.controlsVisible) {
            hideControlsJob?.cancel()
            _ui.value = _ui.value.copy(controlsVisible = false)
        } else {
            showControls()
        }
    }

    







    




    fun currentVolume(): Float = _ui.value.volume

    
    fun dragVolume(startVolume: Float, offsetY: Float) {
        if (_ui.value.locked) { showControls(); return }
        val v = (startVolume - offsetY / 300f).coerceIn(0f, 1f)
        val snapped = Math.round(v * 20f) / 20f
        player.setVolume(snapped)
        prefs.volume = snapped
        
        
        if (snapped != _ui.value.volume) {
            Log.i("[gesture] 音量 ${(snapped * 100).toInt()}%（起点 ${(startVolume * 100).toInt()}% 累计位移 ${offsetY.toInt()}px）")
        }
        _ui.value = _ui.value.copy(
            volume = snapped,
            muted = snapped == 0f,
            gestureHint = Strings.volumeHint((snapped * 100).toInt())
        )
    }

    
    
    
    

    
    fun hintBrightness(percent: Int) {
        _ui.value = _ui.value.copy(gestureHint = Strings.brightnessHint(percent))
    }

    fun clearGestureHint() {
        viewModelScope.launch {
            delay(800)
            _ui.value = _ui.value.copy(gestureHint = "")
        }
    }

    






    fun setTvPlaybackMode(on: Boolean) {
        if (player.relaxedLive == on) return
        player.relaxedLive = on
        Log.i("[tv] 播放参数：${if (on) "TV 稳（落后 10s、不追播）" else "手机 低延迟（6s、0.97~1.03×）"}")
    }

    
    
    

    fun toggleMute() {
        val muted = !_ui.value.muted
        player.setVolume(if (muted) 0f else _ui.value.volume)
        _ui.value = _ui.value.copy(muted = muted)
    }

    fun togglePlayPause() {
        
        if (player.player.isPlaying) {
            player.player.pause(); markPause(true)
        } else {
            player.player.play(); markPause(false)
        }
        showControls()
    }

    fun toggleFullscreen() {
        val f = !_ui.value.fullscreen
        _ui.value = _ui.value.copy(fullscreen = f, controlsVisible = true)
    }

    fun toggleLock() {
        _ui.value = _ui.value.copy(locked = !_ui.value.locked, controlsVisible = true)
    }

    

    fun notice(text: String) {
        _ui.value = _ui.value.copy(videoNotice = text)
        viewModelScope.launch {
            delay(2000)
            if (_ui.value.videoNotice == text) _ui.value = _ui.value.copy(videoNotice = "")
        }
    }

    
    
    

    










    private var videoViewRef: java.lang.ref.WeakReference<android.view.View>? = null

    
    fun attachVideoView(v: android.view.View) {
        videoViewRef = java.lang.ref.WeakReference(v)
    }

    



    private fun reattachVideoSurface() {
        val pv = videoViewRef?.get() as? androidx.media3.ui.PlayerView ?: return
        val sv = pv.videoSurfaceView ?: return
        try {
            when (sv) {
                is android.view.SurfaceView -> player.player.setVideoSurfaceView(sv)
                is android.view.TextureView -> player.player.setVideoTextureView(sv)
                else -> return
            }
            Log.i("[life] 重新挂载视频 Surface（${sv.javaClass.simpleName}）")
        } catch (e: Exception) {
            Log.w("[life] 重挂 Surface 失败: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    





    fun onBackground() {
        hideAt = System.currentTimeMillis()
        Log.i("[life] 退后台 ⇒ 暂停 + 停流（后台不下载/不解密，回前台按离场时长恢复）")
        player.player.pause()
        player.player.stop()   
        cancelWatchdog()
        cancelVideoWatchdog()  
        
        
        
        
        
        PlayerHolder.stopService(getApplication())
    }

    







    fun onForeground() {
        val away = if (hideAt > 0) System.currentTimeMillis() - hideAt else 0L
        hideAt = 0L
        val id = _ui.value.activeChannelId
        val ch = Channels.byId(id) ?: _ui.value.channels.firstOrNull { it.id == id }
        Log.i("[life] 回前台（后台 ${away / 1000}s）")
        if (ch == null) return
        
        
        
        
        val needFull = away > REVIVE_SAME_URL_MAX_MS || needRecoverOnShow || lastPlayUrl.isEmpty()
        if (needFull) {
            
            Log.i("[life] 后台 ${away / 1000}s ⇒ 完整重新拉流（直连台/后台出过错/无可复用 URL）")
            playChannel(ch, userInitiated = false)
        } else {
            Log.i("[life] 后台 ${away / 1000}s（≤${REVIVE_SAME_URL_MAX_MS / 1000}s）⇒ 轻量恢复（复用同一 URL）")
            lightReviving = true   
            val req = ++playRequestId
            retried = false
            _ui.value = _ui.value.copy(playErr = false, playing = false)
            setBoot(Strings.buffering(ch.name))
            player.setVolume(if (_ui.value.muted) 0f else _ui.value.volume)
            
            
            
            PlayerHolder.ensureService(getApplication())
            player.play(ch, lastPlayUrl, lastPlayPlain, isReplay = currentPlaybackTime != null)   
            armWatchdog(ch, req)           
        }
        
        
        
        armVideoWatchdog(playRequestId)
    }

    override fun onCleared() {
        super.onCleared()
        cancelWatchdog()
        PlayerHolder.onSwitchChannel = null   
        
        
        
        
        
        
        
        try {
            player.player.stop()
        } catch (e: Exception) {
            Log.w("[life] onCleared stop 异常: ${e.javaClass.simpleName}: ${e.message}")
        }
        PlayerHolder.stopService(getApplication())
    }

    private fun setBoot(msg: String) {
        _ui.value = _ui.value.copy(bootMsg = msg)
    }

    private fun appVersionName(): String = try {
        val pi = getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
        pi.versionName ?: "-"
    } catch (e: Exception) {
        "-"
    }

    private companion object {
        






    const val FIRST_FRAME_MS = 14_000L
        






        const val LOCAL_DIRECT_NOPIC_MS = 15_000L
        const val NET_RESUME_MAX = 24
        



        const val DIRECT_RETRY_MAX = 1
        const val DIRECT_RETRY_WINDOW_MS = 15_000L
    }
}
