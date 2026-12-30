





import { socket } from '@kit.NetworkKit';
import { util } from '@kit.ArkTS';
import { BusinessError } from '@kit.BasicServicesKit';
import { fetchRemoteWith } from './CctvHttp';
import { JstvChannel, jstvFind, jstvHeaders, jstvUpstreamUrl } from './JiangsuTv';
import { Sm4C } from './Sm4C';
import { Log } from './Log';

const TS_MIME = 'video/mp2t';
const M3U8_MIME = 'application/vnd.apple.mpegurl';


export interface SegStat {
  
  total: number;
  
  cacheHits: number;
  
  failed: number;
}

interface PlCacheEntry {
  body: string;
  at: number;
  
  ttl: number;
}

interface SegCacheEntry {
  data: Uint8Array;
  at: number;
}

export class LocalProxyServer {
  private static readonly PORT: number = 18899;
  private server: socket.TCPSocketServer | null = null;
  private stat: SegStat = { total: 0, cacheHits: 0, failed: 0 };

  
  private plCache: Map<string, PlCacheEntry> = new Map();
  
  private segCache: Map<string, SegCacheEntry> = new Map();
  private segOrder: string[] = [];
  private segCacheBytes: number = 0;

  private static readonly SEG_CACHE_MAX: number = 12;
  private static readonly SEG_TTL_MS: number = 120000;
  
  private static readonly SEG_CACHE_BYTES_MAX: number = 32 * 1024 * 1024;
  
  private static readonly YSP_PL_TTL_MS: number = 4000;
  
  private static readonly VOD_PL_TTL_MS: number = 30000;
  




  private static readonly STRIP_NONSTD_KEY: boolean = true;
  
  private static readonly JSTV_PL_TTL_MS: number = 2500;
  
  private static readonly PREWARM_SEGS: number = 2;
  
  private static readonly PREWARM_SAME_KEY_MS: number = 12000;

  
  private plInflight: Map<string, Promise<string>> = new Map();
  
  private segInflight: Map<string, Promise<Uint8Array | null>> = new Map();
  
  private jstvPlInflight: Map<string, Promise<string | null>> = new Map();
  
  private prewarmGen: number = 0;
  private prewarmKey: string = '';
  private prewarmKeyAt: number = 0;
  
  private playerAsked: Set<string> = new Set<string>();
  
  private suspended: boolean = false;

  



  async start(): Promise<void> {
    if (this.server) {
      return;
    }
    let lastErr: string = '';
    let srv: socket.TCPSocketServer | null = null;
    for (let attempt = 1; attempt <= 3; attempt++) {
      try {
        srv = socket.constructTCPSocketServerInstance();
        srv.on('connect', (client: socket.TCPSocketConnection) => {
          this.handle(client);
        });
        srv.on('error', (err: BusinessError) => {
          Log.e(`[LocalProxy] server error: ${err.message} ⇒ 标记为未启动`);
          this.server = null;
        });
        const addr: socket.NetAddress = {
          address: '127.0.0.1',
          port: LocalProxyServer.PORT
        } as socket.NetAddress;
        await srv.listen(addr);
        this.server = srv;
        Log.i(`[LocalProxy] 已监听 127.0.0.1:${LocalProxyServer.PORT}` +
          (attempt > 1 ? `（第 ${attempt} 次尝试成功）` : ''));
        return;
      } catch (e) {
        const err = e as BusinessError;
        lastErr = `${err.code ?? ''} ${err.message}`;
        Log.w(`[LocalProxy] 监听失败(第 ${attempt}/3 次): ${lastErr}`);
        if (srv !== null) {
          try {
            await srv.close();
          } catch (e2) {
            
          }
          srv = null;
        }
        if (attempt < 3) {
          await new Promise<void>((ok: () => void) => { setTimeout(() => { ok(); }, 400); });
        }
      }
    }
    throw new Error(`本地代理启动失败(已重试 3 次): ${lastErr}`);
  }

  
  async ensureStarted(): Promise<void> {
    if (this.server !== null) {
      return;
    }
    try {
      await this.start();
    } catch (e) {
      Log.e(`[LocalProxy] ensureStarted 失败: ${(e as Error).message}`);
    }
  }

