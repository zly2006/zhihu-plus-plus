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

package com.github.zly2006.zhihu.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import com.github.zly2006.zhihu.desktop.DesktopFileShareBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.IDisconnectCallback
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.DBusSigHandler
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant
import java.io.IOException
import java.nio.file.Path

@Composable
actual fun currentSystemInDarkTheme(): Boolean = isSystemInDarkTheme()

@Composable
actual fun platformDynamicThemeSeedColor(): Color? = produceState<Color?>(null) {
    val publish: (Color?) -> Unit = { color -> launch { value = color } }
    withContext(Dispatchers.IO) {
        try {
            val os = System.getProperty("os.name")
            when {
                os.startsWith("Windows", ignoreCase = true) || os.startsWith("Mac", ignoreCase = true) -> {
                    DesktopFileShareBridge
                        .observeSystemAccent { argb ->
                            publish(if (argb ushr 24 == 0) null else Color(argb))
                        }.use { awaitCancellation() }
                }
                os.startsWith("Linux", ignoreCase = true) -> observePortalAccent(publish)
            }
        } catch (_: TimeoutCancellationException) {
            /** 可选色源超时只禁用动态色；父组合取消仍必须继续传播。 */
            currentCoroutineContext().ensureActive()
            publish(null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            publish(null)
        } catch (_: LinkageError) {
            /** 开发运行或旧包缺少随包 JNI 时明确禁用，不能让可选色源阻断启动。 */
            publish(null)
        }
    }
}.value

/** D-Bus 的公开协议类型由库按签名调用，正式包必须保留接口、信号及泛型。 */
@Suppress("FunctionName")
@DBusInterfaceName("org.freedesktop.portal.Settings")
interface SystemAccentSettings : DBusInterface {
    fun ReadAll(namespaces: List<String>): Map<String, Map<String, Variant<*>>>

    class SettingChanged(
        path: String,
        val namespace: String,
        val key: String,
        val value: Variant<*>,
    ) : DBusSignal(path, namespace, key, value)
}

private const val PORTAL_SERVICE = "org.freedesktop.portal.Desktop"
private const val PORTAL_PATH = "/org/freedesktop/portal/desktop"
private const val APPEARANCE_NAMESPACE = "org.freedesktop.appearance"
private const val ACCENT_COLOR_KEY = "accent-color"

private suspend fun observePortalAccent(onColor: (Color?) -> Unit) {
    /** 仅连接既有本机会话，不扫描配置文件、不启动 portal 或额外后台服务。 */
    val address = System.getenv("DBUS_SESSION_BUS_ADDRESS") ?: return
    require(address.length <= 4096 && !address.contains(';') && address.startsWith("unix:path="))
    val options = address.removePrefix("unix:").split(',')
    require(options.size in 1..2 && options.drop(1).all { it.matches(Regex("guid=[0-9a-fA-F]{32}")) })
    val path = options.first().removePrefix("path=")
    require(path.isNotBlank() && Path.of(path).isAbsolute && path.none { it == '%' || it == '\u0000' })
    val changes = Channel<Unit>(Channel.CONFLATED)
    var ownedConnection: DBusConnection? = null
    try {
        val connection = portalCall {
            val builder = DBusConnectionBuilder
                .forAddress(address)
                .withShared(false)
                .withDisconnectCallback(object : IDisconnectCallback {
                    override fun disconnectOnError(error: IOException) {
                        onColor(null)
                        changes.close()
                    }
                })
            /** build 只做可中断的 NIO/SASL；先持有连接，再执行可能停滞的 Hello。 */
            builder.transportConfig().withRegisterSelf(false).withTimeout(0)
            builder.build().also { ownedConnection = it }
        }
        val owner = portalCall {
            connection.register()
            connection.getDBusOwnerName(PORTAL_SERVICE)
        }
        require(!owner.isNullOrBlank() && owner.startsWith(':'))
        val settings = connection.getRemoteObject(owner, PORTAL_PATH, SystemAccentSettings::class.java, false)
        portalCall {
            connection.addSigHandler(
                SystemAccentSettings.SettingChanged::class.java,
                owner,
                settings,
                DBusSigHandler { signal ->
                    if (signal.source == owner &&
                        signal.path == PORTAL_PATH &&
                        signal.namespace == APPEARANCE_NAMESPACE &&
                        signal.key == ACCENT_COLOR_KEY
                    ) {
                        changes.trySend(Unit)
                    }
                },
            )
            connection.addSigHandler(
                DBus.NameOwnerChanged::class.java,
                DBusSigHandler { signal ->
                    if (signal.source == "org.freedesktop.DBus" && signal.name == PORTAL_SERVICE && signal.oldOwner == owner) {
                        changes.trySend(Unit)
                    }
                },
            )
        }
        changes.trySend(Unit)
        for (change in changes) {
            val sameOwner = portalCall { connection.isConnected && connection.getDBusOwnerName(PORTAL_SERVICE) == owner }
            if (!sameOwner) break
            val color = portalCall { portalAccentColor(settings.ReadAll(listOf(APPEARANCE_NAMESPACE))[APPEARANCE_NAMESPACE]?.get(ACCENT_COLOR_KEY)) }
            onColor(if (connection.isConnected) color else null)
        }
    } finally {
        changes.close()
        try {
            /** 独占连接整体关闭即可撤销订阅，不额外等待同步 RemoveMatch；取消也必须释放 owner。 */
            withContext(NonCancellable) { portalCall { ownedConnection?.close() } }
        } finally {
            onColor(null)
        }
    }
}

/** 5.2.2 的 NIO 握手及 RPC wait 均响应 interrupt；不能只取消等待协程或改全局 RPC timeout。 */
private suspend fun <T> portalCall(block: () -> T): T = withTimeout(2_000) {
    try {
        runInterruptible(Dispatchers.IO, block)
    } catch (error: Exception) {
        /** D-Bus 会把 InterruptedException/ClosedByInterruptException 包成协议异常。 */
        currentCoroutineContext().ensureActive()
        throw error
    }
}

private fun portalAccentColor(variant: Variant<*>?): Color? {
    if (variant?.sig != "(ddd)") return null
    val components = variant.value as? Array<*> ?: return null
    if (components.size != 3 || components.any { it !is Double || !it.isFinite() || it !in 0.0..1.0 }) return null
    return Color((components[0] as Double).toFloat(), (components[1] as Double).toFloat(), (components[2] as Double).toFloat())
}

@Composable
actual fun PlatformSystemBarEffect(darkTheme: Boolean) = Unit
