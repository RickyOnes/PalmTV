import { common, bundleManager } from '@kit.AbilityKit';

import { preferences } from '@kit.ArkData';
import { BusinessError } from '@kit.BasicServicesKit';
import { image } from '@kit.ImageKit';

import { window as ohWindow, display } from '@kit.ArkUI';

import { media } from '@kit.MediaKit';
import { http } from '@kit.NetworkKit';
import { LocalProxyServer, SegStat } from '../common/LocalProxyServer';
import { YspPlayInfo, resolveLive, resolveFrom, lastResolveError, warmDns, warmHostOf } from '../common/YspLive';

import { SelfCKey } from '../common/SelfCKey';

import { unmask } from '../common/AssetMask';
import { Channels, CctvChannel, channelsByGroup, channelIcon, isJstvChannel, isIptvChannel, isLocalDirectChannel, ASPECT_OVERRIDES } from '../common/ChannelList';

import { JSTV_ORIGIN } from '../common/JiangsuTv';
import { decodeEpgProtobuf } from '../common/ProxyEpg';
import { YspAppId, Ua } from '../common/CctvConfig';

import { TvSession } from '../common/TvSession';
import { IptvEntry, loadFile as iptvLoadFile, saveFile as iptvSaveFile, filePath as iptvFilePath, mergeIntoChannels, userChannelCount, parseM3u, validateUrl as iptvValidate, nameOrHost as iptvNameOrHost, stripQuality as iptvStripQuality } from '../common/IptvSources';

import { AudioFocus } from '../common/AudioFocus';
import { audio } from '@kit.AudioKit';
import { Log } from '../common/Log';

interface EpgItem {
  title: string;
  start: string;   
  end: string;
  now: boolean;
  
  startMs: number;
  endMs: number;
  

  replayable: boolean;
  





  ymd: string;
}

interface EpgRow {
  
  key: string;
  
  startText: string;
  title: string;
  color: string;
  bold: boolean;
  
  label: string;
  labelColor: string;
  labelSize: number;
  labelBold: boolean;
  
  state: number;
  item: EpgItem;
}


type ChannelGroup = 'cctv' | 'satellite' | 'local';
const TAB_CCTV: ChannelGroup = 'cctv';
const TAB_SAT: ChannelGroup = 'satellite';
const TAB_LOCAL: ChannelGroup = 'local';






const STATUS_BAR_H0: number = 33;
const EPG_STRIP_H0: number = 38;







const EPG_REFRESH_MS: number = 30000;






const DISCLAIMER_TEXT: string =
  '1. 本应用为纯播放器客户端，自身不提供、不存储、不制作任何音视频内容。\n\n' +
  '2. 所有频道的播放地址（直播流）与台标图片均来自互联网公开渠道，包括 GitHub、Gitee 等开源项目' +
  '以及各地电视台公开发布的直播地址，仅用于网络流媒体播放技术的演示与个人学习。\n\n' +
  '3. 音视频内容的著作权、播出权及解释权归原电视台或相应权利人所有；' +
  '本应用不对其合法性、准确性、完整性与可用性作任何担保。\n\n' +
  '4. 若权利人认为本应用展示或播放的内容侵犯其合法权益，请通过下方联系方式告知我们，核实后将及时移除相关来源。\n\n' +
  '5. 请勿将本应用用于商业用途或二次分发；使用者应自行确保其使用行为符合所在地区法律法规。';





const CONTACT_EMAIL: string = '162004332@qq.com';
const CONTACT_LABEL: string = '举报 / 联系：';






const NET_RESUME_GAP_MS: number = 5000;
const NET_RESUME_MAX: number = 24;

const NET_DOWN_WINDOW_MS: number = 15000;










const IPTV_PROBE_TIMEOUT_MS: number = 6000;









const LOCAL_DIRECT_NOPIC_MS: number = 15000;





const REVIVE_SAME_URL_MAX_MS: number = 30000;




@Entry
@Component
struct Index {
  
  @State bootMsg: string = '正在初始化…';
  @State loading: boolean = false;
  @State videoSrc: string = '';
  @State playing: boolean = false;

  @State currentTab: ChannelGroup = TAB_CCTV;
  @State list: CctvChannel[] = [];
  @State activeChannelId: string = '';
  @State currentName: string = '未选择频道';

  private userPickedId: string = '';
  





  private noticeFallbackAt: number = 0;
  



  private lastPlayingId: string = '';
  @State iconMap: Record<string, image.PixelMap> = {};
  @State iconSize: number = 46;
  
  @State tabBarW: number = 0;

  @State episodeNow: string = '-';
  @State episodeNext: string = '-';
  

  @State replayStart: number = 0;
  
  private replayEnd: number = 0;
  






  private replayIsProgram: boolean = false;
  
  private replayDelaySec: number = 0;
  




  private replayKeyYmd: string = '';
  private replayKeyStart: number = 0;
  
  @State epgSelDay: string = '';
  @State epgItems: EpgItem[] = [];
  @State showEpg: boolean = false;
  
  @State playErr: boolean = false;
  
  @State isFullscreen: boolean = false;
  
  private epgListScroller: ListScroller = new ListScroller();
  
  private epgDayScroller: ListScroller = new ListScroller();
  
  @State videoNotice: string = '';
  private noticeTimer: number = -1;
  
  
  @State controlsVisible: boolean = true;
  
  @State screenLocked: boolean = false;
  
  @State muted: boolean = false;
  
  @State gestureHint: string = '';
  private controlsTimer: number = -1;
  
  private winObj: ohWindow.Window | null = null;
  




  private curBrightness: number = -1;
  
  private gestureActive: boolean = false;
  
  private shiftPendingSec: number = 0;
  
  private shiftSteps: number = 0;
  




  private shiftAccumSec: number = 0;
  private gestureStartRatio: number = 0.5;
  private gestureStartBri: number = 0.5;
  


  @State videoZoneWidth: number = 0;
  




  private avPlayer: media.AVPlayer | null = null;
  private xcController: XComponentController = new XComponentController();
  
  private surfaceId: string = '';
  



  
  private volRatio: number = 0.5;
  

  @State videoW: number = 0;
  @State videoH: number = 0;
  



  @State videoArFix: number = 0;
  
  @State showDisclaimer: boolean = false;
  





  @State disclaimerReadOnly: boolean = false;
  
  @State aboutTab: boolean = false;
  

  @State showIptv: boolean = false;
  @State iptvRows: IptvEntry[] = [];
  @State iptvSel: number = -1;
  @State iptvName: string = '';
  @State iptvUrl: string = '';
  @State iptvErr: string = '';
  @State iptvHint: string = '';
  @State iptvImportText: string = '';
  @State iptvShowImport: boolean = false;
  
  @State appVersion: string = '-';
  
  private discVer: string = 'disc_v2';   
  
  private pendingArFix: number = 0;
  
  @State winW: number = 0;
  @State winH: number = 0;
  
  @State isLandscape: boolean = false;
  
  @State videoZoneHeight: number = 0;
  
  private insetTop: number = 0;
  private insetBottom: number = 0;

  

  private tvSession: TvSession | null = null;
  
  private audioFocus: AudioFocus | null = null;
  
  private pausedByInterrupt: boolean = false;
  

  



  private needRecoverOnShow: boolean = false;
  
  private lastFailedSeen: number = 0;

  private server: LocalProxyServer = new LocalProxyServer();
  private statTimer: number = -1;
  
  private epgTimer: number = -1;
  
  private lastEpgDay: string = '';
  
  private lastEpgFetchAt: number = 0;
  
  private epgRetryTimer: number = -1;
  
  private epgInflightPid: string = '';
  
  private epgTodayInflight: boolean = false;
  private playRequestId: number = 0;
  
  private retried: boolean = false;
  
  private retryTimer: number = -1;
  
  private lastErrReplay: number = 0;
  
  private hideAt: number = 0;
  
  private pauseTask: Promise<void> | null = null;

  
  private playerRebuilds: number = 0;
  
  private netDownAt: number = 0;
  
  private tClickChannel: number = 0;
  
  private tSetupStart: number = 0;
  
  private netResumeTimer: number = -1;
  private netResumeTries: number = 0;

