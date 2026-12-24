package com.github.zly2006.zhihu.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Scrim
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue.Hidden
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.platform.exportTestTagsForUiAutomation
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY = "disableBottomSheetRoundedCorners"

@OptIn(ExperimentalMaterial3Api::class)
private val DefaultBottomSheetDragHandle: @Composable () -> Unit = { BottomSheetDefaults.DragHandle() }

@Suppress("DEPRECATION")
@Composable
@ExperimentalMaterial3Api
fun MyModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = DefaultBottomSheetDragHandle,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    usePlatformWindow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val settings = rememberSettingsStore()
    val uiStyle = LocalUiStyle.current
    val resolvedContainerColor = when (uiStyle) {
        UiStyle.Material3 -> containerColor
        UiStyle.Miuix -> if (containerColor == BottomSheetDefaults.ContainerColor) {
            MiuixTheme.colorScheme.surface
        } else {
            containerColor
        }
        UiStyle.LiquidGlass -> if (containerColor == BottomSheetDefaults.ContainerColor) {
            liquidGlassSemanticTokens().modalCanvas
        } else {
            containerColor
        }
    }
    val resolvedContentColor = if (uiStyle == UiStyle.LiquidGlass && containerColor == BottomSheetDefaults.ContainerColor) {
        MaterialTheme.colorScheme.onSurface
    } else {
        contentColor
    }
    val bottomSheetShape = if (settings.getBoolean(DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY, false)) {
        RectangleShape
    } else if (shape == BottomSheetDefaults.ExpandedShape) {
        when (uiStyle) {
            UiStyle.Material3 -> shape
            UiStyle.Miuix -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            UiStyle.LiquidGlass -> RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        }
    } else {
        shape
    }
    val resolvedDragHandle: (@Composable () -> Unit)? = when {
        dragHandle == null -> null
        dragHandle !== DefaultBottomSheetDragHandle -> dragHandle
        uiStyle == UiStyle.LiquidGlass -> {
            {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 8.dp)
                        .width(36.dp)
                        .height(5.dp)
                        .background(
                            color = Color(0x558E8E93),
                            shape = CircleShape,
                        ),
                )
            }
        }
        uiStyle == UiStyle.Miuix -> {
            {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .background(
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                            shape = CircleShape,
                        ),
                )
            }
        }
        else -> dragHandle
    }

    if (usePlatformWindow) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier.imePadding().exportTestTagsForUiAutomation(),
            sheetState = sheetState,
            sheetMaxWidth = sheetMaxWidth,
            sheetGesturesEnabled = sheetGesturesEnabled,
            shape = bottomSheetShape,
            containerColor = resolvedContainerColor,
            contentColor = resolvedContentColor,
            tonalElevation = tonalElevation,
            scrimColor = scrimColor,
            dragHandle = resolvedDragHandle,
            contentWindowInsets = contentWindowInsets,
            properties = properties,
            content = {
                CompositionLocalProvider(LocalLiquidGlassOverlay provides (uiStyle == UiStyle.LiquidGlass)) {
                    content()
                }
            },
        )
    } else {
        val scope = rememberCoroutineScope()
        val animateToDismiss: () -> Unit = {
            scope
                .launch { sheetState.hide() }
                .invokeOnCompletion {
                    if (!sheetState.isVisible) {
                        onDismissRequest()
                    }
                }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .semantics { isTraversalGroup = true }
                .exportTestTagsForUiAutomation(),
        ) {
            val isScrimVisible by remember(sheetState) {
                derivedStateOf { sheetState.targetValue != Hidden }
            }
            val scrimAlpha by animateFloatAsState(
                targetValue = if (isScrimVisible) 1f else 0f,
                label = "ScrimAlphaAnimation",
            )
            Scrim(
                contentDescription = "关闭弹窗",
                onClick = if (properties.shouldDismissOnClickOutside) animateToDismiss else null,
                alpha = { scrimAlpha },
                color = scrimColor,
            )
            BottomSheet(
                modifier = modifier.align(Alignment.TopCenter),
                state = sheetState,
                onDismissRequest = onDismissRequest,
                maxWidth = sheetMaxWidth,
                gesturesEnabled = sheetGesturesEnabled,
                backHandlerEnabled = properties.shouldDismissOnBackPress,
                shape = bottomSheetShape,
                containerColor = resolvedContainerColor,
                contentColor = resolvedContentColor,
                tonalElevation = tonalElevation,
                dragHandle = resolvedDragHandle,
                contentWindowInsets = contentWindowInsets,
                content = {
                    CompositionLocalProvider(LocalLiquidGlassOverlay provides (uiStyle == UiStyle.LiquidGlass)) {
                        content()
                    }
                },
            )
        }
        if (sheetState.hasExpandedState) {
            LaunchedEffect(sheetState) { sheetState.show() }
        }
    }
}
