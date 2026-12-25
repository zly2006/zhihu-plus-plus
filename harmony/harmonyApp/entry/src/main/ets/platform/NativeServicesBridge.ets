import { common, Want } from '@kit.AbilityKit';
import { pasteboard } from '@kit.BasicServicesKit';
import { fileIo, fileUri, picker } from '@kit.CoreFileKit';
import { photoAccessHelper } from '@kit.MediaLibraryKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { scanBarcode, scanCore } from '@kit.ScanKit';
import { vibrator } from '@kit.SensorServiceKit';
import { systemShare } from '@kit.ShareKit';
import { ReadStateCode, TextReader } from '@kit.SpeechKit';
import { promptAction } from '@kit.ArkUI';
import uniformTypeDescriptor from '@ohos.data.uniformTypeDescriptor';
import nativeApi from 'libentry.so';
import { HarmonyOSCapabilities } from './HarmonyOSCapabilities';
import { setStatusBarHidden, updateStatusBarAppearance } from './SystemBars';

const LOG_DOMAIN: number = 0x0000;
const LOG_TAG: string = 'NativeServicesBridge';

export interface MainTabItemSpec {
  tag: string;
  label: string;
}

export interface MainTabsSyncPayload {
  visible: boolean;
  selectedIndex: number;
  tabs: Array<MainTabItemSpec>;
}

interface OpenUrlPayload {
  url?: string;
  mode?: string;
}

interface TextPayload {
  text?: string;
  message?: string;
  kind?: string;
  title?: string;
  filePath?: string;
  fileName?: string;
  mimeType?: string;
  url?: string;
  mode?: string;
}

interface BoolPayload {
  isDark?: boolean;
  immersive?: boolean;
}

interface PickFilePayload {
  requestId?: number;
  title?: string;
  mimeTypes?: Array<string>;
  extensions?: Array<string>;
}

interface QrScanPayload {
  requestId?: number;
}

let abilityContext: common.UIAbilityContext | undefined = undefined;
let textReaderInitialized: boolean = false;

export function bindNativeServicesContext(context: common.UIAbilityContext | undefined): void {
  abilityContext = context;
}

export function handleKotlinHostEvent(action: string, payloadJson: string): void {
  try {
    switch (action) {
      case 'open_url': {
        const data = JSON.parse(payloadJson) as OpenUrlPayload;
        const url = data.url ?? '';
        if (url.length === 0) {
          return;
        }
        if (data.mode === 'webview') {
          AppStorage.setOrCreate('activeWebSheetUrl', url);
          AppStorage.setOrCreate('activeWebSheetVisible', true);
        } else {
          openExternalUrl(url);
        }
        return;
      }
      case 'copy_text': {
        const data = JSON.parse(payloadJson) as TextPayload;
        copyText(data.text ?? '');
        return;
      }
      case 'show_toast': {
        const data = JSON.parse(payloadJson) as TextPayload;
        showToast(data.message ?? '');
        return;
      }
      case 'haptic': {
        const data = JSON.parse(payloadJson) as TextPayload;
        performHaptic(data.kind ?? 'light');
        return;
      }
      case 'system_bar': {
        const data = JSON.parse(payloadJson) as BoolPayload;
        updateStatusBarAppearance(Boolean(data.isDark));
        return;
      }
      case 'immersive_mode': {
        const data = JSON.parse(payloadJson) as BoolPayload;
        setStatusBarHidden(Boolean(data.immersive));
        return;
      }
      case 'share': {
        const data = JSON.parse(payloadJson) as TextPayload;
        void openSystemShare(data.title ?? 'Zhihu++', data.text ?? '', data.filePath ?? '');
        return;
      }
      case 'save_image': {
        const data = JSON.parse(payloadJson) as TextPayload;
        void saveFileWithPicker(data.filePath ?? '', 'image.jpg');
        return;
      }
      case 'save_document': {
        const data = JSON.parse(payloadJson) as TextPayload;
        void saveFileWithPicker(data.filePath ?? '', data.fileName ?? 'export.html');
        return;
      }
      case 'pick_file': {
        const data = JSON.parse(payloadJson) as PickFilePayload;
        void launchFilePicker(
          data.requestId ?? 0,
          data.mimeTypes ?? [],
          data.extensions ?? []
        );
        return;
      }
      case 'tts_start': {
        const data = JSON.parse(payloadJson) as TextPayload;
        void startSystemTextReader(data.title ?? '知乎朗读', data.text ?? '');
        return;
      }
      case 'tts_stop': {
        stopSystemTextReader();
        return;
      }
      case 'video_play': {
        const data = JSON.parse(payloadJson) as TextPayload;
        if ((data.url ?? '').length > 0) {
          AppStorage.setOrCreate('activeVideoUrl', data.url ?? '');
          AppStorage.setOrCreate('activeVideoTitle', data.title ?? '知乎视频');
          AppStorage.setOrCreate('activeVideoSheetVisible', true);
        }
        return;
      }
      case 'qr_scan': {
        const data = JSON.parse(payloadJson) as QrScanPayload;
        void launchQrScanner(data.requestId ?? 0);
        return;
      }
      case 'main_tabs_sync': {
        AppStorage.setOrCreate('mainTabsSyncJson', payloadJson);
        return;
      }
      case 'material_mode_sync': {
        const data = JSON.parse(payloadJson) as TextPayload;
        AppStorage.setOrCreate('immersiveMaterialLevel', data.mode ?? 'adaptive');
        return;
      }
      default:
        hilog.debug(LOG_DOMAIN, LOG_TAG, 'Unhandled host action: %{public}s', action);
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : `${error}`;
    hilog.error(LOG_DOMAIN, LOG_TAG, 'handleKotlinHostEvent %{public}s failed: %{public}s', action, message);
  }
}

function openExternalUrl(url: string): void {
  if (abilityContext === undefined) {
    return;
  }
  const want: Want = {
    action: 'ohos.want.action.viewData',
    entities: ['entity.system.browsable'],
    uri: url
  };
  abilityContext.startAbility(want).catch((_error: Object): void => {
    AppStorage.setOrCreate('activeWebSheetUrl', url);
    AppStorage.setOrCreate('activeWebSheetVisible', true);
  });
}

function copyText(text: string): void {
  try {
    const data = pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, text);
    pasteboard.getSystemPasteboard().setData(data).catch((_err: Object): void => {
    });
  } catch (_error) {
  }
}

