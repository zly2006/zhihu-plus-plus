package com.github.zly2006.zhihu.ui

internal actual object NativeArticleSpeechController {
    actual val currentState: TtsState = TtsState.Error
    actual fun startSpeaking(text: String): Boolean = false
    actual fun stopSpeaking() = Unit
}
