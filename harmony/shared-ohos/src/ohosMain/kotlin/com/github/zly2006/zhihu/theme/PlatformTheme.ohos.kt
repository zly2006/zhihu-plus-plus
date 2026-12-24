package com.github.zly2006.zhihu.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object OhosSystemThemeState {
    var isDark by mutableStateOf(false)
}

@Composable
actual fun currentSystemInDarkTheme(): Boolean = OhosSystemThemeState.isDark