function showToast(message: string): void {
  if (message.length === 0) {
    return;
  }
  try {
    promptAction.showToast({ message: message, duration: 2000 });
  } catch (_error) {
  }
}

function performHaptic(kind: string): void {
  const effectId = kind === 'hard'
    ? vibrator.HapticFeedback.EFFECT_HARD
    : vibrator.HapticFeedback.EFFECT_SOFT;
  const effect: vibrator.VibratePreset = {
    type: 'preset',
    effectId: effectId,
    count: 1
  };
  const attr: vibrator.VibrateAttribute = { usage: 'touch' };
  try {
    vibrator.startVibration(effect, attr).catch((_err: Object): void => {
    });
  } catch (_error) {
  }
}

async function openSystemShare(title: string, text: string, filePath: string): Promise<void> {
  if (abilityContext === undefined) {
    copyText(text);
    return;
  }
  try {
    const shareData = filePath.length > 0
      ? new systemShare.SharedData({
          utd: uniformTypeDescriptor.UniformDataType.FILE,
          uri: fileUri.getUriFromPath(filePath),
          title: title
        })
      : new systemShare.SharedData({
          utd: uniformTypeDescriptor.UniformDataType.PLAIN_TEXT,
          content: text,
          title: title
        });
    const controller = new systemShare.ShareController(shareData);
    await controller.show(abilityContext, {
      selectionMode: systemShare.SelectionMode.SINGLE,
      previewMode: systemShare.SharePreviewMode.DEFAULT
    });
  } catch (_error) {
    if (text.length > 0) {
      copyText(text);
      showToast('已复制到剪贴板');
    }
  }
}

async function saveFileWithPicker(sourcePath: string, suggestedName: string): Promise<void> {
  if (abilityContext === undefined || sourcePath.length === 0) {
    return;
  }
  try {
    const documentPicker = new picker.DocumentViewPicker(abilityContext);
    const saveOptions = new picker.DocumentSaveOptions();
    saveOptions.newFileNames = [suggestedName];
    const uris = await documentPicker.save(saveOptions);
    if (uris.length === 0) {
      return;
    }
    const srcFile = fileIo.openSync(sourcePath, fileIo.OpenMode.READ_ONLY);
    const dstFile = fileIo.openSync(uris[0], fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.TRUNC);
    try {
      const stat = fileIo.statSync(srcFile.fd);
      const buf = new ArrayBuffer(stat.size);
      fileIo.readSync(srcFile.fd, buf);
      fileIo.writeSync(dstFile.fd, buf);
    } finally {
      fileIo.closeSync(srcFile);
      fileIo.closeSync(dstFile);
    }
    showToast('已保存');
  } catch (_error) {
    showToast(`已保存至应用目录: ${sourcePath}`);
  }
}

