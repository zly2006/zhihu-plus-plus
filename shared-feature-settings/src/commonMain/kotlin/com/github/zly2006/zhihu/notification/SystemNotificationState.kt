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

package com.github.zly2006.zhihu.notification

import com.github.zly2006.zhihu.i18n.NotificationsStrings
import kotlinx.serialization.Serializable

/** 本机授权与一次性回执；排除应用备份，不能从应用内偏好恢复订阅；Web另行披露无法控制浏览器/系统备份。 */
@Serializable
internal data class DeviceNotificationState(
    val accountId: String? = null,
    val epoch: String = "",
    val enabledTypes: Set<NotificationType> = emptySet(),
    val checkpoint: SystemNotificationCheckpoint = SystemNotificationCheckpoint(),
    val reserved: Set<String> = emptySet(),
    val clicks: Map<String, SystemNotificationEvent> = emptyMap(),
)

internal data class SystemNotificationReadSnapshot(
    val accountId: String,
    val entryName: String,
    val clicks: Map<String, SystemNotificationEvent>,
)

internal data class SystemNotificationChange(
    val state: DeviceNotificationState,
    val removed: List<SystemNotificationEvent> = emptyList(),
)

/**
 * 只有成功读取的状态才允许写入。读写失败作废内存副本，下一次显式刷新重新读取，
 * 不能把损坏文件当成从未订阅；平台负责仅在确认不存在时返回默认状态。
 */
internal class NotificationStatePersistence(
    private val read: () -> DeviceNotificationState,
    private val write: (DeviceNotificationState) -> Unit,
) {
    private var loaded: DeviceNotificationState? = null
    val state: DeviceNotificationState get() = checkNotNull(loaded) { "Notification storage unavailable" }
    val available: Boolean get() = loaded != null

    fun retryLoad(): Boolean {
        if (loaded != null) return true
        return try {
            loaded = read().also(::validateDeviceNotificationState)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun save(next: DeviceNotificationState) {
        check(available) { "Notification storage unavailable" }
        if (loaded == next) return
        try {
            validateDeviceNotificationState(next)
            write(next)
            loaded = next
        } catch (error: Exception) {
            loaded = null
            throw error
        }
    }
}

internal fun validateDeviceNotificationState(state: DeviceNotificationState) {
    require(
        if (state.enabledTypes.isEmpty()) {
            state.accountId == null && state.epoch.isEmpty() && state.clicks.isEmpty() && state.reserved.isEmpty()
        } else {
            !state.accountId.isNullOrBlank() && state.epoch.isNotBlank()
        },
    ) { NotificationsStrings.stateIncomplete }
    require(state.clicks.all { (receipt, event) -> receipt.isNotBlank() && event.key.isNotBlank() && event.type in state.enabledTypes })
}

/** 平台只解析自己可信的点击入口；导航目标始终从本机回执取，不接受外部传入的目标。 */
internal data class SystemNotificationClick(
    val accountId: String,
    val eventKey: String,
    val receipt: String,
)

internal data class SystemNotificationClickResult(
    val state: DeviceNotificationState,
    val event: SystemNotificationEvent,
)

internal fun DeviceNotificationState.withTypeEnabled(
    type: NotificationType,
    enabled: Boolean,
    accountId: String,
    epoch: String,
): SystemNotificationChange {
    require(this.accountId == null || this.accountId == accountId)
    if ((type in enabledTypes) == enabled) return SystemNotificationChange(this)
    val types = if (enabled) enabledTypes + type else enabledTypes - type
    val next = if (types.isEmpty()) {
        DeviceNotificationState()
    } else {
        copy(
            accountId = accountId,
            epoch = epoch,
            enabledTypes = types,
            checkpoint = checkpoint.copy(baselinedTypes = checkpoint.baselinedTypes - type),
            clicks = clicks.filterValues { it.type in types },
        )
    }
    return SystemNotificationChange(next, clicks.filterKeys { it !in next.clicks }.values.toList())
}

internal fun DeviceNotificationState.readSnapshot(entryName: String): SystemNotificationReadSnapshot? {
    val accountId = accountId ?: return null
    if (enabledTypes.none { it.timelineEntry == entryName }) return null
    return SystemNotificationReadSnapshot(accountId, entryName, clicks.filterValues { it.type.timelineEntry == entryName })
}

/** 仅撤回请求开始时仍存在的回执；等待服务端期间投递的新提醒不属于本次标读。 */
internal fun DeviceNotificationState.markRead(snapshot: SystemNotificationReadSnapshot): SystemNotificationChange {
    if (accountId != snapshot.accountId) return SystemNotificationChange(this)
    val removed = snapshot.clicks.filter { (receipt, event) ->
        event.type.timelineEntry == snapshot.entryName && clicks[receipt] == event
    }
    val next = copy(clicks = clicks - removed.keys)
    val remainingKeys = next.clicks.values.mapTo(mutableSetOf()) { it.key }
    return SystemNotificationChange(next, removed.values.distinctBy { it.key }.filter { it.key !in remainingKeys })
}

/** 返回状态须先持久化再投递，失败重试不能重复响铃。 */
internal fun DeviceNotificationState.reserve(event: SystemNotificationEvent, receipt: String): DeviceNotificationState? {
    if (accountId == null || event.type !in enabledTypes || event.key in reserved || receipt.isBlank() || receipt in clicks) return null
    return copy(reserved = reserved + event.key, clicks = clicks + (receipt to event))
}

/** 返回状态须先持久化再撤通知和导航，重复点击不能再次消费回执。 */
internal fun DeviceNotificationState.consumeClick(click: SystemNotificationClick, currentAccountId: String?): SystemNotificationClickResult? {
    val event = clicks[click.receipt] ?: return null
    if (click.accountId != currentAccountId || click.accountId != accountId || event.key != click.eventKey || event.type !in enabledTypes) return null
    return SystemNotificationClickResult(copy(clicks = clicks - click.receipt), event)
}
