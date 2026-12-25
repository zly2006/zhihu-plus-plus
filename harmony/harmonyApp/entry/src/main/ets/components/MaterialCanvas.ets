import { DividerMode, hdsMaterial, HdsTabs } from '@kit.UIDesignKit';
import { registerComposeInteropBuilder } from '@cpf-kmp-cmp/compose/src/main/ets/compose/ArkUIView';
import { hdsMaterialLevelFor } from '../style/ImmersiveMaterial';

/**
 * 沉浸光感玻璃画布：以空的 HdsTabs 承载 HDS 原生浮动材质渲染路径（参考卓弈真机实测方案），
 * 画布自身不截获点击事件。
 */
@Component
export struct MaterialCanvas {
  @Prop widthVp: number = 0;
  @Prop heightVp: number = 0;
  @StorageProp('immersiveMaterialLevel') private immersiveMaterialLevel: string = 'adaptive';
  @StorageProp('immersiveMaterialSupport') private immersiveMaterialSupport: string = 'unknown';

  build() {
    HdsTabs({ barPosition: BarPosition.End }) {
    }
    .width(this.widthVp)
    .height(this.heightVp)
    .barPosition(BarPosition.End)
    .barWidth(this.widthVp)
    .barHeight(this.heightVp)
    .barOverlap(true)
    .clip(false)
    .backgroundColor(Color.Transparent)
    .vertical(false)
    .divider({ mode: DividerMode.NONE })
    .hitTestBehavior(HitTestMode.None)
    .barFloatingStyle({
      barWidth: {
        smallWidth: this.widthVp,
        mediumWidth: this.widthVp,
        largeWidth: this.widthVp
      },
      barBottomMargin: 0,
      barSideMargin: 0,
      lightColor: Color.White,
      systemMaterialEffect: {
        materialType: hdsMaterial.MaterialType.ADAPTIVE,
        materialLevel: hdsMaterialLevelFor(this.immersiveMaterialLevel, this.immersiveMaterialSupport)
      },
      thermoCtrl: true
    })
  }
}

interface HdsCanvasInteropArgs {
  cornerRadius?: number;
  materialLevel?: string;
}

@Component
struct InteropHdsGlassSurface {
  @Prop cornerRadius: number = 24;
  @State private measuredWidth: number = 320;
  @State private measuredHeight: number = 64;

  build() {
    Stack({ alignContent: Alignment.Center }) {
      MaterialCanvas({
        widthVp: this.measuredWidth + 48,
        heightVp: this.measuredHeight
      })
    }
    .width('100%')
    .height('100%')
    .borderRadius(this.cornerRadius)
    .clip(true)
    .hitTestBehavior(HitTestMode.None)
    .onAreaChange((_oldArea: Area, newArea: Area): void => {
      const w = Number(newArea.width);
      const h = Number(newArea.height);
      if (w > 1 && Math.abs(w - this.measuredWidth) > 1) {
        this.measuredWidth = w;
      }
      if (h > 1 && Math.abs(h - this.measuredHeight) > 1) {
        this.measuredHeight = h;
      }
    })
  }
}

@Builder
function hdsMaterialCanvasBuilder(args: object): void {
  InteropHdsGlassSurface({
    cornerRadius: (args as HdsCanvasInteropArgs)?.cornerRadius ?? 24
  })
}

let interopBuildersRegistered: boolean = false;

export function registerHarmonyGlassInteropBuilders(): void {
  if (interopBuildersRegistered) {
    return;
  }
  try {
    registerComposeInteropBuilder('hds_material_canvas', hdsMaterialCanvasBuilder);
    interopBuildersRegistered = true;
  } catch (_error) {
  }
}
