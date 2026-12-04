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

/** 诊断尽力输出；普通输出异常不改变业务结果，致命错误不在此吞掉。 */
object AppLog {
    fun d(tag: String, message: String, throwable: Throwable? = null) = write(AppLogLevel.Debug, tag, message, throwable)

    fun i(tag: String, message: String, throwable: Throwable? = null) = write(AppLogLevel.Info, tag, message, throwable)

    fun w(tag: String, message: String, throwable: Throwable? = null) = write(AppLogLevel.Warn, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) = write(AppLogLevel.Error, tag, message, throwable)

    private fun write(level: AppLogLevel, tag: String, message: String, throwable: Throwable?) {
        try {
            writePlatformLog(level, tag, message, throwable)
        } catch (_: Exception) {
            // 输出端不可用时不递归记录自身失败，也不要求业务调用方再次兜底。
        }
    }
}

internal enum class AppLogLevel(
    val label: String,
) {
    Debug("DEBUG"),
    Info("INFO"),
    Warn("WARN"),
    Error("ERROR"),
}

internal expect fun writePlatformLog(level: AppLogLevel, tag: String, message: String, throwable: Throwable?)
