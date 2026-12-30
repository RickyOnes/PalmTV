package com.rickyone.palmtv.ui

import android.app.Activity
import androidx.compose.foundation.Image
import android.view.ViewGroup
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.rickyone.palmtv.data.Log
import com.rickyone.palmtv.player.Logos
import kotlinx.coroutines.delay












private const val LAND_VIDEO_WEIGHT = 0.68f






@Composable
fun MainScreen(vm: MainViewModel, ui: UiState) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    
    
    
    
    LaunchedEffect(ui.showDisclaimer) {
        if (!ui.showDisclaimer) vm.startDefaultChannel()
    }
    
    
    
    
    
    
    
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Palette.Bg)
            
            
            
            
            
            
            .then(if (ui.fullscreen) Modifier else Modifier.safeDrawingPadding())
    ) {
        val isWide = !ui.fullscreen && maxWidth > maxHeight
        
        
        
        
        
        var videoW by remember { mutableStateOf(0.dp) }

        when {
            ui.fullscreen -> PlayerArea(vm, ui, activity, Modifier.fillMaxSize()) { videoW = it }

            isWide -> Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(LAND_VIDEO_WEIGHT).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    StatusBar(ui, videoW)
                    PlayerArea(vm, ui, activity, Modifier.weight(1f).fillMaxWidth()) { videoW = it }
                    EpgStrip(ui, isWide = true, width = videoW, onOpen = { vm.openEpg() },
                onBackToLive = { vm.backToLive() })
                }
                ChannelSection(
                    vm, ui, columns = 3,
                    boxModifier = Modifier.weight(1f - LAND_VIDEO_WEIGHT).fillMaxHeight()
                )
            }

            else -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StatusBar(ui, videoW)
                PlayerArea(vm, ui, activity, Modifier.fillMaxWidth().height(210.dp)) { videoW = it }
                EpgStrip(ui, isWide = false, width = videoW, onOpen = { vm.openEpg() },
                onBackToLive = { vm.backToLive() })
                Spacer(Modifier.height(4.dp))
                ChannelSection(vm, ui, columns = 5)
            }
        }

        if (ui.showEpg) {
            
            EpgModal(
            ui, matchVideo = isWide, videoW = videoW,
            onClose = { vm.closeEpg() },
            
            onReplay = { vm.playReplayFrom(it, newRef = true) }   
        )
        }
        if (ui.showDisclaimer) {
            DisclaimerModal(ui, onAgree = { vm.agreeDisclaimer() }, onRefuse = {
                vm.dismissDisclaimer()
                activity?.finish()
            }, onClose = { vm.dismissDisclaimer() })
        }
    }
}





