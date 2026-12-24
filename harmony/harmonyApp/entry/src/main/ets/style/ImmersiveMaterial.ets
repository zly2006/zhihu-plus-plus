import { uiMaterial } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { hdsMaterial } from '@kit.UIDesignKit';
import { HarmonyOSCapabilities, ImmersiveMaterialSupportKey } from '../platform/HarmonyOSCapabilities';

const LOG_DOMAIN: number = 0x0000;
const LOG_TAG: string = 'ImmersiveMaterial';

export type ImmersiveMaterialModeKey = 'adaptive' | 'exquisite' | 'gentle' | 'smooth';

export function normalizeMaterialMode(raw: string | undefined): ImmersiveMaterialModeKey {
  if (raw === 'exquisite' || raw === 'gentle' || raw === 'smooth' || raw === 'adaptive') {
    return raw;
  }
  return 'adaptive';
}

export function resolveEffectiveMaterialMode(
  mode: ImmersiveMaterialModeKey,
  support: ImmersiveMaterialSupportKey
): ImmersiveMaterialModeKey {
  if (mode === 'exquisite' || mode === 'gentle') {
    return support === 'supported' ? mode : 'smooth';
  }
  return mode;
}

export function hdsMaterialLevelFor(
  modeRaw: string | undefined,
  supportRaw: string | undefined
): hdsMaterial.MaterialLevel {
  const support: ImmersiveMaterialSupportKey =
    supportRaw === 'supported' || supportRaw === 'unsupported' ? supportRaw : 'unknown';
  const effective = resolveEffectiveMaterialMode(normalizeMaterialMode(modeRaw), support);
  if (effective === 'exquisite') {
    return hdsMaterial.MaterialLevel.EXQUISITE;
  }
  if (effective === 'gentle') {
    return hdsMaterial.MaterialLevel.GENTLE;
  }
  if (effective === 'smooth') {
    return hdsMaterial.MaterialLevel.SMOOTH;
  }
  return hdsMaterial.MaterialLevel.ADAPTIVE;
}

function createSystemGlassMaterial(interactive: boolean): uiMaterial.Material | undefined {
  if (!HarmonyOSCapabilities.supportsSystemMaterial()) {
    return undefined;
  }
  try {
    return new uiMaterial.ImmersiveMaterial({
      style: uiMaterial.ImmersiveStyle.ULTRA_THIN,
      interactive: interactive
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : `${error}`;
    hilog.warn(LOG_DOMAIN, LOG_TAG, 'createSystemGlassMaterial failed: %{public}s', message);
    return undefined;
  }
}

/** API 26+ 圆形按钮交互材质（带按压形变）；API 23–25 返回 undefined，调用方降级到普通模糊。 */
export const TOP_BAR_ACTION_GLASS_MATERIAL: uiMaterial.Material | undefined = createSystemGlassMaterial(true);

/** API 26+ 胶囊/容器系统材质（不随按压形变）。 */
export const TOP_BAR_CONTAINER_GLASS_MATERIAL: uiMaterial.Material | undefined = createSystemGlassMaterial(false);
