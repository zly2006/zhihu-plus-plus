import { ArkUIViewController, Compose } from '@cpf-kmp-cmp/compose';
import { hilog } from '@kit.PerformanceAnalysisKit';
import nativeApi from 'libentry.so';
import { registerHarmonyGlassInteropBuilders } from '../components/MaterialCanvas';
import { ZhihuHdsBottomBar } from '../components/ZhihuHdsBottomBar';
import { handleKotlinHostEvent } from '../platform/NativeServicesBridge';
import { NativeVideoSheet, NativeWebSheet } from './NativeMediaSheets';

const LOG_DOMAIN: number = 0x0000;
const LOG_TAG: string = 'ZhihuIndex';

@Entry
@Component
struct Index {
  private controller: ArkUIViewController | undefined = undefined;
  @State private errorMessage: string = '';

  @StorageLink('activeWebSheetVisible') private webSheetVisible: boolean = false;
  @StorageProp('activeWebSheetUrl') private webSheetUrl: string = '';
  @StorageLink('activeVideoSheetVisible') private videoSheetVisible: boolean = false;
  @StorageProp('activeVideoUrl') private videoUrl: string = '';
  @StorageProp('activeVideoTitle') private videoTitle: string = '知乎视频';
  @StorageProp('nativeHdsBottomBarEnabled') private nativeHdsBottomBarEnabled: boolean = false;

  aboutToAppear(): void {
    registerHarmonyGlassInteropBuilders();
    if (nativeApi === undefined) {
      this.errorMessage = 'libentry.so 未加载，请先构建并发布 libkn.so';
      return;
    }
    try {
      nativeApi.registerHostEventHandler((action: string, payloadJson: string): void => {
        handleKotlinHostEvent(action, payloadJson);
      });
      this.controller = nativeApi.MainArkUIViewController();
      if (!this.controller) {
        this.errorMessage = 'MainArkUIViewController 返回空对象';
      }
    } catch (error) {
      const message = error instanceof Error ? error.message : JSON.stringify(error);
      hilog.error(LOG_DOMAIN, LOG_TAG, 'Compose init failed: %{public}s', message);
      this.errorMessage = `初始化失败：${message}`;
    }
  }

  build() {
    Stack({ alignContent: Alignment.Bottom }) {
      if (this.controller) {
        Compose({
          controller: this.controller,
          libraryName: 'entry',
          onBackPressed: (): boolean => this.handleUnifiedBackPress()
        })
          .width('100%')
          .height('100%')
      } else {
        Column() {
          Text(this.errorMessage.length > 0 ? this.errorMessage : '正在启动 Zhihu++...')
            .fontSize(15)
            .fontColor($r('app.color.secondary_text'))
            .padding(24)
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
      }

      if (this.nativeHdsBottomBarEnabled) {
        ZhihuHdsBottomBar()
      }

      if (this.webSheetVisible && this.webSheetUrl.length > 0) {
        NativeWebSheet({
          url: this.webSheetUrl,
          onClose: (): void => {
            this.webSheetVisible = false;
          }
        })
      }

      if (this.videoSheetVisible && this.videoUrl.length > 0) {
        NativeVideoSheet({
          videoUrl: this.videoUrl,
          title: this.videoTitle,
          onClose: (): void => {
            this.videoSheetVisible = false;
          }
        })
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.page_background'))
  }

  onPageShow(): void {
    this.controller?.onPageShow();
  }

  onPageHide(): void {
    this.controller?.onPageHide();
  }

  private handleUnifiedBackPress(): boolean {
    if (this.videoSheetVisible) {
      this.videoSheetVisible = false;
      return true;
    }
    if (this.webSheetVisible) {
      this.webSheetVisible = false;
      return true;
    }
    return nativeApi.handleBackPress() || (this.controller ? this.controller.onBackPress() : false);
  }

  onBackPress(): boolean {
    return this.handleUnifiedBackPress();
  }
}