  async stop(): Promise<void> {
    if (this.server) {
      try {
        await this.server.close();
      } catch (e) {
        
      }
      this.server = null;
    }
  }

  getStat(): SegStat {
    return this.stat;
  }

  
  abortPrewarm(): void {
    const g: number = ++this.prewarmGen;
    Log.i(`[LocalProxy] 已作废进行中的预热（prewarmGen=${g}）`);
  }

  
  setSuspended(on: boolean): void {
    if (this.suspended === on) {
      return;
    }
    this.suspended = on;
    if (!on) {
      this.prewarmKey = '';
    }
    Log.i(`[LocalProxy] ${on ? '已挂起：后台不再转发' : '已恢复：可正常服务'}`);
  }

  

  
  static jstvPlaylistUrl(streamId: string): string {
    return `http://127.0.0.1:${LocalProxyServer.PORT}/jstv.m3u8?ch=${encodeURIComponent(streamId)}`;
  }

  




  static yspPlaylistUrl(remote: string, guid: string): string {
    return `http://127.0.0.1:${LocalProxyServer.PORT}/ysp.m3u8` +
      `?u=${encodeURIComponent(remote)}&g=${encodeURIComponent(guid)}`;
  }

  

  private static enc(): util.TextEncoder {
    return new util.TextEncoder();
  }

  private static dec(buf: Uint8Array): string {
    return new util.TextDecoder('utf-8').decodeToString(buf);
  }

  
  private static isStandardKeyLine(line: string): boolean {
    const t: string = line.toUpperCase();
    const ok: string[] = ['METHOD=NONE', 'METHOD=AES-128', 'METHOD=SAMPLE-AES',
      'METHOD=SAMPLE-AES-CENC', 'METHOD=SAMPLE-AES-CTR'];
    for (const m of ok) {
      if (t.indexOf(m) >= 0) {
        return true;
      }
    }
    return false;
  }

  
  private static pidOf(url: string): string {
    const q: number = url.indexOf('?');
    if (q < 0) {
      return '';
    }
    for (const kv of url.substring(q + 1).split('&')) {
      const i: number = kv.indexOf('=');
      if (i > 0 && kv.substring(0, i) === 'pid') {
        return kv.substring(i + 1);
      }
    }
    return '';
  }

  private static dropKey(order: string[], key: string): void {
    const i: number = order.indexOf(key);
    if (i >= 0) {
      order.splice(i, 1);
    }
  }

  private param(query: string, key: string): string {
    if (!query) {
      return '';
    }
    for (const kv of query.split('&')) {
      const i = kv.indexOf('=');
      if (i > 0 && kv.substring(0, i) === key) {
        try {
          return decodeURIComponent(kv.substring(i + 1));
        } catch (e) {
          return kv.substring(i + 1);
        }
      }
    }
    return '';
  }

  
  private absUrl(base: string, rel: string): string {
    if (rel.startsWith('http://') || rel.startsWith('https://')) {
      return rel;
    }
    const schemeEnd = base.indexOf('://');
    const hostEnd = base.indexOf('/', schemeEnd + 3);
    const origin = hostEnd < 0 ? base : base.substring(0, hostEnd);
    if (rel.startsWith('/')) {
      return origin + rel;
    }
    const i = base.lastIndexOf('/');
    const prefix = i < schemeEnd + 3 ? (origin + '/') : base.substring(0, i + 1);
    return prefix + rel;
  }

  private handle(client: socket.TCPSocketConnection): void {
    let buf: Uint8Array = new Uint8Array(0);
    let handling = false;
    client.on('message', (info: socket.SocketMessageInfo) => {
      if (handling) {
        return;
      }
      const part = new Uint8Array(info.message);
      const merged = new Uint8Array(buf.length + part.length);
      merged.set(buf, 0);
      merged.set(part, buf.length);
      buf = merged;
      const text = LocalProxyServer.dec(buf);
      if (text.indexOf('\r\n\r\n') < 0) {
        return;
      }
      handling = true;
      const firstLine = text.split('\r\n')[0];
      this.route(client, firstLine).catch((e: Error) => {
        Log.e(`[LocalProxy] route 异常: ${e.message}`);
        this.respond(client, 500, 'text/plain', new Uint8Array(0));
      });
    });
    client.on('error', (err: BusinessError) => {
      Log.e(`[LocalProxy] conn error: ${err.message}`);
    });
  }