  aboutToAppear(): void {
    this.list = channelsByGroup(this.currentTab);
    

    try {
      const disp: display.Display = display.getDefaultDisplaySync();
      


      const vpW: number = this.getUIContext().px2vp(disp.width);
      

      this.iconSize = Math.max(48, Math.floor(((vpW - 16) / 5) * 0.88));
      this.winW = vpW;
      this.winH = this.getUIContext().px2vp(disp.height);
      Log.i(`[Index] 台标尺寸=${this.iconSize}vp（屏宽 ${Math.round(vpW)}vp）`);
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[Index] 取屏幕尺寸失败，用默认台标尺寸: ${err.message}`);
    }
    
    this.audioFocus = new AudioFocus((reason: string): void => {
      this.onAudioSessionLost(reason);
    });
    this.audioFocus.init();
    this.bootSequence();
  }

  aboutToDisappear(): void {
    


    this.clearAllTimers();
    this.applyKeepScreenOn(false);
    const ts: TvSession | null = this.tvSession;
    if (ts !== null) {
      ts.destroy();
      this.tvSession = null;
    }
    const af: AudioFocus | null = this.audioFocus;
    if (af !== null) {
      af.deactivate();
    }
    this.videoSrc = '';
    this.server.stop().catch((e: Error) => {
      Log.w(`[Index] 停止本地代理失败: ${e.message}`);
    });
  }

  









  private onAudioSessionLost(reason: string): void {
    const p: media.AVPlayer | null = this.avPlayer;
    if (p !== null && (p.state === 'playing' || p.state === 'prepared')) {
      p.pause().catch((e: BusinessError) => {
        Log.w(`[Index] 音频会话失效后暂停失败: ${e.message}`);
      });
    }
    this.playing = false;
    const timeout: boolean = reason === '1';
    this.bootMsg = timeout
      ? `${this.currentName} 长时间无声音，已暂停`
      : `${this.currentName} 音频被其他应用占用，已暂停`;
    Log.w(`[Index] 音频会话被停用（reason=${reason}${timeout ? '=超时' : '=被抢占'}）⇒ 已暂停（不自动恢复）`);
  }

  
  private clearAllTimers(): void {
    if (this.statTimer >= 0) {
      clearInterval(this.statTimer);
      this.statTimer = -1;
    }
    this.stopEpgTicker();
    if (this.retryTimer !== -1) {
      clearTimeout(this.retryTimer);
      this.retryTimer = -1;
    }
    if (this.controlsTimer !== -1) {
      clearTimeout(this.controlsTimer);
      this.controlsTimer = -1;
    }
    if (this.noticeTimer !== -1) {
      clearTimeout(this.noticeTimer);
      this.noticeTimer = -1;
    }
    this.cancelNetResume();
  }

  private hostContext(): common.UIAbilityContext | undefined {
    try {
      const c = this.getUIContext().getHostContext() as common.UIAbilityContext;
      if (c) {
        return c;
      }
    } catch (e) {
      Log.w(`[Index] getHostContext 异常: ${(e as Error).message}`);
    }
    try {
      return getContext(this) as common.UIAbilityContext;
    } catch (e) {
      Log.e(`[Index] getContext 兜底失败: ${(e as Error).message}`);
      return undefined;
    }
  }

  
  private async bootSequence(): Promise<void> {
    
    warmDns();
    const ctx = this.hostContext();
    if (!ctx) {
      this.bootMsg = '无法获取 UIAbilityContext';
      return;
    }
    try {
      


      if (!SelfCKey.ensure()) {
        this.bootMsg = 'native 模块异常（自研 cKey 不可用）';
        return;
      }

      
      ohWindow.getLastWindow(ctx).then((w: ohWindow.Window) => {
        this.winObj = w;          
        
        
        this.readInsets(w);
        w.on('windowSizeChange', (size: ohWindow.Size) => {
          this.winW = this.getUIContext().px2vp(size.width);
          this.winH = this.getUIContext().px2vp(size.height);
          this.readInsets(w);   
          const land: boolean = size.width > size.height;
          if (land !== this.isLandscape) {
            this.isLandscape = land;
            Log.i(`[Index] 窗口 ${size.width}x${size.height} ⇒ ${land ? '横屏' : '竖屏'}`);
          }
        });
        w.setPreferredOrientation(ohWindow.Orientation.AUTO_ROTATION).catch((e: BusinessError) => {
          Log.w(`[Index] 设置自动旋转失败: ${e.message}`);
        });
        w.setWindowSystemBarEnable(['status', 'navigation']).catch((e: BusinessError) => {
          Log.w(`[Index] 系统栏设置失败: ${e.message}`);
        });
      }).catch((e: BusinessError) => {
        Log.w(`[Index] 获取窗口失败: ${e.message}`);
      });

      await this.server.start();
      
      await this.initTvSession(ctx);
      this.bootMsg = '就绪';

      
      await this.loadIcons(ctx);
      

      this.reloadCustomIptv();
      

      try {
        const store: preferences.Preferences = await preferences.getPreferences(ctx, 'palmtv');
        const agreed: string = String(await store.get('disc', ''));
        this.disclaimerReadOnly = false;   
        this.showDisclaimer = (agreed !== this.discVer);
        if (this.showDisclaimer) {
          Log.i('[Index] 首启免责声明 ⇒ 弹窗');
        }
      } catch (e) {
        this.disclaimerReadOnly = false;
        this.showDisclaimer = true;
        Log.w(`[Index] 读免责声明标记失败（仍弹窗）: ${(e as Error).message}`);
      }
      
      try {
        const bi: bundleManager.BundleInfo =
          bundleManager.getBundleInfoForSelfSync(bundleManager.BundleFlag.GET_BUNDLE_INFO_DEFAULT);
        this.appVersion = bi.versionName;
      } catch (e) {
        Log.w(`[Index] 读版本号失败: ${(e as Error).message}`);
      }
      
      this.statTimer = setInterval(() => {
        const st: SegStat = this.server.getStat();
        if (st.failed > this.lastFailedSeen) {
          Log.w(`[Index] 分片拉取失败累计 ${st.failed} 个（新增 ${st.failed - this.lastFailedSeen}）`);
          this.lastFailedSeen = st.failed;
        }
      }, 5000);

      await this.autoPlayOnBoot();
    } catch (e) {
      const err = e as BusinessError;
      this.bootMsg = `启动异常: ${err.message}`;
      Log.e(`[Index] bootSequence 异常: ${err.message}`);
    }
  }

  
  private saveLastChannel(id: string): void {
    const ctx = this.hostContext();
    if (!ctx || id.length === 0) {
      return;
    }
    preferences.getPreferences(ctx, 'palmtv').then((store: preferences.Preferences) => {
      store.put('lastCh', id).then(() => store.flush()).catch((e: BusinessError) => {
        Log.w(`[Index] 记录上次频道失败: ${e.message}`);
      });
    }).catch((e: BusinessError) => {
      Log.w(`[Index] 打开偏好存储失败: ${e.message}`);
    });
  }

  private async autoPlayOnBoot(): Promise<void> {
    if (this.showDisclaimer) {
      Log.i('[Index] 免责声明未同意 ⇒ 启动不自动播放');
      return;
    }
    if (this.activeChannelId !== '' || this.avPlayer !== null) {
      return;
    }
    let lastId: string = '';
    try {
      const ctx = this.hostContext();
      if (ctx) {
        const store: preferences.Preferences = await preferences.getPreferences(ctx, 'palmtv');
        lastId = String(await store.get('lastCh', ''));
      }
    } catch (e) {
      Log.w(`[Index] 读上次频道失败（用 CCTV-1）: ${(e as Error).message}`);
    }
    let ch: CctvChannel | undefined = lastId.length > 0
      ? Channels.find((c: CctvChannel) => c.id === lastId) : undefined;
    const fromLast: boolean = ch !== undefined;
    if (ch === undefined) {
      ch = Channels.find((c: CctvChannel) => c.id === 'cctv1');
    }
    if (ch === undefined) {
      return;
    }
    const target: CctvChannel = ch;
    Log.i(`[Index] 启动自动播放 ${target.name}（${fromLast ? '上次观看' : '默认 CCTV-1'}）`);
    await this.playChannel(target, false);
  }

  








  private async initTvSession(ctx: common.UIAbilityContext): Promise<void> {
    if (this.tvSession !== null) {
      return;
    }
    const s: TvSession = new TvSession({
      onPlay: () => {
        
        const p: media.AVPlayer | null = this.avPlayer;
        if (p !== null && (p.state === 'prepared' || p.state === 'paused' || p.state === 'playing')) {
          p.play().catch((e: BusinessError) => {
            Log.w(`[Index] 播控 play 失败 ⇒ 重新取流: ${e.message}`);
            this.replayOrWait();
          });
        } else {
          this.replayOrWait();
        }
      },
      onPause: () => {
        const p: media.AVPlayer | null = this.avPlayer;
        if (p !== null && p.state === 'playing') {
          p.pause().catch((e: BusinessError) => {
            Log.w(`[Index] 播控 pause 失败: ${e.message}`);
          });
        }
        this.pausedByInterrupt = false;   
      },
      onStop: () => {
        const p: media.AVPlayer | null = this.avPlayer;
        if (p !== null) {
          p.stop().catch((e: BusinessError) => {
            Log.w(`[Index] 播控 stop 失败: ${e.message}`);
          });
        }
        const ts: TvSession | null = this.tvSession;
        if (ts !== null) {
          ts.setStopped();
        }
      },
      onNextChannel: () => { this.switchChannelBy(1); },
      onPrevChannel: () => { this.switchChannelBy(-1); }
    });
    this.tvSession = s;
    await s.init(ctx);
  }

  
  private switchChannelBy(offset: number): void {
    const list: CctvChannel[] = this.list;
    if (list.length === 0) {
      return;
    }
    let idx: number = list.findIndex((c: CctvChannel) => c.id === this.activeChannelId);
    if (idx < 0) {
      idx = 0;
    }
    const n: number = (idx + offset + list.length) % list.length;
    Log.i(`[Index] 播控切台 ⇒ ${list[n].name}`);
    this.playChannel(list[n]);
  }

  



  private applyKeepScreenOn(on: boolean): void {
    const w: ohWindow.Window | null = this.winObj;
    if (w === null) {
      return;
    }
    w.setWindowKeepScreenOn(on).catch((e: BusinessError) => {
      Log.w(`[Index] keepScreenOn(${on}) 失败: ${e.message}`);
    });
  }

  private logoPack: Map<string, Uint8Array> | null = null;

  
  private async logoEntry(ctx: common.UIAbilityContext, name: string): Promise<Uint8Array | undefined> {
    if (this.logoPack === null) {
      const map: Map<string, Uint8Array> = new Map<string, Uint8Array>();
      try {
        const raw: Uint8Array = await ctx.resourceManager.getRawFileContent('logos.dat');
        const buf: ArrayBuffer = raw.buffer.slice(raw.byteOffset, raw.byteOffset + raw.byteLength);
        const dv: DataView = new DataView(buf);
        const magic: string = 'PALMRES1\n';
        let ok: boolean = magic.length + 4 <= raw.byteLength;
        for (let i = 0; ok && i < magic.length; i++) {
          ok = dv.getUint8(i) === magic.charCodeAt(i);
        }
        if (!ok) {
          Log.e('[Index] logos.dat 头不对（用 tools/pack_harmony_logos.ps1 重新生成）');
        } else {
          const all: Uint8Array = new Uint8Array(buf);
          let p: number = magic.length;
          const count: number = dv.getUint32(p, false); p += 4;   
          for (let n = 0; n < count; n++) {
            const nl: number = dv.getUint16(p, false); p += 2;
            let nm: string = '';
            for (let i = 0; i < nl; i++) {
              nm += String.fromCharCode(dv.getUint8(p + i));       
            }
            p += nl;
            const dl: number = dv.getUint32(p, false); p += 4;
            map.set(nm, all.subarray(p, p + dl));
            p += dl;
          }
          Log.i(`[Index] logos.dat 载入 ${map.size} 项（${raw.byteLength} B）`);
        }
      } catch (e) {
        Log.e('[Index] logos.dat 读取失败: ' + (e as Error).message);
      }
      this.logoPack = map;
    }
    return this.logoPack.get(name);
  }

  private async loadIcons(ctx: common.UIAbilityContext): Promise<void> {
    const next: Record<string, image.PixelMap> = {};
    





    let wantPx: number = 0;
    try {
      wantPx = Math.ceil(this.getUIContext().vp2px(this.iconSize) * 1.25);
    } catch (e) {
      wantPx = Math.ceil(this.iconSize * 4);
    }
    wantPx = Math.max(96, wantPx);
    const tasks: Promise<void>[] = [];
    for (const ch of Channels) {
      tasks.push((async () => {
        try {
          const name: string = channelIcon(ch.id);
          if (name.length === 0) {
            return;
          }

          const packed: Uint8Array | undefined = await this.logoEntry(ctx, name);
          if (packed === undefined) {
            return;
          }
          const u8: Uint8Array = unmask(packed);
          

          const bmpBuf: ArrayBuffer = new ArrayBuffer(u8.byteLength);
          new Uint8Array(bmpBuf).set(u8);
          const src: image.ImageSource = image.createImageSource(bmpBuf);
          const opts: image.DecodingOptions = { desiredPixelFormat: image.PixelMapFormat.RGBA_8888 };
          try {
            const info: image.ImageInfo = src.getImageInfoSync();
            const sw: number = info.size.width;
            const sh: number = info.size.height;
            const longest: number = Math.max(sw, sh);
            if (longest > wantPx && longest > 0) {
              const scale: number = wantPx / longest;
              opts.desiredSize = {
                width: Math.max(1, Math.round(sw * scale)),
                height: Math.max(1, Math.round(sh * scale))
              } as image.Size;
            }
          } catch (e2) {
            
          }
          const pm: image.PixelMap = await src.createPixelMap(opts);
          await src.release();
          if (pm) {
            next[ch.id] = pm;
          }
        } catch (e) {
          Log.i('[Index] 台标加载失败: ' + ch.id + ' ' + (e as Error).message);
        }
      })());
    }
    await Promise.all(tasks);
    this.iconMap = next;
    Log.i(`[Index] 台标加载完成 ${Object.keys(next).length} 个（解码上限 ${wantPx}px）`);
  }

  






  
  private switchTab(t: ChannelGroup): void {
    this.currentTab = t;
    this.aboutTab = false;
    this.list = channelsByGroup(t);
  }

  

  private async playChannel(ch: CctvChannel, byUser: boolean = true, replayAt: number = 0,
    replayEnd: number = 0, replayTitle: string = ''): Promise<void> {
    this.playRequestId++;
    const requestId: number = this.playRequestId;
    if (byUser) {
      this.userPickedId = ch.id;    
    }
    

    this.activeChannelId = ch.id;
    this.currentName = ch.name;
    
    this.pendingArFix = ASPECT_OVERRIDES[ch.name] ?? 0;
    this.loading = true;
    this.playErr = false;
    
    this.cancelNetResume();
    
    const t0: number = Date.now();
    
    this.tClickChannel = t0;   
    this.bootMsg = `${ch.name} 正在获取播放地址…`;
    Log.i(`[Index] 切台 ${ch.name} pid=${ch.pid} t0`);
    

    await this.server.ensureStarted();
    
    const afPlay: AudioFocus | null = this.audioFocus;
    if (afPlay !== null) {
      afPlay.activate();
    }
    this.pausedByInterrupt = false;   
    try {
      




      const jstv: boolean = isJstvChannel(ch);
      
      const iptv: boolean = isIptvChannel(ch);
      let lastErr: Error = new Error('取流失败');
      let started: boolean = false;
      for (let attempt = 1; attempt <= 3; attempt++) {
        try {
          
          let playUrl: string = '';
          if (jstv) {
            const sid: string = ch.streamId !== undefined ? ch.streamId : ch.id;
            playUrl = JSTV_ORIGIN;
            this.videoSrc = LocalProxyServer.jstvPlaylistUrl(sid);
            Log.i(`[Index] 江苏台直连（跳过取流）${ch.name} streamId=${sid}`);
          } else if (iptv) {
            

            const raw: string = ch.streamId !== undefined ? ch.streamId : '';
            


            if (!await probeIptvSource(raw)) {
              Log.w(`[Index] IPTV 源无响应 ⇒ 不换播放器，退回原台: ${ch.name}`);
              

              if (this.noticeNoSignal(ch.name, ch.id) !== '') {
                this.revertToPlayingChannel(ch.name);
              }
              return;
            }
            if (requestId !== this.playRequestId) {
              return;   
            }
            playUrl = raw;
            this.videoSrc = raw;
            Log.i(`[Index] IPTV 直连（跳过取流/代理）${ch.name} url=${raw.substring(0, 60)}…`);
          } else {
            

            this.bootMsg = `${ch.name} ${replayAt > 0 ? '回看取流中…' : '取流中…'}`;
            

            let yp: YspPlayInfo | null;
            if (replayAt > 0) {
              

              const endSec: number = replayEnd > replayAt + 5 ? replayEnd : 0;
              yp = await resolveFrom(ch.cnlId, ch.pid, replayAt, endSec);
            } else {
              yp = await resolveLive(ch.cnlId, ch.pid);
            }
            if (requestId !== this.playRequestId) {
              return;   
            }
            if (yp === null) {
              throw new Error(lastResolveError().length > 0 ? lastResolveError() : '取流失败');
            }
            playUrl = yp.url;
            this.videoSrc = LocalProxyServer.yspPlaylistUrl(yp.url, yp.guid);
            warmHostOf(yp.url);
            
            this.server.prewarmYsp(yp.url, yp.guid, yp.playlist);
            this.fetchEpg(ch.pid);
            Log.i(`[Index] 视频${replayAt > 0 ? '回看' : '明文'}链路 ${ch.name} cnlid=${yp.cnlid} ` +
              `defn=${yp.defn} pb=${yp.playback} start=${yp.playbackStart} guid=${yp.guid.substring(0, 8)}…`);
            if (replayAt > 0) {
              
              this.episodeNow = replayTitle.length > 0 ? replayTitle : '回看中';
              this.episodeNext = '-';
            }
          }
          if (requestId !== this.playRequestId) {
            return;   
          }
          
          
          this.replayStart = replayAt;
          this.replayEnd = replayAt > 0 ? replayEnd : 0;
          
          this.saveLastChannel(ch.id);
          
          this.replayIsProgram = replayAt > 0 && replayEnd > replayAt + 5;
          
          this.replayDelaySec = (replayAt > 0 && !this.replayIsProgram)
            ? Math.max(0, Math.floor(Date.now() / 1000) - replayAt) : 0;
          
          if (!this.replayIsProgram) {
            this.replayKeyYmd = '';
            this.replayKeyStart = 0;
          }
          Log.i(`[Index] play -> ${this.videoSrc}（上游 ${playUrl.substring(0, 80)}…）`);
          this.bootMsg = `${ch.name} 正在缓冲…`;
          if (jstv) {
            

            const sid: string = ch.streamId !== undefined ? ch.streamId : ch.id;
            this.server.prewarmJstv(sid);
            warmHostOf(JSTV_ORIGIN);
            this.stopEpgTicker();
            this.epgItems = [];
            this.episodeNow = '暂无节目单';
            this.episodeNext = '-';
          } else if (iptv) {
            
            this.stopEpgTicker();
            this.epgItems = [];
            this.episodeNow = '暂无节目单';
            this.episodeNext = '-';
          }
          
          this.setupPlayer(this.videoSrc);   
          this.armAutoRetry(ch);   
          
          const ts: TvSession | null = this.tvSession;
          if (ts !== null) {
            ts.setChannel(ch.name, ch.id, this.iconMap[ch.id]);
          }
          Log.i(`[Index] resolve 完成 用时=${Date.now() - t0}ms（${jstv ? '江苏台' : (iptv ? 'IPTV 直链' : '自研 cKey 明文链路')}）`);
          started = true;
          break;
        } catch (e) {
          const err = e as Error;
          lastErr = err;
          if (err.message.indexOf('版权') >= 0 || err.message.indexOf('加密频道') >= 0) {
            throw err;                 
          }
          if (attempt >= 3) {
            break;                     
          }
          

          const netErr: boolean = isNetErr(err.message);
          const waitMs: number = 1500;
          Log.w(`[Index] 取流失败(第 ${attempt}/3 次) ⇒ ${waitMs}ms 后自动重试: ${err.message}`);
          this.bootMsg = netErr
            ? `${ch.name} 网络信号差，正在重试（${attempt}/3）…`
            : `${ch.name} 取流异常，正在重试（${attempt}/3）…`;
          await new Promise<void>((ok: () => void) => {
            setTimeout(() => { ok(); }, waitMs);
          });
          if (requestId !== this.playRequestId) {
            return;                    
          }
        }
      }
      if (!started) {
        throw lastErr;
      }
    } catch (e) {
      const err = e as Error;
      this.playErr = true;
      


      if (err.message.indexOf('版权') >= 0 || err.message.indexOf('加密频道') >= 0) {
        





        Log.i(`[Index] ${ch.name} 无信号（${err.message.indexOf('版权') >= 0 ? '版权停播' : '加密台'}）⇒ 走统一回退提示`);
        if (this.noticeNoSignal(ch.name, ch.id) !== '') {
          this.revertToPlayingChannel(ch.name);
        }
      } else if (isNetErr(err.message)) {
        





        Log.e(`[Index] 取流失败（已重试 3 次）: ${err.message}`);
        this.netDownAt = Date.now();
        this.playErr = false;         
        if (this.netResumeTries === 0) {
          this.showVideoNotice('网络信号差，暂时无法播放，正在自动重试…');
        }
        this.scheduleNetResume();
      } else {
        
        const msg: string = `${ch.name} 取流失败：${err.message}`;
        this.showVideoNotice(msg);
        if (!this.revertToPlayingChannel(ch.name)) {
          this.bootMsg = msg;
          this.activeChannelId = '';
        }
      }
      Log.e(`[Index] playChannel 失败: ${err.message}`);
    } finally {
      if (requestId === this.playRequestId) {
        this.loading = false;
      }
    }
  }

  









  private revertToPlayingChannel(failedName: string): boolean {
    const back: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.lastPlayingId);
    

    if (back === undefined || back.id === this.activeChannelId) {
      return false;
    }
    this.activeChannelId = back.id;    
    this.currentName = back.name;
    this.playErr = false;              
    this.bootMsg = `${back.name} 播放中`;
    Log.i(`[Index] ★ ${failedName} 无信号 ⇒ 状态栏/选中回退到仍在播放的 ${back.name}`);
    return true;
  }

  










  

  private revertTargetName(): string {
    const back: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.lastPlayingId);
    return (back !== undefined && back.id !== this.activeChannelId) ? back.name : '';
  }

  






  private noticeNoSignal(failedName: string, failedId: string): string {
    const backName: string = this.revertTargetName();
    if (backName !== '') {
      this.showVideoNotice(`${failedName} 无信号，已切回 ${backName}`);
      this.noticeFallbackAt = Date.now();   
    } else if (failedId !== '' && failedId !== this.userPickedId) {
      






      this.playErr = false;
      this.bootMsg = `${failedName} 信号中断，正在自动重试…`;
      





      if (Date.now() - this.noticeFallbackAt > 5000) {
        this.showVideoNotice('信号中断，正在自动重试…');
      }
    } else {
      this.playErr = true;
      this.bootMsg = `${failedName} 暂无信号，请点击其他频道`;
      this.showVideoNotice(`${failedName} 暂无信号，请点击其他频道`);
    }
    return backName;
  }

  private fallbackToPlayingChannel(failedName: string, reason: string): boolean {
    const back: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.lastPlayingId);
    if (back === undefined || back.id === this.activeChannelId) {
      return false;
    }
    Log.w(`[Index] ★ ${failedName} 无信号（${reason}）⇒ 自动切回原台 ${back.name}`);
    this.playerRebuilds = 0;   
    this.retried = false;
    




    this.playChannel(back, false);   
    this.showVideoNotice(`${failedName} 无信号，已切回 ${back.name}`);
    this.noticeFallbackAt = Date.now();   
    return true;
  }

  

  private async agreeDisclaimer(): Promise<void> {
    const readOnly: boolean = this.disclaimerReadOnly;
    this.showDisclaimer = false;
    if (readOnly) {
      return;
    }
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    if (ctx === undefined) {
      return;
    }
    try {
      const store: preferences.Preferences = await preferences.getPreferences(ctx, 'palmtv');
      await store.put('disc', this.discVer);
      await store.flush();
      Log.i('[Index] 已记录免责声明同意状态');
    } catch (e) {
      Log.w(`[Index] 写免责声明标记失败: ${(e as Error).message}`);
    }
  }

  
  private refuseDisclaimer(): void {
    Log.i('[Index] 不同意内容来源声明 ⇒ 退出');
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    if (ctx !== undefined) {
      ctx.terminateSelf().catch((e: BusinessError) => {
        Log.w(`[Index] terminateSelf 失败: ${e.message}`);
      });
    }
  }

  

  private showVideoNotice(msg: string): void {
    this.videoNotice = msg;
    if (this.noticeTimer !== -1) {
      clearTimeout(this.noticeTimer);
    }
    this.noticeTimer = setTimeout(() => {
      this.videoNotice = '';
      this.noticeTimer = -1;
    }, 2000);
  }

  









  private armAutoRetry(ch: CctvChannel): void {
    
    if (this.isNetDownRecently()) {
      return;
    }
    if (this.retryTimer !== -1) {
      clearTimeout(this.retryTimer);
      this.retryTimer = -1;
    }
    




    const direct: boolean = isLocalDirectChannel(ch);
    const chId: string = ch.id;
    const before: number = direct ? 0 : this.server.getStat().total;
    this.retryTimer = setTimeout(() => {
      this.retryTimer = -1;
      
      if (this.hideAt > 0) {
        this.needRecoverOnShow = true;
        Log.i('[Index] 看门狗触发时已在后台 ⇒ 跳过重取（回前台再处理）');
        return;
      }
      

      if (this.activeChannelId !== chId) {
        Log.i('[Index] 看门狗触发时已换台 ⇒ 本次作废');
        return;
      }
      if (direct) {
        




        if (this.playing || this.lastPlayingId === chId) {
          this.retried = false;
          return;
        }
        const sec: number = Math.round(LOCAL_DIRECT_NOPIC_MS / 1000);
        Log.w(`[Index] ${ch.name} ${sec} 秒未出画 ⇒ 判无信号`);
        if (this.fallbackToPlayingChannel(ch.name, `${sec}s 未出画`)) {
          return;
        }
        

        this.noticeNoSignal(ch.name, ch.id);
        this.destroyPlayer();   
        return;
      }
      const after: number = this.server.getStat().total;
      if (after > before) {
        this.retried = false;   
        return;
      }
      if (this.retried) {
        
        Log.w('[Index] 自动重试后仍无分片 ⇒ 判无信号');
        if (this.fallbackToPlayingChannel(ch.name, '重取后仍无分片')) {
          return;
        }
        
        this.noticeNoSignal(ch.name, ch.id);
        this.destroyPlayer();
        return;
      }
      this.retried = true;
      Log.w('[Index] 8 秒内无分片解出 ⇒ 自动重取一次（首播连不上 CDN 节点的兜底）');
      this.playChannel(ch, false);   
    }, direct ? LOCAL_DIRECT_NOPIC_MS : 8000);
  }

  
  





  private async fetchEpg(pid: string, attempt: number = 1): Promise<void> {
    const chId: string = this.activeChannelId;
    


    if (this.epgInflightPid === pid) {
      Log.i(`[Index] EPG ${pid} 拉取进行中 ⇒ 跳过重复请求`);
      return;
    }
    this.epgInflightPid = pid;
    try {
      const ymd: string = ymdOf(0);
      
      const items: EpgItem[] = await fetchEpgRange(pid);
      this.lastEpgDay = ymd;          
      this.lastEpgFetchAt = Date.now(); 
      this.epgItems = items;
      
      if (this.replayStart > 0) {
        this.applyReplayStrip();
      } else {
        

        const nowIdx: number = items.findIndex((it: EpgItem) => this.epgRowState(it) === 2);
        if (nowIdx >= 0) {
          this.episodeNow = `${items[nowIdx].start} ${items[nowIdx].title}`;
          this.episodeNext = (nowIdx + 1 < items.length)
            ? `${items[nowIdx + 1].start} ${items[nowIdx + 1].title}` : '暂无';
        } else {
          this.episodeNow = '暂无节目单';
          this.episodeNext = '-';
        }
      }
      Log.i(`[Index] EPG ${pid} 共 ${items.length} 条${attempt > 1 ? `（第 ${attempt} 次尝试成功）` : ''}`);
      
      this.startEpgTicker();
    } catch (e) {
      const err = e as Error;
      Log.w(`[Index] EPG 失败(第 ${attempt}/3 次): ${err.message}`);
      if (attempt < 3) {
        this.episodeNow = 'EPG 获取失败，正在重试…';
        this.episodeNext = '-';
        if (this.epgRetryTimer !== -1) {
          clearTimeout(this.epgRetryTimer);
        }
        this.epgRetryTimer = setTimeout(() => {
          this.epgRetryTimer = -1;
          
          if (this.activeChannelId === '' || this.activeChannelId !== chId) {
            return;
          }
          this.fetchEpg(pid, attempt + 1);
        }, 2000 * attempt);
      } else {
        this.episodeNow = 'EPG 获取失败';
        this.episodeNext = '-';
      }
    } finally {
      
      if (this.epgInflightPid === pid) {
        this.epgInflightPid = '';
      }
    }
  }

  
  private startEpgTicker(): void {
    if (this.epgTimer !== -1) {
      return;
    }
    
    this.epgTimer = setInterval(() => { this.refreshEpgNow(); }, 10000);
  }

  






  private startReplay(it: EpgItem): void {
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined) {
      return;
    }
    if (isJstvChannel(ch) || isIptvChannel(ch)) {
      this.showVideoNotice('该频道不支持回看');
      return;
    }
    const nowSec: number = Math.floor(Date.now() / 1000);
    const nowMs: number = Date.now();
    const ended: boolean = it.endMs > 0 && it.endMs < nowMs;
    const onAir: boolean = it.startMs > 0 && nowMs >= it.startMs && nowMs < it.endMs;
    if (ended && it.replayable) {
      this.showEpg = false;
      
      this.replayKeyYmd = it.ymd;
      this.replayKeyStart = it.startMs;
      Log.i(`[Index] 回看 ${ch.name} ${it.title} ${it.start}-${it.end}（key=${it.ymd}#${it.startMs}）`);
      this.playChannel(ch, true, Math.floor(it.startMs / 1000), Math.floor(it.endMs / 1000), it.title);
    } else if (ended) {
      this.showVideoNotice('该节目暂不可回看');
    } else if (onAir) {
      this.showEpg = false;
      Log.i(`[Index] 时移 ${ch.name} ${it.title} ⇒ 从 ${nowSec - 300} 起播`);
      
      this.replayKeyYmd = '';
      this.replayKeyStart = 0;
      this.playChannel(ch, true, nowSec - 300, 0, it.title);
    } else {
      this.showVideoNotice('该节目尚未开始');
    }
  }

  
  private epgDays(): string[] {
    const seen: Set<string> = new Set<string>();
    const out: string[] = [];
    for (const it of this.epgItems) {
      if (it.ymd.length > 0 && !seen.has(it.ymd)) {
        seen.add(it.ymd);
        out.push(it.ymd);
      }
    }
    out.sort();
    return out;
  }

  





