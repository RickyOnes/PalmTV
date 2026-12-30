
import { http } from '@kit.NetworkKit';
import { SelfCKey, YSP_GUID, YSP_PLATFORM, YSP_CKEY_VER } from './SelfCKey';
import { Sm4C } from './Sm4C';
import { Log } from './Log';


const HOST: string = 'https://liveinfo.ysp.cctv.cn/';


const UA: string = 'qqlive';


const SPVCODE: string =
  'MSgzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MHwzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MCk7' +
  'MigzMDoxNDQwLDYwOjEwODAsOTA6NzIwLDEyMDo3MjB8MzA6MTQ0MCw2MDoxMDgwLDkwOjcyMCwxMjA6NzIwKQ==';


const ESTID: string = 'zg+Ym3rNTnD6DWvhotJfotqgIWJ4Ihv5ouS3Ht1hDVeVyxYbTsD6Htm5HtDjIhAjHai=';







const LIVE_SHIFT_SEC: number = 10;


const MAX_ATTEMPTS: number = 3;


const REQ_MIN_GAP_MS: number = 900;


const PL_PROBE_TIMEOUT_MS: number = 6000;


export const ENC_CHANNEL_ERR: string = '加密频道（暂不支持）';


export interface YspPlayInfo {
  
  url: string;
  
  guid: string;
  
  cnlid: string;
  
  defn: string;
  
  playbackStart: number;
  
  playback: number;
  
  playlist: string;
}

let lastReqAt: number = 0;
let lastErr: string = '';
let lastIret: number = 0;


export function lastResolveError(): string {
  return lastErr;
}


export function lastIretcode(): number {
  return lastIret;
}



let sharedHttp: http.HttpRequest | null = null;

function httpOf(): http.HttpRequest {
  if (sharedHttp === null) {
    sharedHttp = http.createHttp();
  }
  return sharedHttp;
}


async function getText(url: string, headers: Record<string, string>, timeoutMs: number): Promise<string> {
  const resp = await httpOf().request(url, {
    method: http.RequestMethod.GET,
    header: headers,
    expectDataType: http.HttpDataType.STRING,
    connectTimeout: timeoutMs,
    readTimeout: timeoutMs
  });
  if (resp.responseCode < 200 || resp.responseCode >= 300) {
    throw new Error(`HTTP ${resp.responseCode}`);
  }
  const r = resp.result;
  return typeof r === 'string' ? r as string : '';
}

function cdnHeaders(guid: string): Record<string, string> {
  const h: Record<string, string> = {
    'User-Agent': UA,
    'UID': guid,
    'Accept': '*/*'
  };
  return h;
}





async function probePlaylist(url: string, guid: string): Promise<string> {
  try {
    const text: string = await getText(url, cdnHeaders(guid), PL_PROBE_TIMEOUT_MS);
    if (text.indexOf('#EXTM3U') < 0) {
      Log.w(`[YspLive] 自检：清单不含 #EXTM3U ⇒ 判不可用 ${url.substring(0, 100)}…`);
      return '';
    }

    if (text.indexOf('METHOD=SM4-CBC') >= 0) {
      if (!Sm4C.available()) {
        Log.e('[YspLive] 该台是 ChinaDRM( sm4c ) 加密台，但 native sm4c 不可用 ⇒ 判为不可播');
        lastErr = ENC_CHANNEL_ERR;
        return '';
      }
      Log.i('[YspLive] 该台是 ChinaDRM( sm4c ) 加密台 ⇒ 由本地代理 sm4c 解密');
    }
    const segs: number = text.split('\n').filter((l: string) => l.length > 0 && !l.startsWith('#')).length;
    if (segs === 0) {
      Log.w(`[YspLive] 自检：清单没有分片（该台此刻可能没信号）`);
      return '';
    }
    Log.i(`[YspLive] 自检通过：清单 ${text.length}B / 分片 ${segs} 条`);
    return text;
  } catch (e) {
    Log.w(`[YspLive] 自检拉清单失败: ${(e as Error).message}`);
    return '';
  }
}



function genFlowId(): string {
  const s: string = 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c: string): string => {
    const r: number = Math.floor(Math.random() * 16);
    const v: number = c === 'x' ? r : ((r & 0x3) | 0x8);
    return v.toString(16);
  });
  return `${s}${Date.now()}_${YSP_PLATFORM}`;
}


