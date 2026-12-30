





















import { audio } from '@kit.AudioKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { Log } from './Log';

export class AudioFocus {
  private mgr: audio.AudioSessionManager | null = null;
  private active: boolean = false;
  private bound: boolean = false;
  
  private onDeactivated: (reason: string) => void;

  constructor(onDeactivated: (reason: string) => void) {
    this.onDeactivated = onDeactivated;
  }

  isActive(): boolean {
    return this.active;
  }

  
  init(): void {
    if (this.bound) {
      return;
    }
    try {
      this.mgr = audio.getAudioManager().getSessionManager();
      this.mgr.on('audioSessionDeactivated', (e: audio.AudioSessionDeactivatedEvent) => {
        const reason: string = `${e.reason}`;
        this.active = false;
        Log.w(`[AudioFocus] 音频会话被系统停用（reason=${reason}）⇒ 通知页面暂停`);
        this.onDeactivated(reason);
      });
      this.bound = true;
      Log.i('[AudioFocus] AudioSessionManager 就绪');
    } catch (e) {
      const err = e as BusinessError;
      Log.w(`[AudioFocus] 初始化失败（不影响播放）: ${err.code} ${err.message}`);
    }
  }

  



  activate(): void {
    if (this.mgr === null) {
      this.init();
    }
    const m: audio.AudioSessionManager | null = this.mgr;
    if (m === null || this.active) {
      return;
    }
    const strategy: audio.AudioSessionStrategy = {
      concurrencyMode: audio.AudioConcurrencyMode.CONCURRENCY_MIX_WITH_OTHERS
    };
    m.activateAudioSession(strategy).then(() => {
      this.active = true;
      Log.i('[AudioFocus] 已激活音频会话（SHARE/MIX，不独占）');
    }).catch((e: BusinessError) => {
      Log.w(`[AudioFocus] 激活失败（不影响播放）: ${e.code} ${e.message}`);
    });
  }

  
  deactivate(): void {
    const m: audio.AudioSessionManager | null = this.mgr;
    if (m === null || !this.active) {
      return;
    }
    this.active = false;
    m.deactivateAudioSession().then(() => {
      Log.i('[AudioFocus] 已停用音频会话（焦点已归还）');
    }).catch((e: BusinessError) => {
      Log.w(`[AudioFocus] 停用失败（忽略）: ${e.code} ${e.message}`);
    });
  }
}
