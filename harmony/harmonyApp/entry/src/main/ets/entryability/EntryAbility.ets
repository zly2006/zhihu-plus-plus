import { AbilityConstant, bundleManager, ConfigurationConstant, UIAbility, Want } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import type { Configuration } from '@ohos.app.ability.Configuration';
import nativeApi from 'libentry.so';
import { startGripMotionObserver, stopGripMotionObserver } from '../platform/GripMotionBridge';
import { HarmonyOSCapabilities } from '../platform/HarmonyOSCapabilities';
import { bindNativeServicesContext } from '../platform/NativeServicesBridge';
import { bindSystemBarWindow, detachSystemBarWindow, updateStatusBarAppearance } from '../platform/SystemBars';

const LOG_DOMAIN: number = 0x0000;
const LOG_TAG: string = 'ZhihuEntryAbility';

export default class EntryAbility extends UIAbility {
  private pushColorMode(colorMode?: ConfigurationConstant.ColorMode): void {
    const mode = colorMode ?? this.context.config?.colorMode;
    const isDark = mode === ConfigurationConstant.ColorMode.COLOR_MODE_DARK;
    try {
      nativeApi.setDarkTheme(isDark);
      updateStatusBarAppearance(isDark);
    } catch (err) {
      hilog.error(LOG_DOMAIN, LOG_TAG, 'pushColorMode failed: %{public}s', JSON.stringify(err));
    }
  }

  private forwardDeepLink(want: Want): void {
    const uri = want.uri ?? '';
    if (uri.length > 0) {
      try {
        nativeApi.handleDeepLink(uri);
      } catch (err) {
        hilog.warn(LOG_DOMAIN, LOG_TAG, 'forwardDeepLink failed: %{public}s', JSON.stringify(err));
      }
    }
  }

  private resolveAppVersionName(): string {
    try {
      const info = bundleManager.getBundleInfoForSelfSync(bundleManager.BundleFlag.GET_BUNDLE_INFO_DEFAULT);
      return info.versionName || '0.32.1';
    } catch (_error) {
      return '0.32.1';
    }
  }

  onCreate(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    bindNativeServicesContext(this.context);
    try {
      this.context.getApplicationContext().setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
    } catch (_error) {
    }

    const sdkApiVersion = HarmonyOSCapabilities.sdkApiVersion();
    const materialSupport = HarmonyOSCapabilities.immersiveMaterialSupportState();
    AppStorage.setOrCreate('immersiveMaterialSupport', materialSupport);
    AppStorage.setOrCreate('immersiveMaterialLevel', 'adaptive');
    AppStorage.setOrCreate('nativeHdsBottomBarEnabled', HarmonyOSCapabilities.supportsHdsFloatingMaterial());

    try {
      nativeApi.initHostEnvironment(
        this.context.filesDir,
        this.context.resourceDir,
        this.resolveAppVersionName(),
        sdkApiVersion,
        materialSupport
      );
      nativeApi.setNativeHdsBottomBar(HarmonyOSCapabilities.supportsHdsFloatingMaterial());
    } catch (err) {
      hilog.error(LOG_DOMAIN, LOG_TAG, 'initHostEnvironment failed: %{public}s', JSON.stringify(err));
    }

    this.forwardDeepLink(want);
  }

  onNewWant(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    this.forwardDeepLink(want);
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    windowStage.getMainWindow().then((mainWindow: window.Window): void => {
      bindSystemBarWindow(mainWindow);
      this.pushColorMode();
    }).catch((_error: Object): void => {
      this.pushColorMode();
    });

    startGripMotionObserver();

    windowStage.loadContent('pages/Index', (err) => {
      if (err.code) {
        hilog.error(LOG_DOMAIN, LOG_TAG, 'loadContent failed: %{public}s', JSON.stringify(err));
      }
    });
  }

  onWindowStageDestroy(): void {
    stopGripMotionObserver();
    detachSystemBarWindow();
  }

  onDestroy(): void {
    stopGripMotionObserver();
    bindNativeServicesContext(undefined);
  }

  onConfigurationUpdate(newConfig: Configuration): void {
    this.pushColorMode(newConfig.colorMode);
  }
}
