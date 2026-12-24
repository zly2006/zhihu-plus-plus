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

import com.fleeksoft.ksoup.Ksoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageUrlTest {
    @Test
    fun extractsImageUrlByProductionAttributePriority() {
        assertEquals(
            "https://pic1.zhimg.com/v2-token",
            extractImageUrl(
                Ksoup
                    .parseBodyFragment(
                        """<img data-original-token="v2-token" data-original="https://example.com/original.jpg">""",
                    ).selectFirst("img")!!,
            ),
        )
        assertEquals(
            "https://example.com/actual.jpg",
            extractImageUrl(
                Ksoup
                    .parseBodyFragment(
                        """<img data-actualsrc="https://example.com/actual.jpg" data-thumbnail="https://example.com/thumb.jpg" src="https://example.com/src.jpg">""",
                    ).selectFirst("img")!!,
            ),
        )
        assertNull(extractImageUrl(Ksoup.parseBodyFragment("<img>").selectFirst("img")!!))
    }
}
