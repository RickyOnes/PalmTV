package com.rickyone.palmtv.ui

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rickyone.palmtv.MainViewModel
import com.rickyone.palmtv.R
import com.rickyone.palmtv.UiState
import com.rickyone.palmtv.data.Channel
import com.rickyone.palmtv.data.Config
import com.rickyone.palmtv.data.IptvSources
import com.rickyone.palmtv.player.Logos





@Composable
fun AboutView(vm: MainViewModel, ui: UiState) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    var showIptv by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(Palette.ChannelBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(Strings.ABOUT_TITLE, fontSize = 16.sp, color = Palette.TextBright,
                    fontWeight = FontWeight.Bold)
                Text(Strings.aboutVersion(ui.appVersion), fontSize = 12.sp, color = Palette.TextDim)
                Text(Strings.ABOUT_EDITION, fontSize = 12.sp, color = Palette.TextDim)
                
                
                
                
                
                
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.ABOUT_COPYRIGHT, fontSize = 12.sp, color = Palette.TextDim)
                    val cp = remember { Logos.app(ctx, "copyright") }
                    if (cp != null) {
                        Spacer(Modifier.width(5.dp))
                        Image(
                            bitmap = cp.asImageBitmap(),
                            contentDescription = "版权图标",
                            modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        SectionTitle(Strings.SEC_TECH)
        Text(Strings.TECH_1, fontSize = 12.sp, color = Palette.TextMid)
        Text(Strings.TECH_2, fontSize = 12.sp, color = Palette.TextMid)
        Text(Strings.TECH_3, fontSize = 12.sp, color = Palette.TextMid)
        
        
        
        
        
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.IPTV_TECH_ITEM, fontSize = 12.sp, color = Palette.TextMid)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.height(26.dp).clip(RoundedCornerShape(6.dp)).background(Palette.Primary)
                    .clickable { showIptv = true }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(Strings.IPTV_ENTRY_BTN, fontSize = 12.sp, color = Color.White)
            }
        }
        val localCount = ui.channels.count { it.group == Channel.Group.LOCAL }
        val customCount = ui.channels.count { it.id.startsWith("iptv-u") }
        Text(Strings.iptvCount(localCount, customCount), fontSize = 11.sp, color = Palette.TextDim)

        SectionTitle(Strings.SEC_ACCOUNT)
        
        
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LoginButton(Strings.LOGIN_WECHAT, Palette.WechatGreen, Modifier.weight(1f)) {
                vm.notice(Strings.notImplemented(Strings.LOGIN_WECHAT))
            }
            Spacer(Modifier.width(8.dp))
            LoginButton(Strings.LOGIN_HUAWEI, Palette.HuaweiRed, Modifier.weight(1f)) {
                vm.notice(Strings.notImplemented(Strings.LOGIN_HUAWEI))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(Strings.LOGIN_1, fontSize = 11.sp, color = Palette.TextDim)
        Text(Strings.LOGIN_2, fontSize = 11.sp, color = Palette.TextDim)

        SectionTitle(Strings.SEC_LEGAL)
        Text(
            Strings.VIEW_FULL_DISCLAIMER, fontSize = 13.sp, color = Palette.Primary,
            modifier = Modifier.clickable { vm.openDisclaimerReadOnly() }.padding(vertical = 6.dp)
        )

        SectionTitle(Strings.SEC_CONTACT)
        Text(
            Config.CONTACT_EMAIL, fontSize = 13.sp, color = Palette.LinkBlue,
            modifier = Modifier.clickable {
                clipboard.setText(AnnotatedString(Config.CONTACT_EMAIL))
                vm.notice("已复制联系邮箱：${Config.CONTACT_EMAIL}")
            }.padding(vertical = 6.dp)
        )
        Spacer(Modifier.height(12.dp))
    }

    if (showIptv) {
        IptvEditorDialog(
            initial = vm.loadCustomSources(),
            filePath = vm.iptvFilePath(),
            onDismiss = { showIptv = false },
            onSave = { list ->
                
                val ok = vm.saveCustomSources(list)
                if (ok) {
                    showIptv = false
                    vm.notice("已保存自定义 IPTV 源")
                }
                ok
            }
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Spacer(Modifier.height(14.dp))
    Text(t, fontSize = 13.sp, color = Palette.TextBright, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
}


@Composable
private fun LoginButton(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(8.dp)).background(color)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}























@Composable
fun IptvEditorDialog(
    initial: List<IptvSources.Entry>,
    filePath: String,
    onDismiss: () -> Unit,
    onSave: (List<IptvSources.Entry>) -> Boolean
) {
    
    
    val rows = remember { mutableStateListOf<IptvSources.Entry>().apply { addAll(initial) } }
    var sel by remember { mutableStateOf(-1) }        
    var nameBox by remember { mutableStateOf("") }
    var urlBox by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    
    
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    
    
    val maxDialogH = LocalConfiguration.current.screenHeightDp.dp * 0.9f

    
    fun readInputs(): IptvSources.Entry? {
        val url = urlBox.trim()
        IptvSources.validateUrl(url)?.let {
            err = it
            return null
        }
        return IptvSources.Entry(IptvSources.nameOrHost(IptvSources.stripQuality(nameBox), url), url)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,   
            dismissOnClickOutside = false      
        )
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0xCC000000)),
            contentAlignment = Alignment.Center
        ) {
            
            
            
            
            
            
            Column(
                Modifier.fillMaxWidth(0.92f).heightIn(max = maxDialogH)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Palette.CardBg).padding(16.dp)
            ) {
                Text(Strings.SEC_IPTV, fontSize = 15.sp, color = Palette.TextBright,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(Strings.IPTV_DLG_TOP, fontSize = 11.sp, color = Palette.TextMid)

                
                
                
                
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth().height(if (landscape) 90.dp else 140.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Palette.ChannelBg).verticalScroll(rememberScrollState()).padding(4.dp)
                ) {
                    if (rows.isEmpty()) {
                        Text(Strings.IPTV_EMPTY_LIST, fontSize = 11.sp, color = Palette.TextDim,
                            modifier = Modifier.padding(6.dp))
                    }
                    rows.forEachIndexed { i, e ->
                        val on = i == sel
                        Text(
                            "${i + 1}. ${e.name.ifBlank { Strings.IPTV_UNNAMED }}    ${e.url}",
                            fontSize = 11.sp,
                            color = if (on) Color.White else Palette.TextMid,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                                .background(if (on) Palette.Primary else Color.Transparent)
                                .clickable {
                                    sel = i
                                    nameBox = e.name
                                    urlBox = e.url
                                    err = ""
                                    hint = ""
                                }.padding(horizontal = 6.dp, vertical = 7.dp)
                        )
                    }
                }

                
                
                
                Spacer(Modifier.height(8.dp))
                
                
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    
                    
                    FieldRow("频道名", nameBox, "留空则自动取域名") { nameBox = it }
                    Spacer(Modifier.height(6.dp))
                    FieldRow("播放地址", urlBox, "http:// 或 https:// 开头的 m3u8 / ts",
                        KeyboardType.Uri) { urlBox = it }

                    
                    
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        
                        
                        
                        DlgBtn(Strings.IPTV_ADD, BtnKind.PRIMARY) {
                            val e = readInputs() ?: return@DlgBtn
                            if (rows.any { it.url.equals(e.url, ignoreCase = true) }) {
                                err = Strings.IPTV_DUP
                                return@DlgBtn
                            }
                            rows.add(e)
                            sel = rows.size - 1
                            nameBox = ""
                            urlBox = ""
                            err = ""
                            hint = "✓ 已添加第 ${rows.size} 条：${e.name}（共 ${rows.size} 条，未保存）"
                        }
                        Spacer(Modifier.width(8.dp))
                        DlgBtn(Strings.IPTV_UPDATE, BtnKind.GHOST) {
                            if (sel < 0 || sel >= rows.size) {
                                err = Strings.IPTV_NEED_SELECT_EDIT
                                return@DlgBtn
                            }
                            val e = readInputs() ?: return@DlgBtn
                            if (rows.withIndex().any { it.index != sel && it.value.url.equals(e.url, true) }) {
                                err = Strings.IPTV_DUP
                                return@DlgBtn
                            }
                            rows[sel] = e
                            err = ""
                            hint = "✓ 已更新第 ${sel + 1} 条：${e.name}（共 ${rows.size} 条，未保存）"
                        }
                        Spacer(Modifier.width(8.dp))
                        DlgBtn(Strings.IPTV_REMOVE, BtnKind.DANGER) {
                            if (sel < 0 || sel >= rows.size) {
                                err = Strings.IPTV_NEED_SELECT_DEL
                                return@DlgBtn
                            }
                            val no = sel + 1
                            val gone = rows[sel].name
                            rows.removeAt(sel)
                            sel = -1
                            nameBox = ""
                            urlBox = ""
                            err = ""
                            hint = "✓ 已删除第 $no 条：$gone（剩 ${rows.size} 条，未保存）"
                        }
                    }

                    
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (showImport) Strings.IPTV_IMPORT_LABEL else Strings.IPTV_IMPORT_SHOW,
                        fontSize = 11.sp, color = Palette.Primary,
                        modifier = Modifier.clickable { showImport = !showImport }.padding(vertical = 3.dp)
                    )
                    if (showImport) {
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF0F3460))
                                .border(1.dp, Palette.BorderIdle, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            BasicTextField(
                                value = importText,
                                onValueChange = { importText = it },
                                textStyle = TextStyle(color = Palette.TextBright, fontSize = 11.sp),
                                cursorBrush = SolidColor(Palette.Primary),
                                keyboardOptions = KeyboardOptions(autoCorrect = false),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (importText.isEmpty()) {
                                Text("把 m3u 内容粘到这里（可多行）", fontSize = 11.sp,
                                    color = Palette.TextDim)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DlgBtn(Strings.IPTV_IMPORT_DO, BtnKind.PRIMARY) {
                                val parsed = IptvSources.parseM3u(importText)
                                if (parsed.isEmpty()) {
                                    err = Strings.IPTV_IMPORT_EMPTY
                                } else {
                                    parsed.forEach { p ->
                                        if (rows.none { it.url.equals(p.url, ignoreCase = true) }) rows.add(p)
                                    }
                                    importText = ""
                                    showImport = false
                                    err = ""
                                    hint = Strings.iptvImported(parsed.size)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            DlgBtn(Strings.CLOSE, BtnKind.GHOST) { showImport = false }
                        }
                    }

                    
                    Spacer(Modifier.height(8.dp))
                    if (err.isNotEmpty()) {
                        Text(err, fontSize = 11.sp, color = Palette.OnAirRed)
                    } else if (hint.isNotEmpty()) {
                        Text(hint, fontSize = 11.sp, color = Palette.TextDim)
                    } else {
                        Text(Strings.iptvHint(rows.size, filePath), fontSize = 10.sp,
                            color = Palette.TextDim)
                    }
                }

                
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DlgBtn(Strings.CANCEL, BtnKind.GHOST) { onDismiss() }
                    Spacer(Modifier.width(8.dp))
                    DlgBtn(Strings.IPTV_SAVE_APPLY, BtnKind.PRIMARY) {
                        hint = ""
                        err = ""
                        if (!onSave(rows.toList())) {
                            err = Strings.IPTV_SAVE_FAIL + "\n" + filePath
                        }
                    }
                }
            }
        }
    }
}