  private async route(client: socket.TCPSocketConnection, reqLine: string): Promise<void> {
    const parts = reqLine.split(' ');
    if (parts.length < 2) {
      this.respond(client, 400, 'text/plain', new Uint8Array(0));
      return;
    }
    const method = parts[0].toUpperCase();
    const target = parts[1];
    const qIdx = target.indexOf('?');
    const path = qIdx < 0 ? target : target.substring(0, qIdx);
    const query = qIdx < 0 ? '' : target.substring(qIdx + 1);
    const remote = this.param(query, 'u');
    const isHead = (method === 'HEAD');

    if (this.playerAsked.size > 64) {
      this.playerAsked.clear();
    }
    if (remote.length > 0) {
      this.playerAsked.add(remote);
    }
    

    Log.i(`[LocalProxy] --> ${method} ${path}${query.length > 0 ? '?' + query.substring(0, 70) : ''}…`);

    if (path === '/health') {
      this.respond(client, 200, 'text/plain', isHead ? new Uint8Array(0)
        : LocalProxyServer.enc().encodeInto('ok'));
      return;
    }
    if (this.suspended) {
      this.respond(client, 503, 'text/plain', new Uint8Array(0));
      return;
    }

    
    if (path === '/jstv.m3u8') {
      if (isHead) {
        this.respond(client, 200, M3U8_MIME, new Uint8Array(0));
        return;
      }
      const body: string | null = await this.loadJstvPlaylist(this.param(query, 'ch'), remote);
      if (body === null) {
        Log.w(`[LocalProxy] /jstv.m3u8 失败(502)`);
        this.respond(client, 502, 'text/plain', new Uint8Array(0));
        return;
      }
      this.respond(client, 200, M3U8_MIME, LocalProxyServer.enc().encodeInto(body));
      return;
    }
    if (path === '/jstv-seg') {
      if (isHead) {
        this.respond(client, 200, TS_MIME, new Uint8Array(0));
        return;
      }
      if (!remote) {
        this.respond(client, 400, 'text/plain', new Uint8Array(0));
        return;
      }
      const data: Uint8Array | null = await this.cachedOrFetchSeg(remote, true, '', false, '');
      if (data === null) {
        this.stat.failed++;
        this.respond(client, 502, 'text/plain', new Uint8Array(0));
        return;
      }
      this.stat.total++;
      this.respond(client, 200, TS_MIME, data);
      return;
    }

    
    if (path === '/ysp.m3u8') {
      if (isHead) {
        this.respond(client, 200, M3U8_MIME, new Uint8Array(0));
        return;
      }
      if (!remote) {
        this.respond(client, 400, 'text/plain', new Uint8Array(0));
        return;
      }
      let body: string | null = null;
      try {
        body = await this.loadYspPlaylist(remote, this.param(query, 'g'));
      } catch (e) {
        Log.w(`[LocalProxy] /ysp.m3u8 失败: ${(e as Error).message}`);
        body = null;
      }
      if (body === null) {
        Log.w(`[LocalProxy] /ysp.m3u8 失败(502): ${remote.substring(0, 80)}…`);
        this.respond(client, 502, 'text/plain', new Uint8Array(0));
        return;
      }
      this.respond(client, 200, M3U8_MIME, LocalProxyServer.enc().encodeInto(body));
      return;
    }
    if (path === '/ysp-seg') {
      if (isHead) {
        this.respond(client, 200, TS_MIME, new Uint8Array(0));
        return;
      }
      if (!remote) {
        this.respond(client, 400, 'text/plain', new Uint8Array(0));
        return;
      }
      
      const enc: boolean = this.param(query, 'e') === '1';
      if (this.param(query, 'p').length > 0 || enc) {
        Log.i(`[LocalProxy] /ysp-seg enc=${enc} pid=${this.param(query, 'p')} u=${remote.substring(remote.length - 40)}`);
      }
      const data: Uint8Array | null = await this.cachedOrFetchSeg(remote, false,
        this.param(query, 'g'), enc, this.param(query, 'p'));
      if (data === null) {
        this.stat.failed++;
        this.respond(client, 502, 'text/plain', new Uint8Array(0));
        return;
      }
      this.stat.total++;
      this.respond(client, 200, TS_MIME, data);
      return;
    }

    this.respond(client, 404, 'text/plain', new Uint8Array(0));
  }

  

  
  private static yspHeaders(guid: string): Record<string, string> {
    return { 'User-Agent': 'qqlive', 'UID': guid };
  }

  
  private async loadYspPlaylist(up: string, guid: string): Promise<string | null> {
    const cached: PlCacheEntry | undefined = this.plCache.get(up);
    if (cached !== undefined && Date.now() - cached.at < cached.ttl) {
      return cached.body;
    }
    const inflight: Promise<string> | undefined = this.plInflight.get(up);
    if (inflight !== undefined) {
      return inflight;
    }
    const p: Promise<string> = this.doLoadYspPlaylist(up, guid).finally(() => {
      this.plInflight.delete(up);
    });
    this.plInflight.set(up, p);
    return p;
  }

