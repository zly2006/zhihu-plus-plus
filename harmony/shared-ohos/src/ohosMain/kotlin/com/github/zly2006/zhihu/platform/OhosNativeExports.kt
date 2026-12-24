@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)

package com.github.zly2006.zhihu.platform

import com.github.zly2006.zhihu.data.configureOhosAppDataDirectoryProvider
import com.github.zly2006.zhihu.theme.OhosSystemThemeState
import com.github.zly2006.zhihu.ui.NativeArticleSpeechController
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.toKString
import kotlin.native.CName

@CName("OhosSetNativeEventCallback")
fun OhosSetNativeEventCallback(callback: OhosNativeEventCallback?) {
    OhosHostBridge.setNativeEventCallback(callback)
}

@CName("OhosInitHostEnvironment")
fun OhosInitHostEnvironment(
    dataDir: CPointer<ByteVar>?,
    resourceDir: CPointer<ByteVar>?,
    appVersion: CPointer<ByteVar>?,
    sdkApiVersion: Int,
    materialSupport: CPointer<ByteVar>?,
) {
    val resolvedDataDir = dataDir?.toKString()?.takeIf { it.isNotBlank() }
    if (resolvedDataDir != null) {
        configureOhosAppDataDirectoryProvider { resolvedDataDir }
    }
    OhosHostBridge.resourceDirectoryPath = resourceDir?.toKString()?.takeIf { it.isNotBlank() }
    appVersion?.toKString()?.takeIf { it.isNotBlank() }?.let { OhosHostBridge.appVersionName = it }
    OhosImmersiveRuntimeState.sdkApiVersion = sdkApiVersion
    OhosImmersiveRuntimeState.materialSupport =
        OhosImmersiveSupportState.fromKey(materialSupport?.toKString())
}

@CName("OhosSetDarkTheme")
fun OhosSetDarkTheme(isDark: Boolean) {
    OhosSystemThemeState.isDark = isDark
}

@CName("OhosSetGripState")
fun OhosSetGripState(supported: Boolean, isLeftHand: Boolean) {
    OhosImmersiveRuntimeState.gripMotionSupported = supported
    OhosImmersiveRuntimeState.holdingHand =
        if (isLeftHand) OhosHoldingHand.LEFT else OhosHoldingHand.RIGHT
}

@CName("OhosSetNativeHdsBottomBar")
fun OhosSetNativeHdsBottomBar(enabled: Boolean) {
    OhosImmersiveRuntimeState.nativeHdsBottomBarActive = enabled
}

@CName("OhosSetImmersiveMaterialMode")
fun OhosSetImmersiveMaterialMode(mode: CPointer<ByteVar>?) {
    val parsed = OhosImmersiveMaterialMode.fromKey(mode?.toKString())
    OhosImmersiveRuntimeState.materialMode = parsed
    nativeSettingsStore("settings.properties").putString(OHOS_IMMERSIVE_MATERIAL_MODE_KEY, parsed.key)
}

@CName("OhosSetArkUIGlassProbe")
fun OhosSetArkUIGlassProbe(enabled: Boolean) {
    OhosImmersiveRuntimeState.nativeArkUIViewGlassProbeEnabled = enabled
}

@CName("OhosSelectMainTab")
fun OhosSelectMainTab(index: Int) {
    OhosNativeBottomBarRegistry.selectTab(index)
}

@CName("OhosHandleDeepLink")
fun OhosHandleDeepLink(url: CPointer<ByteVar>?) {
    val raw = url?.toKString() ?: return
    OhosDeepLinkChannel.offer(raw)
}

@CName("OhosHandleBackPress")
fun OhosHandleBackPress(): Boolean = OhosBackPressRegistry.dispatch()

@CName("OhosDeliverPickedFile")
fun OhosDeliverPickedFile(
    requestId: Int,
    fileName: CPointer<ByteVar>?,
    sandboxFilePath: CPointer<ByteVar>?,
) {
    OhosHostBridge.deliverPickedFile(
        requestId = requestId,
        fileName = fileName?.toKString().orEmpty(),
        sandboxFilePath = sandboxFilePath?.toKString().orEmpty(),
    )
}

@CName("OhosDeliverQrScanResult")
fun OhosDeliverQrScanResult(
    requestId: Int,
    content: CPointer<ByteVar>?,
) {
    OhosHostBridge.deliverQrScanResult(
        requestId = requestId,
        content = content?.toKString().orEmpty(),
    )
}

@CName("OhosUpdateTtsState")
fun OhosUpdateTtsState(stateCode: Int) {
    NativeArticleSpeechController.updateFromHostStateCode(stateCode)
}
