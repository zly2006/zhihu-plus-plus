/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.subscreens

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.ui.ReaderDisplayFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberLicenseManifestReader(): suspend () -> String {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        {
            withContext(Dispatchers.IO) {
                /** 清单属于 app 变体资源，此模块没有其 R 类，需按资源名查找。 */
                @SuppressLint("DiscouragedApi")
                val id = context.resources.getIdentifier("aboutlibraries", "raw", context.packageName)
                if (id == 0) throw ReaderDisplayFailure(LICENSE_MANIFEST_MISSING_MESSAGE) { ReaderStrings.licenseManifestMissing }
                context.resources
                    .openRawResource(id)
                    .bufferedReader()
                    .use { it.readText() }
            }
        }
    }
}