@Composable
private fun StatusBar(ui: UiState, width: Dp) {
    val dot = when {
        ui.playErr -> Palette.OnAirRed
        ui.playing -> Palette.NextGreen
        else -> Palette.TextDim
    }
    
    
    
    
    
    
    Row(
        Modifier
            
            .then(if (width > 0.dp) Modifier.width(width) else Modifier.fillMaxWidth())
            .background(Palette.StatusBg).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(
            ui.bootMsg,
            
            fontSize = 12.sp, lineHeight = 16.sp,
            color = Palette.TextDim,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}





@Composable
private fun PlayerArea(
    vm: MainViewModel,
    ui: UiState,
    activity: Activity?,
    modifier: Modifier = Modifier,
    

    onVideoWidth: (Dp) -> Unit = {}
) {
    
    
    
    
    val arFix = ui.videoArFix
    
    val density = LocalDensity.current
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var startVolume by remember { mutableFloatStateOf(ui.volume) }
    
    
    
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    
    
    var brightness by remember { mutableFloatStateOf(-1f) }
    
    var brightnessStart by remember { mutableFloatStateOf(0.5f) }

    fun applyBrightness(v: Float) {
        brightness = v
        val w = activity?.window ?: return
        val lp = w.attributes
        lp.screenBrightness = v.coerceIn(0.02f, 1f)
        w.attributes = lp
    }

    BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        
        
        
        
        
        
        
        
        
        val ar = if (arFix > 0f) arFix
        else ui.videoAr.takeIf { it > 0.01f } ?: (16f / 9f)
        
        
        val videoBox = if (maxWidth / maxHeight > ar) {
            Modifier.fillMaxHeight().aspectRatio(ar, matchHeightConstraintsFirst = true)
        } else {
            Modifier.fillMaxWidth().aspectRatio(ar)
        }
        
        
        key(ui.videoViewGen) {
        AndroidView(
            
            modifier = videoBox.onGloballyPositioned { c ->
                val w = with(density) { c.size.width.toDp() }
                if (w > 0.dp) onVideoWidth(w)
            },
            factory = { c ->
                
                
                
                
                
                val v = android.view.LayoutInflater.from(c)
                    .inflate(com.rickyone.palmtv.R.layout.phone_player_view, null) as PlayerView
                v.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    if (arFix > 0f) resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    player = vm.exoPlayer()
                    vm.attachVideoView(this)
                }
                v
            },
            update = { v ->
                v.player = vm.exoPlayer()
                
                
                
                
                v.resizeMode = if (arFix > 0f) AspectRatioFrameLayout.RESIZE_MODE_FILL
                else AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        )
        }

        
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { vm.toggleControls() } }
                
                
                .pointerInput(ui.locked) {
                    if (ui.locked) return@pointerInput   
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { acc = 0f },
                        onHorizontalDrag = { _, delta ->
                            acc += delta
                            
                            
                            
                            
                            
                            
                            
                            
                            
                            while (acc >= 120f) { acc -= 120f; vm.shiftBy(10L) }
                            while (acc <= -120f) { acc += 120f; vm.shiftBy(-10L) }
                        },
                        onDragEnd = { vm.settleTimeshift() },
                        onDragCancel = {
                            
                            vm.settleTimeshift()
                        }
                    )
                }
                .pointerInput(ui.locked) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            dragStartX = offset.x
                            
                            
                            startVolume = vm.currentVolume()
                            dragOffsetY = 0f        
                            
                            
                            
                            
                            if (brightness < 0f) {
                                val cur = activity?.window?.attributes?.screenBrightness ?: -1f
                                brightness = if (cur in 0.01f..1f) cur else 0.5f
                            }
                            brightnessStart = brightness
                        },
                        onVerticalDrag = { _, dy ->
                            dragOffsetY += dy       
                            val leftHalf = dragStartX < size.width / 2f
                            if (leftHalf) {
                                
                                val v = (brightnessStart - dragOffsetY / 300f).coerceIn(0f, 1f)
                                applyBrightness(v)
                                vm.hintBrightness((v * 100).toInt())
                            } else {
                                
                                
                                vm.dragVolume(startVolume, dragOffsetY)
                            }
                        },
                        onDragEnd = { vm.clearGestureHint() },
                        onDragCancel = { vm.clearGestureHint() }
                    )
                }
        )

        
        
        
        
        
        
        
        if (ui.controlsVisible && !ui.locked) {
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .padding(horizontal = if (ui.fullscreen) 40.dp else 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CtrlIcon(if (ui.playing) "pause" else "play", 44.dp, "播放/暂停") { vm.togglePlayPause() }
                Spacer(Modifier.weight(1f))
                CtrlIcon(if (ui.muted) "sound_off" else "sound_on", 36.dp, "静音") { vm.toggleMute() }
                CtrlIcon(if (ui.fullscreen) "window" else "fullscreen", 44.dp, "全屏") { vm.toggleFullscreen() }
            }
        }
        if (ui.fullscreen && ui.controlsVisible) {
            
            
            
            Box(Modifier.align(Alignment.CenterStart).padding(start = 40.dp)) {
                CtrlIcon(if (ui.locked) "locked" else "unlock", 28.dp, "锁屏") { vm.toggleLock() }
            }
        }

        
        if (ui.gestureHint.isNotEmpty()) {
            Text(
                ui.gestureHint,
                fontSize = 13.sp, color = Color.White,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        
        if (ui.activeChannelId.isEmpty() && ui.videoNotice.isEmpty()) {
            
            
            Text(Strings.PICK_CHANNEL, fontSize = 13.sp, color = Palette.TextDim)
        }
        if (ui.videoNotice.isNotEmpty()) {
            Text(
                ui.videoNotice,
                fontSize = 14.sp, color = Color(0xFFDDDDDD), textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color(0xB0000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }
}








@Composable
private fun CtrlIcon(name: String, size: Dp, desc: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val bmp by remember(name) { mutableStateOf(Logos.ui(ctx, name)) }
    val b = bmp ?: return
    Image(
        bitmap = b.asImageBitmap(),
        contentDescription = desc,
        modifier = Modifier.size(size).clickable { onClick() }
    )
}





@Composable
private fun EpgStrip(
    ui: UiState, isWide: Boolean, width: Dp,
    onOpen: () -> Unit,
    
    onBackToLive: () -> Unit = {}
) {
    
    
    
    
    
    
    Row(
        
        
        Modifier
            .then(if (width > 0.dp) Modifier.width(width) else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(8.dp))
            .background(Palette.EpgStripBg)
            .padding(horizontal = 10.dp, vertical = if (isWide) 5.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                
                
                
                
                
                Text(
                    if (ui.replayStart > 0L) Strings.REPLAYING else Strings.EPG_NOW_TITLE,
                    fontSize = 12.sp, lineHeight = 16.sp,
                    color = if (ui.replayStart > 0L) Palette.Primary else Palette.NowRed
                )
                Text(
                    ui.epgNow, fontSize = 13.sp, lineHeight = 17.sp, color = Palette.TextBright,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (!isWide) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        Strings.EPG_NEXT_TITLE, fontSize = 12.sp, lineHeight = 16.sp,
                        color = Palette.NextGreen
                    )
                    Text(
                        ui.epgNext, fontSize = 12.sp, lineHeight = 16.sp, color = Palette.TextDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (ui.replayStart > 0L) {
            Text(
                Strings.BACK_TO_LIVE, fontSize = 12.sp, lineHeight = 16.sp, color = Palette.NextGreen,
                modifier = Modifier.clickable { onBackToLive() }.padding(4.dp)
            )
        }
        Text(
            Strings.EPG_BUTTON, fontSize = 12.sp, lineHeight = 16.sp, color = Palette.Primary,
            modifier = Modifier.clickable { onOpen() }.padding(4.dp)
        )
    }
}





@Composable
private fun ChannelSection(
    vm: MainViewModel,
    ui: UiState,
    
    columns: Int = 5,
    
    boxModifier: Modifier = Modifier
) {
    Column(boxModifier.fillMaxSize()) {
        SegmentedTabs(ui, vm)
        if (ui.aboutTab) {
            Box(Modifier.weight(1f).fillMaxWidth()) { AboutView(vm, ui) }
        } else {
            val list = ui.channels.filter { it.group == ui.activeGroup }
            if (list.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(Strings.GROUP_EMPTY, fontSize = 11.sp, color = Color(0xFF666666))
                }
            } else {
                
                
                
                
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Palette.ChannelBg)) {
                    val tile = ((maxWidth - 8.dp) / columns) * 0.88f
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(list, key = { it.id }) { ch ->
                            ChannelTile(vm, ch, ui.activeChannelId == ch.id, tile)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedTabs(ui: UiState, vm: MainViewModel) {
    val labels = listOf(Strings.TAB_CCTV, Strings.TAB_SATELLITE, Strings.TAB_LOCAL, Strings.TAB_ABOUT)
    val selected = if (ui.aboutTab) 3 else when (ui.activeGroup) {
        Channel.Group.CCTV -> 0
        Channel.Group.SATELLITE -> 1
        Channel.Group.LOCAL -> 2
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
            .height(40.dp).clip(RoundedCornerShape(11.dp)).background(Palette.TabTrack)
    ) {
        val w = maxWidth / 4
        val x by animateDpAsState(targetValue = w * selected + 3.dp, label = "tab")
        Box(Modifier.offset(x = x, y = 3.dp).width(w - 6.dp).height(34.dp)
            .clip(RoundedCornerShape(8.dp)).background(Palette.Primary))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, t ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable {
                        when (i) {
                            0 -> vm.switchGroup(Channel.Group.CCTV)
                            1 -> vm.switchGroup(Channel.Group.SATELLITE)
                            2 -> vm.switchGroup(Channel.Group.LOCAL)
                            else -> vm.switchAbout()
                        }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t,
                        fontSize = if (i == selected) 15.sp else 14.sp,
                        fontWeight = if (i == selected) FontWeight.Medium else FontWeight.Normal,
                        color = if (i == selected) Color.White else Palette.UnselectedTabText
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelTile(vm: MainViewModel, ch: Channel, selected: Boolean, size: Dp) {
    val ctx = LocalContext.current
    val bmp by remember(ch.id) { mutableStateOf(Logos.load(ctx, ch)) }
    Box(Modifier.padding(3.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color.White)
                .border(2.dp, if (selected) Palette.OnAirRed else Palette.BorderIdle, CircleShape)
                .clickable { vm.playChannel(ch) },
            contentAlignment = Alignment.Center
        ) {
            val b = bmp
            if (b != null) {
                androidx.compose.foundation.Image(
                    bitmap = b.asImageBitmap(),
                    contentDescription = ch.name,
                    contentScale = ContentScale.Fit,
                    
                    modifier = Modifier.fillMaxSize().padding(size * 0.07f)
                )
            } else {
                
                
                
                
                
                
                
                
                val n = ch.name.length
                val lines = if (n <= 4) 1 else 2
                val per = if (n <= 4) maxOf(n, 1) else (n + 1) / 2
                val fs = minOf(0.85f / per, if (lines == 1) 0.30f else 0.22f) * size.value
                Text(
                    ch.name,
                    fontSize = fs.sp, color = Color(0xFF333333),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(size * 0.86f)
                )
            }
        }
    }
}


