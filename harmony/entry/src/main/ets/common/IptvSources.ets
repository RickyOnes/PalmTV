
import { fileIo as fs } from '@kit.CoreFileKit';
import { common } from '@kit.AbilityKit';
import { Channels, CctvChannel } from './ChannelList';
import { Log } from './Log';


const USER_ID_PREFIX: string = 'user-iptv-';
const FILE_NAME: string = 'iptv-local.m3u';

export interface IptvEntry {
  name: string;
  url: string;
}


export function validateUrl(url: string): string | null {
  const u: string = url.trim();
  if (u.length === 0) {
    return '请填写播放地址。';
  }
  const lower: string = u.toLowerCase();
  if (lower.indexOf('http://') !== 0 && lower.indexOf('https://') !== 0) {
    return '播放地址需以 http:// 或 https:// 开头。';
  }
  return null;
}


export function nameOrHost(name: string, url: string): string {
  const n: string = name.trim();
  if (n.length > 0) {
    return n;
  }
  try {
    const noScheme: string = url.trim().replace(/^[a-zA-Z]+:\/\
    const host: string = noScheme.split('/')[0].split(':')[0];
    return host.length > 0 ? host : 'IPTV';
  } catch (e) {
    return 'IPTV';
  }
}


export function stripQuality(name: string): string {
  return name.replace(/\s*\(\d{3,4}[pP]\)\s*$/, '').trim();
}


export function parseM3u(text: string): IptvEntry[] {
  const out: IptvEntry[] = [];
  let pending: string = '';
  let hasPending: boolean = false;
  const lines: string[] = text.split('\n');
  for (let i = 0; i < lines.length; i++) {
    const line: string = lines[i].trim();
    if (line.length === 0) {
      continue;
    }
    const upper: string = line.toUpperCase();
    if (upper.indexOf('#EXTM3U') === 0) {
      continue;                                  
    }
    if (upper.indexOf('#EXTINF') === 0) {
      const comma: number = line.indexOf(',');
      pending = comma >= 0 ? line.substring(comma + 1).trim() : '';
      hasPending = true;
      continue;
    }
    if (line.indexOf('#') === 0) {
      continue;                                  
    }
    if (!hasPending) {
      continue;                                  
    }
    let nm: string = stripQuality(pending);
    if (nm.length === 0) {
      nm = 'IPTV';
    }
    out.push({ name: nm, url: line } as IptvEntry);
    hasPending = false;
  }
  return out;
}


export function toM3u(entries: IptvEntry[]): string {
  let s: string = '#EXTM3U\n';
  s += '# 掌上电视 自定义 IPTV 源（由「关于 → 技术说明 → 添加 / 编辑」维护；也可用文本编辑器直接改）\n';
  s += '# 格式：#EXTINF:-1,频道名  换行  http://.../xxx.m3u8\n';
  s += '# ⚠️ 内置的地方台不在本文件里，这里只放你自己加的源。\n';
  for (let i = 0; i < entries.length; i++) {
    s += '#EXTINF:-1,' + entries[i].name + '\n' + entries[i].url + '\n';
  }
  return s;
}


export function loadFile(ctx: common.Context): IptvEntry[] {
  const path: string = ctx.filesDir + '/' + FILE_NAME;
  try {
    if (!fs.accessSync(path)) {
      return [];
    }
    return parseM3u(fs.readTextSync(path));
  } catch (e) {
    Log.w('[iptv] 读自定义源文件失败: ' + (e as Error).message);
    return [];
  }
}


export function saveFile(ctx: common.Context, entries: IptvEntry[]): boolean {
  const path: string = ctx.filesDir + '/' + FILE_NAME;
  const tmp: string = path + '.tmp';
  try {
    if (entries.length === 0) {
      if (fs.accessSync(path)) {
        fs.unlinkSync(path);
      }
      return true;
    }
    const f = fs.openSync(tmp, fs.OpenMode.CREATE | fs.OpenMode.READ_WRITE | fs.OpenMode.TRUNC);
    fs.writeSync(f.fd, toM3u(entries));
    fs.closeSync(f);
    fs.renameSync(tmp, path);
    return true;
  } catch (e) {
    Log.w('[iptv] 写自定义源文件失败: ' + (e as Error).message);
    return false;
  }
}





export function mergeIntoChannels(entries: IptvEntry[]): number {
  for (let i = Channels.length - 1; i >= 0; i--) {
    if (Channels[i].id.indexOf(USER_ID_PREFIX) === 0) {
      Channels.splice(i, 1);
    }
  }
  const builtIn: string[] = [];
  for (let i = 0; i < Channels.length; i++) {
    const c: CctvChannel = Channels[i];
    if (c.src === 'iptv' && c.streamId !== undefined) {
      builtIn.push(c.streamId.toLowerCase());
    }
  }
  const seen: string[] = [];
  let n: number = 0;
  for (let i = 0; i < entries.length; i++) {
    const url: string = entries[i].url.trim();
    if (url.length === 0) {
      continue;
    }
    const key: string = url.toLowerCase();
    if (builtIn.indexOf(key) >= 0 || seen.indexOf(key) >= 0) {
      continue;                                  
    }
    seen.push(key);
    Channels.push({
      id: USER_ID_PREFIX + n,
      name: nameOrHost(entries[i].name, url),
      pid: '',
      cnlId: '',
      group: 'local',
      src: 'iptv',
      streamId: url
    } as CctvChannel);
    n++;
  }
  return n;
}


export function userChannelCount(): number {
  let n: number = 0;
  for (let i = 0; i < Channels.length; i++) {
    if (Channels[i].id.indexOf(USER_ID_PREFIX) === 0) {
      n++;
    }
  }
  return n;
}


export function filePath(ctx: common.Context): string {
  return ctx.filesDir + '/' + FILE_NAME;
}