  private async doLoadYspPlaylist(up: string, guid: string): Promise<string> {
    let raw: Uint8Array | null = null;
    let lastErr: string = '';
    for (let k = 0; k < 3; k++) {
      try {
        raw = await fetchRemoteWith(up, M3U8_MIME, LocalProxyServer.yspHeaders(guid));
        break;
      } catch (e) {
        lastErr = (e as Error).message;
        Log.w(`[LocalProxy] 央视频 playlist 拉取失败(第 ${k + 1}/3 次): ${lastErr}`);
        if (k < 2) {
          await new Promise<void>((ok: () => void) => { setTimeout(() => { ok(); }, 300); });
        }
      }
    }
    if (raw === null) {
      throw new Error(`playlist 拉取失败: ${lastErr}`);
    }
    const text: string = LocalProxyServer.dec(raw);
    const body: string = this.rewriteYspPlaylist(text, up, guid);
    
    const ttl: number = text.indexOf('#EXT-X-ENDLIST') >= 0
      ? LocalProxyServer.VOD_PL_TTL_MS : LocalProxyServer.YSP_PL_TTL_MS;
    this.plCache.set(up, { body: body, at: Date.now(), ttl: ttl } as PlCacheEntry);
    return body;
  }

  













  private rewriteYspPlaylist(text: string, base: string, guid: string): string {
    

    const enc: boolean = text.indexOf('METHOD=SM4-CBC') >= 0;
    const pid: string = LocalProxyServer.pidOf(base);
    const g: string = '&g=' + encodeURIComponent(guid) +
      (enc ? `&e=1&p=${encodeURIComponent(pid)}` : '');
    const out: string[] = [];
    for (const rawLine of text.replace('\r\n', '\n').split('\n')) {
      const line: string = rawLine.replace('\r', '');
      if (line.length === 0) {
        continue;
      }
      if (line.startsWith('#')) {
        if (LocalProxyServer.STRIP_NONSTD_KEY && line.startsWith('#EXT-X-KEY') &&
          !LocalProxyServer.isStandardKeyLine(line)) {
          Log.i('[LocalProxy] 剔除非标准 #EXT-X-KEY（播放器无法解析该 METHOD）：' +
            line.substring(0, 60) + '…');
          continue;
        }
        



        out.push(line);
        continue;
      }
      const abs: string = this.absUrl(base, line);
      if (line.indexOf('.m3u8') >= 0) {
        out.push(`/ysp.m3u8?u=${encodeURIComponent(abs)}${g}`);
      } else {
        out.push(`/ysp-seg?u=${encodeURIComponent(abs)}${g}`);
      }
    }
    return out.join('\n');
  }

  