async function launchFilePicker(
  requestId: number,
  mimeTypes: Array<string>,
  extensions: Array<string>
): Promise<void> {
  if (abilityContext === undefined) {
    nativeApi.deliverPickedFile(requestId, '', '');
    return;
  }
  const wantsImages = mimeTypes.some((m: string): boolean => m.startsWith('image/'));
  try {
    let selectedUri = '';
    if (wantsImages) {
      const photoPicker = new photoAccessHelper.PhotoViewPicker();
      const result = await photoPicker.select({
        MIMEType: photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE,
        maxSelectNumber: 1
      });
      selectedUri = result.photoUris.length > 0 ? result.photoUris[0] : '';
    } else {
      const docPicker = new picker.DocumentViewPicker(abilityContext);
      const options = new picker.DocumentSelectOptions();
      options.maxSelectNumber = 1;
      if (extensions.length > 0) {
        options.fileSuffixFilters = extensions;
      }
      const uris = await docPicker.select(options);
      selectedUri = uris.length > 0 ? uris[0] : '';
    }
    if (selectedUri.length === 0) {
      nativeApi.deliverPickedFile(requestId, '', '');
      return;
    }
    const baseName = decodeURIComponent(selectedUri.substring(selectedUri.lastIndexOf('/') + 1)) || 'picked_file';
    const destPath = `${abilityContext.cacheDir}/picked_${Date.now()}_${baseName}`;
    const srcFile = fileIo.openSync(selectedUri, fileIo.OpenMode.READ_ONLY);
    const dstFile = fileIo.openSync(
      destPath,
      fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.CREATE | fileIo.OpenMode.TRUNC
    );
    try {
      const stat = fileIo.statSync(srcFile.fd);
      const buf = new ArrayBuffer(stat.size);
      fileIo.readSync(srcFile.fd, buf);
      fileIo.writeSync(dstFile.fd, buf);
    } finally {
      fileIo.closeSync(srcFile);
      fileIo.closeSync(dstFile);
    }
    nativeApi.deliverPickedFile(requestId, baseName, destPath);
  } catch (error) {
    const message = error instanceof Error ? error.message : `${error}`;
    hilog.warn(LOG_DOMAIN, LOG_TAG, 'launchFilePicker failed: %{public}s', message);
    nativeApi.deliverPickedFile(requestId, '', '');
  }
}

async function launchQrScanner(requestId: number): Promise<void> {
  if (abilityContext === undefined) {
    nativeApi.deliverQrScanResult(requestId, '');
    return;
  }
  try {
    const result = await scanBarcode.startScanForResult(abilityContext, {
      scanTypes: [scanCore.ScanType.QR_CODE],
      enableMultiMode: false,
      enableAlbum: true
    });
    nativeApi.deliverQrScanResult(requestId, result.originalValue.trim());
  } catch (_error) {
    nativeApi.deliverQrScanResult(requestId, '');
  }
}

async function startSystemTextReader(title: string, text: string): Promise<void> {
  if (abilityContext === undefined || !HarmonyOSCapabilities.supportsTextReader()) {
    nativeApi.updateTtsState(3);
    showToast('当前设备暂不支持系统朗读服务');
    return;
  }
  try {
    if (!textReaderInitialized) {
      await TextReader.init(abilityContext, {
        brandName: 'Zhihu++',
        isMinibarNeeded: false
      });
      TextReader.on('stateChange', (state: TextReader.ReadState): void => {
        if (state.state === ReadStateCode.PLAYING) {
          nativeApi.updateTtsState(1);
        } else if (state.state === ReadStateCode.PAUSED) {
          nativeApi.updateTtsState(2);
        } else {
          nativeApi.updateTtsState(0);
        }
      });
      textReaderInitialized = true;
    }
    const id = `zhihu_${Date.now()}`;
    const info: TextReader.ReadInfo = {
      id: id,
      title: { text: title, isClickable: false },
      bodyInfo: text
    };
    await TextReader.start([info], id);
    nativeApi.updateTtsState(1);
  } catch (error) {
    const message = error instanceof Error ? error.message : `${error}`;
    hilog.warn(LOG_DOMAIN, LOG_TAG, 'TextReader start failed: %{public}s', message);
    nativeApi.updateTtsState(3);
    showToast('启动系统朗读失败');
  }
}

function stopSystemTextReader(): void {
  if (!textReaderInitialized) {
    return;
  }
  try {
    TextReader.stop().catch((_err: Object): void => {
    });
    nativeApi.updateTtsState(0);
  } catch (_error) {
  }
}
