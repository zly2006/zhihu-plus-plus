import { media } from '@kit.MediaKit';
import { webview } from '@kit.ArkWeb';
import { TOP_BAR_ACTION_GLASS_MATERIAL } from '../style/ImmersiveMaterial';

/**
 * 原生 ArkWeb 弹层：用于网页登录、风控验证与知乎网页链接浏览。
 */
@Component
export struct NativeWebSheet {
  @Prop url: string = '';
  @StorageProp('topRectHeight') private topRectHeight: number = 0;
  onClose: () => void = (): void => {
  };
  private controller: webview.WebviewController = new webview.WebviewController();

  build() {
    Column() {
      Row({ space: 12 }) {
        Button({ type: ButtonType.Circle, stateEffect: TOP_BAR_ACTION_GLASS_MATERIAL === undefined }) {
          SymbolGlyph($r('sys.symbol.xmark'))
            .fontSize(20)
            .fontColor([$r('app.color.primary_text')])
        }
        .width(40)
        .height(40)
        .backgroundColor(Color.Transparent)
        .backgroundBlurStyle(TOP_BAR_ACTION_GLASS_MATERIAL === undefined
          ? BlurStyle.COMPONENT_ULTRA_THIN : BlurStyle.NONE)
        .systemMaterial(TOP_BAR_ACTION_GLASS_MATERIAL)
        .onClick((): void => {
          this.onClose();
        })

        Text(this.url)
          .fontSize(14)
          .fontColor($r('app.color.primary_text'))
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .layoutWeight(1)
      }
      .width('100%')
      .padding({
        top: Math.max(12, this.topRectHeight + 6),
        bottom: 8,
        left: 12,
        right: 12
      })
      .alignItems(VerticalAlign.Center)

      Web({ src: this.url, controller: this.controller })
        .javaScriptAccess(true)
        .domStorageAccess(true)
        .layoutWeight(1)
        .width('100%')
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.page_background'))
  }
}

/**
 * 原生 MediaKit AVPlayer 视频播放弹层。
 */
@Component
export struct NativeVideoSheet {
  @Prop videoUrl: string = '';
  @Prop title: string = '知乎视频';
  @StorageProp('topRectHeight') private topRectHeight: number = 0;
  onClose: () => void = (): void => {
  };

  private xComponentController: XComponentController = new XComponentController();
  private player: media.AVPlayer | undefined = undefined;
  @State private playing: boolean = false;
  @State private errorText: string = '';

  private async startPlayback(surfaceId: string): Promise<void> {
    try {
      const avPlayer = await media.createAVPlayer();
      this.player = avPlayer;
      avPlayer.on('stateChange', (state: string): void => {
        if (state === 'initialized') {
          avPlayer.surfaceId = surfaceId;
          avPlayer.videoScaleType = media.VideoScaleType.VIDEO_SCALE_TYPE_SCALED_ASPECT;
          void avPlayer.prepare();
        } else if (state === 'prepared') {
          void avPlayer.play();
          this.playing = true;
        } else if (state === 'playing') {
          this.playing = true;
        } else if (state === 'paused' || state === 'completed') {
          this.playing = false;
        }
      });
      avPlayer.on('error', (err: Error): void => {
        this.errorText = err.message;
      });
      avPlayer.url = this.videoUrl;
    } catch (error) {
      this.errorText = error instanceof Error ? error.message : `${error}`;
    }
  }

  aboutToDisappear(): void {
    const current = this.player;
    this.player = undefined;
    if (current !== undefined) {
      void current.release();
    }
  }

  build() {
    Stack({ alignContent: Alignment.TopStart }) {
      XComponent({
        id: 'zhihu_avplayer_surface',
        type: XComponentType.SURFACE,
        controller: this.xComponentController
      })
        .width('100%')
        .height('100%')
        .onLoad((): void => {
          const surfaceId = this.xComponentController.getXComponentSurfaceId();
          void this.startPlayback(surfaceId);
        })
        .onClick((): void => {
          if (this.player === undefined) {
            return;
          }
          if (this.playing) {
            void this.player.pause();
          } else {
            void this.player.play();
          }
        })

      Row({ space: 12 }) {
        Button({ type: ButtonType.Circle }) {
          SymbolGlyph($r('sys.symbol.xmark'))
            .fontSize(20)
            .fontColor(['#FFFFFF'])
        }
        .width(40)
        .height(40)
        .backgroundColor('#66000000')
        .onClick((): void => {
          this.onClose();
        })

        Text(this.title)
          .fontSize(15)
          .fontColor('#FFFFFF')
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .layoutWeight(1)
      }
      .width('100%')
      .padding({
        top: Math.max(16, this.topRectHeight + 8),
        left: 14,
        right: 14
      })

      if (this.errorText.length > 0) {
        Text(`播放失败：${this.errorText}`)
          .fontColor('#FFB4AB')
          .fontSize(14)
          .padding(16)
          .align(Alignment.Center)
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#000000')
  }
}
