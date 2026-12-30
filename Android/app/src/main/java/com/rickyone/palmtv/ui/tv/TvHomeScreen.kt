package com.rickyone.palmtv.ui.tv

import android.app.Activity
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.rickyone.palmtv.MainViewModel
import com.rickyone.palmtv.UiState
import com.rickyone.palmtv.data.Channel
import com.rickyone.palmtv.data.Config
import com.rickyone.palmtv.data.Epg
import com.rickyone.palmtv.data.Log



import com.rickyone.palmtv.R
import com.rickyone.palmtv.player.Logos
import com.rickyone.palmtv.player.PalmPlayer
import com.rickyone.palmtv.player.PlayStats
import com.rickyone.palmtv.ui.Palette
import com.rickyone.palmtv.ui.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext






















private const val HUD_AUTO_HIDE_MS = 4_000L









private const val AUTO_FULLSCREEN_MS = 8_000L

@Composable
fun TvHomeScreen(vm: MainViewModel, ui: UiState, activity: Activity?) {
    
    BackHandler(enabled = true) {
        when {
            ui.showEpg -> vm.closeEpg()
            ui.fullscreen -> vm.toggleFullscreen()
            else -> activity?.finish()
        }
    }

    
    
    
    
    
    
    
    
    
    var hudVisible by remember { mutableStateOf(true) }
    var hudTick by remember { mutableIntStateOf(0) }
    fun pokeHud() { hudVisible = true; hudTick++ }
    LaunchedEffect(ui.fullscreen) { pokeHud() }          
    LaunchedEffect(hudTick, hudVisible) {
        if (hudVisible) {
            delay(HUD_AUTO_HIDE_MS)
            hudVisible = false
            
            Log.i("[tv] 全屏控制条自动隐藏（方向键唤出 · OK 直接退出全屏）")
        }
    }

    
    
    
    
    val ctx = LocalContext.current
    LaunchedEffect(ui.activeGroup, ui.channels) {
        withContext(Dispatchers.IO) {
            ui.channels.filter { it.group == ui.activeGroup }.forEach { c ->
                runCatching { Logos.load(ctx, c) }
            }
        }
    }

    
    
    
    
    
    LaunchedEffect(ui.showDisclaimer) {
        if (!ui.showDisclaimer) vm.startDefaultChannel()
    }

    
    
    
    
    
    
    val gridFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    LaunchedEffect(ui.activeGroup, ui.aboutTab, ui.fullscreen, ui.showDisclaimer) {
        if (ui.showDisclaimer) return@LaunchedEffect
        withFrameNanos { }   
        runCatching {
            if (ui.aboutTab || ui.fullscreen) barFocus.requestFocus() else gridFocus.requestFocus()
        }
    }

    
    
    
    
    
    
    
    
    
    val uiScope = rememberCoroutineScope()
    val epgScroll = rememberScrollState()
    val epgRowPx = with(LocalDensity.current) { 46.dp.roundToPx() }
    
    
    
    var epgFocusIdx by remember { mutableStateOf(-1) }
    var autoFsPending by remember { mutableStateOf(false) }
    
    
    
    
    
    
    LaunchedEffect(ui.activeChannelId, ui.playing) {
        autoFsPending = ui.playing && ui.activeChannelId.isNotEmpty() && !ui.fullscreen
    }
    LaunchedEffect(autoFsPending) {
        if (!autoFsPending) return@LaunchedEffect
        delay(AUTO_FULLSCREEN_MS)
        autoFsPending = false
        if (!ui.fullscreen && !ui.showEpg && !ui.showDisclaimer && !ui.aboutTab) {
            Log.i("[tv] ${AUTO_FULLSCREEN_MS / 1000} 秒无操作 ⇒ 自动进全屏")
            vm.toggleFullscreen()
        }
    }

    
    
    
    
    var dbg by remember { mutableStateOf(false) }
    var dbgText by remember { mutableStateOf("") }
    
    
    
    
    
    
    
    
    val audioCaps = remember {
        runCatching { androidx.media3.exoplayer.audio.AudioCapabilities.getCapabilities(ctx) }.getOrNull()
    }
    LaunchedEffect(dbg) {
        if (!dbg) return@LaunchedEffect
        while (true) {
            val p = vm.exoPlayer()
            var br = 0
            var wh = ""
            var audio = ""
            for (g in p.currentTracks.groups) {
                for (i in 0 until g.length) {
                    if (!g.isSelected || !g.isSupported) continue
                    val f = g.getTrackFormat(i)
                    
                    if (androidx.media3.common.MimeTypes.isVideo(f.sampleMimeType)) {
                        if (f.bitrate > 0) br = f.bitrate
                        if (f.width > 0 && f.height > 0) wh = "${f.width}x${f.height}"
                    } else if (androidx.media3.common.MimeTypes.isAudio(f.sampleMimeType)) {
                        
                        
                        val name = (f.sampleMimeType ?: "?").substringAfterLast('/')
                        val ch = if (f.channelCount > 0) f.channelCount else 0
                        
                        
                        
                        
                        
                        val direct = audioCaps?.isPassthroughPlaybackSupported(f) == true
                        audio = " · 音频 $name/${ch}ch" + (if (direct) "（电视直通）" else "（本机解码）")
                        if (br == 0 && f.bitrate > 0) br = f.bitrate
                    } else if (br == 0 && f.bitrate > 0) {
                        br = f.bitrate
                    }
                }
            }
            
            
            
            
            val buffered = ((p.bufferedPosition - p.currentPosition).coerceAtLeast(0) / 1000.0)
            dbgText = "诊断 · 取流 ${PlayStats.resolveMs}ms" +
                (if (br > 0) " · 码率 ${br / 1000}kbps" else " · 码率未知") +
                (if (wh.isEmpty()) "" else " · $wh") + audio +
                " · 缓冲 " + String.format("%.1f", buffered) + "s" +
                " · ${PalmPlayer.stateName(p.playbackState)}" + (if (p.isPlaying) "(播放中)" else "")
            delay(1000)
        }
    }

    
    
    
    LaunchedEffect(ui.showEpg) {
        Log.i("[tv] 节目单" + (if (ui.showEpg) "打开：${ui.epg.size} 条" else "关闭"))
    }

    
    
    
    
    
    
    
    
    
    
    
    
    val playerContent = remember { movableContentOf { m: Modifier, s: UiState -> TvPlayerArea(vm, s, m) } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Bg)
            
            
            
            
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                
                if (e.key == Key.Menu) {
                    dbg = !dbg
                    Log.i("[tv] 诊断浮层${if (dbg) "开" else "关"}")
                    return@onPreviewKeyEvent true
                }
                
                
                
                
                
                
                
                
                
                
                if (ui.showEpg) {
                    return@onPreviewKeyEvent when (e.key) {
                        Key.DirectionUp -> { uiScope.launch { epgScroll.scrollBy(-epgRowPx * 2f) }; true }
                        Key.DirectionDown -> { uiScope.launch { epgScroll.scrollBy(epgRowPx * 2f) }; true }
                        Key.DirectionCenter, Key.Enter, Key.Spacebar -> {
                            
                            
                            val nowS = System.currentTimeMillis() / 1000
                            val pick = ui.epg.getOrNull(epgFocusIdx)
                            if (pick != null && pick.start > 0 && pick.end > 0 && pick.end < nowS) {
                                vm.playReplayFrom(pick.start)
                                true
                            } else {
                                vm.closeEpg()
                                true
                            }
                        }
                        Key.Back -> { vm.closeEpg(); true }
                        Key.ChannelUp, Key.ChannelDown,
                        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> true
                        else -> false
                    }
                }
                
                autoFsPending = false
                
                
                if (ui.fullscreen && (e.key == Key.DirectionUp || e.key == Key.DirectionDown)) {
                    pokeHud()
                    vm.switchChannelBy(if (e.key == Key.DirectionUp) -1 else 1)
                    Log.i("[tv] 全屏 上/下 换台：${if (e.key == Key.DirectionUp) "上一台" else "下一台"}")
                    return@onPreviewKeyEvent true
                }
                val wasHidden = ui.fullscreen && !hudVisible
                if (ui.fullscreen) pokeHud()      
                when {
                    
                    
                    
                    
                    wasHidden -> when (e.key) {
                        
                        
                        Key.DirectionLeft -> {
                            vm.shiftBy(-10L); Log.i("[tv] 遥控 左 ⇒ 时移 -10s"); true
                        }
                        Key.DirectionRight -> {
                            vm.shiftBy(10L); Log.i("[tv] 遥控 右 ⇒ 时移 +10s"); true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            Log.i("[tv] 这一下方向键只用于唤出控制条: ${e.key}")
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.Spacebar -> {
                            Log.i("[tv] 全屏下按 OK ⇒ 直接退出全屏（2026-10-05 用户要求）")
                            vm.toggleFullscreen()
                            true
                        }
                        Key.ChannelUp -> { vm.switchChannelBy(-1); true }
                        Key.ChannelDown -> { vm.switchChannelBy(1); true }
                        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { vm.togglePlayPause(); true }
                        else -> false
                    }
                    
                    else -> when (e.key) {
                        
                        
                        
                        
                        Key.DirectionUp -> {
                            if (ui.fullscreen) { pokeHud(); vm.switchChannelBy(-1); true } else false
                        }
                        Key.DirectionDown -> {
                            if (ui.fullscreen) { pokeHud(); vm.switchChannelBy(1); true } else false
                        }
                        
                        
                        
                        Key.DirectionLeft -> {
                            if (ui.fullscreen) { pokeHud(); vm.shiftBy(-10L); true } else false
                        }
                        Key.DirectionRight -> {
                            if (ui.fullscreen) { pokeHud(); vm.shiftBy(10L); true } else false
                        }
                        Key.ChannelUp -> { vm.switchChannelBy(-1); true }
                        Key.ChannelDown -> { vm.switchChannelBy(1); true }
                        
                        Key.MediaNext -> { vm.switchChannelBy(1); true }
                        Key.MediaPrevious -> { vm.switchChannelBy(-1); true }
                        
                        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { vm.togglePlayPause(); true }
                        else -> false
                    }
                }
            }
    ) {
        if (ui.fullscreen) {
            
            
            
            
            
            
            Box(Modifier.fillMaxSize()) {
                playerContent(Modifier.fillMaxSize(), ui)
                TvControlRow(
                    vm, ui,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        
                        .alpha(if (hudVisible) 1f else 0f)
                        .background(Color(0x88000000))
                        .padding(horizontal = 12.dp),
                    focusReq = barFocus      
                )
                
                if (dbg) {
                    Text(
                        dbgText, fontSize = 15.sp, color = Color(0xFF7FE07F),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(0.68f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TvStatusBar(ui)
                    
                    if (dbg) {
                        Text(
                            dbgText, fontSize = 14.sp, color = Color(0xFF7FE07F),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().background(Color(0xCC000000))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    playerContent(Modifier.weight(1f).fillMaxWidth(), ui)
                    
                    TvEpgLine(ui) { vm.openEpg() }
                    TvControlRow(vm, ui, focusReq = barFocus)
                }
                Column(Modifier.weight(0.32f).fillMaxHeight().background(Palette.ChannelBg)) {
                    TvTabs(vm, ui)
                    if (ui.aboutTab) TvAboutScreen(ui) else TvChannelGrid(vm, ui, gridFocus)
                }
            }
        }

        
        
        
        if (ui.gestureHint.isNotEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    ui.gestureHint,
                    fontSize = 28.sp, color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 28.dp, vertical = 14.dp)
                )
            }
        }

        
        if (ui.showEpg) TvEpgModal(vm, ui, epgScroll, epgFocusIdx) { epgFocusIdx = it }

        if (ui.showDisclaimer) TvDisclaimer(vm, ui)
    }
}









