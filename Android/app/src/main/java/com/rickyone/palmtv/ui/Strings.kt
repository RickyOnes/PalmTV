package com.rickyone.palmtv.ui





object Strings {

    
    const val BOOT_INIT = "正在初始化…"
    


    const val READY = "就绪"
    const val NO_CHANNEL = "未选择频道"
    fun gettingUrl(name: String) = "$name 正在获取播放地址…"
    fun phaseAuth(name: String) = "$name 鉴权中…"
    fun phaseSign(name: String) = "$name 签名中…"
    fun phaseToken(name: String) = "$name 换取会话…"
    fun phaseLive(name: String) = "$name 取流中…"
    fun buffering(name: String) = "$name 正在缓冲…"
    fun retryAuth(name: String, n: Int) = "$name 登录态过期，正在重新鉴权（$n/3）…"
    fun retryNet(name: String, n: Int) = "$name 网络信号差，正在重试（$n/3）…"
    fun retryOther(name: String, n: Int) = "$name 取流异常，正在重试（$n/3）…"
    fun noSignal(name: String) = "$name 暂无直播信号"
    fun authLater(name: String) = "$name 登录态异常，稍后自动重试…"
    fun fetchFailed(name: String, msg: String) = "$name 取流失败：$msg"
    fun playingOf(name: String) = "$name 播放中"
    fun netUnavailable(name: String) = "$name 网络不可用，请检查网络后重新点击频道"
    fun netResume(name: String, sec: Int, n: Int) = "$name 网络异常，${sec}s 后自动重试（$n/24）"
    fun playErrGiveUp(name: String) = "$name 播放异常，请换台或重开应用"
    fun waitingNet(name: String) = "$name 网络异常，正在等待网络恢复…"
    fun recovering(name: String, n: Int) = "$name 播放异常，正在恢复（$n/3）…"
    fun interrupted(name: String) = "$name 播放中断"
    fun reconnecting(name: String) = "$name 信号中断，正在重连…"
    fun audioTaken(name: String) = "$name 被其他应用中断，稍后自动恢复"
    fun resuming(name: String) = "$name 正在恢复…"
    fun initFailed(name: String) = "$name 播放器初始化失败"
    fun nativeInitFailed(err: String) = "native 初始化失败: $err"
    const val NO_CONTEXT = "无法获取 UIAbilityContext"

    
    
    
    
    
    
    
    
    
    const val NET_BAD_RETRYING = "网络信号差，暂时无法播放，正在自动重试…"
    fun fallbackTo(failed: String, back: String) = "$failed 无信号，已切回 $back"
    fun noSignalClick(name: String) = "$name 暂无信号，请点击其他频道"
    



    const val INTERRUPTED_RETRY = "信号中断，正在自动重试…"
    const val PLAYER_UNRECOVERABLE = "播放器异常，无法自动恢复，请换台或重新打开应用"

    
    const val EPG_DASH = "-"
    const val EPG_NONE = "暂无节目单"

    
    const val REPLAY = "回看"
    
    

    fun timeshiftSigned(sec: Int): String = "时移 " + (if (sec >= 0) "+$sec" else "$sec") + " 秒"

    

    fun posHint(posSec: Int, durSec: Int): String {
        fun mmss(t: Int): String {
            val v = t.coerceAtLeast(0)
            return "%02d:%02d".format(v / 60, v % 60)
        }
        return if (durSec > 0) "${mmss(posSec)} / ${mmss(durSec)}" else mmss(posSec)
    }

    

    fun timeshiftHint(sec: Int): String = when {
        sec <= 0 -> "直播"
        sec < 60 -> "时移 ${sec} 秒"
        else -> "时移 ${sec / 60} 分 ${sec % 60} 秒"
    }

    
    const val EPG_IN_REPLAY = "回看中"
    const val EPG_LIVE_NOW = "直播中"
    

    const val EPG_LIVE = "直播"
    
    const val EPG_NO_REPLAY_ITEM = "不可回看"

    const val REPLAY_UNAVAILABLE = "该频道暂不支持回看（可能需登录/会员），已切回直播"
    
    const val TIMESHIFT = "时移"
    
    const val REPLAYING = "回看中"
    const val BACK_TO_LIVE = "回到直播"
    const val EPG_NO_NEXT = "暂无"
    
    const val EPG_NO_REPLAY_HINT = "该频道暂无节目单，因此无法回看 / 时移"
    const val EPG_RETRYING = "EPG 获取失败，正在重试…"
    const val EPG_FAILED = "EPG 获取失败"
    const val EPG_BUTTON = "节目单 ☰"
    const val EPG_NOW_TITLE = "正在播出"
    const val EPG_NEXT_TITLE = "接下来"
    fun epgTitle(name: String) = "$name · 节目单"
    const val CLOSE = "关闭"

    
    fun volumeHint(p: Int) = "音量 $p%"
    fun brightnessHint(p: Int) = "亮度 $p%"

    
    const val TAB_CCTV = "央视"
    const val TAB_SATELLITE = "卫视"
    const val TAB_LOCAL = "地方"
    const val TAB_ABOUT = "关于"
    const val GROUP_EMPTY = "该分组暂无频道"
    
    
    const val PICK_CHANNEL = "请选择频道开始观看"

    
    

