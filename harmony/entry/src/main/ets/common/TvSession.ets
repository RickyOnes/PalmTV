





















import { avSession as AVSessionManager } from '@kit.AVSessionKit';
import { common } from '@kit.AbilityKit';
import { image } from '@kit.ImageKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { Log } from './Log';


export interface TvSessionHandlers {
  onPlay: () => void;
  onPause: () => void;
  onStop: () => void;
  onNextChannel: () => void;
  onPrevChannel: () => void;
}

export class TvSession {
  private static readonly TAG: string = 'PalmTV';
  
  private static readonly COVER_MAX: number = 3;
  private session: AVSessionManager.AVSession | null = null;
  private ready: boolean = false;
  private handlers: TvSessionHandlers;
  
  private coverCache: Map<string, image.PixelMap> = new Map();
  private coverOrder: string[] = [];

  constructor(handlers: TvSessionHandlers) {
    this.handlers = handlers;
  }

  isReady(): boolean {
    return this.ready;
  }

  
  async init(ctx: common.UIAbilityContext): Promise<void> {
    if (this.ready) {
      return;
    }
    try {
      const s: AVSessionManager.AVSession = await AVSessionManager.createAVSession(ctx, TvSession.TAG, 'video');
      
      s.on('play', () => {
        Log.i('[TvSession] 播控中心 ⇒ play');
        this.handlers.onPlay();
      });
      s.on('pause', () => {
        Log.i('[TvSession] 播控中心 ⇒ pause');
        this.handlers.onPause();
      });
      s.on('stop', () => {
        Log.i('[TvSession] 播控中心 ⇒ stop');
        this.handlers.onStop();
      });
      s.on('playNext', () => {
        Log.i('[TvSession] 播控中心 ⇒ 下一台');
        this.handlers.onNextChannel();
      });
      s.on('playPrevious', () => {
        Log.i('[TvSession] 播控中心 ⇒ 上一台');
        this.handlers.onPrevChannel();
      });
      await s.activate();
      this.session = s;
      this.ready = true;
      Log.i('[TvSession] AVSession 已创建并激活（播控中心 / 锁屏可见且可控制）');
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] 创建/激活失败（不影响播放）: ${err.code} ${err.message}`);
    }
  }

  











  private async buildSquareCover(src: image.PixelMap): Promise<image.PixelMap | null> {
    try {
      const info: image.ImageInfo = await src.getImageInfo();
      const sw: number = info.size.width;
      const sh: number = info.size.height;
      if (sw <= 0 || sh <= 0) {
        return null;
      }
      const canvasSize: number = Math.max(64, Math.round(Math.max(sw, sh) * 1.1));  
      const offX: number = Math.floor((canvasSize - sw) / 2);
      const offY: number = Math.floor((canvasSize - sh) / 2);

      
      const srcRowBytes: number = sw * 4;
      const srcBuf: ArrayBuffer = new ArrayBuffer(sh * srcRowBytes);
      const area: image.PositionArea = {
        pixels: srcBuf,
        offset: 0,
        stride: srcRowBytes,
        region: {
          size: { width: sw, height: sh } as image.Size,
          x: 0,
          y: 0
        }
      };
      await src.readPixels(area);
      const srcU8: Uint8Array = new Uint8Array(srcBuf);

      
      const dstRowBytes: number = canvasSize * 4;
      const dstU8: Uint8Array = new Uint8Array(canvasSize * dstRowBytes);
      dstU8.fill(255);

      
      for (let row = 0; row < sh; row++) {
        const sOff: number = row * srcRowBytes;
        const dOff: number = (offY + row) * dstRowBytes + offX * 4;
        for (let col = 0; col < sw; col++) {
          const s: number = sOff + col * 4;
          const d: number = dOff + col * 4;
          const a: number = srcU8[s + 3] / 255.0;
          dstU8[d] = Math.round(srcU8[s] * a + 255 * (1 - a));          
          dstU8[d + 1] = Math.round(srcU8[s + 1] * a + 255 * (1 - a));  
          dstU8[d + 2] = Math.round(srcU8[s + 2] * a + 255 * (1 - a));  
          dstU8[d + 3] = 255;                                           
        }
      }

      const opts: image.InitializationOptions = {
        size: { width: canvasSize, height: canvasSize } as image.Size,
        pixelFormat: image.PixelMapFormat.RGBA_8888,
        editable: false
      };
      const cover: image.PixelMap = await image.createPixelMap(dstU8.buffer, opts);
      Log.i(`[TvSession] 已生成白底方形封面 ${canvasSize}x${canvasSize}（源图 ${sw}x${sh}）`);
      return cover;
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] 生成封面失败（改用原始台标）: ${err.message}`);
      return null;
    }
  }

  
  private async coverFor(assetId: string, icon: image.PixelMap | undefined): Promise<image.PixelMap | undefined> {
    const cached: image.PixelMap | undefined = this.coverCache.get(assetId);
    if (cached !== undefined) {
      return cached;
    }
    if (icon === undefined) {
      return undefined;
    }
    const cover: image.PixelMap | null = await this.buildSquareCover(icon);
    if (cover === null) {
      return undefined;   
    }
    this.coverCache.set(assetId, cover);
    this.coverOrder.push(assetId);
    while (this.coverOrder.length > TvSession.COVER_MAX) {
      const old: string = this.coverOrder.shift() as string;
      const pm: image.PixelMap | undefined = this.coverCache.get(old);
      this.coverCache.delete(old);
      if (pm !== undefined) {
        pm.release().catch((e: BusinessError) => {
          Log.w(`[TvSession] 释放旧封面失败（忽略）: ${e.message}`);
        });
      }
    }
    return cover;
  }

  
  async setChannel(title: string, assetId: string, icon: image.PixelMap | undefined): Promise<void> {
    const s: AVSessionManager.AVSession | null = this.session;
    if (s === null) {
      return;
    }
    try {
      const md: AVSessionManager.AVMetadata = {
        assetId: assetId,
        title: title,
        artist: '掌上电视',
        album: '央视频直播·直播流'
      };
      const cover: image.PixelMap | undefined = await this.coverFor(assetId, icon);
      if (cover !== undefined) {
        md.mediaImage = cover;              
      } else if (icon !== undefined) {
        md.mediaImage = icon;               
      }
      await s.setAVMetadata(md);
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] setAVMetadata 失败（忽略）: ${err.message}`);
    }
  }

  
  async setPlaying(playing: boolean): Promise<void> {
    const s: AVSessionManager.AVSession | null = this.session;
    if (s === null) {
      return;
    }
    const st: AVSessionManager.AVPlaybackState = {
      state: playing
        ? AVSessionManager.PlaybackState.PLAYBACK_STATE_PLAY
        : AVSessionManager.PlaybackState.PLAYBACK_STATE_PAUSE,
      speed: 1.0,
      
      isFavorite: false
    };
    try {
      await s.setAVPlaybackState(st);
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] setAVPlaybackState 失败（忽略）: ${err.message}`);
    }
  }

  
  async setStopped(): Promise<void> {
    const s: AVSessionManager.AVSession | null = this.session;
    if (s === null) {
      return;
    }
    const st: AVSessionManager.AVPlaybackState = {
      state: AVSessionManager.PlaybackState.PLAYBACK_STATE_STOP,
      speed: 1.0
    };
    try {
      await s.setAVPlaybackState(st);
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] setAVPlaybackState(stop) 失败（忽略）: ${err.message}`);
    }
  }

  





  async destroy(): Promise<void> {
    
    this.coverOrder.forEach((k: string) => {
      const pm: image.PixelMap | undefined = this.coverCache.get(k);
      if (pm !== undefined) {
        pm.release().catch((e: BusinessError) => {
          Log.w(`[TvSession] 释放封面失败（忽略）: ${e.message}`);
        });
      }
    });
    this.coverCache.clear();
    this.coverOrder = [];
    const s: AVSessionManager.AVSession | null = this.session;
    if (s === null) {
      return;
    }
    this.session = null;
    this.ready = false;
    try {
      await s.destroy();
      Log.i('[TvSession] AVSession 已销毁');
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[TvSession] destroy 失败（忽略）: ${err.message}`);
    }
  }
}