@Composable
private fun TvFocusable(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(if (focused) Palette.TabTrack else Color.Transparent)
            .border(width = if (focused) 2.dp else 1.dp,
                color = if (focused) Palette.Primary else Palette.BorderIdle, shape = shape),
        contentAlignment = Alignment.Center
    ) { content() }
}





@Composable
private fun TvStatusBar(ui: UiState) {
    val dot = when {
        ui.playErr -> Palette.OnAirRed
        ui.playing -> Palette.NextGreen
        else -> Palette.TextDim
    }
    Row(
        Modifier.fillMaxWidth().background(Palette.StatusBg).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Text(ui.bootMsg, fontSize = 16.sp, color = Palette.TextMid, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(ui.currentName, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            color = Palette.TextBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun TvPlayerArea(vm: MainViewModel, ui: UiState, modifier: Modifier = Modifier) {
    val arFix = ui.videoArFix
    BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val ar = if (arFix > 0f) arFix else ui.videoAr.takeIf { it > 0.01f } ?: (16f / 9f)
        val videoBox = if (maxWidth / maxHeight > ar) {
            Modifier.fillMaxHeight().aspectRatio(ar, matchHeightConstraintsFirst = true)
        } else {
            Modifier.fillMaxWidth().aspectRatio(ar)
        }
        
        key(ui.videoViewGen) {
        AndroidView(
            modifier = videoBox,
            factory = { c ->
                
                
                
                
                
                
                @Suppress("InflateParams")
                val v = android.view.LayoutInflater.from(c)
                    .inflate(R.layout.tv_player_view, null) as PlayerView
                v.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    if (arFix > 0f) resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    player = vm.exoPlayer()
                    
                    vm.attachVideoView(this)
                }
                v
            },
            update = { v ->
                if (v.player !== vm.exoPlayer()) v.player = vm.exoPlayer()
                val want = if (arFix > 0f) AspectRatioFrameLayout.RESIZE_MODE_FILL
                else AspectRatioFrameLayout.RESIZE_MODE_FIT
                
                if (v.resizeMode != want) v.resizeMode = want
            }
        )
        }
        
        
        
        if (ui.activeChannelId.isEmpty() && !ui.playing && ui.videoNotice.isEmpty()) {
            Text(Strings.PICK_CHANNEL, fontSize = 20.sp, color = Palette.TextDim)
        }
        if (ui.videoNotice.isNotEmpty()) {
            Text(
                ui.videoNotice, fontSize = 20.sp, color = Color(0xFFDDDDDD), textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(Color(0xB0000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 28.dp, vertical = 18.dp)
            )
        }
    }
}








@Composable
private fun TvEpgLine(ui: UiState, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onOpen() }
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Palette.TabTrack else Palette.EpgStripBg)
            .border(width = if (focused) 2.dp else 1.dp,
                color = if (focused) Palette.Primary else Color.Transparent,
                shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Strings.EPG_NOW_TITLE, fontSize = 15.sp, color = Palette.NowRed)
        Spacer(Modifier.width(10.dp))
        Text(ui.epgNow, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(Strings.EPG_NEXT_TITLE, fontSize = 15.sp, color = Palette.NextGreen)
        Spacer(Modifier.width(8.dp))
        Text(ui.epgNext, fontSize = 15.sp, color = Palette.TextDim, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(Strings.EPG_BUTTON, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = if (focused) Color.White else Palette.Primary)
    }
}








@Composable
private fun TvControlRow(
    vm: MainViewModel,
    ui: UiState,
    modifier: Modifier = Modifier,
    focusReq: FocusRequester? = null
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvFocusable(
            modifier = Modifier
                .then(if (focusReq != null) Modifier.focusRequester(focusReq) else Modifier)
                .height(48.dp).padding(horizontal = 4.dp),
            onClick = { vm.togglePlayPause() }
        ) {
            Text(
                if (ui.playing) Strings.TV_PAUSE else Strings.TV_PLAY,
                fontSize = 18.sp, color = Palette.TextBright, modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        
        
        
        
        
        
        TvFocusable(
            modifier = Modifier.height(48.dp).padding(horizontal = 4.dp),
            onClick = { vm.toggleMute() }
        ) {
            Text(
                if (ui.muted) Strings.TV_UNMUTE else Strings.TV_MUTE,
                fontSize = 18.sp, color = Palette.TextBright, modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        TvFocusable(
            modifier = Modifier.height(48.dp).padding(horizontal = 4.dp),
            onClick = { vm.toggleFullscreen() }
        ) {
            Text(
                if (ui.fullscreen) Strings.TV_EXIT_FULLSCREEN else Strings.TV_FULLSCREEN,
                fontSize = 18.sp, color = Palette.TextBright, modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Text(Strings.TV_KEY_HINT, fontSize = 13.sp, color = Palette.TextDim, maxLines = 2)
    }
}





@Composable
private fun TvTabs(vm: MainViewModel, ui: UiState) {
    val labels = listOf(Strings.TAB_CCTV, Strings.TAB_SATELLITE, Strings.TAB_LOCAL, Strings.TAB_ABOUT)
    val selected = if (ui.aboutTab) 3 else when (ui.activeGroup) {
        Channel.Group.CCTV -> 0
        Channel.Group.SATELLITE -> 1
        Channel.Group.LOCAL -> 2
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.forEachIndexed { i, t ->
            TvFocusable(
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(9.dp),
                onClick = {
                    when (i) {
                        0 -> vm.switchGroup(Channel.Group.CCTV)
                        1 -> vm.switchGroup(Channel.Group.SATELLITE)
                        2 -> vm.switchGroup(Channel.Group.LOCAL)
                        else -> vm.switchAbout()
                    }
                }
            ) {
                Text(
                    t, fontSize = if (i == selected) 18.sp else 17.sp,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (i == selected) Color.White else Palette.UnselectedTabText
                )
            }
        }
    }
}

@Composable
private fun TvChannelGrid(vm: MainViewModel, ui: UiState, focusReq: FocusRequester) {
    val list = ui.channels.filter { it.group == ui.activeGroup }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.GROUP_EMPTY, fontSize = 16.sp, color = Color(0xFF666666))
        }
        return
    }
    
    
    val targetId = if (list.any { it.id == ui.activeChannelId }) ui.activeChannelId else list.first().id
    BoxWithConstraints(Modifier.fillMaxSize()) {
        
        val tile = ((maxWidth - 16.dp) / 3) * 0.88f
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(list, key = { it.id }) { ch ->
                TvChannelTile(vm, ch, ui.activeChannelId == ch.id, tile,
                    focusReq = if (ch.id == targetId) focusReq else null)
            }
        }
    }
}

@Composable
private fun TvChannelTile(
    vm: MainViewModel,
    ch: Channel,
    onAir: Boolean,
    size: Dp,
    
    focusReq: FocusRequester? = null
) {
    val ctx = LocalContext.current
    val bmp by remember(ch.id) { mutableStateOf(Logos.load(ctx, ch)) }
    var focused by remember { mutableStateOf(false) }
    
    
    
    
    Box(
        Modifier
            
            .then(if (focusReq != null) Modifier.focusRequester(focusReq) else Modifier)
            .padding(6.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { vm.playChannel(ch) }
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(
                width = if (focused) 4.dp else 2.dp,
                color = when {
                    focused -> Palette.Primary
                    onAir -> Palette.OnAirRed
                    else -> Palette.BorderIdle
                },
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(bitmap = b.asImageBitmap(), contentDescription = ch.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.07f))
        } else {
            
            
            val n = ch.name.length
            val lines = if (n <= 4) 1 else 2
            val per = if (n <= 4) maxOf(n, 1) else (n + 1) / 2
            val fs = minOf(0.85f / per, if (lines == 1) 0.30f else 0.22f) * size.value
            Text(ch.name, fontSize = fs.sp, color = Color(0xFF333333), fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(size * 0.86f))
        }
    }
}

















@Composable
private fun TvEpgModal(
    vm: MainViewModel,
    ui: UiState,
    scroll: androidx.compose.foundation.ScrollState,
    
    focusIdx: Int,
    onFocusIdx: (Int) -> Unit
) {
    val fr = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val rowH = 46.dp
    val rowPx = with(LocalDensity.current) { rowH.roundToPx() }

    
    
    
    
    
    
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { fr.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
            delay(40)
        }
    }
    LaunchedEffect(ui.epg) {
        val idx = Epg.indexOfNow(ui.epg, System.currentTimeMillis() / 1000)
        if (idx > 0) {
            withFrameNanos { }                                        
            runCatching { scroll.scrollTo(idx * rowPx) }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xC0000000)).clickable { vm.closeEpg() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                
                
                
                .fillMaxWidth(0.62f).fillMaxHeight(0.84f)
                .clip(RoundedCornerShape(14.dp)).background(Palette.CardBg).padding(20.dp)
                .focusRequester(fr)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionUp -> { scope.launch { scroll.scrollBy(-rowPx * 2f) }; true }
                        Key.DirectionDown -> { scope.launch { scroll.scrollBy(rowPx * 2f) }; true }
                        Key.DirectionCenter, Key.Enter, Key.Spacebar -> { vm.closeEpg(); true }
                        else -> false
                    }
                }
        ) {
            
            
            Text(
                Strings.epgTitle(ui.currentName),
                fontSize = 24.sp, color = Palette.TextBright, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(Strings.TV_EPG_HINT, fontSize = 15.sp, color = Palette.TextDim,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            if (ui.epg.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(Strings.EPG_NONE, fontSize = 20.sp, color = Palette.TextDim)
                }
            } else {
                val now = System.currentTimeMillis() / 1000
                
                
                val hasReplay = ui.replayStart > 0L
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)) {
                    var lastYmd = ""
                    ui.epg.forEachIndexed { idx, it ->
                        val onAir = it.start > 0 && it.end > 0 && now in it.start until it.end
                        
                        
                        
                        val replayable = it.start > 0 && it.end > 0 && it.end < now && it.replayable
                        
                        val inReplay = ui.replayStart > 0L && it.start > 0 &&
                            ui.replayStart >= it.start - 5 && ui.replayStart < it.end
                        val liveSecondary = onAir && hasReplay
                        
                        if (it.ymd.isNotEmpty() && it.ymd != lastYmd) {
                            lastYmd = it.ymd
                            Text(
                                dayLabel(it.ymd),
                                fontSize = 17.sp, color = Palette.NextGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().height(rowH)
                                .then(
                                    if (replayable) {
                                        Modifier.onFocusChanged { if (it.isFocused) onFocusIdx(idx) }
                                            .clickable { vm.playReplayFrom(it.start) }
                                    } else Modifier
                                )
                                .background(
                                    if (replayable && focusIdx == idx) Palette.CardBg else Color.Transparent
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${Epg.hhmm(it, true)}-${Epg.hhmm(it, false)}", fontSize = 18.sp,
                                color = when {
                                    inReplay -> Color(0xFFFF7B7B)
                                    
                                    liveSecondary -> Palette.NextGreen
                                    onAir -> Color(0xFFFF7B7B)
                                    else -> Palette.TextDim
                                },
                                modifier = Modifier.width(170.dp)
                            )
                            Text(
                                it.title, fontSize = 19.sp,
                                color = when {
                                    inReplay -> Palette.NowRed
                                    
                                    liveSecondary -> Palette.NextGreen
                                    onAir -> Palette.NowRed
                                    else -> Palette.TextBright
                                },
                                fontWeight = if (inReplay || onAir)
                                    FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            
                            when {
                                inReplay -> Text(Strings.EPG_IN_REPLAY, fontSize = 17.sp,
                                    color = Palette.NowRed, fontWeight = FontWeight.Bold)
                                onAir -> Text(
                                    if (liveSecondary) Strings.EPG_LIVE else Strings.EPG_LIVE_NOW,
                                    fontSize = 16.sp,
                                    color = if (liveSecondary) Palette.NextGreen else Palette.NowRed,
                                    fontWeight = FontWeight.Bold)
                                replayable -> Text(Strings.REPLAY, fontSize = 16.sp,
                                    color = Palette.Primary)
                                it.start > 0 && it.end > 0 && it.end < now && !it.replayable ->
                                    Text(Strings.EPG_NO_REPLAY_ITEM, fontSize = 14.sp,
                                        color = Palette.TextDim)
                            }
                        }
                    }
                }
            }
        }
    }
}





