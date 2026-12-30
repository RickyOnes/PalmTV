package com.rickyone.palmtv.data












data class Channel(
    val id: String,
    val name: String,
    val pid: String,
    val cnlId: String,
    val group: Group,
    val src: Src = Src.YSP,
    
    val streamId: String = ""
) {
    enum class Group { CCTV, SATELLITE, LOCAL }
    enum class Src { YSP, JSTV, IPTV }

    val isJstv: Boolean get() = src == Src.JSTV
    












    val needsCmg: Boolean get() = id in CMG_IDS
    val isIptv: Boolean get() = src == Src.IPTV
    
    val isLocalDirect: Boolean get() = isJstv || isIptv

    
    val logoNames: List<String> get() = listOf(id, name)
}
















val CMG_IDS: Set<String> = setOf(
    "cctv4k", "cctv11", "cctv12", "cctv14",
    "cctv15", "cctv16", "cctv16k", "cctv17"
)

object Channels {

    val all: List<Channel> = listOf(
        
        Channel("cctv1", "CCTV-1 综合", "600001859", "2024078203", Channel.Group.CCTV),
        Channel("cctv2", "CCTV-2 财经", "600001800", "2024075403", Channel.Group.CCTV),
        Channel("cctv3", "CCTV-3 综艺", "600001801", "2024068503", Channel.Group.CCTV),
        Channel("cctv4", "CCTV-4 中文国际", "600001814", "2029797103", Channel.Group.CCTV),
        Channel("cctv5", "CCTV-5 体育", "600001818", "2024078403", Channel.Group.CCTV),
        Channel("cctv5p", "CCTV-5+ 赛事", "600001817", "2024078003", Channel.Group.CCTV),
        Channel("cctv6", "CCTV-6 电影", "600108442", "2013693901", Channel.Group.CCTV),
        Channel("cctv7", "CCTV-7 军事", "600004092", "2024072003", Channel.Group.CCTV),
        Channel("cctv8", "CCTV-8 电视剧", "600001803", "2029793003", Channel.Group.CCTV),
        Channel("cctv9", "CCTV-9 纪录", "600004078", "2024078603", Channel.Group.CCTV),
        Channel("cctv10", "CCTV-10 科教", "600001805", "2024078703", Channel.Group.CCTV),
        Channel("cctv11", "CCTV-11 戏曲", "600001806", "2027248703", Channel.Group.CCTV),
        Channel("cctv12", "CCTV-12 社会与法", "600001807", "2027248803", Channel.Group.CCTV),
        Channel("cctv13", "CCTV-13 新闻", "600001811", "2029797203", Channel.Group.CCTV),
        Channel("cctv14", "CCTV-14 少儿", "600001809", "2027248903", Channel.Group.CCTV),
        Channel("cctv15", "CCTV-15 音乐", "600001815", "2027249003", Channel.Group.CCTV),
        Channel("cctv16", "CCTV-16 奥林匹克", "600098637", "2027249103", Channel.Group.CCTV),
        Channel("cctv16k", "CCTV-16(4K)", "600099502", "2027249303", Channel.Group.CCTV),
        Channel("cctv17", "CCTV-17 农业", "600001810", "2027249403", Channel.Group.CCTV),
        Channel("cctv4k", "CCTV-4K 超高清", "600002264", "2029810303", Channel.Group.CCTV),
        Channel("cctv8k", "CCTV-8K", "600156816", "2026774121", Channel.Group.CCTV),
        Channel("cetv1", "中国教育1台", "600171827", "2022823801", Channel.Group.CCTV),
        Channel("cgne", "CGN英文台", "600014550", "2024181703", Channel.Group.CCTV),

        
        Channel("jsws", "江苏卫视", "600002521", "2024171103", Channel.Group.SATELLITE),
        Channel("hnws", "湖南卫视", "600002475", "2024054803", Channel.Group.SATELLITE),
        Channel("zjws", "浙江卫视", "600002520", "2024054703", Channel.Group.SATELLITE),
        Channel("bjws", "北京卫视", "600002309", "2024052703", Channel.Group.SATELLITE),
        Channel("dfws", "东方卫视", "600002483", "2024054503", Channel.Group.SATELLITE),
        Channel("henws", "河南卫视", "600002525", "2029797303", Channel.Group.SATELLITE),
        Channel("hebws", "河北卫视", "600002493", "2024171503", Channel.Group.SATELLITE),
        Channel("ahws", "安徽卫视", "600002532", "2024171403", Channel.Group.SATELLITE),
        Channel("tjws", "天津卫视", "600152137", "2019927003", Channel.Group.SATELLITE),
        Channel("sdws", "山东卫视", "600002513", "2029787903", Channel.Group.SATELLITE),
        Channel("sxws", "山西卫视", "600190407", "2025560803", Channel.Group.SATELLITE),
        Channel("dnws", "东南卫视", "600002484", "2024061503", Channel.Group.SATELLITE),
        Channel("hbws", "湖北卫视", "600002508", "2024171203", Channel.Group.SATELLITE),
        Channel("jxws", "江西卫视", "600002503", "2024061703", Channel.Group.SATELLITE),
        Channel("shxws", "陕西卫视", "600190400", "2029795103", Channel.Group.SATELLITE),
        Channel("lnws", "辽宁卫视", "600002505", "2024171303", Channel.Group.SATELLITE),
        Channel("jlws", "吉林卫视", "600190405", "2025561503", Channel.Group.SATELLITE),
        Channel("hebs", "黑龙江卫视", "600002498", "2029797003", Channel.Group.SATELLITE),
        Channel("ynws", "云南卫视", "600190402", "2025561303", Channel.Group.SATELLITE),
        Channel("gzws", "贵州卫视", "600002490", "2024061603", Channel.Group.SATELLITE),
        Channel("scws", "四川卫视", "600002516", "2024061403", Channel.Group.SATELLITE),
        Channel("cqws", "重庆卫视", "600002531", "2024061103", Channel.Group.SATELLITE),
        Channel("hainanws", "海南卫视", "600002506", "2024055603", Channel.Group.SATELLITE),
        Channel("gdws", "广东卫视", "600002485", "2024060903", Channel.Group.SATELLITE),
        Channel("gxws", "广西卫视", "600002509", "2024060703", Channel.Group.SATELLITE),
        Channel("szws", "深圳卫视", "600002481", "2024061303", Channel.Group.SATELLITE),
        Channel("nmgws", "内蒙古卫视", "600190401", "2025561203", Channel.Group.SATELLITE),
        Channel("gansuws", "甘肃卫视", "600190408", "2025561703", Channel.Group.SATELLITE),
        Channel("qhws", "青海卫视", "600190406", "2025559103", Channel.Group.SATELLITE),
        Channel("xzws", "西藏卫视", "600190403", "2025558003", Channel.Group.SATELLITE),
        Channel("xinjiangws", "新疆卫视", "600152138", "2019927403", Channel.Group.SATELLITE),
        Channel("ningxiaws", "宁夏卫视", "600190737", "2025608503", Channel.Group.SATELLITE),

        
        
        Channel("jsws4kpro", "江苏卫视4K", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsws4kpro"),
        Channel("jszypro", "江苏综艺", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jszypro"),
        Channel("jsyspro", "江苏影视", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsyspro"),
        Channel("jscspro", "江苏城市", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jscspro"),
        Channel("jsxwpro", "江苏新闻", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsxwpro"),
        Channel("jsjypro", "江苏教育", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsjypro"),
        Channel("jsxxpro", "江苏休闲", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsxxpro"),
        Channel("jsgjpro", "江苏国际", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "jsgjpro"),
        Channel("ymktpro", "优漫卡通", "", "", Channel.Group.LOCAL, Channel.Src.JSTV, "ymktpro"),

        
        
        Channel("iptv-0", "广州电视", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://tencentplaybusiness.gztv.com/live/zonghes.m3u8"),
        Channel("iptv-7", "广州新闻", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://tencentplay.gztv.com/live/nanguodushi.m3u8?txSecret=550af55c0ea34ce492748481415b6dfa&txTime=1903e7b17de"),
        Channel("iptv-1", "哈尔滨电影", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://stream.hrbtv.net/yspd/playlist.m3u8"),
        Channel("iptv-2", "哈尔滨综合", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://stream.hrbtv.net/xwzh/playlist.m3u8?_upt=ef41dd531755913594"),
        Channel("iptv-3", "吉林都市", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/7e8474e6daea44ccaa5aa2300191439e/index.m3u8"),
        Channel("iptv-4", "吉林乡村", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/3ffc4824dce54b92be185555923ce382/index.m3u8"),
        Channel("iptv-5", "吉林生活", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/0a76740c72b74fabae611845aa21e06a/index.m3u8"),
        Channel("iptv-6", "吉林影视", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/906341e6f19b4c4bacdc89941eb85d12/index.m3u8"),
        Channel("iptv-8", "农林卫视", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://124.116.183.146:9901/tsfile/live/1004_1.m3u8"),
        Channel("iptv-9", "山东教育", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://test1.live.sdetv.com.cn/live/dianshizhibo/playlist.m3u8"),
        Channel("iptv-10", "四平综合", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://stream2.jlntv.cn/sptv/sd/live.m3u8?_upt=f27750421743154598"),
        Channel("iptv-11", "通化新闻", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/43ea5771aa44421591f9dfd2b71f1b9b/index.m3u8"),
        Channel("iptv-12", "赤峰综合", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://play1-qk.nmtv.cn/live/1735546697341033.m3u8"),
        Channel("iptv-13", "香港卫视", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "https://hkstv.tv/api/m3u8-proxy?url=http%3A%2F%2Fwebcast.hkstv.tv%2Flivestream%2Fmutfysrq%2Fplaylist.m3u8"),
        Channel("iptv-14", "金鹰卡通", "", "", Channel.Group.LOCAL, Channel.Src.IPTV, "http://59.39.89.130:60901/tsfile/live/0125_25.m3u8?key=txiptv&playlive=1&authid=0")
    )

    
    fun byGroup(g: Channel.Group): List<Channel> = all.filter { it.group == g }

    fun byId(id: String): Channel? = all.firstOrNull { it.id == id }

    fun byName(name: String): Channel? = all.firstOrNull { it.name == name }

    



    val aspectOverrides: Map<String, Float> = mapOf(
        "哈尔滨电影" to 16f / 9f,
        "哈尔滨综合" to 16f / 9f,
        "农林卫视" to 16f / 9f
    )

    
    fun groupLabel(g: Channel.Group): String = when (g) {
        Channel.Group.CCTV -> "视"
        Channel.Group.SATELLITE -> "卫视"
        Channel.Group.LOCAL -> "地方"
    }
}