const BASE: string[][] = [
  ['spacode', '23'], ['app_version', '305030'], ['spwm', '2'], ['hevclv', '26'],
  ['platform', YSP_PLATFORM], ['sdtfrom', 'v5028'], ['stream', '3'],
  ['sphttps', '0'], ['spdynamicrange', '1'], ['refer_pageId', 'page_tv_500102'],
  ['wxopenid', ''], ['spdemuxer', '14'], ['spvcode', SPVCODE], ['sphdrfps', '60'],
  ['qq', ''], ['defnsrc', '3'], ['estid', ESTID],
  ['appVer', YSP_CKEY_VER], ['defn', 'auto'], ['encryptVer', '4.2'],
  ['spdrm', '2'], ['pageId', 'page_tv_500102'], ['newnettype', '1'],
  ['spflvaudio', '1'], ['adjust', '1'], ['vip_status', '0'], ['spflv', '1'],
  ['uhd_flag', '4'], ['cmd', '2'], ['otype', 'json'], ['caplv', '1']
];







async function resolveOnce(cnlid: string, livepid: string, playbackTime: number,
  endTime: number): Promise<YspPlayInfo | null> {
  
  lastIret = 0;
  const nowSec: number = Math.floor(Date.now() / 1000);
  
  const ck: string = SelfCKey.gen(nowSec, cnlid, YSP_GUID);
  if (ck.length === 0) {
    lastErr = 'cKey 生成失败';
    return null;
  }

  const parts: string[] = [];
  const add = (k: string, v: string): void => {
    parts.push(`${encodeURIComponent(k)}=${encodeURIComponent(v)}`);
  };
  for (const kv of BASE) {
    add(kv[0], kv[1]);
  }
  
  add('cKey', ck);
  add('fntick', String(nowSec));
  add('guid', YSP_GUID);
  add('cnlid', cnlid);
  add('livepid', livepid);
  add('randnum', Math.random().toFixed(16));
  add('flowid', genFlowId());
  if (playbackTime > 0) {
    add('playbacktime', String(playbackTime));
  }
  const url: string = HOST + '?' + parts.join('&');

  let text: string = '';
  try {
    text = await getText(url, cdnHeaders(YSP_GUID), 12000);
  } catch (e) {
    lastErr = `取流请求失败: ${(e as Error).message}`;
    Log.w(`[YspLive] 请求异常 cnlid=${cnlid} pb=${playbackTime}: ${lastErr}`);
    return null;
  }

  try {
    const o = JSON.parse(text) as Record<string, Object>;
    
    const codeRaw: Object | undefined = o['iretcode'];
    const code: number = typeof codeRaw === 'number' ? codeRaw as number
      : (typeof codeRaw === 'string' ? Number(codeRaw as string) : -1);
    const detRaw: Object | undefined = o['iretdetailcode'];
    const detail: number = typeof detRaw === 'number' ? detRaw as number
      : (typeof detRaw === 'string' ? Number(detRaw as string) : 0);
    lastIret = Number.isFinite(code) ? code : -1;
    
    const data: Record<string, Object> =
      (o['data'] !== undefined && o['data'] !== null && typeof o['data'] === 'object')
        ? o['data'] as Record<string, Object> : o;
    let play: string = typeof data['playurl'] === 'string' ? data['playurl'] as string : '';
    if (play.length === 0 && typeof o['playurl'] === 'string') {
      play = o['playurl'] as string;
    }
    play = play.replace(/\\u0026/g, '&');
    const defn: string = typeof data['defn'] === 'string' ? data['defn'] as string
      : (typeof o['defn'] === 'string' ? o['defn'] as string : '');
    let pbStart: number = 0;
    const pbObj = o['playback'];
    if (pbObj !== undefined && pbObj !== null && typeof pbObj === 'object') {
      const pbn: Object | undefined = (pbObj as Record<string, Object>)['playbackstart'];
      if (typeof pbn === 'number') {
        pbStart = pbn as number;
      }
    }

    if (code !== 0 || play.length === 0) {
      const errinfo: string = typeof o['errinfo'] === 'string' ? (o['errinfo'] as string).trim() : '';
      lastErr = errinfo.length > 0 ? errinfo : `取流失败（iretcode=${code}）`;
      Log.w(`[YspLive] 取流失败 iretcode=${code} detail=${detail} cnlid=${cnlid} pb=${playbackTime} ` +
        `body=${text.substring(0, 320)}`);
      return null;
    }

    
    if (playbackTime > 0 && endTime > playbackTime + 5 && play.indexOf('endtime=') < 0) {
      play = play + (play.indexOf('?') >= 0 ? '&' : '?') + 'endtime=' + endTime;
    }

    Log.i(`[YspLive] 取流 OK defn=${defn} pb=${playbackTime} start=${pbStart} ` +
      `url=${play.substring(0, 110)}`);
    return {
      url: play,
      guid: YSP_GUID,
      cnlid: cnlid,
      defn: defn,
      playbackStart: pbStart,
      playback: playbackTime,
      playlist: ''
    } as YspPlayInfo;
  } catch (e) {
    lastErr = `响应解析失败: ${(e as Error).message}`;
    Log.w(`[YspLive] 解析失败: ${lastErr} body=${text.substring(0, 240)}`);
    return null;
  }
}