  private async loadJstvPlaylist(streamId: string, upUrl: string): Promise<string | null> {
    const ck: string = 'jstv|' + (upUrl.length > 0 ? upUrl : streamId);
    const inflight: Promise<string | null> | undefined = this.jstvPlInflight.get(ck);
    if (inflight !== undefined) {
      return inflight;
    }
    const p: Promise<string | null> = this.doLoadJstvPlaylist(streamId, upUrl, ck).finally(() => {
      this.jstvPlInflight.delete(ck);
    });
    this.jstvPlInflight.set(ck, p);
    return p;
  }

  private async doLoadJstvPlaylist(streamId: string, upUrl: string, ck: string): Promise<string | null> {
    const c: PlCacheEntry | undefined = this.plCache.get(ck);
    if (c !== undefined && Date.now() - c.at < c.ttl) {
      return c.body;
    }
    let up: string = upUrl;
    if (up.length === 0) {
      const ch: JstvChannel | undefined = jstvFind(streamId);
      if (ch === undefined) {
        Log.w(`[LocalProxy] 江苏台未知频道: ${streamId}`);
        return null;
      }
      up = jstvUpstreamUrl(ch);   
    }
    if (up.length === 0) {
      return null;
    }
    let raw: Uint8Array | null = null;
    let lastErr: string = '';
    for (let k = 0; k < 3; k++) {
      try {
        raw = await fetchRemoteWith(up, M3U8_MIME, jstvHeaders());
        break;
      } catch (e) {
        lastErr = (e as Error).message;
        Log.w(`[LocalProxy] 江苏台 playlist 拉取失败(第 ${k + 1}/3 次): ${lastErr}`);
        if (k < 2) {
          await new Promise<void>((ok: () => void) => { setTimeout(() => { ok(); }, 300); });
        }
      }
    }
    if (raw === null) {
      Log.w(`[LocalProxy] 江苏台 playlist 最终失败: ${lastErr}`);
      return null;
    }
    const body: string = this.rewriteJstvPlaylist(LocalProxyServer.dec(raw), up);
    this.plCache.set(ck, {
      body: body, at: Date.now(), ttl: LocalProxyServer.JSTV_PL_TTL_MS
    } as PlCacheEntry);
    let segLines: number = 0;
    for (const l of body.split('\n')) {
      if (l.indexOf('/jstv-seg?') === 0) {
        segLines++;
      }
    }
    Log.i(`[LocalProxy] 江苏台 playlist 改写完成 分片 ${segLines} 条`);
    return body;
  }

  
  private rewriteJstvPlaylist(text: string, base: string): string {
    const out: string[] = [];
    for (const rawLine of text.replace('\r\n', '\n').split('\n')) {
      const line: string = rawLine.replace('\r', '');
      if (line.length === 0) {
        continue;
      }
      if (line.startsWith('#')) {
        out.push(line);
        continue;
      }
      const abs: string = this.absUrl(base, line);
      if (line.indexOf('.m3u8') >= 0) {
        out.push(`/jstv.m3u8?u=${encodeURIComponent(abs)}`);
      } else {
        out.push(`/jstv-seg?u=${encodeURIComponent(abs)}`);
      }
    }
    return out.join('\n');
  }

  

  




  private async cachedOrFetchSeg(url: string, isJstv: boolean, guid: string,
    enc: boolean, pid: string): Promise<Uint8Array | null> {
    const hit: SegCacheEntry | undefined = this.cachedSeg(url);
    if (hit !== undefined) {
      this.stat.cacheHits++;
      Log.i(`[LocalProxy] ◀ 分片命中缓存 ${hit.data.length}B`);
      return hit.data;
    }
    const data: Uint8Array | null = await this.fetchSeg(url, isJstv, guid, enc, pid);
    if (data !== null) {
      this.putSeg(url, data);   
    }
    return data;
  }

  