@Composable
private fun TvAboutScreen(ui: UiState) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(Strings.ABOUT_TITLE, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright)
        
        
        
        Text(Strings.aboutVersion(ui.appVersion), fontSize = 15.sp, color = Palette.TextDim)
        Text(Strings.ABOUT_EDITION_TV, fontSize = 15.sp, color = Palette.TextDim)
        Text(Strings.ABOUT_COPYRIGHT, fontSize = 15.sp, color = Palette.TextDim)

        Spacer(Modifier.height(4.dp))
        Text(Strings.SEC_TECH, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright)
        Text(Strings.TECH_1, fontSize = 14.sp, color = Palette.TextMid)
        Text(Strings.TECH_2, fontSize = 14.sp, color = Palette.TextMid)
        Text(Strings.TECH_3, fontSize = 14.sp, color = Palette.TextMid)
        
        Text(Strings.TV_IPTV_NOTE, fontSize = 14.sp, color = Palette.TextMid)

        Spacer(Modifier.height(4.dp))
        Text(Strings.SEC_LEGAL, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright)
        Text(Strings.DISC_TEXT, fontSize = 13.sp, lineHeight = 20.sp, color = Palette.TextDim)

        Spacer(Modifier.height(4.dp))
        Text(Strings.SEC_CONTACT, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright)
        Text(Config.CONTACT_EMAIL, fontSize = 14.sp, color = Palette.LinkBlue)
    }
}





