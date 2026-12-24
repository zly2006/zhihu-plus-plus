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

package com.github.zly2006.zhihu

import android.app.Activity
import android.app.Application
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.AndroidActivityHost

class ZhihuApplication :
    Application(),
    AndroidActivityHost {
    override val mainActivityClass: Class<out Activity> = MainActivity::class.java
    override val webviewActivityClass: Class<out Activity> = WebviewActivity::class.java
    override val qrCodeScanActivityClass: Class<out Activity> = QRCodeScanActivity::class.java

    override fun navigateIfMainActivity(activity: Activity?, route: NavDestination, popup: Boolean): Boolean {
        val mainActivity = activity as? MainActivity ?: return false
        mainActivity.navigate(route, popup)
        return true
    }
}
