package com.moremoney.app.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
internal fun supportsNativeBottomBlur(apiLevel: Int, hardwareAccelerated: Boolean): Boolean =
    apiLevel >= Build.VERSION_CODES.TIRAMISU && hardwareAccelerated

internal class BottomBlurProfile private constructor(
    val startY: Float,
    val heightPx: Float,
    val maxRadiusPx: Float,
) {
    // CPU reference for the curve evaluated by the shader on each fragment.
    private fun depthAt(y: Float): Float {
        val fraction = ((y - startY) / (heightPx - startY)).coerceIn(0f, 1f)
        val smooth = fraction * fraction * (3f - 2f * fraction)
        return smooth * smooth
    }

    fun radiusAt(y: Float): Float = depthAt(y) * maxRadiusPx

    fun nativeMistAt(y: Float, strength: Float): Float = depthAt(y) * strength

    fun fallbackMistStops(strength: Float): List<Pair<Float, Float>> = listOf(
        0f to 0f,
        .35f to strength * (.18f / .84f),
        .70f to strength * (.55f / .84f),
        1f to strength,
    )

    companion object {
        fun create(heightPx: Float, bandPx: Float, maxRadiusPx: Float): BottomBlurProfile? {
            if (!heightPx.isFinite() || heightPx <= 0f || !bandPx.isFinite() || bandPx <= 0f ||
                !maxRadiusPx.isFinite() || maxRadiusPx <= 0f) return null
            val startY = (heightPx - bandPx).coerceAtLeast(0f)
            return if (startY < heightPx) BottomBlurProfile(startY, heightPx, maxRadiusPx) else null
        }
    }
}

@Composable
internal fun ProgressiveBottomBlur(
    modifier: Modifier = Modifier,
    navigationBottom: Dp = 0.dp,
    mistColor: Color,
    bandHeight: Dp = 96.dp + navigationBottom.coerceAtLeast(0.dp),
    maxRadius: Dp = 16.dp,
    mistStrength: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val hardwareAccelerated = LocalView.current.isHardwareAccelerated
    val bandPx = with(density) { bandHeight.toPx() }
    val maxRadiusPx = with(density) { maxRadius.toPx() }
    val strength = mistStrength?.takeIf(Float::isFinite)?.coerceIn(0f, 1f)
    val nativeStrength = strength ?: .52f
    val fallbackStrength = strength ?: .84f
    val effect = remember(size, bandPx, maxRadiusPx, mistColor, nativeStrength, hardwareAccelerated) {
        if (supportsNativeBottomBlur(Build.VERSION.SDK_INT, hardwareAccelerated) && size.width > 0) {
            BottomBlurProfile.create(size.height.toFloat(), bandPx, maxRadiusPx)?.let { profile ->
                createNativeBlur(size.width.toFloat(), profile, mistColor, nativeStrength)
            }
        } else null
    }
    val treatment = if (effect == null) Modifier.bottomMist(bandPx, mistColor, fallbackStrength)
        else Modifier.graphicsLayer { renderEffect = effect }
    Box(modifier.onSizeChanged { size = it }.then(treatment), content = content)
}

private fun Modifier.bottomMist(bandPx: Float, mistColor: Color, strength: Float): Modifier = drawWithCache {
    val profile = BottomBlurProfile.create(size.height, bandPx, 1f)
    if (profile == null || size.width <= 0f) {
        onDrawWithContent { drawContent() }
    } else {
        val offset = Offset(0f, profile.startY)
        val band = Size(size.width, size.height - profile.startY)
        val brush = Brush.verticalGradient(
            *profile.fallbackMistStops(strength).map { (position, alpha) -> position to mistColor.copy(alpha = alpha) }
                .toTypedArray(),
            startY = profile.startY,
            endY = size.height,
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush, topLeft = offset, size = band)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createNativeBlur(widthPx: Float, profile: BottomBlurProfile, mistColor: Color, mistStrength: Float): RenderEffect? {
    return try {
        fun pass(axisX: Float, axisY: Float, applyMist: Float): AndroidRenderEffect {
            val shader = RuntimeShader(BOTTOM_BLUR_SHADER).apply {
                setFloatUniform("resolution", widthPx, profile.heightPx)
                setFloatUniform("blurStart", profile.startY)
                setFloatUniform("radiusEnd", profile.heightPx)
                setFloatUniform("maxRadiusPx", profile.maxRadiusPx)
                setFloatUniform("axis", axisX, axisY)
                setFloatUniform("applyMist", applyMist)
                setFloatUniform("mistStrength", mistStrength)
                setColorUniform("mistColor", mistColor.toArgb())
            }
            return AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        }

        val horizontal = pass(1f, 0f, 0f)
        val vertical = pass(0f, 1f, 1f)
        AndroidRenderEffect.createChainEffect(vertical, horizontal).asComposeRenderEffect()
    } catch (_: RuntimeException) {
        // Devices that cannot compile the effect still have the same touch-through mist.
        Log.w("ProgressiveBottomBlur", "Native bottom blur unavailable. Using gradient mist.")
        null
    }
}

private const val BOTTOM_BLUR_SHADER = """
    uniform shader content;
    uniform float2 resolution;
    uniform float blurStart;
    uniform float radiusEnd;
    uniform float maxRadiusPx;
    uniform float2 axis;
    uniform float applyMist;
    uniform float mistStrength;
    layout(color) uniform half4 mistColor;

    half4 sampleContent(float2 coordinate) {
        return content.eval(clamp(coordinate, float2(0.5), resolution - float2(0.5)));
    }

    half4 samplePair(float2 center, float2 distance) {
        return sampleContent(center + distance) + sampleContent(center - distance);
    }

    half4 gaussian(float2 center, float2 stepSize, half4 original) {
        // Normalized 27-sample Gaussian along one axis. The two passes cover the
        // area continuously without repeating distinct copies of text and icons.
        return original * 0.07405024 +
            samplePair(center, stepSize * 1.0) * 0.07281863 +
            samplePair(center, stepSize * 2.0) * 0.06924534 +
            samplePair(center, stepSize * 3.0) * 0.06367525 +
            samplePair(center, stepSize * 4.0) * 0.05662168 +
            samplePair(center, stepSize * 5.0) * 0.04868855 +
            samplePair(center, stepSize * 6.0) * 0.04048583 +
            samplePair(center, stepSize * 7.0) * 0.03255452 +
            samplePair(center, stepSize * 8.0) * 0.02531346 +
            samplePair(center, stepSize * 9.0) * 0.01903372 +
            samplePair(center, stepSize * 10.0) * 0.01383974 +
            samplePair(center, stepSize * 11.0) * 0.00973115 +
            samplePair(center, stepSize * 12.0) * 0.00661657 +
            samplePair(center, stepSize * 13.0) * 0.00435044;
    }

    half4 main(float2 fragCoord) {
        half4 original = content.eval(fragCoord);
        if (fragCoord.y <= blurStart) {
            return original;
        }

        float t = smoothstep(blurStart, radiusEnd, fragCoord.y);
        float depth = t * t;
        float radius = depth * maxRadiusPx;
        half4 blurred = original;
        if (radius >= 0.5) {
            blurred = gaussian(fragCoord, axis * (radius / 13.0), original);
        }

        // The content samples are premultiplied; convert the color uniform before mixing.
        half4 mist = half4(mistColor.rgb * mistColor.a, mistColor.a);
        float opacity = depth * mistStrength;
        return mix(blurred, mist, half(applyMist * opacity));
    }
"""