  private async fetchSeg(url: string, isJstv: boolean, guid: string,
    enc: boolean, pid: string): Promise<Uint8Array | null> {
    const existing: Promise<Uint8Array | null> | undefined = this.segInflight.get(url);
    if (existing !== undefined) {
      Log.i(`[LocalProxy] 分片下载 in-flight 命中，复用同一请求`);
      return existing;
    }
    const p: Promise<Uint8Array | null> = (async (): Promise<Uint8Array | null> => {
      try {
        const headers: Record<string, string> = isJstv ? jstvHeaders()
          : LocalProxyServer.yspHeaders(guid);
        let data: Uint8Array = await fetchRemoteWith(url, TS_MIME, headers);
        if (enc) {
          


          const t0: number = Date.now();
          const dec: Uint8Array | null = Sm4C.decrypt(data, pid);
          if (dec !== null) {
            data = dec;
            Log.i(`[LocalProxy] sm4c 解密 ${data.length}B 用时=${Date.now() - t0}ms（pid=${pid}）`);
          }
        }
        return data;
      } catch (e) {
        Log.w(`[LocalProxy] 分片下载失败: ${(e as Error).message}`);
        return null;
      }
    })().finally(() => {
      this.segInflight.delete(url);
    });
    this.segInflight.set(url, p);
    return p;
  }

  private cachedSeg(key: string): SegCacheEntry | undefined {
    const e: SegCacheEntry | undefined = this.segCache.get(key);
    if (e === undefined) {
      return undefined;
    }
    if (Date.now() - e.at > LocalProxyServer.SEG_TTL_MS) {
      this.segCache.delete(key);
      this.segCacheBytes -= e.data.length;
      if (this.segCacheBytes < 0) {
        this.segCacheBytes = 0;
      }
      LocalProxyServer.dropKey(this.segOrder, key);
      return undefined;
    }
    return e;
  }

  
  getSegCacheInfo(): string {
    return `${this.segOrder.length}片/${Math.round(this.segCacheBytes / 1048576 * 10) / 10}MB`;
  }

  private putSeg(key: string, data: Uint8Array): void {
    const old: SegCacheEntry | undefined = this.segCache.get(key);
    if (old !== undefined) {
      this.segCacheBytes -= old.data.length;
    }
    LocalProxyServer.dropKey(this.segOrder, key);
    this.segCache.set(key, { data: data, at: Date.now() } as SegCacheEntry);
    this.segOrder.push(key);
    this.segCacheBytes += data.length;
    while (this.segOrder.length > LocalProxyServer.SEG_CACHE_MAX ||
      (this.segCacheBytes > LocalProxyServer.SEG_CACHE_BYTES_MAX && this.segOrder.length > 1)) {
      const oldKey: string = this.segOrder.shift() as string;
      const e: SegCacheEntry | undefined = this.segCache.get(oldKey);
      if (e !== undefined) {
        this.segCacheBytes -= e.data.length;
        this.segCache.delete(oldKey);
      }
    }
    if (this.segCacheBytes < 0) {
      this.segCacheBytes = 0;
    }
  }

  

  





