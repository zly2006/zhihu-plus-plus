import { window } from '@kit.ArkUI';

let boundWindow: window.Window | undefined = undefined;
let avoidAreaListener: ((data: window.AvoidAreaOptions) => void) | undefined = undefined;

export function bindSystemBarWindow(mainWindow: window.Window): void {
  detachSystemBarWindow();
  boundWindow = mainWindow;
  try {
    mainWindow.setWindowLayoutFullScreen(true).catch((_err: Object): void => {
    });
    const uiContext = mainWindow.getUIContext();
    const updateInsets = (): void => {
      try {
        const sysArea = mainWindow.getWindowAvoidArea(window.AvoidAreaType.TYPE_SYSTEM);
        const navArea = mainWindow.getWindowAvoidArea(window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR);
        const topVp = uiContext.px2vp(sysArea.topRect.height);
        const bottomVp = uiContext.px2vp(Math.max(sysArea.bottomRect.height, navArea.bottomRect.height));
        AppStorage.setOrCreate('topRectHeight', topVp);
        AppStorage.setOrCreate('bottomRectHeight', bottomVp);
      } catch (_error) {
      }
    };
    updateInsets();
    avoidAreaListener = (_data: window.AvoidAreaOptions): void => {
      updateInsets();
    };
    mainWindow.on('avoidAreaChange', avoidAreaListener);
  } catch (_error) {
  }
}

export function detachSystemBarWindow(): void {
  if (boundWindow !== undefined && avoidAreaListener !== undefined) {
    try {
      boundWindow.off('avoidAreaChange', avoidAreaListener);
    } catch (_error) {
    }
  }
  avoidAreaListener = undefined;
  boundWindow = undefined;
}

export function updateStatusBarAppearance(isDark: boolean): void {
  AppStorage.setOrCreate('isDarkTheme', isDark);
  if (boundWindow === undefined) {
    return;
  }
  const contentColor = isDark ? '#FFFFFF' : '#000000';
  try {
    boundWindow.setWindowSystemBarProperties({
      statusBarColor: '#00000000',
      navigationBarColor: '#00000000',
      isStatusBarLightIcon: isDark,
      isNavigationBarLightIcon: isDark,
      statusBarContentColor: contentColor,
      navigationBarContentColor: contentColor
    }).catch((_error: Object): void => {
    });
  } catch (_error) {
  }
}

export function setStatusBarHidden(hidden: boolean): void {
  if (boundWindow === undefined) {
    return;
  }
  try {
    boundWindow.setSpecificSystemBarEnabled('status', !hidden).catch((_error: Object): void => {
    });
  } catch (_error) {
  }
}
