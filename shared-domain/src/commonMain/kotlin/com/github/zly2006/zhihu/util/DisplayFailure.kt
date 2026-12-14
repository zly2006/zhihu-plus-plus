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

package com.github.zly2006.zhihu.util

/** 异步失败仅保留展示所需的参数；提供诊断文本时保留原文，展示时按当前语言求值。 */
open class DisplayFailure(
    diagnosticMessage: String?,
    val displayMessage: () -> String,
) : IllegalStateException(diagnosticMessage) {
    constructor(displayMessage: () -> String) : this(null, displayMessage)

    override val message: String get() = super.message ?: displayMessage()
}