    const val ABOUT_TITLE = "掌上电视"
    fun aboutVersion(v: String) = "版本 $v"
    const val ABOUT_EDITION = "安卓版 · com.rickyone.palmtv"
    const val ABOUT_COPYRIGHT = "版权人：飘渺峰"
    const val SEC_TECH = "技术说明"
    const val TECH_1 = "· 客户端：Kotlin / Jetpack Compose（界面与取流编排）"
    const val TECH_2 = "· 播放器：Media3 (ExoPlayer)，HLS 原生播放"
    const val TECH_3 = "· 数据来源：各电视台/内容方公开发布的直播地址"
    const val SEC_ACCOUNT = "账号与登录"
    const val LOGIN_WECHAT = "微信登录"
    const val LOGIN_HUAWEI = "华为账号登录"
    const val LOGIN_1 = "· 登录用于跨设备同步「收藏」与偏好；未登录也可正常观看"
    const val LOGIN_2 = "· 收藏、登录同步将在后续版本提供"
    const val SEC_LEGAL = "内容来源与免责"
    const val VIEW_FULL_DISCLAIMER = "查看完整声明 >"
    const val SEC_CONTACT = "举报 / 联系"
    fun notImplemented(name: String) = "$name：后续版本开放"
    const val SEC_IPTV = "自定义 IPTV 源"
    const val IPTV_ENTRY = "添加 / 编辑自定义源…"
    
    
    const val IPTV_TECH_ITEM = "· 支持自定义 IPTV 源"
    const val IPTV_ENTRY_BTN = "添加 / 编辑"
    
    const val IPTV_DLG_TOP = "填写电视台/运营方公开发布的直播直链（.m3u8 或 .ts）。支持多路，保存后立即生效、无需重启。"
    const val IPTV_ADD = "添加到列表"
    const val IPTV_UPDATE = "更新选中"
    const val IPTV_REMOVE = "删除选中"
    const val IPTV_NEED_SELECT_EDIT = "请先在列表里选中要修改的那条。"
    const val IPTV_NEED_SELECT_DEL = "请先在列表里选中要删除的那条。"
    const val IPTV_SAVE_APPLY = "保存并生效"
    const val IPTV_EMPTY_LIST = "（还没有自定义源：填好下面两项，点「添加到列表」）"
    const val IPTV_UNNAMED = "(未命名)"
    const val CANCEL = "取消"
    
    fun iptvCount(local: Int, custom: Int) = "已载入 $local 个地方台（自定义 $custom 条）"
    
    fun iptvHint(count: Int, path: String) =
        "当前 $count 条自定义源。\n" +
            "· 支持 m3u8 / ts 直播直链；保存后立即生效，无需重启\n" +
            "· 自定义源写在应用私有目录（升级 / 重装都不会丢）\n" +
            "· 也可用文本编辑器直接编辑：$path"
    const val IPTV_IMPORT_SHOW = "从 m3u 文本导入 ▾"
    const val IPTV_IMPORT_LABEL = "粘贴 m3u 文本（#EXTINF:-1,频道名 换行 地址）"
    const val IPTV_IMPORT_DO = "导入到列表"
    fun iptvImported(n: Int) = "已导入 $n 条"
    const val IPTV_IMPORT_EMPTY = "没解析到条目（需要 #EXTINF:-1,频道名 与地址各占一行）"
    const val IPTV_DUP = "该地址已在列表里。"
    const val IPTV_SAVE_FAIL = "保存失败（目录不可写？）"
    const val SAVE = "保存"

    
    const val TV_PLAY = "▶ 播放"
    const val TV_PAUSE = "⏸ 暂停"
    const val TV_MUTE = "静音"
    const val TV_UNMUTE = "取消静音"
    const val TV_FULLSCREEN = "全屏"
    const val TV_EXIT_FULLSCREEN = "退出全屏"
    




    const val TV_KEY_HINT = "方向键选台 · OK 确认 · 频道±切台 · 音量键＝电视音量\n" +
        "全屏时：左右＝时移 ±10 秒、上下＝换台、OK 唤出控制条（4 秒自动收起）"
    
    const val TV_IPTV_NOTE = "· 自定义 IPTV 源：请在手机版 / 桌面版编辑（TV 上不便输入）"
    
    const val ABOUT_EDITION_TV = "TV 版 · com.rickyone.palmtv"
    
    const val TV_EPG_HINT = "上下滚动 · OK 回看已播节目 · 返回 关闭（带「回看」标的才可回看）"

    
    const val DISC_TITLE = "内容来源与免责声明"
    const val DISC_AGREE = "我已阅读并同意"
    const val DISC_REFUSE = "不同意并退出"
    const val DISC_AGREED_NOTE = "以上为当前生效的声明内容"
    const val DISC_FIRST_NOTE = "继续使用即表示您已阅读并同意以上说明"

    
    val DISC_TEXT = """
        1. 本应用为纯播放器客户端，自身不提供、不存储、不制作任何音视频内容。

        2. 所有频道的播放地址（直播流）与台标图片均来自互联网公开渠道，包括 GitHub、Gitee 等开源项目以及各地电视台公开发布的直播地址，仅用于网络流媒体播放技术的演示与个人学习。

        3. 音视频内容的著作权、播出权及解释权归原电视台或相应权利人所有；本应用不对其合法性、准确性、完整性与可用性作任何担保。

        4. 若权利人认为本应用展示或播放的内容侵犯其合法权益，请通过下方联系方式告知我们，核实后将及时移除相关来源。

        5. 请勿将本应用用于商业用途或二次分发；使用者应自行确保其使用行为符合所在地区法律法规。
    """.trimIndent()
}
