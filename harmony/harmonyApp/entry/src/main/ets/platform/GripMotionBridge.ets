import { motion } from '@kit.MultimodalAwarenessKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import nativeApi from 'libentry.so';
import { HarmonyOSCapabilities } from './HarmonyOSCapabilities';

const LOG_DOMAIN: number = 0x0000;
const LOG_TAG: string = 'GripMotionBridge';

let subscribed: boolean = false;
let lastIsLeftHand: boolean = false;

const holdingHandCallback = (status: motion.HoldingHandStatus): void => {
  if (status === motion.HoldingHandStatus.LEFT_HAND_HELD) {
    lastIsLeftHand = true;
    nativeApi.setGripState(true, true);
  } else if (status === motion.HoldingHandStatus.RIGHT_HAND_HELD) {
    lastIsLeftHand = false;
    nativeApi.setGripState(true, false);
  }
  // 双手/未识别保持上一次左右手判定，避免布局抖动。
};

export function startGripMotionObserver(): void {
  const supported = HarmonyOSCapabilities.supportsHoldingHandMotion();
  nativeApi.setGripState(supported, lastIsLeftHand);
  if (!supported || subscribed) {
    return;
  }
  try {
    motion.on('holdingHandChanged', holdingHandCallback);
    subscribed = true;
  } catch (error) {
    const message = error instanceof Error ? error.message : `${error}`;
    hilog.warn(LOG_DOMAIN, LOG_TAG, 'holdingHandChanged subscribe failed (degraded): %{public}s', message);
    nativeApi.setGripState(false, false);
  }
}

export function stopGripMotionObserver(): void {
  if (!subscribed) {
    return;
  }
  try {
    motion.off('holdingHandChanged', holdingHandCallback);
  } catch (_error) {
  } finally {
    subscribed = false;
  }
}
