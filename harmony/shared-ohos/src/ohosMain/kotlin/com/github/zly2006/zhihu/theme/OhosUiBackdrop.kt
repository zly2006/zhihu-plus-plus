package com.github.zly2006.zhihu.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.platform.OhosImmersiveMaterialMode
import com.github.zly2006.zhihu.platform.OhosImmersiveRuntimeState
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.colorControls
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect
import kotlin.math.min

/**
 * 鸿蒙 Skia 端边缘折射玻璃着色器（SkSL）。
 *
 * 所有像素坐标 uniform 均按 `BackdropEffectScope.downscaleFactor` 缩放后再传入，
 * 在圆角矩形边缘带内计算平滑法线并沿内向折射采样，辅以轻微边缘色散与菲涅尔提亮。
 */
private const val OHOS_LIQUID_LENS_SKSL = """
uniform shader child;
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRefractionBand;
uniform float uRefractionStrength;
uniform float uChromaticShift;
uniform float uEdgeLift;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 halfSize = uSize * 0.5;
    float2 p = coord - halfSize;
    float r = clamp(uCornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float d = sdRoundedBox(p, halfSize, r);

    if (d > 1.0 || uRefractionBand <= 0.5) {
        return child.eval(coord);
    }

    float edge = smoothstep(-uRefractionBand, 0.0, d);
    float2 eps = float2(1.0, 0.0);
    float gx = sdRoundedBox(p + eps.xy, halfSize, r) - sdRoundedBox(p - eps.xy, halfSize, r);
    float gy = sdRoundedBox(p + eps.yx, halfSize, r) - sdRoundedBox(p - eps.yx, halfSize, r);
    float2 n = normalize(float2(gx, gy) + float2(0.0001));

    float2 sampleBase = coord - n * (edge * edge * uRefractionStrength);
    half4 base = child.eval(sampleBase);

    if (uChromaticShift > 0.01) {
        float2 shift = n * (edge * uChromaticShift);
        half rCh = child.eval(sampleBase + shift).r;
        half bCh = child.eval(sampleBase - shift).b;
        base = half4(rCh, base.g, bCh, base.a);
    }

    float rim = pow(edge, 2.2) * uEdgeLift;
    return half4(clamp(base.rgb + half3(rim), half3(0.0), half3(1.0)), base.a);
}
"""

actual val isLiquidGlassSupported: Boolean
    get() = isRuntimeShaderSupported()

internal interface OhosLiquidBackdrop : UiBackdrop {
    val miuixBackdrop: Backdrop
}

@Composable
internal fun rememberDefaultOhosLiquidBackdrop(): Backdrop {
    val active = LocalUiBackdrop.current as? OhosLiquidBackdrop
    if (active != null) return active.miuixBackdrop
    val fallbackSurface by rememberUpdatedState(MaterialTheme.colorScheme.surface)
    return rememberLayerBackdrop {
        drawRect(fallbackSurface)
        drawContent()
    }
}

@Composable
internal actual fun rememberLiquidGlassBackdrop(): UiBackdrop {
    val currentSurface by rememberUpdatedState(MaterialTheme.colorScheme.surface)
    val layerBackdrop: LayerBackdrop = rememberLayerBackdrop {
        drawRect(currentSurface)
        drawContent()
    }
    return remember(layerBackdrop) {
        object : OhosLiquidBackdrop {
            override val isActive: Boolean = true
            override val miuixBackdrop: Backdrop = layerBackdrop
            override val source: Modifier = Modifier.layerBackdrop(layerBackdrop)

            @Composable
            override fun chromeSurface(
                shape: Shape,
                tint: Color,
                floating: Boolean,
            ): Modifier = Modifier.ohosLiquidGlassBackdrop(
                backdrop = layerBackdrop,
                shape = shape,
                tint = tint,
                floating = floating,
            )
        }
    }
}

