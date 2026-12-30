package com.rickyone.palmtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rickyone.palmtv.UiState
import com.rickyone.palmtv.data.Epg
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter










@Composable
fun EpgModal(
    ui: UiState,
    matchVideo: Boolean,
    videoW: androidx.compose.ui.unit.Dp,
    
    onReplay: (Long) -> Unit = {},
    onClose: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val fmt = remember { DateTimeFormatter.ofPattern("yyyyMMdd") }
    val todayYmd = remember { today.format(fmt) }
    



    val watchDayYmd = remember(ui.replayStart, todayYmd) {
        if (ui.replayStart <= 0L) todayYmd
        else java.time.Instant.ofEpochSecond(ui.replayStart)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(fmt)
    }

    
    val byDay = remember(ui.epg) { Epg.groupByDay(ui.epg) }
    
    var selDay by remember(ui.epg, ui.replayStart) {
        val ref = if (ui.replayStart > 0L) ui.replayStart else System.currentTimeMillis() / 1000
        val d = byDay.firstOrNull { (_, list) -> list.any { it.start > 0 && ref in it.start until it.end } }
            ?.first
        mutableStateOf(d ?: todayYmd)
    }
    val dayList = byDay.firstOrNull { it.first == selDay }?.second ?: emptyList()
    val listState = rememberLazyListState()
    
    val dayRowState = rememberLazyListState()
    LaunchedEffect(selDay, byDay.size) {
        val i = byDay.indexOfFirst { it.first == selDay }
        if (i >= 0) {
            
            dayRowState.scrollToItem((i - 2).coerceAtLeast(0))
        }
    }

    
    LaunchedEffect(selDay, dayList, ui.replayStart) {
        val ref = if (ui.replayStart > 0L) ui.replayStart else System.currentTimeMillis() / 1000
        val idx = dayList.indexOfFirst { it.start > 0 && it.end > 0 && ref in it.start until it.end }
        if (idx >= 0) {
            delay(200)
            listState.scrollToItem((idx - 3).coerceAtLeast(0))
        } else {
            listState.scrollToItem(0)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.then(
                if (matchVideo && videoW > 0.dp) Modifier.width(videoW).fillMaxHeight(0.86f)
                
                else Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.72f)
            )
                .clip(RoundedCornerShape(12.dp)).background(Palette.CardBg)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clickable {  }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.epgTitle(ui.currentName), fontSize = 15.sp,
                    color = Palette.TextBright, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                Text(Strings.CLOSE, fontSize = 13.sp, color = Palette.Primary,
                    modifier = Modifier.clickable { onClose() }.padding(6.dp))
            }

            if (byDay.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(Strings.EPG_NONE, fontSize = 13.sp, color = Palette.TextDim)
                Spacer(Modifier.height(6.dp))
                Text(Strings.EPG_NO_REPLAY_HINT, fontSize = 12.sp, color = Palette.TextDim)
                return@Column
            }

            Spacer(Modifier.height(8.dp))
            
            LazyRow(state = dayRowState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(byDay.map { it.first }) { day ->
                    val on = day == selDay
                    val isToday = day == todayYmd
                    val isWatch = day == watchDayYmd
                    val d = runCatching { LocalDate.parse(day, fmt) }.getOrNull()
                    val week = when (d?.dayOfWeek?.value) {
                        1 -> "星期一"; 2 -> "星期二"; 3 -> "星期三"; 4 -> "星期四"
                        5 -> "星期五"; 6 -> "星期六"; else -> "星期日"
                    }
                    val label = if (isToday) "今日" else week
                    




                    val fg = when {
                        isWatch -> Palette.NowRed
                        on -> Palette.SelPurple
                        isToday -> Palette.NextGreen
                        else -> Palette.TextDim
                    }
                    val bold = isWatch || on
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    !on -> Color.Transparent
                                    isWatch -> Color(0x33FF4444)
                                    else -> Color(0x33A78BFA)
                                }
                            )
                            .clickable { selDay = day }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            label, fontSize = 12.sp, color = fg,
                            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
                        )
                        Text(
                            "${d?.monthValue ?: ""}/${d?.dayOfMonth ?: ""}", fontSize = 11.sp, color = fg
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))

            
            val now = System.currentTimeMillis() / 1000
            
            
            
            
            
            fun isReplaying(it: Epg.Item) = ui.replayStart > 0L && it.start > 0 &&
                ui.replayStart >= it.start - 5 && ui.replayStart < it.end
            val hasReplay = ui.replayStart > 0L
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(dayList) { _, it ->
                    val liveOnAir = it.start > 0 && it.end > 0 && now in it.start until it.end
                    val inReplay = isReplaying(it)
                    
                    val liveSecondary = liveOnAir && hasReplay
                    val ended = it.start > 0 && it.end > 0 && it.end < now
                    
                    val canReplay = ended && it.replayable
                    val canShift = liveOnAir
                    val clickTarget = when {
                        inReplay -> null                    
                        canReplay -> it.start
                        canShift -> now - 300               
                        else -> null
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .then(
                                if (clickTarget != null)
                                    Modifier.clickable { onReplay(clickTarget) }
                                else Modifier
                            )
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${Epg.hhmm(it, true)}-${Epg.hhmm(it, false)}",
                            fontSize = 12.sp,
                            color = when {
                                inReplay -> Color(0xFFFF7B7B)
                                
                                liveSecondary -> Palette.NextGreen
                                liveOnAir -> Color(0xFFFF7B7B)
                                else -> Palette.TextDim
                            },
                            modifier = Modifier.width(92.dp)
                        )
                        Text(
                            it.title, fontSize = 13.sp,
                            color = when {
                                inReplay -> Palette.NowRed
                                
                                liveSecondary -> Palette.NextGreen
                                liveOnAir -> Palette.NowRed
                                else -> Palette.TextBright
                            },
                            fontWeight = if (inReplay || liveOnAir)
                                FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        
                        when {
                            inReplay -> Text(
                                Strings.EPG_IN_REPLAY, fontSize = 12.sp,
                                color = Palette.NowRed, fontWeight = FontWeight.Bold
                            )
                            liveOnAir -> Text(
                                
                                if (liveSecondary) Strings.EPG_LIVE else Strings.EPG_LIVE_NOW,
                                fontSize = 12.sp,
                                color = if (liveSecondary) Palette.NextGreen else Palette.NowRed,
                                fontWeight = FontWeight.Bold
                            )
                            canReplay -> Text(
                                Strings.REPLAY, fontSize = 11.sp, color = Palette.Primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x1AFFFFFF))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            canShift -> Text(
                                Strings.TIMESHIFT, fontSize = 11.sp, color = Palette.NextGreen
                            )
                            ended && !it.replayable -> Text(
                                Strings.EPG_NO_REPLAY_ITEM, fontSize = 11.sp, color = Palette.TextDim
                            )
                        }
                    }
                }
            }
        }
    }
}
