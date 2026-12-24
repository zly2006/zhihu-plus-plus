package com.hrm.codehigh.i18n

import androidx.compose.ui.text.intl.Locale

internal actual object PlatformLocale {
    actual fun current(): LocaleInfo {
        val locale = runCatching { Locale.current }.getOrNull()
        return LocaleInfo(
            language = locale?.language?.ifBlank { "zh" } ?: "zh",
            country = locale?.region.orEmpty(),
        )
    }
}