@Composable
internal fun Modifier.ohosLiquidGlassBackdrop(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color,
    floating: Boolean,
): Modifier {
    val darkTheme = ThemeManager.isDarkTheme()
    val effectiveLevel = OhosImmersiveRuntimeState.effectiveMaterialLevel()
    val resolvedTint = if (tint != Color.Unspecified) {
        tint
    } else {
        liquidGlassSemanticTokens().chromeTint
    }
    val blurDp = when (effectiveLevel) {
        OhosImmersiveMaterialMode.EXQUISITE -> if (floating) 10.dp else 14.dp
        OhosImmersiveMaterialMode.ADAPTIVE -> if (floating) 8.dp else 11.dp
        OhosImmersiveMaterialMode.GENTLE -> if (floating) 7.dp else 9.dp
        OhosImmersiveMaterialMode.SMOOTH -> if (floating) 5.dp else 6.dp
    }
    val enableLens = floating && effectiveLevel != OhosImmersiveMaterialMode.SMOOTH
    val refractionStrengthDp = when (effectiveLevel) {
        OhosImmersiveMaterialMode.EXQUISITE -> 7.5f
        OhosImmersiveMaterialMode.ADAPTIVE -> 5.5f
        OhosImmersiveMaterialMode.GENTLE -> 4.0f
        OhosImmersiveMaterialMode.SMOOTH -> 0f
    }
    val chromaticShiftDp = if (effectiveLevel == OhosImmersiveMaterialMode.EXQUISITE) 1.2f else 0.5f
    val edgeLift = when {
        !floating -> 0f
        darkTheme -> if (effectiveLevel == OhosImmersiveMaterialMode.EXQUISITE) 0.10f else 0.06f
        else -> if (effectiveLevel == OhosImmersiveMaterialMode.EXQUISITE) 0.14f else 0.08f
    }
    val baseModifier = if (floating) {
        this.shadow(
            elevation = if (darkTheme) 8.dp else 6.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (darkTheme) 0.32f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (darkTheme) 0.36f else 0.12f),
        )
    } else {
        this
    }
    return baseModifier.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(
                brightness = if (darkTheme) 0.02f else 0.03f,
                contrast = if (effectiveLevel == OhosImmersiveMaterialMode.SMOOTH) 1.0f else 1.04f,
                saturation = if (effectiveLevel == OhosImmersiveMaterialMode.SMOOTH) 1.05f else 1.18f,
            )
            blur(blurDp.toPx())
            if (enableLens && size.width > 2f && size.height > 2f) {
                val scale = downscaleFactor.coerceAtLeast(1).toFloat()
                val scaledW = size.width / scale
                val scaledH = size.height / scale
                val rawCorner = resolveCornerRadiusPx(shape, size, this)
                val bandPx = min(14.dp.toPx(), min(size.width, size.height) * 0.38f)
                runtimeShaderEffect(
                    key = "OhosLiquidLens",
                    shaderString = OHOS_LIQUID_LENS_SKSL,
                    uniformShaderName = "child",
                ) {
                    setFloatUniform("uSize", scaledW, scaledH)
                    setFloatUniform("uCornerRadius", rawCorner / scale)
                    setFloatUniform("uRefractionBand", bandPx / scale)
                    setFloatUniform("uRefractionStrength", (refractionStrengthDp * density) / scale)
                    setFloatUniform("uChromaticShift", (chromaticShiftDp * density) / scale)
                    setFloatUniform("uEdgeLift", edgeLift)
                }
            }
        },
        highlight = {
            if (!floating) {
                null
            } else if (darkTheme) {
                if (effectiveLevel == OhosImmersiveMaterialMode.EXQUISITE) {
                    Highlight.GlassStrokeMiddleDark
                } else {
                    Highlight.GlassStrokeSmallDark
                }
            } else {
                if (effectiveLevel == OhosImmersiveMaterialMode.EXQUISITE) {
                    Highlight.GlassStrokeMiddleLight
                } else {
                    Highlight.GlassStrokeSmallLight
                }
            }
        },
        onDrawSurface = { drawRect(resolvedTint) },
    )
}

private fun resolveCornerRadiusPx(shape: Shape, size: Size, density: Density): Float = when (shape) {
    CircleShape -> min(size.width, size.height) * 0.5f
    is CornerBasedShape -> shape.topStart.toPx(size, density).coerceAtLeast(1f)
    else -> 16f * density.density
}
