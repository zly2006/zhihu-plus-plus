package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.platform.OhosHostBridge

/**
 * 鸿蒙连续朗读控制器：桥接 ArkTS 壳层的 `@kit.SpeechKit` (`TextReader`)。
 *
 * 状态码约定（由 ArkTS 通过 `OhosUpdateTtsState` 回调）：
 * - 0 = Ready（空闲就绪）
 * - 1 = Speaking（正在朗读）
 * - 2 = Paused（已暂停）
 * - 3 = Error（设备不支持或播放失败）
 */
internal actual object NativeArticleSpeechController {
    private var state by mutableStateOf(TtsState.Ready)

    actual val currentState: TtsState
        get() = state

    actual fun startSpeaking(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        val title = cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.take(48) ?: "知乎朗读"
        val dispatched = OhosHostBridge.startTts(title = title, text = cleaned)
        state = if (dispatched) TtsState.Speaking else TtsState.Error
        return dispatched
    }

    actual fun stopSpeaking() {
        OhosHostBridge.stopTts()
        state = TtsState.Ready
    }

    fun updateFromHostStateCode(code: Int) {
        state = when (code) {
            0 -> TtsState.Ready
            1 -> TtsState.Speaking
            2 -> TtsState.Paused
            else -> TtsState.Error
        }
    }
}