private enum class BtnKind { PRIMARY, GHOST, DANGER }


@Composable
private fun DlgBtn(label: String, kind: BtnKind, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val bg = if (kind == BtnKind.PRIMARY) Palette.Primary else Color.Transparent
    val line = when (kind) {
        BtnKind.PRIMARY -> Palette.Primary
        BtnKind.DANGER -> Color(0xFF5C2A2A)
        BtnKind.GHOST -> Palette.BorderIdle
    }
    val fg = when (kind) {
        BtnKind.PRIMARY -> Color.White
        BtnKind.DANGER -> Color(0xFFFF6B6B)
        BtnKind.GHOST -> Palette.TextBright
    }
    Box(
        Modifier.height(32.dp).clip(shape).background(bg).border(1.dp, line, shape)
            .clickable { onClick() }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, color = fg)
    }
}





@Composable
private fun FieldRow(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = Palette.TextMid, modifier = Modifier.width(52.dp))
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0F3460))
                .border(1.dp, Palette.BorderIdle, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Palette.TextBright, fontSize = 12.sp),
                cursorBrush = SolidColor(Palette.Primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrect = false),
                modifier = Modifier.fillMaxWidth()
            )
            if (value.isEmpty()) {
                Text(placeholder, fontSize = 11.sp, color = Palette.TextDim, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


