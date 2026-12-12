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

package com.github.zly2006.zhihu.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix

/** 二维码呈现复用各平台渲染器，协议与轮询统一由 SharedQrLoginPane 持有。 */
@Composable
internal fun QrLoginContent(
    bitmap: ImageBitmap?,
    status: String,
    loading: Boolean,
    modifier: Modifier = Modifier,
    error: String? = null,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .testTag("qr_login_content"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (bitmap != null) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CardCornerRadius),
                    color = Color.White,
                ) {
                    Image(
                        bitmap = bitmap,
                        filterQuality = FilterQuality.None,
                        contentDescription = AccountStrings.qrImageDescription,
                        modifier = Modifier
                            .widthIn(max = AppDimens.QrCodeSize + AppDimens.Space16 + AppDimens.Space16)
                            .fillMaxWidth()
                            .padding(AppDimens.Space16)
                            .aspectRatio(1f)
                            .testTag("qr_login_image"),
                    )
                }
                Spacer(modifier = Modifier.size(AppDimens.IconSizeCompact))
            } else if (loading) {
                AppSpinner(
                    modifier = Modifier.testTag("qr_login_loading"),
                    size = AppDimens.ProgressIndicatorSize,
                )
                Spacer(modifier = Modifier.size(AppDimens.IconSizeCompact))
            }

            Text(
                text = status,
                style = if (settingSkinIsMiuix()) {
                    LocalAppSkinTokens.current.main
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = if (settingSkinIsMiuix()) {
                    LocalAppSkinTokens.current.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.PageHeaderM3eHorizontalPadding)
                    .testTag("qr_login_status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )

            if (!error.isNullOrBlank()) {
                Spacer(modifier = Modifier.size(AppDimens.Space12))
                Text(
                    text = error,
                    style = if (settingSkinIsMiuix()) {
                        LocalAppSkinTokens.current.footnote2
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (settingSkinIsMiuix()) {
                        LocalAppSkinTokens.current.error
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.PageHeaderM3eHorizontalPadding),
                )
            }

            Spacer(modifier = Modifier.size(AppDimens.Space20))

            Row(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
            ) {
                actions()
            }
        }
    }
}
