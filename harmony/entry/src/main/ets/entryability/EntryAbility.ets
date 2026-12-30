import { AbilityConstant, ConfigurationConstant, UIAbility, Want } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { Log } from '../common/Log';










export default class EntryAbility extends UIAbility {
  onCreate(want: Want, launchParam: AbilityConstant.LaunchParam): void {
    try {
      this.context.getApplicationContext().setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
    } catch (err) {
      Log.e(`[Ability] setColorMode 失败: ${JSON.stringify(err)}`);
    }
    Log.i('[Ability] onCreate');
  }

  onDestroy(): void {
    Log.i('[Ability] onDestroy');
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    
    Log.i('[Ability] onWindowStageCreate');

    windowStage.loadContent('pages/Index', (err) => {
      if (err.code) {
        Log.e(`[Ability] 加载 pages/Index 失败: ${JSON.stringify(err)}`);
        return;
      }
      Log.i('[Ability] pages/Index 加载完成');
    });
  }

  onWindowStageDestroy(): void {
    
    Log.i('[Ability] onWindowStageDestroy');
  }

  onForeground(): void {
    
    Log.i('[Ability] onForeground');
    
    
    try {
      this.context.eventHub.emit('tvpForeground');
    } catch (err) {
      Log.e(`[Ability] emit tvpForeground 失败: ${JSON.stringify(err)}`);
    }
  }

  onBackground(): void {
    
    Log.i('[Ability] onBackground');
    
    
    
    
    
    
    try {
      this.context.eventHub.emit('tvpBackground');
    } catch (err) {
      Log.e(`[Ability] emit tvpBackground 失败: ${JSON.stringify(err)}`);
    }
  }
}