@Composable
private fun TvDisclaimer(vm: MainViewModel, ui: UiState) {
    Box(
        Modifier.fillMaxSize().background(Color(0xE6000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(14.dp)).background(Palette.DisclaimerBg).padding(24.dp)
        ) {
            Text(Strings.DISC_TITLE, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.TextBright)
            Spacer(Modifier.height(8.dp))
            Text(
                Strings.DISC_TEXT, fontSize = 15.sp, lineHeight = 24.sp, color = Palette.TextMid,
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (ui.disclaimerReadOnly) Strings.DISC_AGREED_NOTE else Strings.DISC_FIRST_NOTE,
                fontSize = 13.sp, color = Palette.TextDim
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.weight(1f))
                if (!ui.disclaimerReadOnly) {
                    TvFocusable(
                        modifier = Modifier.height(46.dp),
                        onClick = { vm.dismissDisclaimer() }
                    ) {
                        Text(Strings.DISC_REFUSE, fontSize = 17.sp, color = Palette.TextMid,
                            modifier = Modifier.padding(horizontal = 22.dp))
                    }
                }
                TvFocusable(
                    modifier = Modifier.height(46.dp),
                    onClick = { if (ui.disclaimerReadOnly) vm.dismissDisclaimer() else vm.agreeDisclaimer() }
                ) {
                    Text(
                        if (ui.disclaimerReadOnly) Strings.CLOSE else Strings.DISC_AGREE,
                        fontSize = 17.sp, color = Color.White, modifier = Modifier.padding(horizontal = 22.dp)
                    )
                }
            }
        }
    }
}


private fun dayLabel(ymd: String): String {
    val d = runCatching { java.time.LocalDate.parse(ymd, java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")) }
        .getOrNull() ?: return ymd
    val week = when (d.dayOfWeek.value) {
        1 -> "星期一"; 2 -> "星期二"; 3 -> "星期三"; 4 -> "星期四"
        5 -> "星期五"; 6 -> "星期六"; else -> "星期日"
    }
    val today = java.time.LocalDate.now()
    val head = if (d == today) "今日" else week
    return "$head ${d.monthValue}/${d.dayOfMonth}"
}
