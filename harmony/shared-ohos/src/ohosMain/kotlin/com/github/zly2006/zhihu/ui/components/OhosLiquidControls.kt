package com.github.zly2006.zhihu.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.interop.ArkUIView
import androidx.compose.ui.interop.InteropContainer
import androidx.compose.ui.napi.js
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.platform.OhosHostBridge
import com.github.zly2006.zhihu.platform.OhosImmersiveRuntimeState
import com.github.zly2006.zhihu.platform.OhosNativeBottomBarRegistry
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.theme.ohosLiquidGlassBackdrop
import com.github.zly2006.zhihu.theme.rememberDefaultOhosLiquidBackdrop
import kotlin.math.roundToInt

@Composable
internal actual fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ohosLiquidButtonScale",
    )
    val tokens = liquidGlassSemanticTokens()
    val shape = CircleShape
    val resolvedTint = when {
        containerColor == Color.Unspecified || containerColor.alpha == 0f -> tokens.chromeTint
        else -> containerColor.copy(alpha = (containerColor.alpha * 0.72f).coerceIn(0.28f, 0.92f))
    }
    CompositionLocalProvider(
        LocalContentColor provides contentColor,
        LocalUiBackdrop provides NoOpUiBackdrop,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Row(
                modifier = modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .alpha(if (enabled) 1f else 0.45f)
                    .liquidGlassSurface(shape = shape, tint = resolvedTint, floating = true)
                    .clip(shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            OhosHostBridge.triggerHaptic("light")
                            onClick()
                        },
                    )
                    .defaultMinSize(minHeight = 40.dp)
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
internal actual fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ohosLiquidSwitchThumb",
    )
    val trackColor = if (checked) {
        MaterialTheme.colorScheme.primary
    } else {
        liquidGlassSemanticTokens().segmentedContainer
    }
    Box(
        modifier = modifier
            .size(width = 50.dp, height = 30.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch,
                onClick = {
                    OhosHostBridge.triggerHaptic("selection")
                    onCheckedChange?.invoke(!checked)
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
internal actual fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChangeFinished: (() -> Unit)?,
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun quantize(rawFraction: Float): Float {
        val clamped = rawFraction.coerceIn(0f, 1f)
        val stepped = if (steps > 0) {
            (clamped * (steps + 1)).roundToInt().toFloat() / (steps + 1)
        } else {
            clamped
        }
        return valueRange.start + stepped * span
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    currentOnValueChange(quantize(offset.x / widthPx))
                    OhosHostBridge.triggerHaptic("selection")
                    currentOnFinished?.invoke()
                }
            }
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = { currentOnFinished?.invoke() },
                    onDragCancel = { currentOnFinished?.invoke() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        currentOnValueChange(quantize(change.position.x / widthPx))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackHeight = 6.dp
        val thumbSize = 24.dp
        val trackWidth = (maxWidth - thumbSize).coerceAtLeast(0.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(liquidGlassSemanticTokens().segmentedContainer),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Box(
            modifier = Modifier
                .offset(x = trackWidth * fraction)
                .size(thumbSize)
                .liquidGlassSurface(shape = CircleShape, tint = Color.White.copy(alpha = 0.92f), floating = true),
        )
    }
}

@Composable
internal actual fun LiquidNavigationBar(
    items: List<AppNavigationItem>,
) {
    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val bottomInset = navInsets.calculateBottomPadding()
    val useNativeHds = OhosImmersiveRuntimeState.nativeHdsBottomBarActive
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)

    if (useNativeHds) {
        val currentItems by rememberUpdatedState(items)
        LaunchedEffect(items, selectedIndex) {
            OhosNativeBottomBarRegistry.update(
                items = currentItems,
                selectedIndex = selectedIndex,
            )
        }
        DisposableEffect(Unit) {
            onDispose {
                OhosNativeBottomBarRegistry.hide()
            }
        }
        // Track 1（原生 HDS 悬浮底栏）由 ArkTS 壳层叠放于全屏 Compose 之上，此处仅保留安全让位高度。
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp + bottomInset),
        )
        return
    }

    val tokens = liquidGlassSemanticTokens()
    val pillShape = RoundedCornerShape(32.dp)
    val activePillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = tokens.navigationHorizontalInset,
                end = tokens.navigationHorizontalInset,
                top = 6.dp,
                bottom = bottomInset + 10.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (OhosImmersiveRuntimeState.nativeArkUIViewGlassProbeEnabled) {
                OhosArkUIForegroundGlassCanvas(
                    modifier = Modifier.fillMaxSize(),
                    cornerRadiusDp = 32f,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassSurface(
                        shape = pillShape,
                        tint = tokens.chromeTint,
                        floating = true,
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                    items.forEach { item ->
                        val itemColor = if (item.selected) activeColor else inactiveColor
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .background(if (item.selected) activePillColor else Color.Transparent)
                                .semantics { selected = item.selected }
                                .testTag(item.tag)
                                .clickable(
                                    role = Role.Tab,
                                    onClick = {
                                        OhosHostBridge.triggerHaptic("selection")
                                        item.onClick()
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (item.selected) item.icon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = itemColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = item.label,
                                color = itemColor,
                                fontSize = 11.sp,
                                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal actual fun Modifier.liquidGlassSurface(
    shape: Shape,
    tint: Color,
    floating: Boolean,
): Modifier {
    val active = LocalUiBackdrop.current
    if (active.isActive) {
        return then(active.chromeSurface(shape = shape, tint = tint, floating = floating))
    }
    val fallbackBackdrop = rememberDefaultOhosLiquidBackdrop()
    return ohosLiquidGlassBackdrop(
        backdrop = fallbackBackdrop,
        shape = shape,
        tint = tint,
        floating = floating,
    )
}

/**
 * 原生 HDS 前景玻璃画布探针（Track 1 互操作通道）：通过 CPF `InteropContainer.FORE` 将 ArkTS 注册的
 * `hds_material_canvas` 透明叠放于 Skia 画布之上，用于真机实测 RenderService 跨层采样效果。
 */
@Composable
fun OhosArkUIForegroundGlassCanvas(
    modifier: Modifier = Modifier,
    cornerRadiusDp: Float = 24f,
) {
    ArkUIView(
        name = "hds_material_canvas",
        modifier = modifier,
        parameter = js {
            "cornerRadius"(cornerRadiusDp)
            "materialLevel"(OhosImmersiveRuntimeState.materialMode.key)
        },
        background = Color.Transparent,
        interactive = false,
        container = InteropContainer.FORE,
    )
}
