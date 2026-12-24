package com.github.zly2006.zhihu.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

const val OHOS_IMMERSIVE_MATERIAL_MODE_KEY = "ohos_immersive_material_mode"
const val OHOS_GRIP_FOLLOW_ACTIONS_KEY = "ohos_grip_follow_actions"
const val OHOS_NATIVE_HDS_BOTTOM_BAR_KEY = "ohos_native_hds_bottom_bar"

enum class OhosImmersiveMaterialMode(
    val key: String,
    val label: String,
    val description: String,
) {
    ADAPTIVE("adaptive", "自适应", "根据设备性能自动选择材质效果"),
    EXQUISITE("exquisite", "精美", "更精美的材质与边缘折射效果，性能开销较高"),
    GENTLE("gentle", "轻柔", "柔和平衡的材质与光感效果"),
    SMOOTH("smooth", "流畅", "优先保证流畅，减少材质渲染开销"),
    ;

    companion object {
        fun fromKey(raw: String?): OhosImmersiveMaterialMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ADAPTIVE
    }
}

enum class OhosImmersiveSupportState(val key: String) {
    SUPPORTED("supported"),
    UNSUPPORTED("unsupported"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromKey(raw: String?): OhosImmersiveSupportState =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class OhosHoldingHand {
    RIGHT,
    LEFT,
}

/**
 * 鸿蒙双轨材质与硬件感知运行时状态（由 ArkTS 壳层启动时及事件变化时通过 NAPI 写入）。
 *
 * - Track 1：原生 HDS 悬浮底栏（[nativeHdsBottomBarActive]）与可选前景 `ArkUIView` 玻璃画布探针
 *   （[nativeArkUIViewGlassProbeEnabled]）。
 * - Track 2：Skia SkSL 液态玻璃材质（[OhosUiBackdrop]），按 [effectiveMaterialLevel] 动态调节
 *   模糊半径、边缘光学折射与高光描边强度。
 * - 智感握姿：[gripMotionSupported] 与 [holdingHand] 反映 `@kit.MultimodalAwarenessKit` 判定结果。
 */
object OhosImmersiveRuntimeState {
    var sdkApiVersion by mutableIntStateOf(0)
    var materialMode by mutableStateOf(OhosImmersiveMaterialMode.ADAPTIVE)
    var materialSupport by mutableStateOf(OhosImmersiveSupportState.UNKNOWN)
    var nativeHdsBottomBarActive by mutableStateOf(false)
    var nativeArkUIViewGlassProbeEnabled by mutableStateOf(false)
    var gripMotionSupported by mutableStateOf(false)
    var gripFollowActionsEnabled by mutableStateOf(false)
    var holdingHand by mutableStateOf(OhosHoldingHand.RIGHT)

    fun effectiveMaterialLevel(): OhosImmersiveMaterialMode {
        val selected = materialMode
        return when (selected) {
            OhosImmersiveMaterialMode.EXQUISITE, OhosImmersiveMaterialMode.GENTLE ->
                if (materialSupport == OhosImmersiveSupportState.SUPPORTED || sdkApiVersion == 0) {
                    selected
                } else {
                    OhosImmersiveMaterialMode.SMOOTH
                }
            else -> selected
        }
    }

    fun effectiveNotice(): String = when (materialMode) {
        OhosImmersiveMaterialMode.EXQUISITE, OhosImmersiveMaterialMode.GENTLE -> when (materialSupport) {
            OhosImmersiveSupportState.UNSUPPORTED -> "当前设备暂不支持所选系统材质，已切换为兼容效果"
            OhosImmersiveSupportState.UNKNOWN -> "暂时无法确认设备材质支持情况，已使用兼容效果"
            OhosImmersiveSupportState.SUPPORTED -> ""
        }
        else -> ""
    }

    fun isLeftHandEffective(): Boolean =
        gripMotionSupported && gripFollowActionsEnabled && holdingHand == OhosHoldingHand.LEFT
}
