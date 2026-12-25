import nativeApi from 'libentry.so';
import { MainTabItemSpec, MainTabsSyncPayload } from '../platform/NativeServicesBridge';
import { MaterialCanvas } from './MaterialCanvas';

function parseMainTabsPayload(raw: string): MainTabsSyncPayload {
  if (raw.length === 0) {
    return { visible: false, selectedIndex: 0, tabs: [] };
  }
  try {
    const parsed = JSON.parse(raw) as MainTabsSyncPayload;
    return {
      visible: Boolean(parsed.visible),
      selectedIndex: typeof parsed.selectedIndex === 'number' ? parsed.selectedIndex : 0,
      tabs: Array.isArray(parsed.tabs) ? parsed.tabs : []
    };
  } catch (_error) {
    return { visible: false, selectedIndex: 0, tabs: [] };
  }
}

function symbolForTabTag(tag: string, selected: boolean): Resource {
  if (tag.includes('home')) {
    return selected ? $r('sys.symbol.house_fill') : $r('sys.symbol.house');
  }
  if (tag.includes('follow')) {
    return selected ? $r('sys.symbol.person_2_fill') : $r('sys.symbol.person_2');
  }
  if (tag.includes('hot')) {
    return selected ? $r('sys.symbol.flame_fill') : $r('sys.symbol.flame');
  }
  if (tag.includes('daily')) {
    return selected ? $r('sys.symbol.doc_text_fill') : $r('sys.symbol.doc_text');
  }
  if (tag.includes('history')) {
    return $r('sys.symbol.clock');
  }
  if (tag.includes('collection')) {
    return selected ? $r('sys.symbol.star_fill') : $r('sys.symbol.star');
  }
  return selected ? $r('sys.symbol.person_crop_circle_fill') : $r('sys.symbol.person_crop_circle');
}

/**
 * Track 1 原生 HDS 悬浮底栏：直接叠放于全屏 Compose 之上，
 * 通过 MaterialCanvas（空 HdsTabs）承载系统级沉浸光感与四挡材质等级，
 * 点击页签后回调 Kotlin 的 `OhosSelectMainTab`，完整复用主仓导航与双击回顶逻辑。
 */
@Component
export struct ZhihuHdsBottomBar {
  @StorageProp('mainTabsSyncJson') private mainTabsSyncJson: string = '';
  @StorageProp('bottomRectHeight') private bottomRectHeight: number = 0;
  @StorageProp('isDarkTheme') private isDarkTheme: boolean = false;
  @State private capsuleWidth: number = 340;

  build() {
    const payload = parseMainTabsPayload(this.mainTabsSyncJson);
    if (payload.visible && payload.tabs.length > 0) {
      Column() {
        Stack({ alignContent: Alignment.Center }) {
          MaterialCanvas({
            widthVp: this.capsuleWidth + 48,
            heightVp: 64
          })
          Row({ space: 2 }) {
            ForEach(payload.tabs, (item: MainTabItemSpec, index: number) => {
              Column({ space: 2 }) {
                SymbolGlyph(symbolForTabTag(item.tag, index === payload.selectedIndex))
                  .fontSize(21)
                  .fontColor([index === payload.selectedIndex
                    ? '#0A59F7'
                    : (this.isDarkTheme ? '#B8B8C0' : '#555860')])
                Text(item.label)
                  .fontSize(11)
                  .fontWeight(index === payload.selectedIndex ? FontWeight.Medium : FontWeight.Regular)
                  .fontColor(index === payload.selectedIndex
                    ? '#0A59F7'
                    : (this.isDarkTheme ? '#B8B8C0' : '#555860'))
                  .maxLines(1)
                  .textOverflow({ overflow: TextOverflow.Ellipsis })
              }
              .layoutWeight(1)
              .height(54)
              .borderRadius(27)
              .justifyContent(FlexAlign.Center)
              .backgroundColor(index === payload.selectedIndex
                ? (this.isDarkTheme ? '#220A59F7' : '#180A59F7')
                : Color.Transparent)
              .onClick((): void => {
                nativeApi.selectMainTab(index);
              })
            }, (item: MainTabItemSpec): string => item.tag)
          }
          .width('100%')
          .height(64)
          .padding({ left: 6, right: 6 })
          .alignItems(VerticalAlign.Center)
        }
        .width('100%')
        .constraintSize({ maxWidth: 460 })
        .height(64)
        .borderRadius(32)
        .clip(true)
        .onAreaChange((_oldArea: Area, newArea: Area): void => {
          const w = Number(newArea.width);
          if (w > 1 && Math.abs(w - this.capsuleWidth) > 1) {
            this.capsuleWidth = w;
          }
        })
      }
      .width('100%')
      .padding({
        left: 16,
        right: 16,
        bottom: Math.max(12, this.bottomRectHeight)
      })
      .alignItems(HorizontalAlign.Center)
      .hitTestBehavior(HitTestMode.Transparent)
    }
  }
}
