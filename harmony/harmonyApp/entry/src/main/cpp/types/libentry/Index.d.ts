import { ArkUIViewController } from '@cpf-kmp-cmp/compose';

export const MainArkUIViewController: () => ArkUIViewController;
export const registerHostEventHandler: (handler: (action: string, payloadJson: string) => void) => void;
export const initHostEnvironment: (
  dataDir: string,
  resourceDir: string,
  appVersion: string,
  sdkApiVersion: number,
  materialSupport: string
) => void;
export const setDarkTheme: (isDark: boolean) => void;
export const setGripState: (supported: boolean, isLeftHand: boolean) => void;
export const setNativeHdsBottomBar: (enabled: boolean) => void;
export const setImmersiveMaterialMode: (mode: string) => void;
export const setArkUIGlassProbe: (enabled: boolean) => void;
export const selectMainTab: (index: number) => void;
export const handleDeepLink: (url: string) => void;
export const handleBackPress: () => boolean;
export const deliverPickedFile: (requestId: number, fileName: string, sandboxFilePath: string) => void;
export const deliverQrScanResult: (requestId: number, content: string) => void;
export const updateTtsState: (stateCode: number) => void;
