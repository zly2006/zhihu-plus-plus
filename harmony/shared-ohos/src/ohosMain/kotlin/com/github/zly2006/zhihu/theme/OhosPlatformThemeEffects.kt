package com.github.zly2006.zhihu.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.github.zly2006.zhihu.platform.OhosHostBridge

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

@Composable
actual fun PlatformSystemBarEffect(darkTheme: Boolean) {
    LaunchedEffect(darkTheme) {
        OhosHostBridge.syncSystemBarDarkTheme(darkTheme)
    }
}