async function resolveWithRetry(cnlid: string, livepid: string, playbackTime: number,
  endTime: number, attempt: number): Promise<YspPlayInfo | null> {
  if (attempt === 0) {
    const gap: number = REQ_MIN_GAP_MS - (Date.now() - lastReqAt);
    if (gap > 0) {
      await new Promise<void>((ok: () => void) => { setTimeout(() => { ok(); }, gap); });
    }
  }
  lastReqAt = Date.now();
  const r: YspPlayInfo | null = await resolveOnce(cnlid, livepid, playbackTime, endTime);
  if (r !== null) {
    return r;
  }
  
  if ((lastIret === 32 || lastIret === 12) && attempt + 1 < MAX_ATTEMPTS) {
    await new Promise<void>((ok: () => void) => { setTimeout(() => { ok(); }, 250); });
    Log.i(`[YspLive] iretcode=${lastIret} ⇒ 第 ${attempt + 2}/${MAX_ATTEMPTS} 次尝试`);
    return resolveWithRetry(cnlid, livepid, playbackTime, endTime, attempt + 1);
  }
  return null;
}










export async function resolveFrom(cnlid: string, livepid: string, playbackTime: number,
  endTime: number): Promise<YspPlayInfo | null> {
  lastErr = '';
  lastIret = 0;
  const r: YspPlayInfo | null = await resolveWithRetry(cnlid, livepid, playbackTime, endTime, 0);
  if (r === null) {
    return null;
  }
  const pl: string = await probePlaylist(r.url, r.guid);
  if (pl.length === 0) {
    if (lastErr.indexOf('加密频道') < 0) {
      lastErr = '回看地址不可用（CDN 拒绝）';
    }
    return null;
  }
  r.playlist = pl;
  return r;
}








export async function resolveLive(cnlid: string, livepid: string): Promise<YspPlayInfo | null> {
  lastErr = '';
  lastIret = 0;

  let r: YspPlayInfo | null = await resolveWithRetry(cnlid, livepid, 0, 0, 0);
  if (r !== null) {
    const pl: string = await probePlaylist(r.url, r.guid);
    if (pl.length > 0) {
      r.playlist = pl;
      return r;
    }
    
    if (lastErr.indexOf('加密频道') >= 0) {
      return null;
    }
    Log.w(`[YspLive] 真直播地址不可播 ⇒ 退时移 ${LIVE_SHIFT_SEC}s`);
  } else {
    Log.w(`[YspLive] 真直播取流失败（${lastErr}）⇒ 退时移 ${LIVE_SHIFT_SEC}s`);
  }

  const liveReason: string = lastErr;
  const pb: number = Math.floor(Date.now() / 1000) - LIVE_SHIFT_SEC;
  r = await resolveWithRetry(cnlid, livepid, pb, 0, 0);
  if (r === null) {
    
    lastErr = liveReason.length > 0 ? liveReason : lastErr;
    return null;
  }
  const pl2: string = await probePlaylist(r.url, r.guid);
  if (pl2.length === 0) {
    if (lastErr.indexOf('加密频道') < 0) {
      lastErr = '播放地址不可用（CDN 拒绝）';
    }
    return null;
  }
  r.playlist = pl2;
  return r;
}





export function warmDns(): void {
  const urls: string[] = [
    'https://liveinfo.palmtv.cn/robots.txt',
  ];
  for (const u of urls) {
    getText(u, { 'User-Agent': 'Mozilla/5.0', 'Accept': '*/*' }, 4000)
      .then(() => {})
      .catch(() => {});
  }
  Log.i(`[YspLive] warmDns 已发 ${urls.length} 个`);
}


const warmedHosts: Set<string> = new Set<string>();

export function warmHostOf(url: string): void {
  const i: number = url.indexOf('://');
  if (i < 0) {
    return;
  }
  const j: number = url.indexOf('/', i + 3);
  const origin: string = j < 0 ? url : url.substring(0, j);
  if (origin.length === 0 || warmedHosts.has(origin)) {
    return;
  }
  warmedHosts.add(origin);
  getText(origin + '/robots.txt', { 'User-Agent': 'Mozilla/5.0', 'Accept': '*/*' }, 4000)
    .then(() => { Log.i(`[YspLive] 主机预热完成 ${origin}`); })
    .catch(() => {
      warmedHosts.delete(origin);   
    });
}
