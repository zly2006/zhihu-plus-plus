import { deviceInfo } from '@kit.BasicServicesKit';
import { hdsMaterial } from '@kit.UIDesignKit';

export type ImmersiveMaterialSupportKey = 'supported' | 'unsupported' | 'unknown';

export class HarmonyOSCapabilities {
  static sdkApiVersion(): number {
    try {
      return deviceInfo.sdkApiVersion;
    } catch (_error) {
      return 0;
    }
  }

  static supportsTextReader(): boolean {
    try {
      return canIUse('SystemCapability.AI.Component.TextReader');
    } catch (_error) {
      return false;
    }
  }

  static supportsHoldingHandMotion(): boolean {
    try {
      return canIUse('SystemCapability.MultimodalAwareness.Motion');
    } catch (_error) {
      return false;
    }
  }

  /**
   * 沉浸材质能力三态查询（API 23+）：启动时查询一次并同步给 Kotlin 与 AppStorage，
   * 避免在 UI build 阶段反复查询。
   */
  static immersiveMaterialSupportState(): ImmersiveMaterialSupportKey {
    try {
      return hdsMaterial.getSystemMaterialTypes().includes(hdsMaterial.MaterialType.IMMERSIVE)
        ? 'supported'
        : 'unsupported';
    } catch (_error) {
      return 'unknown';
    }
  }

  /**
   * HDS 悬浮底栏与空 HdsTabs 玻璃画布自 API 23 起可用。
   */
  static supportsHdsFloatingMaterial(): boolean {
    return HarmonyOSCapabilities.sdkApiVersion() >= 23;
  }

  /**
   * ArkUI 系统材质（uiMaterial.ImmersiveMaterial / .systemMaterial）自 API 26 起可用。
   */
  static supportsSystemMaterial(): boolean {
    return HarmonyOSCapabilities.sdkApiVersion() >= 26;
  }
}