  private epgWatchDay(): string {
    if (this.replayStart <= 0) {
      return ymdOf(0);
    }
    return this.replayKeyYmd.length === 8 ? this.replayKeyYmd : ymdOfSec(this.replayStart);
  }

  






  private epgDayColor(d: string): string {
    if (d === this.epgWatchDay()) {
      return '#ff5c5c';
    }
    if (d === this.epgSelDay) {
      return '#a78bfa';
    }
    if (d === ymdOf(0)) {
      return '#3ddc84';
    }
    return '#999';
  }

  
  private epgDayBold(d: string): boolean {
    return d === this.epgWatchDay() || d === this.epgSelDay;
  }

  
  private epgDayBg(d: string): string {
    if (d !== this.epgSelDay) {
      return '#00000000';
    }
    return d === this.epgWatchDay() ? '#33ff5c5c' : '#33a78bfa';
  }

  
  private scrollEpgDayToSel(): void {
    const days: string[] = this.epgDays();
    const i: number = days.indexOf(this.epgSelDay);
    if (i < 0) {
      return;
    }
    setTimeout(() => {
      try {
        this.epgDayScroller.scrollToIndex(i, true, ScrollAlign.CENTER);
      } catch (e) {
        Log.w(`[Index] 日期行定位失败: ${(e as Error).message}`);
      }
    }, 200);
  }

  
  private epgOfDay(ymd: string): EpgItem[] {
    const out: EpgItem[] = [];
    for (const it of this.epgItems) {
      if (it.ymd === ymd) {
        out.push(it);
      }
    }
    out.sort((a: EpgItem, b: EpgItem) => a.startMs - b.startMs);
    return out;
  }

  
  private openEpg(): void {
    const days: string[] = this.epgDays();
    let sel: string = '';
    if (this.replayStart > 0) {
      const t: number = this.replayStart * 1000;
      for (const it of this.epgItems) {
        if (it.startMs > 0 && t >= it.startMs && t < it.endMs) {
          sel = it.ymd;
          break;
        }
      }
    }
    if (sel.length === 0) {
      const today: string = ymdOf(0);
      sel = days.indexOf(today) >= 0 ? today : (days.length > 0 ? days[0] : today);
    }
    this.epgSelDay = sel;
    this.showEpg = true;
    this.scrollEpgDayToSel();   
    this.scrollEpgToNow();
    
    this.logEpgDayStats('打开', sel);
  }

  
  private logEpgDayStats(tag: string, day: string): void {
    const list: EpgItem[] = this.epgOfDay(day);
    let c1: number = 0;
    let c2: number = 0;
    let c3: number = 0;
    let zero: number = 0;
    for (const it of list) {
      const st: number = this.epgRowState(it);
      if (st === 1) {
        c1++;
      } else if (st === 2) {
        c2++;
      } else if (st === 3) {
        c3++;
      }
      if (it.endMs <= it.startMs) {
        zero++;   
      }
    }
    Log.i(`[EPG] ${tag} sel=${day} 行=${list.length} 零长=${zero} 回看中=${c1} 直播中=${c2} 回看=${c3}` +
      ` key=${this.replayKeyYmd}#${this.replayKeyStart} start=${this.replayStart}`);
  }

  





















  private epgRowState(it: EpgItem): number {
    const nowMs: number = Date.now();
    
    if (this.replayStart > 0 && it.startMs > 0 && it.endMs > it.startMs) {
      const keyed: boolean = this.replayKeyYmd.length === 8 && this.replayKeyStart > 0;
      const t0: number = this.replayStart * 1000;
      if (keyed) {
        if (it.ymd === this.replayKeyYmd && it.startMs === this.replayKeyStart && t0 < it.endMs) {
          return 1;
        }
      } else if (t0 >= it.startMs - 5000 && t0 < it.endMs) {
        return 1;
      }
    }
    
    if (it.startMs <= 0 || it.endMs <= it.startMs) {
      return 0;
    }
    
    if (nowMs >= it.startMs && nowMs < it.endMs) {
      return 2;
    }
    
    if (it.endMs <= nowMs) {
      return it.replayable ? 3 : 4;
    }
    return 0;
  }

  
  private epgInReplay(it: EpgItem): boolean {
    return this.epgRowState(it) === 1;
  }

  




  private epgRows(): EpgRow[] {
    const list: EpgItem[] = this.epgOfDay(this.epgSelDay);
    


    const replaying: boolean = this.hasReplay();
    const rows: EpgRow[] = [];
    for (let i = 0; i < list.length; i++) {
      const it: EpgItem = list[i];
      const st: number = this.epgRowState(it);
      let color: string = '#c8c8c8';
      let bold: boolean = false;
      let label: string = '';
      let labelColor: string = '';
      let labelSize: number = 11;
      let labelBold: boolean = false;
      if (st === 1) {
        color = '#ff4444';
        bold = true;
        label = '回看中';
        labelColor = '#ff4444';
        labelBold = true;
      } else if (st === 2) {
        


        color = replaying ? '#3ddc84' : '#ff4444';
        bold = true;
        label = replaying ? '直播' : '直播中';
        labelColor = replaying ? '#3ddc84' : '#ff4444';
        labelBold = true;
      } else if (st === 3) {
        label = '回看';
        labelColor = '#2f6bff';
      } else if (st === 4) {
        label = '不可回看';
        labelColor = '#666666';
        labelSize = 10;
      }
      rows.push({
        key: `${it.ymd}#${it.startMs}#${i}#${st}#${color}`,
        startText: `${it.start}-${it.end}`,
        title: it.title,
        color: color,
        bold: bold,
        label: label,
        labelColor: labelColor,
        labelSize: labelSize,
        labelBold: labelBold,
        state: st,
        item: it
      } as EpgRow);
    }
    return rows;
  }

  
  private hasReplay(): boolean {
    return this.replayStart > 0;
  }

  
  private applyReplayStrip(): void {
    const t: number = this.replayStart * 1000;
    const items: EpgItem[] = this.epgItems;
    const day: string = ymdOfSec(this.replayStart);   
    for (let k = 0; k < items.length; k++) {
      const it: EpgItem = items[k];
      if (it.ymd === day && it.startMs > 0 && t >= it.startMs && t < it.endMs) {
        this.episodeNow = `${it.start} ${it.title}`;
        this.episodeNext = (k + 1 < items.length && items[k + 1].ymd === day)
          ? `${items[k + 1].start} ${items[k + 1].title}` : '暂无';
        return;
      }
    }
    if (this.episodeNow.length === 0 || this.episodeNow === '暂无节目单') {
      this.episodeNow = '回看中';
      this.episodeNext = '-';
    }
  }

  