  async prewarmYsp(remote: string, guid: string, seedPlaylist: string = ''): Promise<void> {
    if (this.suspended || remote.length === 0) {
      return;
    }
    const key: string = 'ysp|' + remote;
    if (key === this.prewarmKey && Date.now() - this.prewarmKeyAt < LocalProxyServer.PREWARM_SAME_KEY_MS) {
      Log.i(`[LocalProxy] prewarmYsp 同频道已于 ${Date.now() - this.prewarmKeyAt}ms 前启动 ⇒ 沿用进度`);
      return;
    }
    this.prewarmKey = key;
    this.prewarmKeyAt = Date.now();
    const myGen: number = ++this.prewarmGen;
    const t0: number = Date.now();
    try {
      let body: string;
      if (seedPlaylist.length > 0) {
        body = this.rewriteYspPlaylist(seedPlaylist, remote, guid);
        const ttl: number = seedPlaylist.indexOf('#EXT-X-ENDLIST') >= 0
          ? LocalProxyServer.VOD_PL_TTL_MS : LocalProxyServer.YSP_PL_TTL_MS;
        this.plCache.set(remote, { body: body, at: Date.now(), ttl: ttl } as PlCacheEntry);
        Log.i(`[LocalProxy] prewarmYsp[gen=${myGen}] 复用自检清单 ${body.length}B`);
      } else {
        body = await this.loadYspPlaylist(remote, guid) as string;
      }
      if (myGen !== this.prewarmGen || this.suspended) {
        return;
      }
      




      const enc: boolean = body.indexOf('&e=1') >= 0;
      const pid: string = enc ? LocalProxyServer.pidOf(remote) : '';
      const urls: string[] = [];
      for (const line of body.split('\n')) {
        if (line.indexOf('/ysp-seg?') !== 0) {
          continue;
        }
        const u: string = this.param(line.substring(line.indexOf('?') + 1), 'u');
        if (u.length > 0 && urls.length < LocalProxyServer.PREWARM_SEGS) {
          urls.push(u);
        }
      }
      for (const u of urls) {
        if (this.suspended || myGen !== this.prewarmGen) {
          return;
        }
        if (this.playerAsked.has(u) || this.cachedSeg(u) !== undefined) {
          continue;
        }
        const data: Uint8Array | null = await this.fetchSeg(u, false, guid, enc, pid);
        if (data === null || this.suspended || myGen !== this.prewarmGen) {
          return;
        }
        this.putSeg(u, data);
        Log.i(`[LocalProxy] ★ prewarmYsp 已预下载分片 ${data.length}B（共 ${Date.now() - t0}ms）`);
      }
      Log.i(`[LocalProxy] prewarmYsp 完成：${Date.now() - t0}ms｜分片缓存 ${this.getSegCacheInfo()}`);
    } catch (e) {
      Log.w(`[LocalProxy] prewarmYsp 失败（不影响播放）: ${(e as Error).message}`);
    }
  }

  
  async prewarmJstv(streamId: string): Promise<void> {
    if (this.suspended || streamId.length === 0) {
      return;
    }
    const key: string = 'jstv|' + streamId;
    if (key === this.prewarmKey && Date.now() - this.prewarmKeyAt < LocalProxyServer.PREWARM_SAME_KEY_MS) {
      return;
    }
    this.prewarmKey = key;
    this.prewarmKeyAt = Date.now();
    const myGen: number = ++this.prewarmGen;
    const t0: number = Date.now();
    try {
      const body: string | null = await this.loadJstvPlaylist(streamId, '');
      if (body === null || this.suspended || myGen !== this.prewarmGen) {
        return;
      }
      const urls: string[] = [];
      for (const line of body.split('\n')) {
        if (line.indexOf('/jstv-seg?') !== 0) {
          continue;
        }
        const u: string = this.param(line.substring(line.indexOf('?') + 1), 'u');
        if (u.length > 0 && urls.length < LocalProxyServer.PREWARM_SEGS) {
          urls.push(u);
        }
      }
      for (const u of urls) {
        if (this.suspended || myGen !== this.prewarmGen) {
          return;
        }
        if (this.playerAsked.has(u) || this.cachedSeg(u) !== undefined) {
          continue;
        }
        const data: Uint8Array | null = await this.fetchSeg(u, true, '', false, '');
        if (data === null || this.suspended || myGen !== this.prewarmGen) {
          return;
        }
        this.putSeg(u, data);
      }
      Log.i(`[LocalProxy] prewarmJstv ${streamId} 完成：${Date.now() - t0}ms｜分片缓存 ${this.getSegCacheInfo()}`);
    } catch (e) {
      Log.w(`[LocalProxy] prewarmJstv 失败（不影响播放）: ${(e as Error).message}`);
    }
  }

  

  private respond(client: socket.TCPSocketConnection, code: number, mime: string, body: Uint8Array): void {
    const head = `HTTP/1.1 ${code} ${code === 200 ? 'OK' : 'ERR'}\r\n` +
      `Content-Type: ${mime}\r\n` +
      `Content-Length: ${body.length}\r\n` +
      `Access-Control-Allow-Origin: *\r\n` +
      `Cache-Control: no-store\r\n` +
      `Connection: close\r\n\r\n`;
    const headBytes = LocalProxyServer.enc().encodeInto(head);
    const all = new Uint8Array(headBytes.length + body.length);
    all.set(headBytes, 0);
    all.set(body, headBytes.length);
    client.send({ data: all.buffer as ArrayBuffer })
      .then(() => {
        client.close();
      })
      .catch((e: Error) => {
        Log.e(`[LocalProxy] send 失败: ${e.message}`);
        try {
          client.close();
        } catch (e2) {
          
        }
      });
  }
}
