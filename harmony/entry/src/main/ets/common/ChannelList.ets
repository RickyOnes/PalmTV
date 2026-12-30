export interface CctvChannel {
  id: string;
  name: string;
  pid: string;
  cnlId: string;
  group: 'cctv' | 'satellite' | 'local';  

  src?: 'ysp' | 'jstv' | 'iptv';
  



  streamId?: string;
}


export function isJstvChannel(ch: CctvChannel): boolean {
  return ch.src === 'jstv';
}


export function isIptvChannel(ch: CctvChannel): boolean {
  return ch.src === 'iptv';
}


export function isLocalDirectChannel(ch: CctvChannel): boolean {
  return ch.src === 'jstv' || ch.src === 'iptv';
}

export const Channels: CctvChannel[] = [
  
  { id: 'cctv1', name: 'CCTV-1 综合', pid: '600001859', cnlId: '2024078203', group: 'cctv' },
  { id: 'cctv2', name: 'CCTV-2 财经', pid: '600001800', cnlId: '2024075403', group: 'cctv' },
  { id: 'cctv3', name: 'CCTV-3 综艺', pid: '600001801', cnlId: '2024068503', group: 'cctv' },
  { id: 'cctv4', name: 'CCTV-4 中文国际', pid: '600001814', cnlId: '2029797103', group: 'cctv' },
  { id: 'cctv5', name: 'CCTV-5 体育', pid: '600001818', cnlId: '2024078403', group: 'cctv' },
  { id: 'cctv5p', name: 'CCTV-5+ 赛事', pid: '600001817', cnlId: '2024078003', group: 'cctv' },
  { id: 'cctv6', name: 'CCTV-6 电影', pid: '600108442', cnlId: '2013693901', group: 'cctv' },
  { id: 'cctv7', name: 'CCTV-7 军事', pid: '600004092', cnlId: '2024072003', group: 'cctv' },
  { id: 'cctv8', name: 'CCTV-8 电视剧', pid: '600001803', cnlId: '2029793003', group: 'cctv' },
  { id: 'cctv9', name: 'CCTV-9 纪录', pid: '600004078', cnlId: '2024078603', group: 'cctv' },
  { id: 'cctv10', name: 'CCTV-10 科教', pid: '600001805', cnlId: '2024078703', group: 'cctv' },
  { id: 'cctv11', name: 'CCTV-11 戏曲', pid: '600001806', cnlId: '2027248703', group: 'cctv' },
  { id: 'cctv12', name: 'CCTV-12 社会与法', pid: '600001807', cnlId: '2027248803', group: 'cctv' },
  { id: 'cctv13', name: 'CCTV-13 新闻', pid: '600001811', cnlId: '2029797203', group: 'cctv' },
  { id: 'cctv14', name: 'CCTV-14 少儿', pid: '600001809', cnlId: '2027248903', group: 'cctv' },
  { id: 'cctv15', name: 'CCTV-15 音乐', pid: '600001815', cnlId: '2027249003', group: 'cctv' },
  { id: 'cctv16', name: 'CCTV-16 奥林匹克', pid: '600098637', cnlId: '2027249103', group: 'cctv' },
  { id: 'cctv16k', name: 'CCTV-16(4K)', pid: '600099502', cnlId: '2027249303', group: 'cctv' },
  { id: 'cctv17', name: 'CCTV-17 农业', pid: '600001810', cnlId: '2027249403', group: 'cctv' },
  { id: 'cctv4k', name: 'CCTV-4K 超高清', pid: '600002264', cnlId: '2029810303', group: 'cctv' },
  { id: 'cctv8k', name: 'CCTV-8K', pid: '600156816', cnlId: '2026774121', group: 'cctv' },
  { id: 'cetv1', name: '中国教育1台', pid: '600171827', cnlId: '2022823801', group: 'cctv' },
  { id: 'cgne', name: 'CGN英文台', pid: '600014550', cnlId: '2024181703', group: 'cctv' },
  
  { id: 'jsws', name: '江苏卫视', pid: '600002521', cnlId: '2024171103', group: 'satellite' },
  { id: 'hnws', name: '湖南卫视', pid: '600002475', cnlId: '2024054803', group: 'satellite' },
  { id: 'zjws', name: '浙江卫视', pid: '600002520', cnlId: '2024054703', group: 'satellite' },
  { id: 'bjws', name: '北京卫视', pid: '600002309', cnlId: '2024052703', group: 'satellite' },
  { id: 'dfws', name: '东方卫视', pid: '600002483', cnlId: '2024054503', group: 'satellite' },
  { id: 'henws', name: '河南卫视', pid: '600002525', cnlId: '2029797303', group: 'satellite' },
  { id: 'hebws', name: '河北卫视', pid: '600002493', cnlId: '2024171503', group: 'satellite' },
  { id: 'ahws', name: '安徽卫视', pid: '600002532', cnlId: '2024171403', group: 'satellite' },
  { id: 'tjws', name: '天津卫视', pid: '600152137', cnlId: '2019927003', group: 'satellite' },
  { id: 'sdws', name: '山东卫视', pid: '600002513', cnlId: '2029787903', group: 'satellite' },
  { id: 'sxws', name: '山西卫视', pid: '600190407', cnlId: '2025560803', group: 'satellite' },
  { id: 'dnws', name: '东南卫视', pid: '600002484', cnlId: '2024061503', group: 'satellite' },
  { id: 'hbws', name: '湖北卫视', pid: '600002508', cnlId: '2024171203', group: 'satellite' },
  { id: 'jxws', name: '江西卫视', pid: '600002503', cnlId: '2024061703', group: 'satellite' },
  { id: 'shxws', name: '陕西卫视', pid: '600190400', cnlId: '2029795103', group: 'satellite' },
  { id: 'lnws', name: '辽宁卫视', pid: '600002505', cnlId: '2024171303', group: 'satellite' },
  { id: 'jlws', name: '吉林卫视', pid: '600190405', cnlId: '2025561503', group: 'satellite' },
  { id: 'hebs', name: '黑龙江卫视', pid: '600002498', cnlId: '2029797003', group: 'satellite' },
  { id: 'ynws', name: '云南卫视', pid: '600190402', cnlId: '2025561303', group: 'satellite' },
  { id: 'gzws', name: '贵州卫视', pid: '600002490', cnlId: '2024061603', group: 'satellite' },
  { id: 'scws', name: '四川卫视', pid: '600002516', cnlId: '2024061403', group: 'satellite' },
  { id: 'cqws', name: '重庆卫视', pid: '600002531', cnlId: '2024061103', group: 'satellite' },
  { id: 'hainanws', name: '海南卫视', pid: '600002506', cnlId: '2024055603', group: 'satellite' },
  { id: 'gdws', name: '广东卫视', pid: '600002485', cnlId: '2024060903', group: 'satellite' },
  { id: 'gxws', name: '广西卫视', pid: '600002509', cnlId: '2024060703', group: 'satellite' },
  { id: 'szws', name: '深圳卫视', pid: '600002481', cnlId: '2024061303', group: 'satellite' },
  { id: 'nmgws', name: '内蒙古卫视', pid: '600190401', cnlId: '2025561203', group: 'satellite' },
  { id: 'gansuws', name: '甘肃卫视', pid: '600190408', cnlId: '2025561703', group: 'satellite' },
  { id: 'qhws', name: '青海卫视', pid: '600190406', cnlId: '2025559103', group: 'satellite' },
  { id: 'xzws', name: '西藏卫视', pid: '600190403', cnlId: '2025558003', group: 'satellite' },
  { id: 'xinjiangws', name: '新疆卫视', pid: '600152138', cnlId: '2019927403', group: 'satellite' },
  { id: 'ningxiaws', name: '宁夏卫视', pid: '600190737', cnlId: '2025608503', group: 'satellite' },

  { id: 'jsws4kpro', name: '江苏卫视4K', pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsws4kpro' },
  { id: 'jszypro',   name: '江苏综艺',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jszypro' },
  { id: 'jsyspro',   name: '江苏影视',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsyspro' },
  { id: 'jscspro',   name: '江苏城市',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jscspro' },
  { id: 'jsxwpro',   name: '江苏新闻',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsxwpro' },
  { id: 'jsjypro',   name: '江苏教育',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsjypro' },
  { id: 'jsxxpro',   name: '江苏休闲',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsxxpro' },
  { id: 'jsgjpro',   name: '江苏国际',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'jsgjpro' },
  { id: 'ymktpro',   name: '优漫卡通',   pid: '', cnlId: '', group: 'local', src: 'jstv', streamId: 'ymktpro' },

  { id: 'iptv-0',  name: '广州电视',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://tencentplaybusiness.gztv.com/live/zonghes.m3u8' },
  { id: 'iptv-7',  name: '广州新闻',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://tencentplay.gztv.com/live/nanguodushi.m3u8?txSecret=550af55c0ea34ce492748481415b6dfa&txTime=1903e7b17de' },
  { id: 'iptv-1',  name: '哈尔滨电影', pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://stream.hrbtv.net/yspd/playlist.m3u8' },
  { id: 'iptv-2',  name: '哈尔滨综合', pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://stream.hrbtv.net/xwzh/playlist.m3u8?_upt=ef41dd531755913594' },
  { id: 'iptv-3',  name: '吉林都市',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/7e8474e6daea44ccaa5aa2300191439e/index.m3u8' },
  { id: 'iptv-4',  name: '吉林乡村',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/3ffc4824dce54b92be185555923ce382/index.m3u8' },
  { id: 'iptv-5',  name: '吉林生活',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/0a76740c72b74fabae611845aa21e06a/index.m3u8' },
  { id: 'iptv-6',  name: '吉林影视',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/906341e6f19b4c4bacdc89941eb85d12/index.m3u8' },
  { id: 'iptv-8',  name: '农林卫视',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://124.116.183.146:9901/tsfile/live/1004_1.m3u8' },
  { id: 'iptv-9',  name: '山东教育',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://test1.live.sdetv.com.cn/live/dianshizhibo/playlist.m3u8' },
  { id: 'iptv-10', name: '四平综合',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://stream2.jlntv.cn/sptv/sd/live.m3u8?_upt=f27750421743154598' },
  { id: 'iptv-11', name: '通化新闻',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/43ea5771aa44421591f9dfd2b71f1b9b/index.m3u8' },
  { id: 'iptv-12', name: '赤峰综合',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://play1-qk.nmtv.cn/live/1735546697341033.m3u8' },
  { id: 'iptv-13', name: '香港卫视',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'https://hkstv.tv/api/m3u8-proxy?url=http%3A%2F%2Fwebcast.hkstv.tv%2Flivestream%2Fmutfysrq%2Fplaylist.m3u8' },
  { id: 'iptv-14', name: '金鹰卡通',  pid: '', cnlId: '', group: 'local', src: 'iptv', streamId: 'http://59.39.89.130:60901/tsfile/live/0125_25.m3u8?key=txiptv&playlive=1&authid=0' },

  
  
];


export function channelsByGroup(g: 'cctv' | 'satellite' | 'local'): CctvChannel[] {
  return Channels.filter((c) => c.group === g);
}

const CHANNEL_ICONS: Record<string, string> = {
  
  'cctv1': 'l03',
  'cctv2': 'l13',
  'cctv3': 'l14',
  'cctv4': 'l15',
  'cctv5': 'l17',
  'cctv5p': 'l18',
  'cctv6': 'l19',
  'cctv7': 'l20',
  'cctv8': 'l21',
  'cctv9': 'l23',
  'cctv10': 'l04',
  'cctv11': 'l05',
  'cctv12': 'l06',
  'cctv13': 'l07',
  'cctv14': 'l08',
  'cctv15': 'l09',
  'cctv16': 'l10',
  'cctv16k': 'l11',
  'cctv17': 'l12',
  'cctv4k': 'l16',
  'cctv8k': 'l22',
  'cetv1': 'l24',
  'cgne': 'l00',
  
  'jsws': 'l38',
  'hnws': 'l37',
  'zjws': 'l54',
  'bjws': 'l02',
  'dfws': 'l26',
  'szws': 'l48',
  'ahws': 'l01',
  'gdws': 'l29',
  'tjws': 'l50',
  'hbws': 'l36',
  'sdws': 'l46',
  'dnws': 'l27',
  'hebs': 'l34',
  'lnws': 'l41',
  'sxws': 'l47',
  'jxws': 'l39',
  'jlws': 'l40',
  'shxws': 'l45',
  'ynws': 'l53',
  'scws': 'l49',
  'gxws': 'l30',
  'gzws': 'l31',
  'hebws': 'l33',
  'hainanws': 'l32',
  'cqws': 'l25',
  'henws': 'l35',
  'gansuws': 'l28',
  'qhws': 'l44',
  'xzws': 'l52',
  'xinjiangws': 'l51',
  'ningxiaws': 'l43',
  'nmgws': 'l42',
  

  'jsws4kpro': 'l58',
  'jszypro': 'l62',
  'jsyspro': 'l61',
  'jscspro': 'l55',
  'jsxwpro': 'l59',
  'jsjypro': 'l57',
  'jsxxpro': 'l60',
  'jsgjpro': 'l56',
  'ymktpro': 'l63',

  'iptv-0': 'l64',
  'iptv-1': 'l65',
  'iptv-2': 'l66',
  'iptv-3': 'l67',
  'iptv-4': 'l68',
  'iptv-5': 'l69',
  'iptv-6': 'l70',
  'iptv-7': 'l71',
  'iptv-8': 'l72',
  'iptv-9': 'l73',
  'iptv-10': 'l74',
  'iptv-11': 'l75',
  'iptv-12': 'l76',
  'iptv-13': 'l77',
  'iptv-14': 'l78'
};



export function channelIcon(id: string): string {
  return CHANNEL_ICONS[id] ?? '';
}


export const ASPECT_OVERRIDES: Record<string, number> = {
  '哈尔滨电影': 16 / 9,
  '哈尔滨综合': 16 / 9,
  '农林卫视': 16 /9
};