  private shiftBy(deltaSec: number): void {
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined || isJstvChannel(ch) || isIptvChannel(ch)) {
      return;
    }
    const nowSec: number = Math.floor(Date.now() / 1000);
    const liveEdge: number = nowSec - 2;
    
    const base: number = this.shiftPendingSec > 0 ? this.shiftPendingSec
      : (this.replayStart > 0 ? this.replayStart : liveEdge);
    let target: number = base + deltaSec;
    const lo: number = nowSec - 7 * 24 * 3600;
    if (target > liveEdge) {
      target = liveEdge;
    }
    if (target < lo) {
      target = lo;
    }
    if (target === base) {
      this.gestureHint = target >= liveEdge ? '直播' : '已到回看最早处';
      return;
    }
    this.shiftPendingSec = target;
    this.shiftAccumSec += (target - base);
    


    if (this.replayStart > 0) {
      const d: number = target - this.replayStart;
      this.gestureHint = `时移 ${d >= 0 ? '+' : ''}${d} 秒`;
    } else {
      this.gestureHint = this.shiftAccumSec >= 0 ? '直播' : `时移 ${this.shiftAccumSec} 秒`;
    }
  }

  





  private applyShift(): void {
    const target: number = this.shiftPendingSec;
    this.shiftPendingSec = 0;
    this.shiftSteps = 0;
    if (target <= 0) {
      Log.i('[Index] 时移：本次无位移（已在边界）⇒ 不处理');
      return;
    }
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined) {
      return;
    }
    const nowSec: number = Math.floor(Date.now() / 1000);
    if (target >= nowSec - 2) {
      Log.i('[Index] 时移：目标已到直播沿 ⇒ 回直播');
      this.backToLive();
      return;
    }
    Log.i(`[Index] 时移落地 ⇒ 起播 playbacktime=${target}（落后直播 ${nowSec - target}s）`);
    this.playChannel(ch, true, target, 0, this.currentName);
  }

  





  private autoNextReplay(): void {
    const cur: number = this.replayStart;
    if (cur <= 0) {
      return;
    }
    
    if (!this.replayIsProgram) {
      Log.i('[Index] 时移窗口结束（非整档回看）⇒ 保持当前位置');
      return;
    }
    const nowSec: number = Math.floor(Date.now() / 1000);
    const list: EpgItem[] = this.epgItems;
    if (list.length === 0) {
      Log.i('[Index] 回看结束：节目单为空 ⇒ 回直播');
      this.backToLive();
      return;
    }
    let next: EpgItem | undefined = undefined;
    let nextStart: number = 0;
    for (const it of list) {
      if (it.startMs <= 0 || it.endMs <= it.startMs) {
        continue;
      }
      const s: number = Math.floor(it.startMs / 1000);
      const e: number = Math.floor(it.endMs / 1000);
      if (s > cur && e <= nowSec && it.replayable) {
        if (next === undefined || s < nextStart) {
          next = it;
          nextStart = s;
        }
      }
    }
    if (next === undefined) {
      Log.i(`[Index] 回看结束：没有下一档可回看（cur=${cur}）⇒ 回直播`);
      this.backToLive();
      return;
    }
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined) {
      return;
    }
    Log.i(`[Index] 回看结束 ⇒ 接下一档 ${next.title} ${next.start}-${next.end}`);
    this.replayKeyYmd = next.ymd;
    this.replayKeyStart = next.startMs;
    this.playChannel(ch, true, nextStart, Math.floor(next.endMs / 1000), next.title);
  }

  
  private backToLive(): void {
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined) {
      return;
    }
    Log.i(`[Index] 返回直播 ${ch.name}`);
    this.replayStart = 0;
    this.replayEnd = 0;
    this.replayKeyYmd = '';
    this.replayKeyStart = 0;
    this.playChannel(ch, true);
  }

  private stopEpgTicker(): void {
    if (this.epgTimer !== -1) {
      clearInterval(this.epgTimer);
      this.epgTimer = -1;
    }
    if (this.epgRetryTimer !== -1) {
      clearTimeout(this.epgRetryTimer);
      this.epgRetryTimer = -1;
    }
  }

  




  private refreshEpgNow(): void {
    const items: EpgItem[] = this.epgItems;
    if (items.length === 0) {
      return;
    }
    


    

    if (!this.loading && this.activeChannelId !== '' && Date.now() - this.lastEpgFetchAt > EPG_REFRESH_MS) {
      const chRefresh: CctvChannel | undefined =
        Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
      if (chRefresh !== undefined) {
        

        Log.i(`[Index] EPG 距上次网络刷新 ≥${Math.round(EPG_REFRESH_MS / 1000)}s ⇒ 重新拉取今天`);
        this.fetchEpgToday(chRefresh.pid);
      }
    }
    const nowMs: number = Date.now();
    let nowIdx: number = -1;
    let changed: boolean = false;
    const next: EpgItem[] = [];
    for (let i = 0; i < items.length; i++) {
      const it: EpgItem = items[i];
      

      const cur: boolean = this.epgRowState(it) === 2;
      if (cur) {
        nowIdx = i;
      }
      if (it.now !== cur) {
        changed = true;
      }
      next.push({
        title: it.title, start: it.start, end: it.end, now: cur,
        startMs: it.startMs, endMs: it.endMs, replayable: it.replayable, ymd: it.ymd
      } as EpgItem);
    }
    if (this.replayStart > 0) {
      
      this.applyReplayStrip();
    } else if (nowIdx >= 0) {
      const n: string = `${next[nowIdx].start} ${next[nowIdx].title}`;
      const nx: string = (nowIdx + 1 < next.length)
        ? `${next[nowIdx + 1].start} ${next[nowIdx + 1].title}` : '暂无';
      if (n !== this.episodeNow || nx !== this.episodeNext) {
        this.episodeNow = n;
        this.episodeNext = nx;
        Log.i(`[Index] 节目单跨点 ⇒ 正在播出: ${n}`);
      }
    }
    if (nowIdx < 0 && next.length > 0) {
      

      const last: EpgItem = next[next.length - 1];
      const d: Date = new Date();
      const ymd: string =
        `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
      if (last.endMs > 0 && nowMs >= last.endMs && ymd !== this.lastEpgDay) {
        const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
        if (ch !== undefined) {
          Log.i('[Index] 当天节目单已播完（跨天）⇒ 重新拉取 EPG');
          this.fetchEpg(ch.pid);
        }
      }
    }
    if (changed) {
      this.epgItems = next;
    }
  }

  






  private async toggleFullscreen(): Promise<void> {
    try {
      const win: ohWindow.Window = this.winObj !== null
        ? this.winObj : await ohWindow.getLastWindow(getContext(this) as common.UIAbilityContext);
      this.winObj = win;
      if (!this.isFullscreen) {
        await win.setPreferredOrientation(ohWindow.Orientation.AUTO_ROTATION_LANDSCAPE);
        await win.setWindowSystemBarEnable([]);
        await win.setWindowLayoutFullScreen(true);
        this.isFullscreen = true;
        Log.i('[Index] 进入全屏（横屏自动旋转）');
      } else {
        await win.setPreferredOrientation(ohWindow.Orientation.AUTO_ROTATION);
        await win.setWindowSystemBarEnable(['status', 'navigation']);
        await win.setWindowLayoutFullScreen(false);
        this.isFullscreen = false;
        
        this.screenLocked = false;
        this.controlsVisible = true;
        try {
          await win.setWindowBrightness(-1);
        } catch (e2) {
          Log.w('[Index] 恢复系统亮度失败');
        }
        this.curBrightness = -1;
        Log.i('[Index] 退出全屏');
      }
    } catch (e) {
      const err = e as BusinessError;
      Log.e(`[Index] 全屏切换失败: ${err.message}`);
    }
  }

  




  private async fetchEpgToday(pid: string): Promise<void> {
    if (this.epgInflightPid !== '' || this.epgTodayInflight) {
      return;   
    }
    this.epgTodayInflight = true;
    const chId: string = this.activeChannelId;
    const ymd: string = ymdOf(0);
    const url: string = `https://capi.yangshipin.cn/api/yspepg/program/${pid}/${ymd}`;
    try {
      const one: EpgItem[] = await fetchEpgItems(url, ymd);
      if (one.length === 0 || this.activeChannelId !== chId) {
        return;
      }
      

      const kept: EpgItem[] = [];
      for (const it of this.epgItems) {
        if (it.ymd !== ymd) {
          kept.push(it);
        }
      }
      const merged: EpgItem[] = epgDedupe(kept.concat(one));
      this.epgItems = merged;
      this.lastEpgFetchAt = Date.now();
      Log.i(`[Index] EPG 今日对齐完成（${one.length} 条，共 ${merged.length} 条）`);
      this.refreshEpgNow();   
    } catch (e) {
      Log.w(`[Index] EPG 今日刷新失败（不影响播放）: ${(e as Error).message}`);
    } finally {
      this.epgTodayInflight = false;
    }
  }

  



  private scrollEpgToNow(): void {
    


    const day: EpgItem[] = this.epgOfDay(this.epgSelDay);
    let idx: number = -1;
    if (this.replayStart > 0) {
      idx = day.findIndex((it: EpgItem) => this.epgInReplay(it));
    }
    if (idx < 0) {
      
      idx = day.findIndex((it: EpgItem) => this.epgRowState(it) === 2);
    }
    if (idx < 0) {
      idx = 0;
    }
    



    setTimeout(() => {
      try {
        this.epgListScroller.scrollToIndex(idx, false, ScrollAlign.CENTER);
        Log.i(`[Index] EPG 定位到第 ${idx + 1} 条（正在播出，居中）`);
      } catch (e) {
        const err = e as Error;
        Log.w(`[Index] EPG 定位到当前节目失败: ${err.message}`);
      }
    }, 250);
  }

  





  onPageShow(): void {
    const wasHidden: boolean = this.hideAt > 0;
    const away: number = wasHidden ? (Date.now() - this.hideAt) : 0;
    this.hideAt = 0;
    
    
    this.tClickChannel = 0;
    this.tSetupStart = 0;
    


    if (!wasHidden && this.avPlayer === null && this.activeChannelId === '') {
      Log.i('[Index] onPageShow ⇒ 冷启动（初始化由 bootSequence 负责）');
      return;
    }
    
    this.resetNetResume();
    
    this.server.setSuspended(false);
    
    const afShow: AudioFocus | null = this.audioFocus;
    if (afShow !== null) {
      afShow.activate();
    }
    
    const ctxShow: common.UIAbilityContext | undefined = this.hostContext();
    if (ctxShow !== undefined) {
      this.initTvSession(ctxShow).then(() => {
        const chShow: CctvChannel | undefined =
          Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
        const tsShow: TvSession | null = this.tvSession;
        if (tsShow !== null && chShow !== undefined) {
          tsShow.setChannel(chShow.name, chShow.id, this.iconMap[chShow.id]);
        }
      }).catch((e: Error) => {
        Log.w(`[Index] 回前台重建媒体卡失败（忽略）: ${e.message}`);
      });
    }
    
    if (this.epgItems.length > 0) {
      this.refreshEpgNow();
      this.startEpgTicker();
    }
    









    if (this.activeChannelId !== '') {
      this.needRecoverOnShow = false;
      if (away > REVIVE_SAME_URL_MAX_MS) {
        Log.i(`[Index] onPageShow ⇒ 后台 ${Math.round(away / 1000)}s（>${Math.round(REVIVE_SAME_URL_MAX_MS / 1000)}s）⇒ 当前频道重新拉流`);
        this.replayActiveChannel();
      } else {
        Log.i(`[Index] onPageShow ⇒ 后台 ${Math.round(away / 1000)}s（≤${Math.round(REVIVE_SAME_URL_MAX_MS / 1000)}s）⇒ 轻量恢复（复用本地 URL 重建播放器）`);
        this.reviveSameUrl();
      }
      return;
    }
    
    if (this.needRecoverOnShow) {
      this.needRecoverOnShow = false;
      Log.i(`[Index] onPageShow ⇒ 后台 ${Math.round(away / 1000)}s，恢复播放器（后台曾报错，未在后台重建）`);
      this.destroyPlayer().then(() => {
        setTimeout(() => { this.replayActiveChannel(); }, 300);
      });
      return;
    }
    Log.i(`[Index] onPageShow ⇒ 恢复播放（后台 ${Math.round(away / 1000)}s）`);
    this.resumePlayback();
  }

  








  onPageHide(): void {
    this.hideAt = Date.now();
    this.stopEpgTicker();   
    this.cancelNetResume(); 
    






    this.pauseTask = null;
    const p: media.AVPlayer | null = this.avPlayer;
    if (p !== null && p.state === 'playing') {
      this.pauseTask = p.pause().then(() => {
      }).catch((e: BusinessError) => {
        Log.w(`[Index] 退后台暂停失败: ${e.message}`);
      });
    }
    this.pausedByInterrupt = false;
    this.applyKeepScreenOn(false);
    const afHide: AudioFocus | null = this.audioFocus;
    if (afHide !== null) {
      afHide.deactivate();
    }
    this.server.abortPrewarm();
    this.server.setSuspended(true);
    const tsHide: TvSession | null = this.tvSession;
    if (tsHide !== null) {
      tsHide.destroy();
      this.tvSession = null;
    }
    Log.i('[Index] onPageHide ⇒ 立即退后台：已暂停、归还焦点、作废预热、挂起代理、销毁媒体卡');
  }

  



  private resumePlayback(): void {
    

    const task: Promise<void> | null = this.pauseTask;
    this.pauseTask = null;
    if (task !== null) {
      task.then(() => { this.doResumePlayback(); });
      return;
    }
    this.doResumePlayback();
  }

  
  private doResumePlayback(): void {
    if (this.hideAt > 0) {
      return;   
    }
    const p: media.AVPlayer | null = this.avPlayer;
    if (p === null) {
      return;
    }
    const s: string = p.state;
    if (s === 'prepared' || s === 'paused' || s === 'playing') {
      p.play().catch((e: BusinessError) => {
        Log.w(`[Index] 恢复播放失败(${e.message}) ⇒ 重新取流`);
        this.replayOrWait();   
      });
    } else if (s === 'idle' || s === 'stopped' || s === 'initialized') {
      this.replayOrWait();
    }
  }

  








  private reviveSameUrl(): void {
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined || this.videoSrc === '') {
      this.replayActiveChannel();   
      return;
    }
    const url: string = this.videoSrc;
    Log.i(`[Index] 轻量恢复 ⇒ 重建播放器（复用同一本地 URL，跳过 auth/签名/取流）`);
    this.bootMsg = `${ch.name} 正在恢复…`;
    this.tClickChannel = Date.now();
    if (isJstvChannel(ch)) {
      
      this.server.prewarmJstv(ch.streamId !== undefined ? ch.streamId : ch.id);
    }
    

    this.server.ensureStarted().then(() => {
      this.setupPlayer(url);
      this.armAutoRetry(ch);
      const ts: TvSession | null = this.tvSession;
      if (ts !== null) {
        ts.setChannel(ch.name, ch.id, this.iconMap[ch.id]);
      }
    }).catch((e: Error) => {
      Log.w(`[Index] 轻量恢复失败(${e.message}) ⇒ 完整重新拉流`);
      this.replayActiveChannel();
    });
  }

  
  private replayActiveChannel(): void {
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch !== undefined) {
      
      this.playChannel(ch, false, this.replayStart, this.replayEnd, this.currentName);
    }
  }

  
  private isNetDownRecently(): boolean {
    return this.netDownAt > 0 && (Date.now() - this.netDownAt) < NET_DOWN_WINDOW_MS;
  }

  



  private replayOrWait(): void {
    

    if (this.hideAt > 0) {
      this.needRecoverOnShow = true;
      Log.w('[Index] 已在后台 ⇒ 不重拉流（回前台再恢复）');
      return;
    }
    if (this.isNetDownRecently()) {
      Log.w('[Index] 网络刚失败 ⇒ 暂不重拉流（改为 5s 轮询续播）');
      this.scheduleNetResume();   
      return;
    }
    this.replayActiveChannel();
  }

  
  private cancelNetResume(): void {
    if (this.netResumeTimer !== -1) {
      clearTimeout(this.netResumeTimer);
      this.netResumeTimer = -1;
    }
  }

  
  private resetNetResume(): void {
    this.cancelNetResume();
    this.netResumeTries = 0;
    this.netDownAt = 0;
  }

  





  private scheduleNetResume(): void {
    this.cancelNetResume();
    const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (ch === undefined) {
      return;
    }
    if (this.netResumeTries >= NET_RESUME_MAX) {
      this.bootMsg = `${this.currentName} 网络不可用，请检查网络后重新点击频道`;
      Log.w('[Index] 网络恢复续播已达上限 ⇒ 停止自动重试');
      return;
    }
    this.netResumeTries++;
    const sec: number = Math.round(NET_RESUME_GAP_MS / 1000);
    const chId: string = ch.id;
    this.bootMsg = `${this.currentName} 网络异常，${sec}s 后自动重试（${this.netResumeTries}/${NET_RESUME_MAX}）`;
    Log.w(`[Index] 网络异常 ⇒ ${sec}s 后自动重试续播（第 ${this.netResumeTries}/${NET_RESUME_MAX} 次）`);
    this.netResumeTimer = setTimeout(() => {
      this.netResumeTimer = -1;
      if (this.activeChannelId !== chId || this.loading) {
        return;   
      }
      const c: CctvChannel | undefined = Channels.find((x: CctvChannel) => x.id === chId);
      if (c !== undefined) {
        this.playChannel(c, false);   
      }
    }, NET_RESUME_GAP_MS);
  }

  





  





  private isWide(): boolean {
    return this.isLandscape && !this.isFullscreen;
  }

  


  private readInsets(w: ohWindow.Window): void {
    try {
      const avoid: ohWindow.AvoidArea = w.getWindowAvoidArea(ohWindow.AvoidAreaType.TYPE_SYSTEM);
      this.insetTop = this.getUIContext().px2vp(avoid.topRect.height);
      this.insetBottom = this.getUIContext().px2vp(avoid.bottomRect.height);
      Log.i(`[Index] 安全区 top=${this.insetTop} bottom=${this.insetBottom}`);
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[Index] 读安全区失败: ${err.message}`);
    }
  }

  





  






  private videoAreaW(): number {
    if (this.videoZoneWidth > 0) {
      return this.videoZoneWidth;
    }
    const w: number = this.winW > 0 ? this.winW : 360;
    if (this.isFullscreen) {
      return w;                             
    }
    return this.isWide() ? w * 0.68 : w;    
  }

  private videoAreaH(): number {
    if (this.videoZoneHeight > 0) {
      return this.videoZoneHeight;
    }
    const h: number = this.winH > 0 ? this.winH : 640;
    if (this.isFullscreen) {
      return h;                             
    }
    if (this.isWide()) {
      



      return Math.max(90, h - this.insetBottom - STATUS_BAR_H0 - EPG_STRIP_H0 - 16);
    }
    return 210;                             
  }

  





  private videoBoxW(): number {
    const av: number[] = this.videoBox();
    return av[0];
  }

  private videoBoxH(): number {
    const av: number[] = this.videoBox();
    return av[1];
  }

  
  private videoBoxBottom(): number {
    return Math.max(0, Math.floor((this.videoAreaH() - this.videoBoxH()) / 2));
  }

  private videoBox(): number[] {
    const aw: number = this.videoAreaW();
    const ah: number = this.videoAreaH();
    let vw: number = this.videoW > 0 ? this.videoW : 16;
    let vh: number = this.videoH > 0 ? this.videoH : 9;
    
    if (this.videoArFix > 0) {
      vw = this.videoArFix;
      vh = 1;
    }
    let w: number = aw;
    let h: number = w * vh / vw;
    if (h > ah) {
      h = ah;
      w = h * vw / vh;
    }
    return [Math.floor(w), Math.floor(h)];
  }

  
  private showControls(): void {
    this.controlsVisible = true;
    if (this.controlsTimer !== -1) {
      clearTimeout(this.controlsTimer);
    }
    this.controlsTimer = setTimeout(() => {
      
      this.controlsVisible = false;
      this.controlsTimer = -1;
    }, 3000);
  }

  
  private applyVolume(): void {
    const p: media.AVPlayer | null = this.avPlayer;
    if (p === null) {
      return;
    }
    

    const s: string = p.state;
    if (s === 'prepared' || s === 'playing' || s === 'paused' || s === 'completed') {
      p.setVolume(this.muted ? 0 : this.volRatio);
    }
  }

  





  private setPlayerVolumeByRatio(ratio: number): void {
    this.volRatio = Math.max(0, Math.min(1, ratio));
    if (this.muted && this.volRatio > 0) {
      this.muted = false;   
    }
    this.applyVolume();
  }

  







  private recoverPlayer(reason: string): void {
    





    if (this.hideAt > 0) {
      this.needRecoverOnShow = true;
      Log.w(`[Index] 已在后台 ⇒ 不重建/不重拉，只登记待恢复: ${reason}`);
      return;
    }
    






    const cur: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
    if (cur !== undefined && isLocalDirectChannel(cur)) {
      Log.w(`[Index] ${cur.name} 直连源播放器报错(${reason}) ⇒ 立即回退原台（不重建）`);
      if (this.fallbackToPlayingChannel(cur.name, reason)) {
        return;
      }
      
      this.noticeNoSignal(cur.name, cur.id);
      this.destroyPlayer();
      return;
    }
    if (this.playerRebuilds >= 3) {
      Log.e(`[Index] 播放器重建已达上限(3): ${reason}`);
      



      if (this.fallbackToPlayingChannel(this.currentName, `重建上限(${reason})`)) {
        return;
      }
      this.playErr = true;
      this.bootMsg = `${this.currentName} 播放异常，请换台或重开应用`;
      this.showVideoNotice('播放器异常，无法自动恢复，请换台或重新打开应用');
      this.applyKeepScreenOn(false);
      const tsFail: TvSession | null = this.tvSession;
      if (tsFail !== null) {
        tsFail.setStopped();
      }
      
      this.destroyPlayer();
      return;
    }
    


    if (this.isNetDownRecently()) {
      Log.w(`[Index] 网络不可用期间不重建播放器，等待网络恢复续播: ${reason}`);
      this.playErr = false;
      this.bootMsg = `${this.currentName} 网络异常，正在等待网络恢复…`;
      this.scheduleNetResume();
      return;
    }
    this.playerRebuilds++;
    Log.w(`[Index] 播放器异常(${reason}) ⇒ 销毁重建并重拉流（第 ${this.playerRebuilds}/3 次）`);
    this.bootMsg = `${this.currentName} 播放异常，正在恢复（${this.playerRebuilds}/3）…`;
    this.destroyPlayer().then(() => {
      setTimeout(() => { this.replayActiveChannel(); }, 300);
    });
  }

  
  private async destroyPlayer(): Promise<void> {
    const p: media.AVPlayer | null = this.avPlayer;
    if (p === null) {
      return;
    }
    this.avPlayer = null;
    this.playing = false;
    this.setupGen++;   
    try {
      await p.release();
      Log.i('[Index] 已释放 AVPlayer（下次换台将重建）');
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[Index] release 失败（忽略）: ${err.message}`);
    }
  }

  
  private setupGen: number = 0;

  











  private async setupPlayer(url: string): Promise<void> {
    const myGen: number = ++this.setupGen;
    try {
      this.tSetupStart = Date.now();   
      Log.i(`[Index] ▶ setupPlayer[gen=${myGen}] 开始 at ${this.tSetupStart}`);

      




      if (this.avPlayer !== null) {
        const old: media.AVPlayer = this.avPlayer;
        this.avPlayer = null;
        this.playing = false;
        Log.i(`[Index] setupPlayer[gen=${myGen}] 旧实例 release 已异步发起（不阻塞）`);
        old.release()
          .then(() => {
            Log.i(`[Index] setupPlayer[gen=${myGen}] 旧实例 release 完成（异步）`);
          })
          .catch((e: BusinessError) => {
            Log.w(`[Index] setupPlayer[gen=${myGen}] 旧实例 release 失败（忽略）: ${e.message}`);
          });
      }

      const p: media.AVPlayer = await media.createAVPlayer();

      
      if (myGen !== this.setupGen) {
        Log.w(`[Index] setupPlayer[gen=${myGen}] 被新台取代（新 gen=${this.setupGen}）⇒ 释放并放弃`);
        try {
          await p.release();
        } catch (e) {
          
        }
        return;
      }

      p.on('stateChange', (state: string) => {
        
        if (myGen !== this.setupGen) {
          Log.i(`[Index] setupPlayer[gen=${myGen}] 旧实例 state=${state} 回调被忽略`);
          return;
        }
        this.onPlayerState(state);
      });
      p.on('error', (err: BusinessError) => {
        if (myGen !== this.setupGen) {
          return;
        }
        Log.e(`[Index] AVPlayer error ${err.code}: ${err.message}`);
        const st: string = this.avPlayer !== null ? this.avPlayer.state : 'idle';
        if (st === 'playing' || st === 'prepared') {
          Log.w(`[Index] 忽略瞬时网络错误（播放器状态 ${st}，仍在播）: ${err.code}`);
          return;
        }
        const now: number = Date.now();
        if (now - this.lastErrReplay < 10000) {
          Log.w('[Index] 距上次自动重连不足 10s，本次只告警');
          this.playErr = true;
          this.bootMsg = `${this.currentName} 播放中断`;
          return;
        }
        this.lastErrReplay = now;
        this.bootMsg = `${this.currentName} 信号中断，正在重连…`;
        this.playErr = false;
        Log.w('[Index] 播放中断 ⇒ 重新取流续播（网络刚失败则转 5s 轮询）');
        this.replayOrWait();
      });
      p.on('videoSizeChange', (w: number, h: number) => {
        if (myGen !== this.setupGen) {
          return;
        }
        if (w > 0 && h > 0) {
          this.videoW = w;
          this.videoH = h;
          Log.i(`[Index] 视频分辨率 ${w}x${h}`);
        }
      });
      






      p.on('audioInterrupt', (info: audio.InterruptEvent) => {
        if (myGen !== this.setupGen) {
          return;
        }
        const forced: boolean = info.forceType === audio.InterruptForceType.INTERRUPT_FORCE;
        Log.i(`[Index] 音频打断: event=${info.eventType} hint=${info.hintType} force=${info.forceType}`);
        if (info.hintType === audio.InterruptHint.INTERRUPT_HINT_PAUSE ||
          info.hintType === audio.InterruptHint.INTERRUPT_HINT_STOP) {
          
          this.pausedByInterrupt = (info.hintType === audio.InterruptHint.INTERRUPT_HINT_PAUSE);
          if (!forced) {
            const cur: media.AVPlayer | null = this.avPlayer;
            if (cur !== null && cur.state === 'playing') {
              cur.pause().catch((e: BusinessError) => {
                Log.w(`[Index] 打断暂停失败: ${e.message}`);
              });
            }
          }
          this.playing = false;
          this.bootMsg = `${this.currentName} 被其他应用中断，稍后自动恢复`;
        } else if (info.hintType === audio.InterruptHint.INTERRUPT_HINT_RESUME) {
          if (this.pausedByInterrupt) {
            this.pausedByInterrupt = false;
            Log.i('[Index] 音频打断结束 ⇒ 恢复播放');
            this.bootMsg = `${this.currentName} 正在恢复…`;
            this.resumePlayback();
          }
        }
      });

      this.avPlayer = p;
      Log.i(`[Index] setupPlayer[gen=${myGen}] 原生 AVPlayer 已创建`);

      

      const strategy: media.PlaybackStrategy = {
        preferredBufferDurationForPlaying: 2,
        showFirstFrameOnPrepare: true
      };
      const src: media.MediaSource = media.createMediaSourceWithUrl(url);
      await p.setMediaSource(src, strategy);
    } catch (e) {
      const err = e as BusinessError;
      this.playErr = true;
      this.bootMsg = `${this.currentName} 播放器初始化失败`;
      Log.e(`[Index] setupPlayer[gen=${myGen}] 失败 ${err.code}: ${err.message}`);
    }
  }

  
  private onPlayerState(state: string): void {
    const p: media.AVPlayer | null = this.avPlayer;
    if (p === null) {
      return;
    }
    if (state === 'initialized') {
      
      if (this.surfaceId !== '') {
        p.surfaceId = this.surfaceId;
        Log.i('[Index] AVPlayer 已挂载 surface');
      } else {
        Log.w('[Index] surfaceId 尚未就绪，先 prepare（onLoad 后补挂）');
      }
      

      const st2: media.PlaybackStrategy = {
        preferredBufferDurationForPlaying: 2,
        showFirstFrameOnPrepare: true
      };
      Log.i(`[Index] ▶ prepare 发起 at ${Date.now()}`);
      p.setPlaybackStrategy(st2)
        .catch((e: BusinessError) => {
          Log.w(`[Index] setPlaybackStrategy 失败（忽略，用 setMediaSource 那份）: ${e.message}`);
        })
        .then(() => {
          Log.i(`[Index] ▶ prepare 实际调用 at ${Date.now()}`);
          p.prepare().catch((e: BusinessError) => {
            Log.e(`[Index] prepare 失败: ${e.message}`);
            this.recoverPlayer(`prepare 失败: ${e.message}`);
          });
        });
    } else if (state === 'prepared') {
      
      this.videoArFix = this.pendingArFix;
      
      p.videoScaleType = media.VideoScaleType.VIDEO_SCALE_TYPE_FIT;   
      

      p.audioInterruptMode = audio.InterruptMode.SHARE_MODE;
      p.setVolume(this.muted ? 0 : this.volRatio);   
      p.play().catch((e: BusinessError) => { Log.e(`[Index] play 失败: ${e.message}`); });
    } else if (state === 'playing') {
      this.playing = true;
      this.playErr = false;
      
      this.lastPlayingId = this.activeChannelId;
      this.bootMsg = `${this.currentName} 播放中`;
      
      const now: number = Date.now();
      Log.i(`[Index] ◀ AVPlayer 开始播放 at ${now}` +
        (this.tClickChannel > 0 ? `｜点击→出画 ${now - this.tClickChannel}ms` : '') +
        (this.tSetupStart > 0 ? `｜setup→出画 ${now - this.tSetupStart}ms` : ''));
      this.playerRebuilds = 0;   
      this.resetNetResume();     
      
      this.showControls();
      
      this.applyKeepScreenOn(true);
      const tsPlay: TvSession | null = this.tvSession;
      if (tsPlay !== null) {
        tsPlay.setPlaying(true);
      }
    } else if (state === 'paused') {
      this.playing = false;
      this.applyKeepScreenOn(false);
      const tsPause: TvSession | null = this.tvSession;
      if (tsPause !== null) {
        tsPause.setPlaying(false);
      }
    } else if (state === 'completed') {
      



      this.playing = false;
      if (this.replayStart <= 0) {
        
        return;
      }
      if (this.replayIsProgram) {
        Log.i(`[Index] 回看播放结束（playbacktime=${this.replayStart}）⇒ 自动接下一档`);
        this.autoNextReplay();
      } else {
        const ch: CctvChannel | undefined = Channels.find((c: CctvChannel) => c.id === this.activeChannelId);
        if (ch === undefined) {
          return;
        }
        const nowSec: number = Math.floor(Date.now() / 1000);
        const target: number = Math.min(nowSec - 2, nowSec - this.replayDelaySec);
        Log.i(`[Index] 时移流结束 ⇒ 按当前位置继续 playbacktime=${target}（延迟 ${this.replayDelaySec}s，不跳直播）`);
        this.playChannel(ch, false, target, 0, this.currentName);
      }
    } else if (state === 'error') {
      this.playErr = true;
      




      if (this.lastPlayingId === this.activeChannelId) {
        this.lastPlayingId = '';
      }
      this.applyKeepScreenOn(false);
      
      this.recoverPlayer('state=error');
    }
  }

  
  private applyBrightness(v: number): void {
    this.curBrightness = v;
    if (this.winObj === null) {
      return;   
    }
    this.winObj.setWindowBrightness(v).catch((e: BusinessError) => {
      Log.w(`[Index] 设置亮度失败: ${e.message}`);
    });
  }

  
  @Builder
  statusBar() {
    Row({ space: 8 }) {
      






      Image($r('app.media.dot'))
        .width(8)
        .height(8)
        .fillColor(this.playErr ? '#ff3b3b' : (this.playing ? '#3ddc84' : '#888888'))
      Text(this.bootMsg)
        .fontSize(12)
        .fontColor('#888')
        
        .maxLines(1)
        .textAlign(TextAlign.Start)        
        .textOverflow({ overflow: TextOverflow.Ellipsis })
        .layoutWeight(1)                   

    }
    .width(this.videoBoxW())   
    

    .alignItems(VerticalAlign.Center)
    .justifyContent(FlexAlign.Start)   
    
    .padding({ left: 12, right: 12, top: this.isWide() ? 3 : 5, bottom: this.isWide() ? 3 : 5 })
    
    .constraintSize({ minHeight: this.isWide() ? 22 : 26 })
    .backgroundColor('#101010')
  }

  @Builder
  playerArea() {
    Stack({ alignContent: Alignment.Bottom }) {
      



      XComponent({ id: 'palm_player', type: XComponentType.SURFACE, controller: this.xcController })
        
        .width(this.videoBoxW())
        .height(this.videoBoxH())
        .margin({ bottom: this.videoBoxBottom() })   
        .backgroundColor('#000')
        .onLoad(() => {
          const sid: string = this.xcController.getXComponentSurfaceId();
          this.surfaceId = sid;
          Log.i(`[Index] XComponent surface 就绪: ${sid.substring(0, 24)}…`);
          const p: media.AVPlayer | null = this.avPlayer;
          if (p === null) {
            if (this.videoSrc !== '') {
              this.setupPlayer(this.videoSrc);   
            }
          } else if (p.state === 'initialized') {
            
            p.surfaceId = sid;
            Log.i('[Index] surfaceId 已补挂到 AVPlayer');
          }
        })
        
        .gesture(
          TapGesture({ fingers: 1, count: 1 })
            .onAction(() => { this.showControls(); })
        )
        
        .priorityGesture(
          PanGesture({ fingers: 1, direction: PanDirection.Vertical, distance: 8 })
            .onActionStart(() => {
              if (this.screenLocked) {
                this.showControls();
                return;
              }
              this.gestureStartRatio = this.volRatio;    
              this.gestureStartBri = this.curBrightness < 0 ? 0.5 : this.curBrightness;
              this.gestureActive = true;
            })
            .onActionUpdate((event: GestureEvent) => {
              if (this.screenLocked) {
                this.showControls();
                return;
              }
              if (!this.gestureActive) {
                return;
              }
              const step: number = -event.offsetY / 300;   
              const fx: number = (event.fingerList !== undefined && event.fingerList.length > 0)
                ? event.fingerList[0].localX : 0;
              if (fx > this.videoZoneWidth / 2) {
                const r: number = Math.max(0, Math.min(1, this.gestureStartRatio + step));
                const snap: number = Math.round(r * 20) / 20;   
                this.setPlayerVolumeByRatio(snap);
                this.gestureHint = `音量 ${Math.round(snap * 100)}%`;
              } else {
                const b: number = Math.max(0, Math.min(1, this.gestureStartBri + step));
                this.applyBrightness(b);
                this.gestureHint = `亮度 ${Math.round(b * 100)}%`;
              }
            })
            .onActionEnd(() => {
              this.gestureActive = false;
              const h: string = this.gestureHint;
              setTimeout(() => {
                if (this.gestureHint === h) {
                  this.gestureHint = '';
                }
              }, 800);
            })
        )
        



        .priorityGesture(
          PanGesture({ fingers: 1, direction: PanDirection.Horizontal, distance: 8 })
            .onActionStart(() => {
              this.shiftPendingSec = 0;
              this.shiftSteps = 0;
              this.shiftAccumSec = 0;   
            })
            .onActionUpdate((event: GestureEvent) => {
              if (this.screenLocked) {
                return;
              }
              
              const steps: number = Math.trunc(event.offsetX / 40);
              while (this.shiftSteps < steps) {
                this.shiftSteps++;
                this.shiftBy(10);
              }
              while (this.shiftSteps > steps) {
                this.shiftSteps--;
                this.shiftBy(-10);
              }
            })
            .onActionEnd(() => {
              this.applyShift();
              const h: string = this.gestureHint;
              setTimeout(() => {
                if (this.gestureHint === h) {
                  this.gestureHint = '';
                }
              }, 800);
            })
        )

      





      if (this.controlsVisible && !this.screenLocked) {
        Row({ space: 16 }) {
          Image(this.playing ? $r('app.media.pause') : $r('app.media.plyay'))
            .width(44).height(44).objectFit(ImageFit.Contain)
            .onClick(() => {
              const p: media.AVPlayer | null = this.avPlayer;
              if (p !== null) {
                if (this.playing) {
                  p.pause().catch((e: BusinessError) => { Log.w(`[Index] pause 失败: ${e.message}`); });
                  this.playing = false;
                  this.pausedByInterrupt = false;   
                } else {
                  p.play().catch((e: BusinessError) => { Log.w(`[Index] play 失败: ${e.message}`); });
                  this.playing = true;
                }
              }
              this.showControls();
            })
          Blank()   
          
          Image(this.muted ? $r('app.media.player_sound_off') : $r('app.media.player_sound_on'))
            .width(36).height(36).objectFit(ImageFit.Contain)
            .onClick(() => {
              this.muted = !this.muted;
              this.applyVolume();   
              this.showControls();
            })
          Image(this.isFullscreen ? $r('app.media.window') : $r('app.media.fullscreen'))
            .width(44).height(44).objectFit(ImageFit.Contain)
            .onClick(() => {
              this.toggleFullscreen();
              this.showControls();
            })
        }
        .width('100%')
        
        .padding({
          left: this.isFullscreen ? 40 : 10,
          right: this.isFullscreen ? 40 : 10,
          top: this.isFullscreen ? 8 : 2,
          bottom: this.isFullscreen ? 8 : 2
        })
        .backgroundColor('#00000088')
      }

      

      if (this.isFullscreen && this.controlsVisible) {
        Image(this.screenLocked ? $r('app.media.locked') : $r('app.media.unlock'))
          .width(28).height(28).objectFit(ImageFit.Contain)
          
          .position({ x: this.isFullscreen ? 40 : 12, y: '50%' })
          .translate({ y: '-50%' })
          .onClick(() => {
            this.screenLocked = !this.screenLocked;
            Log.i(`[Index] ${this.screenLocked ? '已锁屏（仅左上角可解锁）' : '已解锁'}`);
            setTimeout(() => { this.showControls(); }, 0);
          })
      }

      
      if (this.gestureHint !== '') {
        Text(this.gestureHint)
          .fontSize(13)
          .fontColor('#ffffff')
          .backgroundColor('#99000000')
          .borderRadius(8)
          .padding({ left: 12, right: 12, top: 6, bottom: 6 })
          .position({ x: '50%', y: '25%' })
          .translate({ x: '-50%' })
          .hitTestBehavior(HitTestMode.None)
      }

      


      if (this.videoSrc === '' && this.videoNotice === '') {
        Column() {
          Text('请选择频道开始观看')
            .fontSize(13)
            .fontColor('#888888')
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
        .hitTestBehavior(HitTestMode.None)
      }

      
      if (this.videoNotice !== '') {
        Column() {
          Text(this.videoNotice)
            .fontSize(14)
            .fontColor('#dddddd')
            .backgroundColor('#b0000000')
            .borderRadius(12)
            .padding({ left: 20, right: 20, top: 14, bottom: 14 })
            .textAlign(TextAlign.Center)
            .margin({ left: 16, right: 16 })
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
        .hitTestBehavior(HitTestMode.None)
      }
    }
    .width('100%')
    



    .layoutWeight(this.isWide() || this.isFullscreen ? 1 : 0)
    .height(this.isWide() || this.isFullscreen ? '100%' : 210)
    


    .onAreaChange((_oldArea: Area, newArea: Area) => {
      const zw: number = Number(newArea.width);
      const zh: number = Number(newArea.height);
      if (Math.abs(zw - this.videoZoneWidth) > 0.5) {
        this.videoZoneWidth = zw;
      }
      if (Math.abs(zh - this.videoZoneHeight) > 0.5) {
        this.videoZoneHeight = zh;
      }
    })
    .backgroundColor('#000')
  }

  @Builder
  channelIconItem(ch: CctvChannel) {
    Stack({ alignContent: Alignment.Center }) {
      if (this.iconMap[ch.id] !== undefined) {
        Image(this.iconMap[ch.id])
          .width('100%')
          .height('100%')
          
          .objectFit(ImageFit.Contain)
      } else {
        





        Text(ch.name)
          .fontSize(this.tileFontSize(ch.name))
          .fontColor('#333333')
          .fontWeight(FontWeight.Medium)
          .textAlign(TextAlign.Center)
          .maxLines(ch.name.length > 4 ? 2 : 1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .width(this.iconSize * 0.86)
      }
    }
    .width(this.iconSize)
    .height(this.iconSize)
    .borderRadius(this.iconSize / 2)
    .backgroundColor('#ffffff')
    .clip(true)
    .border({
      width: 2,
      color: this.activeChannelId === ch.id ? '#ff3b3b' : '#3a3a3a'
    })
    .onClick(() => {
      
      this.resetNetResume();
      this.playChannel(ch);
    })
  }

  

  private tileFontSize(name: string): number {
    const n: number = name.length;
    const per: number = n <= 4 ? Math.max(n, 1) : Math.ceil(n / 2);   
    const cap: number = n <= 4 ? 0.30 : 0.22;                         
    return Math.min(0.85 / per, cap) * this.iconSize;
  }

  

  private tabIdx(): number {
    return this.currentTab === TAB_CCTV ? 0 : (this.currentTab === TAB_SAT ? 1 : 2);
  }

  
  private tabSelIdx(): number {
    return this.aboutTab ? 3 : this.tabIdx();
  }

  
  private switchAbout(): void {
    if (this.aboutTab) {
      return;
    }
    this.aboutTab = true;
    Log.i('[Index] 切到「关于」页');
  }

  
  @Builder
  tabItem(label: string, tab: ChannelGroup) {
    Text(label)
      .fontSize(this.currentTab === tab ? 15 : 14)
      .fontWeight(this.currentTab === tab ? FontWeight.Medium : FontWeight.Normal)
      .fontColor(this.currentTab === tab ? '#ffffff' : '#a8a8a8')
      .textAlign(TextAlign.Center)
      .layoutWeight(1)
      .onClick(() => { this.switchTab(tab); })
  }

  
  @Builder
  tabAboutItem() {
    Text('关于')
      .fontSize(this.aboutTab ? 15 : 14)
      .fontWeight(this.aboutTab ? FontWeight.Medium : FontWeight.Normal)
      .fontColor(this.aboutTab ? '#ffffff' : '#a8a8a8')
      .textAlign(TextAlign.Center)
      .layoutWeight(1)
      .onClick(() => { this.switchAbout(); })
  }

  @Builder
  channelTabsAndList() {
    
    Stack({ alignContent: Alignment.TopStart }) {
      Row()
        .width(this.tabBarW > 0 ? this.tabBarW / 4 : 0)
        .height(34)
        .backgroundColor('#2f6bff')
        .borderRadius(8)
        .position({ x: 3 + this.tabSelIdx() * (this.tabBarW / 4), y: 3 })
        .animation({ duration: 220, curve: Curve.EaseInOut })
      Row() {
        this.tabItem('视', TAB_CCTV);
        this.tabItem('卫视', TAB_SAT);
        this.tabItem('地方', TAB_LOCAL);
        this.tabAboutItem();
      }
      .width('100%')
      .height(40)
      .padding({ left: 3, right: 3 })
    }
    .width('100%')          
    .height(40)
    .backgroundColor('#262626')
    .borderRadius(11)
    .onAreaChange((_old: Area, now: Area) => {
      const w: number = Number(now.width) - 6;
      if (w > 0 && Math.abs(w - this.tabBarW) > 0.5) {
        this.tabBarW = w;
      }
    })
    .margin({ top: 6, bottom: 4 })

    if (this.aboutTab) {
      this.aboutView();
    } else if (this.list.length === 0) {
      Text('该分组暂无频道')
        .fontSize(11)
        .fontColor('#666')
        .padding(12)
    } else {
      


      Grid() {
        ForEach(this.list, (ch: CctvChannel) => {
          GridItem() {
            this.channelIconItem(ch);
          }
          .padding({ top: 3, bottom: 3 })   
        }, (ch: CctvChannel) => ch.id)
      }
      
      .columnsTemplate(this.isWide() ? '1fr 1fr 1fr' : '1fr 1fr 1fr 1fr 1fr')
      .columnsGap(0)
      .rowsGap(0)
      .width('100%')
      .layoutWeight(1)
      .scrollBar(BarState.Off)
    }
  }

  @Builder
  epgStrip() {
    

    Row({ space: 10 }) {
      Column({ space: 4 }) {
        Row({ space: 6 }) {
          Text(this.replayStart > 0 ? '回看中' : '正在播出')
            .fontSize(12)
            .fontColor(this.replayStart > 0 ? '#2f6bff' : '#ff4444')
          Text(this.episodeNow)
            .fontSize(13)
            .fontColor('#e0e0e0')
            .fontWeight(FontWeight.Bold)   
            .layoutWeight(1)
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
        }
        .width('100%')
        
        if (!this.isWide()) {
        Row({ space: 4 }) {
          Text('接下来')
            .fontSize(12)
            .fontColor('#3ddc84')           
          




          Image($r('app.media.tri_right'))
            .width(8)
            .height(8)
            .fillColor('#3ddc84')
          Text(this.episodeNext)
            .fontSize(12)
            .fontColor('#888888')
            .layoutWeight(1)
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
        }
        .width('100%')
        }   
      }
      .layoutWeight(1)
      .alignItems(HorizontalAlign.Start)

      


      if (this.replayStart > 0) {
        Text('返回直播')
          .fontSize(12)
          .fontColor('#3ddc84')
          .onClick(() => { this.backToLive(); })
      }
      Text('节目单 ☰')                       
        .fontSize(12)
        .fontColor('#2f6bff')
        .onClick(() => {
          this.openEpg();   
        })
    }
    .width(this.videoBoxW())   
    .alignItems(VerticalAlign.Center)       
    
    .padding({ left: 10, right: 10, top: this.isWide() ? 5 : 10, bottom: this.isWide() ? 5 : 10 })
    .backgroundColor('#181818')
    .borderRadius(8)
  }

  
  @Builder
  aboutTitle(t: string) {
    Text(t)
      .fontSize(12)
      .fontColor('#2f6bff')
      .width('100%')
      .margin({ top: 6 })
  }

  
  @Builder
  aboutView() {
    Scroll() {
      Column({ space: 8 }) {
        Row({ space: 10 }) {
          


          Image($r('app.media.app_icon'))
            .width(48)
            .height(48)
            .borderRadius(10)
            .interpolation(ImageInterpolation.High)
          Column({ space: 3 }) {
            Text('掌上电视').fontSize(16).fontWeight(FontWeight.Medium).fontColor('#ffffff')
            Text(`版本 ${this.appVersion}`).fontSize(12).fontColor('#8a8a8a')
            Text('鸿蒙版 · com.RickyOne.PalmTV').fontSize(11).fontColor('#666666')
            

            Row({ space: 5 }) {
              Text('版权人：飘渺峰').fontSize(11).fontColor('#666666')
              Image($r('app.media.copyright'))
                .width(16)
                .height(16)
                .borderRadius(4)
                .clip(true)
                .interpolation(ImageInterpolation.High)
            }
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)
        }
        .width('100%')
        .alignItems(VerticalAlign.Center)

        this.aboutTitle('技术说明');
        Text('· 客户端：ArkTS（界面与取流编排）\n' +
          '· 播放器：系统 AVPlayer（Surface 原生渲染）\n' +
          '· 数据来源：各电视台/内容方公开发布的直播地址')
          .fontSize(12)
          .fontColor('#bbbbbb')
          .textAlign(TextAlign.Start)
          .width('100%')
        


        Row({ space: 8 }) {
          Text('· 支持自定义 IPTV 源').fontSize(12).fontColor('#bbbbbb')
          Text('添加 / 编辑')
            .fontSize(11)
            .fontColor('#ffffff')
            .padding({ left: 12, right: 12, top: 5, bottom: 5 })
            .borderRadius(6)
            .backgroundColor('#2f6bff')
            .onClick(() => { this.openIptvEditor(); })
        }
        .width('100%')
        .justifyContent(FlexAlign.Start)
        
        Text(`已载入 ${this.iptvLocalCount()} 个地方台（自定义 ${this.iptvUserCount()} 条）`)
          .fontSize(11)
          .fontColor('#8a8a8a')
          .width('100%')

        this.aboutTitle('账号与登录');
        

        Row({ space: 10 }) {
          Text('微信登录')
            .fontSize(13)
            .fontColor('#ffffff')
            .backgroundColor('#07c160')
            .borderRadius(18)
            .padding({ left: 16, right: 16, top: 8, bottom: 8 })
            .textAlign(TextAlign.Center)
            .layoutWeight(1)
            .onClick(() => { this.notImplemented('微信登录'); })
          Text('华为账号登录')
            .fontSize(13)
            .fontColor('#ffffff')
            .backgroundColor('#cf0a2c')
            .borderRadius(18)
            .padding({ left: 16, right: 16, top: 8, bottom: 8 })
            .textAlign(TextAlign.Center)
            .layoutWeight(1)
            .onClick(() => { this.notImplemented('华为账号登录'); })
        }
        .width('100%')
        Text('· 登录用于跨设备同步「收藏」与偏好；未登录也可正常观看\n' +
          '· 收藏、登录同步将在后续版本提供')
          .fontSize(11)
          .fontColor('#8a8a8a')
          .textAlign(TextAlign.Start)
          .width('100%')

        this.aboutTitle('内容来源与免责');
        Text('查看完整声明 >')
          .fontSize(12)
          .fontColor('#2f6bff')
          .padding({ top: 2, bottom: 2 })
          
          .onClick(() => { this.disclaimerReadOnly = true; this.showDisclaimer = true; })

        this.aboutTitle('举报 / 联系');
        Text(CONTACT_EMAIL)
          .fontSize(13)
          .fontColor('#8ab4ff')
          .copyOption(CopyOptions.LocalDevice)
      }
      .width('100%')
      .padding({ left: 12, right: 12, top: 4, bottom: 12 })
      .alignItems(HorizontalAlign.Start)
    }
    .width('100%')
    .layoutWeight(1)
    .scrollBar(BarState.Auto)
  }

  
  
  

  

  private reloadCustomIptv(): void {
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    if (ctx === undefined) {
      Log.w('[iptv] 拿不到 UIAbilityContext ⇒ 跳过自定义源载入');
      return;
    }
    const entries: IptvEntry[] = iptvLoadFile(ctx);
    const n: number = mergeIntoChannels(entries);
    this.list = channelsByGroup(this.currentTab);   
    Log.i(`[iptv] 自定义源：文件 ${entries.length} 条 ⇒ 并表 ${n} 条（内置优先去重）｜${iptvFilePath(ctx)}`);
  }

  
  private iptvLocalCount(): number {
    return Channels.filter((c: CctvChannel) => c.group === 'local').length;
  }

  
  private iptvUserCount(): number {
    return userChannelCount();
  }

  
  private openIptvEditor(): void {
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    this.iptvRows = ctx === undefined ? [] : iptvLoadFile(ctx);
    this.iptvSel = -1;
    this.iptvName = '';
    this.iptvUrl = '';
    this.iptvErr = '';
    this.iptvHint = '';
    this.iptvImportText = '';
    this.iptvShowImport = false;
    this.showIptv = true;
  }

  
  private readIptvInputs(): IptvEntry | undefined {
    const url: string = this.iptvUrl.trim();
    const bad: string | null = iptvValidate(url);
    if (bad !== null) {
      this.iptvErr = bad;
      return undefined;
    }
    return { name: iptvNameOrHost(iptvStripQuality(this.iptvName), url), url: url } as IptvEntry;
  }

  private iptvAdd(): void {
    const e: IptvEntry | undefined = this.readIptvInputs();
    if (e === undefined) {
      return;
    }
    const key: string = e.url.toLowerCase();
    for (let i = 0; i < this.iptvRows.length; i++) {
      if (this.iptvRows[i].url.toLowerCase() === key) {
        this.iptvErr = '该地址已在列表里。';
        return;
      }
    }
    const next: IptvEntry[] = this.iptvRows.slice();
    next.push(e);
    this.iptvRows = next;
    this.iptvSel = next.length - 1;
    this.iptvName = '';
    this.iptvUrl = '';
    this.iptvErr = '';
    


    this.iptvHint = `✓ 已添加第 ${next.length} 条：${e.name}（共 ${next.length} 条，未保存）`;
  }

  private iptvUpdate(): void {
    if (this.iptvSel < 0 || this.iptvSel >= this.iptvRows.length) {
      this.iptvErr = '请先在列表里选中要修改的那条。';
      return;
    }
    const e: IptvEntry | undefined = this.readIptvInputs();
    if (e === undefined) {
      return;
    }
    const key: string = e.url.toLowerCase();
    for (let i = 0; i < this.iptvRows.length; i++) {
      if (i !== this.iptvSel && this.iptvRows[i].url.toLowerCase() === key) {
        this.iptvErr = '该地址已在列表里。';
        return;
      }
    }
    const next: IptvEntry[] = this.iptvRows.slice();
    next[this.iptvSel] = e;
    this.iptvRows = next;
    this.iptvErr = '';
    this.iptvHint = `✓ 已更新第 ${this.iptvSel + 1} 条：${e.name}（共 ${next.length} 条，未保存）`;
  }

  private iptvRemove(): void {
    if (this.iptvSel < 0 || this.iptvSel >= this.iptvRows.length) {
      this.iptvErr = '请先在列表里选中要删除的那条。';
      return;
    }
    const no: number = this.iptvSel + 1;
    const who: string = this.iptvRows[this.iptvSel].name.length > 0
      ? this.iptvRows[this.iptvSel].name : '(未命名)';
    const next: IptvEntry[] = this.iptvRows.slice();
    next.splice(this.iptvSel, 1);
    this.iptvRows = next;
    this.iptvSel = -1;
    this.iptvName = '';
    this.iptvUrl = '';
    this.iptvErr = '';
    this.iptvHint = `✓ 已删除第 ${no} 条：${who}（剩 ${next.length} 条，未保存）`;
  }

  
  private iptvImport(): void {
    const parsed: IptvEntry[] = parseM3u(this.iptvImportText);
    if (parsed.length === 0) {
      this.iptvErr = '没解析到条目（需要 #EXTINF:-1,频道名 与地址各占一行）';
      return;
    }
    const next: IptvEntry[] = this.iptvRows.slice();
    for (let i = 0; i < parsed.length; i++) {
      let dup: boolean = false;
      for (let j = 0; j < next.length; j++) {
        if (next[j].url.toLowerCase() === parsed[i].url.toLowerCase()) {
          dup = true;
          break;
        }
      }
      if (!dup) {
        next.push(parsed[i]);
      }
    }
    this.iptvRows = next;
    this.iptvImportText = '';
    this.iptvShowImport = false;
    this.iptvErr = '';
    this.iptvHint = `已导入 ${parsed.length} 条`;
  }

  
  private iptvSave(): void {
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    if (ctx === undefined) {
      this.iptvErr = '无法获取应用上下文';
      return;
    }
    const count: number = this.iptvRows.length;
    if (!iptvSaveFile(ctx, this.iptvRows)) {
      this.iptvErr = `保存失败（目录不可写？）：${iptvFilePath(ctx)}`;
      return;
    }
    this.reloadCustomIptv();
    this.showIptv = false;
    this.showVideoNotice(`已保存自定义 IPTV 源（自定义 ${count} 条）`);
    Log.i(`[iptv] 自定义源已保存：${count} 条`);
  }

  





  @Builder
  iptvBtn(label: string, cb: () => void, kind: string) {
    Text(label)
      .fontSize(12)
      .fontColor(kind === 'primary' ? '#ffffff' : (kind === 'danger' ? '#ff6b6b' : '#cfcfcf'))
      .padding({ left: 12, right: 12, top: 7, bottom: 7 })
      .borderRadius(6)
      .backgroundColor(kind === 'primary' ? '#2f6bff' : '#00000000')
      .border({
        width: 1,
        color: kind === 'primary' ? '#2f6bff' : (kind === 'danger' ? '#5c2a2a' : '#3a3a3a')
      })
      .onClick(() => { cb(); })
  }

  












  @Builder
  iptvModal() {
    Column({ space: 8 }) {
      






      Text('自定义 IPTV 源').fontSize(16).fontWeight(FontWeight.Medium).fontColor('#ffffff')
        .flexShrink(0)
      if (!this.isWide()) {
        Text('填写电视台/运营方公开发布的直播直链（.m3u8 或 .ts）。支持多路，保存后立即生效、无需重启。')
          .fontSize(11)
          .fontColor('#bbbbbb')
          .textAlign(TextAlign.Start)
          .width('100%')
          .flexShrink(0)
      }

      

      List({ space: 0 }) {
        ForEach(this.iptvRows, (e: IptvEntry, i: number) => {
          ListItem() {
            Text(`${i + 1}. ${e.name.length > 0 ? e.name : '(未命名)'}    ${e.url}`)
              .fontSize(11)
              .fontColor(this.iptvSel === i ? '#ffffff' : '#bbbbbb')
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
              .width('100%')
              .padding({ left: 6, right: 6, top: 7, bottom: 7 })
              .borderRadius(4)
              .backgroundColor(this.iptvSel === i ? '#2f6bff' : '#00000000')
              .onClick(() => {
                this.iptvSel = i;
                this.iptvName = e.name;
                this.iptvUrl = e.url;
                this.iptvErr = '';
                this.iptvHint = '';
              })
          }
        





        }, (e: IptvEntry, i: number) => `${i}-${e.name}-${e.url}`)
      }
      .height(this.isWide() ? 90 : 140)
      .width('100%')
      .scrollBar(BarState.Auto)
      .backgroundColor('#0a0a0a')
      .borderRadius(6)
      .padding(4)
      .flexShrink(0)      

      

      Scroll() {
        Column({ space: 8 }) {
          





          Row({ space: 8 }) {
            Text('频道名').fontSize(12).fontColor('#bbbbbb').width(52)
            TextInput({ text: $$this.iptvName, placeholder: '留空则自动取域名' })
              .layoutWeight(1)
              .height(36)
              .fontSize(12)
              .placeholderFont({ size: 12 })
              .backgroundColor('#0f3460')
              .fontColor('#eeeeee')
              .placeholderColor('#7a7a7a')
              .borderRadius(6)
          }
          .width('100%')

          Row({ space: 8 }) {
            Text('播放地址').fontSize(12).fontColor('#bbbbbb').width(52)
            TextInput({ text: $$this.iptvUrl, placeholder: 'http:// 或 https:// 开头的 m3u8 / ts' })
              .layoutWeight(1)
              .height(36)
              .fontSize(12)
              .placeholderFont({ size: 12 })
              .backgroundColor('#0f3460')
              .fontColor('#eeeeee')
              .placeholderColor('#7a7a7a')
              .borderRadius(6)
          }
          .width('100%')

          
          Row({ space: 8 }) {
            this.iptvBtn('添加到列表', () => { this.iptvAdd(); }, 'primary')
            this.iptvBtn('更新选中', () => { this.iptvUpdate(); }, 'ghost')
            this.iptvBtn('删除选中', () => { this.iptvRemove(); }, 'danger')
          }
          .width('100%')
          .justifyContent(FlexAlign.Start)

          
          Text(this.iptvShowImport ? '粘贴 m3u 文本（#EXTINF:-1,频道名 换行 地址）' : '从 m3u 文本导入 ▾')
            .fontSize(11)
            .fontColor('#2f6bff')
            .width('100%')
            .onClick(() => { this.iptvShowImport = !this.iptvShowImport; })
          if (this.iptvShowImport) {
            TextArea({ text: $$this.iptvImportText, placeholder: '把 m3u 内容粘到这里' })
              .height(72)
              .width('100%')
              .fontSize(11)
              .placeholderFont({ size: 11 })
              .backgroundColor('#0f3460')
              .fontColor('#eeeeee')
              .placeholderColor('#7a7a7a')
              .borderRadius(6)
              .margin({ bottom: 8 })
            Row({ space: 8 }) {
              this.iptvBtn('导入到列表', () => { this.iptvImport(); }, 'primary')
              this.iptvBtn('关闭', () => { this.iptvShowImport = false; }, 'ghost')
            }
            .width('100%')
            .justifyContent(FlexAlign.Start)
          }

          
          Text(this.iptvErr.length > 0
            ? this.iptvErr
            : (this.iptvHint.length > 0
              ? this.iptvHint
              : `当前 ${this.iptvRows.length} 条自定义源。\n· 支持 m3u8 / ts 直播直链；保存后立即生效，无需重启\n· 也可用文本编辑器直接编辑：${this.iptvPathText()}`))
            .fontSize(10)
            .fontColor(this.iptvErr.length > 0 ? '#ff3b3b' : '#8a8a8a')
            .textAlign(TextAlign.Start)
            .width('100%')
        }
        .width('100%')
      }
      





      .flexShrink(1)
      .constraintSize({ maxHeight: this.isWide() ? 110 : 420 })
      .width('100%')
      .scrollBar(BarState.Auto)

      
      Row({ space: 10 }) {
        Blank()
        this.iptvBtn('取消', () => { this.showIptv = false; }, 'ghost')
        this.iptvBtn('保存并生效', () => { this.iptvSave(); }, 'primary')
      }
      .width('100%')
      .flexShrink(0)      
    }
    .width('90%')
    




    .constraintSize({ maxHeight: '92%' })
    .padding(16)
    .borderRadius(14)
    .backgroundColor('#161616')
  }

  
  private iptvPathText(): string {
    const ctx: common.UIAbilityContext | undefined = this.hostContext();
    return ctx === undefined ? 'iptv-local.m3u' : iptvFilePath(ctx);
  }

  
  private notImplemented(name: string): void {
    this.getUIContext().getPromptAction().showToast({ message: `${name}：后续版本开放`, duration: 1500 });
    Log.i(`[Index] 点击未实现功能: ${name}`);
  }

  
  @Builder
  disclaimerModal() {
    Column({ space: 10 }) {
      Text('内容来源与免责声明')
        .fontSize(16)
        .fontWeight(FontWeight.Medium)
        .fontColor('#ffffff')
      Scroll() {
        Text(DISCLAIMER_TEXT)
          .fontSize(12)
          .fontColor('#cccccc')
          .textAlign(TextAlign.Start)
          .width('100%')
      }
      .height(250)
      .width('100%')
      .scrollBar(BarState.Auto)
      
      Text(`${CONTACT_LABEL}${CONTACT_EMAIL}`)
        .fontSize(12)
        .fontColor('#8ab4ff')
        .copyOption(CopyOptions.LocalDevice)
      Text(this.disclaimerReadOnly ? '以上为当前生效的声明内容' : '继续使用即表示您已阅读并同意以上说明')
        .fontSize(10)
        .fontColor('#777777')
      Row({ space: 10 }) {
        

        if (!this.disclaimerReadOnly) {
          Text('不同意并退出')
            .fontSize(13)
            .fontColor('#999999')
            .padding({ left: 16, right: 16, top: 8, bottom: 8 })
            .borderRadius(18)
            .backgroundColor('#2a2a2a')
            .onClick(() => { this.refuseDisclaimer(); })
        }
        Text(this.disclaimerReadOnly ? '关闭' : '我已阅读并同意')
          .fontSize(13)
          .fontColor('#ffffff')
          .padding({ left: 16, right: 16, top: 8, bottom: 8 })
          .borderRadius(18)
          .backgroundColor('#2f6bff')
          .onClick(() => { this.agreeDisclaimer(); })
      }
      .margin({ top: 2 })
    }
    .width('86%')
    .padding(16)
    .borderRadius(14)
    .backgroundColor('#161616')
  }

  @Builder
  epgModal() {
    Column({ space: 10 }) {
      Row({ space: 8 }) {
        Text(`${this.currentName} · 节目单`).fontSize(14).fontColor('#e0e0e0').layoutWeight(1)
        Text('关闭').fontSize(13).fontColor('#2f6bff')
          .onClick(() => { this.showEpg = false; })
      }
      .width('100%')
      


      List({ space: 6, scroller: this.epgDayScroller }) {
        ForEach(this.epgDays(), (d: string) => {
          ListItem() {
            Column({ space: 1 }) {
              Text(dayHead(d))
                .fontSize(12)
                .fontColor(this.epgDayColor(d))
                .fontWeight(this.epgDayBold(d) ? FontWeight.Bold : FontWeight.Normal)
              Text(dayDate(d))
                .fontSize(11)
                .fontColor(this.epgDayColor(d))
            }
            .padding({ left: 10, right: 10, top: 4, bottom: 4 })
            .borderRadius(8)
            .backgroundColor(this.epgDayBg(d))
            .onClick(() => {
              this.epgSelDay = d;
              this.scrollEpgToNow();
              this.logEpgDayStats('切日', d);
            })
          }
        }, (d: string) => d)
      }
      .width('100%')
      .height(46)
      .listDirection(Axis.Horizontal)
      .scrollBar(BarState.Off)

      



      List({ space: 0, scroller: this.epgListScroller }) {
        ForEach(this.epgRows(), (row: EpgRow) => {
          ListItem() {
            

            Column() {
              Row({ space: 8 }) {
                


                Text(row.startText)
                  .fontSize(11)
                  .fontColor(row.color)
                  .width(84)
                Text(row.title)
                  .fontSize(12)
                  .fontColor(row.color)
                  .fontWeight(row.bold ? FontWeight.Bold : FontWeight.Normal)
                  .layoutWeight(1)
                  .maxLines(2)
                  .textOverflow({ overflow: TextOverflow.Ellipsis })
                


                if (row.label.length > 0) {
                  Text(row.label)
                    .fontSize(row.labelSize)
                    .fontColor(row.labelColor)
                    .fontWeight(row.labelBold ? FontWeight.Bold : FontWeight.Normal)
                }
              }
              .width('100%')
              .padding({ left: 2, right: 2, top: 7, bottom: 7 })
              Divider().color('#2f2f2f').strokeWidth(0.5)
            }
            .width('100%')
            .onClick(() => {
              
              if (row.state === 1 || row.state === 2 || row.state === 3) {
                this.startReplay(row.item);
              }
            })
          }
        }, (row: EpgRow) => row.key)
      }
      .width('100%')
      .layoutWeight(1)
      
      .scrollBar(BarState.Off)
    }
    

    .width(this.isWide() ? this.videoBoxW() : '92%')
    .height(this.isWide() ? '86%' : '72%')
    .padding(14)
    .backgroundColor('#1e1e1e')
    .borderRadius(12)
  }

  build() {
    Stack() {
      




      Flex({
        direction: this.isWide() ? FlexDirection.Row : FlexDirection.Column,
        justifyContent: FlexAlign.Start
      }) {
        
        Column({ space: this.isWide() ? 4 : 8 }) {
          if (!this.isFullscreen) {
            this.statusBar();
          }
          this.playerArea();
          if (!this.isFullscreen) {
            this.epgStrip();   
          }
        }
        .width('100%')
        
        .alignItems(HorizontalAlign.Center)
        .layoutWeight(this.isWide() ? 68 : (this.isFullscreen ? 1 : 0))
        .backgroundColor('#0a0a0a')

        if (!this.isFullscreen) {
          Column() {
            this.channelTabsAndList();
          }
          .width('100%')
          .layoutWeight(this.isWide() ? 32 : 1)
          .backgroundColor('#0d0d0d')
        }
      }
      





      .padding({ bottom: this.isWide() ? this.insetBottom : 0 })
      .width('100%')
      .height('100%')
      .backgroundColor('#0a0a0a')

      if (this.showEpg) {
        Column() {
          this.epgModal();
        }
        .width('100%')
        .height('100%')
        .backgroundColor('#000000aa')
        .justifyContent(FlexAlign.Center)
        .alignItems(HorizontalAlign.Center)
        .onClick(() => { this.showEpg = false; })
      }

      
      if (this.showDisclaimer) {
        Column() {
          this.disclaimerModal();
        }
        .width('100%')
        .height('100%')
        .backgroundColor('#000000cc')
        .justifyContent(FlexAlign.Center)
        .alignItems(HorizontalAlign.Center)
      }

      
      if (this.showIptv) {
        Column() {
          this.iptvModal();
        }
        .width('100%')
        .height('100%')
        .backgroundColor('#000000cc')
        .justifyContent(FlexAlign.Center)
        .alignItems(HorizontalAlign.Center)
      }
    }
    .width('100%')
    .height('100%')
  }
}






async function fetchEpgItems(url: string, ymd: string = ''): Promise<EpgItem[]> {
  const client = http.createHttp();
  try {
    const resp = await client.request(url, {
      method: http.RequestMethod.GET,
      header: {
        'User-Agent': Ua,
        'yspappid': YspAppId,
        'Accept': '*/*'
      },
      expectDataType: http.HttpDataType.ARRAY_BUFFER,
      connectTimeout: 8000,
      readTimeout: 8000
    });
    const r = resp.result;
    let bytes: Uint8Array = new Uint8Array(0);
    if (r instanceof ArrayBuffer) {
      bytes = new Uint8Array(r);
    }
    const json: string = decodeEpgProtobuf(bytes);
    const raw = JSON.parse(json) as Array<Record<string, Object>>;
    const out: EpgItem[] = [];
    for (const x of raw) {
      const s: string = String(x['start'] ?? '');
      const e: string = String(x['end'] ?? '');
      const sm: number = toMs(s);
      out.push({
        title: String(x['title'] ?? ''),
        

        start: sm > 0 ? hhmm(s) : (s.indexOf(':') >= 0 ? s : '--:--'),
        end: toMs(e) > 0 ? hhmm(e) : (e.indexOf(':') >= 0 ? e : '--:--'),
        now: isNow(s, e),
        
        startMs: sm,
        endMs: toMs(e),
        
        replayable: (x['rp'] as number) !== 0,
        



        ymd: sm > 0 ? ymdOfMs(sm) : ymd
      } as EpgItem);
    }
    return out;
  } finally {
    client.destroy();
  }
}


function ymdOf(offsetDays: number): string {
  const d: Date = new Date(Date.now() + offsetDays * 86400000);
  return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
}


function ymdOfMs(ms: number): string {
  const d: Date = new Date(ms);
  return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
}


function ymdOfSec(sec: number): string {
  return ymdOfMs(sec * 1000);
}







function epgDedupe(items: EpgItem[]): EpgItem[] {
  const seen: Set<string> = new Set<string>();
  const out: EpgItem[] = [];
  for (const it of items) {
    const k: string = `${it.ymd}#${it.startMs}#${it.endMs}#${it.title}`;
    if (seen.has(k)) {
      continue;
    }
    seen.add(k);
    out.push(it);
  }
  out.sort((a: EpgItem, b: EpgItem) => a.startMs - b.startMs);
  return out;
}







async function fetchEpgRange(pid: string): Promise<EpgItem[]> {
  const out: EpgItem[] = [];
  for (let d = -6; d <= 3; d++) {
    const ymd: string = ymdOf(d);
    const url: string = `https://capi.yangshipin.cn/api/yspepg/program/${pid}/${ymd}`;
    try {
      const one: EpgItem[] = await fetchEpgItems(url, ymd);
      for (const it of one) {
        out.push(it);
      }
    } catch (e) {
      
    }
  }
  return epgDedupe(out);
}


function dayHead(ymd: string): string {
  if (ymd.length !== 8) {
    return ymd;
  }
  const y: number = Number(ymd.substring(0, 4));
  const m: number = Number(ymd.substring(4, 6));
  const d: number = Number(ymd.substring(6, 8));
  if (ymd === ymdOf(0)) {
    return '今日';
  }
  const w: string[] = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'];
  return w[new Date(y, m - 1, d).getDay()];
}


function dayDate(ymd: string): string {
  if (ymd.length !== 8) {
    return '';
  }
  return `${Number(ymd.substring(4, 6))}/${Number(ymd.substring(6, 8))}`;
}













async function probeIptvSource(url: string): Promise<boolean> {
  if (url.length === 0) {
    return false;
  }
  const client = http.createHttp();
  try {
    const resp = await client.request(url, {
      method: http.RequestMethod.GET,
      header: {
        'User-Agent': Ua,
        'Accept': '*/*'
      },
      expectDataType: http.HttpDataType.ARRAY_BUFFER,
      connectTimeout: IPTV_PROBE_TIMEOUT_MS,
      readTimeout: IPTV_PROBE_TIMEOUT_MS
    });
    const code: number = resp.responseCode;
    if (code < 200 || code >= 300) {
      Log.w(`[Index] IPTV 预检 HTTP ${code}（不拦，交播放器试播）`);
      return true;
    }
    const r = resp.result;
    let len: number = 0;
    if (r instanceof ArrayBuffer) {
      len = r.byteLength;
    }
    return len > 0;
  } catch (e) {
    Log.w(`[Index] IPTV 预检失败（超时/不可达）: ${(e as Error).message}`);
    return false;
  } finally {
    client.destroy();
  }
}


function hhmm(v: string): string {
  let n: number = Number(v);
  if (!Number.isFinite(n) || n <= 0) {
    return '--:--';
  }
  if (n < 100000000000) {
    n = n * 1000;
  }
  const d = new Date(n);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}


function toMs(v: string): number {
  let n: number = Number(v);
  if (!Number.isFinite(n) || n <= 0) {
    return 0;
  }
  if (n < 100000000000) {
    n = n * 1000;
  }
  return n;
}


function isNow(s: string, e: string): boolean {
  const a: number = toMs(s);
  const b: number = toMs(e);
  if (a <= 0 || b <= 0) {
    return false;
  }
  const now: number = Date.now();
  return now >= a && now < b;
}









function isNetErr(msg: string): boolean {
  const m: string = msg.toLowerCase();
  return m.indexOf('resolve the host') >= 0 || m.indexOf('failed to connect') >= 0 ||
    m.indexOf('timeout') >= 0 || m.indexOf('timed out') >= 0 || m.indexOf('network') >= 0 ||
    m.indexOf('socket') >= 0 || m.indexOf('unreachable') >= 0 || m.indexOf('econn') >= 0 ||
    m.indexOf('网络无响应') >= 0 || m.indexOf('网络响应异常') >= 0 || m.indexOf('http 0') >= 0 ||
    m.indexOf('network is down') >= 0 || m.indexOf('connection') >= 0 ||
    m.indexOf('取流请求失败') >= 0 || m.indexOf('http ') >= 0;
}
