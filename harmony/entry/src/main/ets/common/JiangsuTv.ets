
import palmtv from 'libpalmtv_napi.so';
import { Log } from './Log';


export const JSTV_ORIGIN: string = 'https://litchi-play-encrypted-site.jstv.com';


export const JSTV_REFERER: string = 'https://live.jstv.com/';


export const JSTV_USER_AGENT: string =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';


export interface JstvChannel {
  
  streamId: string;
  
  name: string;
  
  path: string;
}


export const JSTV_CHANNELS: JstvChannel[] = [
  { streamId: 'jsws4kpro', name: '江苏卫视4K', path: '/4klive/' },
  { streamId: 'jszypro',   name: '江苏综艺',   path: '/applive/' },
  { streamId: 'jsyspro',   name: '江苏影视',   path: '/applive/' },
  { streamId: 'jscspro',   name: '江苏城市',   path: '/applive/' },
  { streamId: 'jsxwpro',   name: '江苏新闻',   path: '/applive/' },
  { streamId: 'jsjypro',   name: '江苏教育',   path: '/applive/' },
  { streamId: 'jsxxpro',   name: '江苏休闲',   path: '/applive/' },
  { streamId: 'jsgjpro',   name: '江苏国际',   path: '/applive/' },
  { streamId: 'ymktpro',   name: '优漫卡通',   path: '/applive/' }
];


export function jstvFind(streamId: string): JstvChannel | undefined {
  for (const c of JSTV_CHANNELS) {
    if (c.streamId === streamId) {
      return c;
    }
  }
  return undefined;
}









export function jstvUpstreamUrl(ch: JstvChannel): string {
  const sec: number = Math.floor(Date.now() / 1000);
  

  try {
    const q: string = palmtv.jstvSignQuery(ch.streamId, sec);
    if (q.length === 0) {
      Log.e(`[Jstv] 签名失败 ${ch.streamId}: ${palmtv.jstvSignLastError()}`);
      return '';
    }
    return `${JSTV_ORIGIN}${ch.path}${ch.streamId}.m3u8?${q}`;
  } catch (e) {
    Log.e(`[Jstv] 调用 jstvSignQuery 异常（.so 是否已重新编译？）: ${(e as Error).message}`);
    return '';
  }
}


export function jstvHeaders(): Record<string, string> {
  const h: Record<string, string> = {
    'Referer': JSTV_REFERER,
    'User-Agent': JSTV_USER_AGENT,
    'Accept': '*/*'
  };
  return h;
}
