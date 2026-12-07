package com.moremoney.app.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal fun motionAllowed(requested: Boolean, animatorScale: Float, powerSave: Boolean) =
    requested && animatorScale > 0f && !powerSave

@Composable
internal fun systemAllowsMotion(requested: Boolean): Boolean {
    if (!requested) return false
    val context = LocalContext.current.applicationContext
    val resolver = context.contentResolver
    val pm = remember(context) { context.getSystemService(PowerManager::class.java) }
    fun read() = motionAllowed(true, Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f), pm.isPowerSaveMode)
    var allowed by remember(context) { mutableStateOf(read()) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { allowed = read() }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { allowed = read() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        allowed = read()
        onDispose {
            resolver.unregisterContentObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }
    return allowed
}

internal val LocalThemeClock = staticCompositionLocalOf { mutableFloatStateOf(0f) }
val LocalThemeMotion = staticCompositionLocalOf { false }

private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()
private fun pen(width: Float) = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Model-space outlines for the seasonal themes.
 * Keep outlines in a shared immutable atlas; the renderer only transforms and paints them.
 */
private object Shapes {
    val snowArm = svg("M0,0 V-21 M-5.88,-10.92 L0,-7.14 L5.88,-10.92 M-5.04,-17.22 L0,-13.86 L5.04,-17.22")
    val snowPrint = svg("M0,0 V-40 M-8,-18 L0,-11 L8,-18 M-11,-30 L0,-21 L11,-30 M-5,-37 L0,-33 L5,-37")
    val snowCore = svg("M0,-9 L8,-4.5 L8,4.5 L0,9 L-8,4.5 L-8,-4.5 Z")
    val snowCap = svg("M0,0 H360 V14 C315,20 282,6 232,11.5 C182,17 142,4.5 90,12.5 C48,19 20,9 0,14.5 Z")
    val snowRoof = svg(
        "M2,13 Q4,1.5 22,-3.2 C58,-6.2 98,-1.8 136,-4.4 C178,-6.5 218,-1.6 262,-4.8 C302,-6.4 336,-2.2 346,-0.5 Q356,1.8 358,13 " +
            "C340,7.5 304,9.2 262,7.2 C218,5.4 182,9.4 138,7.4 C94,5.6 52,9.2 18,7.6 Q7,8.5 2,13 Z"
    )
    val ginkgo = svg("M0,15 C-5.5,6.5 -14.5,0.5 -25.5,-5 C-28,-10.5 -23.5,-16.5 -18,-18.5 C-13.5,-21.5 -7,-22.5 -2.8,-19.8 C-1.2,-18.2 -0.9,-10.5 0,-9.2 C0.9,-10.5 1.2,-18.2 2.8,-19.8 C7,-22.5 13.5,-21.5 18,-18.5 C23.5,-16.5 28,-10.5 25.5,-5 C14.5,0.5 5.5,6.5 0,15 Z")
    val ginkgoVeins = svg("M0,13 Q-7,4 -21,-8 M0,13 Q-5.5,3 -16,-14.5 M0,13 Q-3.5,2 -11,-18 M0,13 Q-1.8,2 -5.5,-18.5 M0,13 Q1.8,2 5.5,-18.5 M0,13 Q3.5,2 11,-18 M0,13 Q5.5,3 16,-14.5 M0,13 Q7,4 21,-8")
    // Terminal forks give the fan its dichotomous venation at larger sizes.
    val ginkgoForks = svg("M-12.6,-1 Q-16.8,-5.8 -22,-6.4 M-10,-4 Q-13,-8 -17.7,-11.6 M-6.4,-5 Q-8.3,-11 -13.2,-16.8 M-3,-5 Q-4,-11 -7.5,-17.6 M3,-5 Q4,-11 7.5,-17.6 M6.4,-5 Q8.3,-11 13.2,-16.8 M10,-4 Q13,-8 17.7,-11.6 M12.6,-1 Q16.8,-5.8 22,-6.4")
    val petiole = svg("M0,14.2 C-0.4,20 -2,25 -4.5,29.5")
    val flowerPetal = svg("M0,-2.2 C-7.5,-7 -8.2,-17.5 -3,-20.5 L0,-16 L3,-20.5 C8.2,-17.5 7.5,-7 0,-2.2 Z")
    val singlePetal = svg("M0,15 C-12.4,5 -13,-13 -4.4,-16.4 L0,-9.6 L4.4,-16.4 C13,-13 12.4,5 0,15 Z")
    val petalVein = svg("M0,13 C-1,5 -1,-1 0,-6")
    val flowerBranch = svg("M182,10 C148,16 120,28 84,22 C66,19 52,12 36,16")
    val flowerTwig = svg("M134,20 C124,38 110,48 94,55 M82,22 Q74,15 65,17")
    val bud = svg("M0,0 C2,-4 6,-6 9,-5 C10,-2 6,2 0,0 Z")
    val drop = svg("M0,-26 C3.2,-10 10,-1.5 10,4.5 A10,10 0,0 1 -10,4.5 C-10,-1.5 -3.2,-10 0,-26 Z")
    val crescent = svg("M-5,0 C-6.6,0.9 -7.3,4.7 -6,7 C-4.5,9.3 -2.9,8.6 -3,7.3 C-4.1,5.3 -4,2.2 -3.5,0.9 Q-3.5,-0.2 -5,0 Z")
    val splashCrown = svg("M-4,-2.8 Q-2.6,-2.4 -1.5,-.7 Q0,1 1.5,-.7 Q2.6,-2.4 4,-2.8")
    val farMountain = svg("M52,190 C118,108 175,98 228,128 C278,76 326,74 360,104 V190 Z")
    val nearMountain = svg("M0,168 C68,122 132,134 196,158 C258,134 312,108 360,132 V190 H0 Z")
    val stream = svg("M0,156 C82,134 158,174 242,150 C296,135 332,158 360,146 V190 H0 Z")
    val streamLip = svg("M0,156 C82,134 158,174 242,150 C296,135 332,158 360,146")
    val streamFlow = svg("M18,172 C105,154 188,186 286,164 C320,156 342,166 360,160")
    val star = svg("M0,-20 Q2.8,-2.8 20,0 Q2.8,2.8 0,20 Q-2.8,2.8 -20,0 Q-2.8,-2.8 0,-20 Z")
    val windLeaf = svg("M-28,0 Q-3,-7.6 30,1.6 Q-2,6 -28,0 Z")
    val windVein = svg("M-24,0 Q-5,-1.1 22,1")
    val inkLeaf = svg("M0,0 C22,-13 58,-8 100,0.4 C55,9 20,11 0,0 Z")
    val inkBranch = svg("M114,71 C94,58 72,54 50,58")
    val inkJoints = svg("M115,133 Q120,130 125,132 M109,71 Q114,68 119,70")
    val inkImpact = svg("M-12,-1 C-11,-5 -4,-7 2,-6 C8,-6 13,-3 13,0 C13,3 7,6 1,6 C-5,6 -11,4 -12,1")
    val inkBadge = svg("M6,20 C8,13 13,7 20,4 C16,10 12,16 6,20 Z")
    val inkBadgeSmall = svg("M10,18 C13,14 17,12 22,12 C18,16 14,18 10,18 Z")
    val rimBambooStalk = svg("M-20,-3.5 Q-15,-2.2 -11,-.7 M-9,0 Q-4,2 0,5 M1.7,6 Q6,8 9,11")
    val rimBambooJoints = svg("M-12,0 Q-10,-1.5 -8,-1 M-1,6 Q0,4.6 2.6,4.5")
    val rimBambooTwigs = svg("M-8,.5 Q-17,.3 -23,4 M-4,2 Q-13,4 -16,8 M2,6 Q-6,6.4 -12,9")
    val starTrail = svg("M0,38 C24,35 49,9 79,5 C100,2 121,8 139,2 M22,41 C51,29 70,17 92,14")
}

private inline fun DrawScope.at(x: Float, y: Float, zoom: Float, angle: Float = 0f, block: DrawScope.() -> Unit) =
    withTransform({ translate(x, y); rotate(angle, Offset.Zero); scale(zoom, zoom, Offset.Zero) }, block)
private val chalk = Color.White
private val gold = Color(0xFFFDE68A)
private val amber = Color(0xFF92400E)
private val palePetals = arrayOf(Color(0xFFF9A8D4), Color(0xFFFBCFE8), Color(0xFFFFE4EE))
private val leaves = listOf(0xFFFEF08A to 0xFFEA980C, 0xFFFDE047 to 0xFFD97706, 0xFFFACC15 to 0xFFB45309)
    .map { (a, b) -> Brush.verticalGradient(listOf(Color(a), Color(b)), startY = -23f, endY = 15f) }

private fun DrawScope.snow(color: Color, alpha: Float) {
    repeat(6) { axis -> rotate(axis * 60f, Offset.Zero) { drawPath(Shapes.snowArm, color, alpha, style = pen(2.3f)) } }
    drawCircle(color, 2.7f, Offset.Zero, alpha * .85f)
}
private fun DrawScope.leaf(variant: Int, alpha: Float, tint: Color? = null) {
    if (tint == null) drawPath(Shapes.ginkgo, leaves[variant % 3], alpha)
    else drawPath(Shapes.ginkgo, tint, alpha)
    val vein = if (tint == null) amber else tint
    drawPath(Shapes.ginkgo, vein, alpha * .5f, style = pen(.7f))
    drawPath(Shapes.ginkgoVeins, if (tint == null) amber else Color(0xFF60451D), alpha * .64f, style = pen(.77f))
    drawPath(Shapes.ginkgoForks, if (tint == null) amber else Color(0xFF60451D), alpha * .45f, style = pen(.55f))
    drawPath(Shapes.petiole, vein, alpha, style = pen(if (tint == null) 1.85f else 2.8f))
}
private fun DrawScope.blossom(color: Color, alpha: Float) {
    repeat(5) { n -> rotate(n * 72f, Offset.Zero) { drawPath(Shapes.flowerPetal, color, alpha) } }
    drawCircle(Color(0xFFF472B6), 3.2f, Offset.Zero, alpha)
    repeat(8) { n ->
        rotate(n * 45f, Offset.Zero) {
            drawLine(Color(0xFFFDE047), Offset.Zero, Offset(0f, -6.5f), .9f, alpha = alpha)
            drawCircle(Color(0xFFFEF08A), 1.18f, Offset(0f, -6.8f), alpha)
        }
    }
}
private val rainTeal = Color(0xFF236B5B)
private val rainLight = Color(0xFFCCFBF1)
private val distantFlakeShadow = Color(0xFF334155).copy(alpha = .13f)
private val nearFlakeShadow = Color(0xFF334155).copy(alpha = .14f)
private val lightRoofSnow = Brush.verticalGradient(
    0f to Color.White, .74f to Color.White, 1f to Color(0xFFEEF3F9), startY = -6f, endY = 13f
)
private val darkRoofSnow = Brush.verticalGradient(
    0f to Color(0xFFF8FAFC), .72f to Color(0xFFE5ECF6), 1f to Color(0xFFCFD9E8), startY = -6f, endY = 13f
)

internal fun roofSnowContactShadow(dark: Boolean): Color =
    Color(0xFF0F172A).copy(alpha = if (dark) .26f else .055f)

internal fun hasCardArtwork(style: AppThemeStyle): Boolean = style != AppThemeStyle.DYNAMIC_WALLPAPER
internal fun rippleExpansion(progress: Float): Float {
    val remaining = 1f - progress.coerceIn(0f, 1f)
    return 1f - remaining * remaining
}
internal fun rippleSecondaryProgress(progress: Float) = ((progress - .18f) / .82f).coerceIn(0f, 1f)
internal fun waterDropJump(progress: Float): Float =
    if (progress > 0f && progress < .36f) sin(progress / .36f * Math.PI).toFloat() * 6.5f else 0f

/** The bright foreground lip and two faint rear arcs leave breaks where the wave turns away. */
private fun DrawScope.rippleCrest(center: Offset, radius: Float, tint: Color, opacity: Float, width: Float) {
    val verticalRadius = radius * .27f
    val origin = center - Offset(radius, verticalRadius)
    val bounds = Size(radius * 2f, verticalRadius * 2f)
    drawArc(tint, 18f, 144f, false, origin, bounds, opacity, style = pen(width))
    drawArc(tint, 200f, 52f, false, origin, bounds, opacity * .42f, style = pen(width * .47f))
    drawArc(tint, 288f, 52f, false, origin, bounds, opacity * .42f, style = pen(width * .47f))
}

private fun DrawScope.waterRipple(
    cx: Float, cy: Float, rx: Float, progress: Float, light: Boolean, alpha: Float, haloEnabled: Boolean = true
) {
    val phase = progress.coerceIn(0f, 1f)
    val opacity = alpha * (1f - phase * phase)
    if (opacity <= 0f || rx <= 0f) return
    val center = Offset(cx, cy)
    val tint = if (light) rainLight else rainTeal
    val radius = rx * (.14f + .86f * rippleExpansion(phase))
    if (haloEnabled) {
        val halo = radius * 1.34f
        scale(1f, .27f, center) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(0xFF073C36).copy(alpha = opacity * .13f),
                    .72f to tint.copy(alpha = opacity * .24f),
                    1f to Color.Transparent,
                    center = center, radius = halo
                ),
                radius = halo, center = center
            )
        }
    }
    val crestWidth = 1.7f - .4f * phase
    rippleCrest(center, radius, tint, opacity, crestWidth)
    val echo = rippleSecondaryProgress(phase)
    if (echo > 0f) {
        val echoRadius = rx * (.1f + .62f * rippleExpansion(echo))
        val echoAlpha = opacity * .56f * (echo * 7f).coerceAtMost(1f)
        rippleCrest(center, echoRadius, tint, echoAlpha, crestWidth * .82f)
    }
    val tailRadius = radius * 1.16f
    drawArc(tint, 32f, 116f, false, center - Offset(tailRadius, tailRadius * .27f),
        Size(tailRadius * 2f, tailRadius * .54f), opacity * .22f, style = pen(.68f))

    val jump = waterDropJump(phase)
    if (jump > 0f) {
        val splashAlpha = opacity * jump / 6.5f
        at(cx, cy - jump, .12f) { raindrop(splashAlpha, light, tint) }
        translate(cx, cy) { drawPath(Shapes.splashCrown, tint, splashAlpha * .73f, style = pen(.65f)) }
    }
}
private fun dropFill(c: Color) = Brush.verticalGradient(listOf(c.copy(alpha = .12f), c.copy(alpha = .87f)), -26f, 14.5f)
private val tealDrop = dropFill(rainTeal)
private val lightDrop = dropFill(rainLight)
private fun DrawScope.raindrop(alpha: Float, light: Boolean, tint: Color? = null) {
    if (tint != null) drawPath(Shapes.drop, tint, alpha)
    else drawPath(Shapes.drop, if (light) lightDrop else tealDrop, alpha)
    drawPath(Shapes.crescent, chalk, alpha * .94f)
}
private fun DrawScope.bambooLeaf(color: Color, alpha: Float) {
    drawPath(Shapes.windLeaf, color, alpha)
    drawPath(Shapes.windVein, chalk, alpha * .35f, style = pen(.8f))
}

private const val FULL_TURN = 6.2831855f

private fun burstVariation(seed: Int, index: Int, property: Int): Float {
    var hash = seed xor (index * 0x45D9F3B) xor (property * 0x27D4EB2D)
    hash = (hash xor (hash ushr 16)) * 0x45D9F3B
    hash = (hash xor (hash ushr 16)) * 0x45D9F3B
    return ((hash xor (hash ushr 16)) and 0x00FFFFFF) / 16777216f
}

private fun DrawScope.celadonTapBurst(progress: Float, dark: Boolean, count: Int, seed: Int) {
    val posting = count >= 5
    // The flash ripple shares the atmosphere's crests and splash, without building a gradient per frame.
    waterRipple(0f, 0f, if (posting) 32f else 25f, progress, light = dark, alpha = .8f, haloEnabled = false)
    if (posting) {
        val tint = if (dark) rainLight else rainTeal
        repeat(count - 3) { index ->
            val delay = .035f + .026f * index
            val phase = ((progress - delay) / (1f - delay)).coerceAtLeast(0f)
            val jump = waterDropJump(phase)
            if (jump > 0f) {
                val spread = 11f + 8f * burstVariation(seed, index, 6)
                val direction = if (index % 2 == 0) 1f else -1f
                val x = direction * spread * (phase / .36f)
                val y = -jump * (.66f + .44f * burstVariation(seed, index, 7)) + index * .8f
                at(x, y, .1f, direction * 15f) { raindrop(.7f * jump / 6.5f, dark, tint) }
            }
        }
    }
}

internal fun DrawScope.drawSeasonalTapBurst(theme: AppThemeStyle, dark: Boolean, group: TapBurstGroup, ageMillis: Float) {
    val lifetime = group.lifetimeMillis.toFloat()
    if (theme == AppThemeStyle.DYNAMIC_WALLPAPER || group.count <= 0 || !(ageMillis >= 0f && ageMillis < lifetime)) return
    val progress = ageMillis / lifetime
    val posting = group.count >= 5
    at(group.xPx, group.yPx, density) {
        if (theme == AppThemeStyle.RU_CELADON) {
            celadonTapBurst(progress, dark, group.count.coerceAtMost(7), group.seed)
            return@at
        }
        val departure = 1f - (ageMillis / 90f).coerceAtMost(1f)
        val spread = 1f - departure * departure * departure
        val drift = ((ageMillis - 90f) / (lifetime - 90f)).coerceIn(0f, 1f)
        val fade = ((progress - .13f) / .87f).coerceIn(0f, 1f)
        val opacity = 1f - fade * fade * (3f - 2f * fade)
        val ink = if (dark) Color(0xFFCFD2CB) else Color(0xFF3E5147)
        val inkBurst = theme == AppThemeStyle.EINK_MONO
        val count = if (inkBurst) (group.count - 1).coerceIn(2, 6) else group.count.coerceAtMost(7)
        if (inkBurst) {
            at(0f, 0f, .27f + 1.35f * rippleExpansion(progress), -8f) {
                drawPath(Shapes.inkImpact, ink, opacity * .19f, style = pen(.82f))
            }
        }
        val startAngle = FULL_TURN * burstVariation(group.seed, 0, 1)
        repeat(count) { index ->
            val wander = burstVariation(group.seed, index, 2)
            val angle = startAngle + FULL_TURN * ((index + (wander - .5f) * .44f) / count)
            val reach = (if (posting) 22f else 16f) + 14f * burstVariation(group.seed, index, 3)
            val wobble = sin(drift * FULL_TURN * .78f + angle)
            val fall = drift * drift
            val x = cos(angle) * reach * spread + when (theme) {
                AppThemeStyle.TURBO_CORAL -> 5.5f * wobble * drift
                AppThemeStyle.MONET_LAVENDER -> 6f * drift
                AppThemeStyle.EINK_MONO -> 4f * drift + 2f * wobble * drift
                else -> 1.8f * wobble * drift
            }
            val y = sin(angle) * reach * spread * .79f + when (theme) {
                AppThemeStyle.MONET_LAVENDER -> 9f * fall - 4f * drift
                AppThemeStyle.OBSIDIAN_GOLD -> 2f * fall
                else -> 10f * fall
            }
            val rotation = -26f + 52f * wander + drift * (26f - 52f * burstVariation(group.seed, index, 4))
            val diameter = 7f + 5f * burstVariation(group.seed, index, 5)
            val alpha = opacity * (.78f + .22f * wander)
            when (theme) {
                AppThemeStyle.HYPER_GLASS -> {
                    val zoom = diameter / 44f
                    if (!dark) at(x, y + .55f, zoom, rotation) { snow(nearFlakeShadow, alpha * .74f) }
                    at(x, y, zoom, rotation) { snow(chalk, alpha) }
                }
                AppThemeStyle.TURBO_CORAL ->
                    at(x, y, diameter / 54f, rotation + 17f * wobble * drift) { leaf(index, alpha) }
                AppThemeStyle.MONET_LAVENDER -> {
                    val tint = palePetals[index % palePetals.size]
                    if (index % 3 == 0) at(x, y, diameter / 42f, rotation) { blossom(tint, alpha) }
                    else at(x, y, diameter / 32f, rotation + 28f * drift) {
                        drawPath(Shapes.singlePetal, tint, alpha)
                        drawPath(Shapes.petalVein, Color(0xFF9D174D), alpha * .38f, style = pen(.8f))
                    }
                }
                AppThemeStyle.OBSIDIAN_GOLD -> {
                    val twinkle = .78f + .22f * sin(progress * FULL_TURN * 1.45f + angle)
                    at(x, y, diameter / 40f * (1f - .32f * drift), rotation * .35f) {
                        drawPath(Shapes.star, gold, alpha * twinkle)
                    }
                }
                AppThemeStyle.EINK_MONO ->
                    at(x, y, diameter / 58f, rotation + 35f * sin(angle)) { bambooLeaf(ink, alpha * .73f) }
                AppThemeStyle.RU_CELADON, AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

/** Monochrome miniature illustrations for the mode capsule and theme picker. */
@Composable
fun ThemeBadge(modifier: Modifier = Modifier, tint: Color = LocalHeroColors.current.heroText, style: AppThemeStyle = LocalThemeStyle.current) {
    if (style == AppThemeStyle.DYNAMIC_WALLPAPER) return
    Canvas(modifier) {
        val unit = size.minDimension / 48f
        at(center.x, center.y, unit) {
            when (style) {
                AppThemeStyle.HYPER_GLASS -> snow(tint, 1f)
                AppThemeStyle.TURBO_CORAL -> at(0f, -3f, .83f) { leaf(0, 1f, tint) }
                AppThemeStyle.MONET_LAVENDER -> blossom(tint, 1f)
                AppThemeStyle.RU_CELADON -> {
                    at(0f, -2.5f, .76f) { raindrop(1f, true, tint) }
                    waterRipple(0f, 15f, 23f, .49f, light = tint.luminance() > .4f, alpha = 1f)
                }
                AppThemeStyle.OBSIDIAN_GOLD -> { drawPath(Shapes.star, tint); drawCircle(tint, 2f, Offset(14f, -14f), .7f) }
                AppThemeStyle.EINK_MONO -> at(-24f, -24f, 2f) {
                    drawPath(Shapes.inkBadge, tint); drawPath(Shapes.inkBadgeSmall, tint, .78f)
                    drawLine(tint, Offset(4f,4f), Offset(6f,21f), 1.6f, StrokeCap.Round)
                }
                AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

/** Compact monochrome artwork for the leading edge of the budget capsule. */
@Composable
internal fun BudgetThemeMarker(markerTint: Color, modifier: Modifier = Modifier) {
    val style = LocalThemeStyle.current
    Canvas(modifier.size(14.dp)) {
        val unit = size.minDimension / 48f
        if (unit <= 0f) return@Canvas
        at(center.x, center.y, unit) {
            when (style) {
                AppThemeStyle.HYPER_GLASS -> snow(markerTint, 1f)
                AppThemeStyle.TURBO_CORAL -> at(0f, -3f, .75f) {
                    drawPath(Shapes.ginkgo, markerTint)
                    drawPath(Shapes.petiole, markerTint, style = pen(3.4f))
                }
                AppThemeStyle.MONET_LAVENDER -> {
                    repeat(5) { petal ->
                        rotate(petal * 72f, Offset.Zero) { drawPath(Shapes.flowerPetal, markerTint) }
                    }
                    drawCircle(markerTint, radius = 3.3f, center = Offset.Zero, alpha = .55f)
                }
                AppThemeStyle.RU_CELADON -> {
                    at(0f, -4.5f, .65f) { drawPath(Shapes.drop, markerTint) }
                    drawOval(markerTint, topLeft = Offset(-19f, 6.8f), size = Size(38f, 13.4f), style = pen(2.1f))
                    drawOval(markerTint, topLeft = Offset(-10f, 10.8f), size = Size(20f, 5.4f), style = pen(1.8f))
                }
                AppThemeStyle.OBSIDIAN_GOLD -> {
                    at(-2f, 2f, .87f) { drawPath(Shapes.star, markerTint) }
                    drawCircle(markerTint, radius = 2.4f, center = Offset(15f, -14f))
                }
                AppThemeStyle.EINK_MONO -> {
                    at(-8f, 4f, 1.13f, 61f) {
                        drawPath(Shapes.rimBambooStalk, markerTint, style = pen(2f))
                        drawPath(Shapes.rimBambooJoints, markerTint, style = pen(1.7f))
                    }
                    at(-14f, -6f, .29f, -24f) { drawPath(Shapes.inkLeaf, markerTint) }
                    at(-14f, 2f, .28f, 23f) { drawPath(Shapes.inkLeaf, markerTint) }
                }
                AppThemeStyle.DYNAMIC_WALLPAPER -> {
                    val dotRadius = 3.25.dp.toPx().coerceAtMost(size.minDimension / 2f)
                    drawCircle(markerTint, radius = dotRadius / unit, center = Offset.Zero)
                }
            }
        }
    }
}

/** Draw before and after the ledger content for two full-width layers.
 * Only the background owns the frame clock; redraws skip composition and layout entirely.
 */
@Composable
fun ThemeAtmosphere(modifier: Modifier = Modifier, foreground: Boolean = false) {
    val style = LocalThemeStyle.current
    val active = LocalThemeMotion.current
    if (style == AppThemeStyle.DYNAMIC_WALLPAPER || (foreground && !active)) return
    val owner = LocalLifecycleOwner.current
    val clock = LocalThemeClock.current
    val dark = LocalDarkAppearance.current
    if (!foreground && active) LaunchedEffect(clock, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previous = -1L
            while (true) {
                withFrameMillis { frame ->
                    if (previous >= 0) clock.floatValue += ((frame - previous).coerceIn(0, 150)) / 1000f
                    previous = frame
                }
                delay(26) // a slow decorative fall needs at most ~30 frames per second
            }
        }
    }
    val seeds = remember(style) { particleSeeds(style) }
    Canvas(modifier) {
        val t = if (active) clock.floatValue else 0f
        val w = size.width / density
        val h = size.height / density
        if (w <= 0f || h <= 0f) return@Canvas
        scale(density, density, Offset.Zero) {
            for ((i, seed) in seeds.withIndex()) {
                if (seed.front != foreground || (!active && i % 2 != 0)) continue
                val offset = if (style == AppThemeStyle.MONET_LAVENDER) t * 8f
                    else if (style == AppThemeStyle.RU_CELADON) -t * 7f
                    else sin(t * .48f + i) * 6f
                val a = (if (foreground) .42f else .54f) * seed.opacity
                val dx = particleX(seed.u, offset, w)
                val speed = when (style) {
                    AppThemeStyle.RU_CELADON -> 125f
                    AppThemeStyle.OBSIDIAN_GOLD -> 10f
                    else -> 23f
                } * seed.speed
                val phase = if (!active && style == AppThemeStyle.RU_CELADON && i % 6 == 2) .9f
                    else wrap(seed.v + t * speed / (h + 32f), 1f)
                val y = phase * (h + 32f) - 16f
                when (style) {
                    AppThemeStyle.HYPER_GLASS -> {
                        val zoom = seed.radius / 21f
                        val angle = seed.deg + t * seed.spin
                        if (!dark) {
                            val shadow = if (foreground) nearFlakeShadow else distantFlakeShadow
                            val shadowOffset = if (foreground) .9f else 1.1f
                            at(dx, y + shadowOffset, zoom, angle) { snow(shadow, seed.opacity) }
                        }
                        val opacity = if (dark) a else (if (foreground) .78f else .86f) * seed.opacity
                        at(dx, y, zoom, angle) { snow(Color.White, opacity) }
                    }
                    AppThemeStyle.TURBO_CORAL -> at(dx,y,seed.radius / 21f,seed.deg + t * seed.spin) { leaf((i + i / 3) % 3, a) }
                    AppThemeStyle.MONET_LAVENDER -> at(dx,y,seed.radius / 20f,seed.deg + t * seed.spin) {
                        if (i % 4 == 0) blossom(palePetals[i / 4 % palePetals.size], a)
                        else {
                            drawPath(Shapes.singlePetal, palePetals[i % 2], a)
                            drawPath(Shapes.petalVein, Color(0xFF9D174D), a * .3f, style = pen(.8f))
                        }
                    }
                    AppThemeStyle.RU_CELADON -> {
                        val surfaceY = h - 8f - seed.u * 25f
                        // Last portion of this same droplet's cycle is the expanding double ripple.
                        if (phase < .83f) {
                            val fall = phase / .83f
                            val dropScale = seed.radius / 10f
                            val dy = (surfaceY + 14f - 14.5f * dropScale) * fall - 14f
                            at(dx + (1f - fall) * 12f, dy, dropScale, 8f) { raindrop(a, dark) }
                        } else {
                            waterRipple(dx, surfaceY, 17f + seed.u * 15f, (phase - .83f) / .17f, light = dark, alpha = a)
                        }
                    }
                    AppThemeStyle.OBSIDIAN_GOLD -> at(dx,y,seed.radius / 20f) {
                        drawPath(Shapes.star, gold, a * (.65f + .35f * sin(seed.deg + t * 1.15f)))
                    }
                    AppThemeStyle.EINK_MONO -> at(dx,y,seed.radius / 20f,seed.deg + t * seed.spin) {
                        val ink = if (dark) Color(0xFFBDBABB) else if (i % 2 == 0) Color(0xFF27272A) else Color(0xFF52525B)
                        bambooLeaf(ink, a * .68f)
                    }
                    AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
                }
            }
        }
    }
}
private fun wrap(x: Float, span: Float): Float = ((x % span) + span) % span
internal fun particleX(fraction: Float, offset: Float, width: Float): Float =
    if (width > 0f) wrap(fraction * width + offset, width) else 0f

internal data class ParticleSeed(
    val u: Float, val v: Float, val radius: Float, val deg: Float,
    val speed: Float, val spin: Float, val opacity: Float, val front: Boolean
)

internal fun particleSeeds(style: AppThemeStyle): List<ParticleSeed> {
    val random = kotlin.random.Random(704 + style.ordinal)
    val count = when (style) {
        AppThemeStyle.RU_CELADON -> 16
        AppThemeStyle.EINK_MONO -> 12
        AppThemeStyle.DYNAMIC_WALLPAPER -> 0
        else -> 18
    }
    val frontCount = (count + 2) / 3
    return List(count) { i ->
        val (minR, delta) = when (style) {
            AppThemeStyle.HYPER_GLASS -> 5.5f to 5.5f
            AppThemeStyle.TURBO_CORAL -> 10.5f to 5.5f
            AppThemeStyle.MONET_LAVENDER -> 6.5f to 5.2f
            AppThemeStyle.RU_CELADON -> 2.6f to 1.9f
            AppThemeStyle.OBSIDIAN_GOLD -> 3.5f to 5.2f
            else -> 7f to 5f
        }
        val front = i % 3 == 0
        val xJitter = random.nextFloat()
        // Jitter each foreground seed within its own band so nearby shapes spread across the page.
        val x = if (front) (i / 3 + xJitter) / frontCount else xJitter
        ParticleSeed(x, (i+random.nextFloat())/count, minR + delta * random.nextFloat(),
            360f*random.nextFloat(), .65f + random.nextFloat() * .75f,
            (random.nextFloat() - .5f) * 40f, .7f + .3f*random.nextFloat(), front)
    }
}

/** Full-bleed background art, placed *below* hero text and controls. */
@Composable
fun HeroArtwork(modifier: Modifier = Modifier) {
    val style = LocalThemeStyle.current
    val hero = LocalHeroColors.current
    val motion = LocalThemeMotion.current
    val clock = LocalThemeClock.current
    Canvas(modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        drawRect(Brush.linearGradient(0f to hero.start, hero.stop to hero.middle, 1f to hero.end,
            start = Offset(size.width * .26f, 0f), end = Offset(size.width * .74f, size.height)))
        if (style == AppThemeStyle.DYNAMIC_WALLPAPER) return@Canvas
        val sx = size.width / 360f
        val sy = size.height / 190f
        // Illustrations use uniform scaling. Only landscape/snow surfaces stretch to the card edges.
        clipRect {
            when (style) {
                AppThemeStyle.HYPER_GLASS -> {
                    withTransform({ scale(sx, this@Canvas.density, Offset.Zero) }) {
                        translate(0f, 1.8f) { drawPath(Shapes.snowCap, Color.White.copy(alpha = .22f)) }
                        drawPath(Shapes.snowCap, chalk, .97f)
                    }
                    at(size.width - 36.dp.toPx(), size.height - 29.dp.toPx(), 1.25f * density) {
                        repeat(6) { n -> rotate(n * 60f, Offset.Zero) {
                            drawPath(Shapes.snowPrint, chalk, .18f, style = pen(2.2f))
                        } }
                        drawPath(Shapes.snowCore, chalk, .13f)
                    }
                }
                AppThemeStyle.TURBO_CORAL -> {
                    at(316*sx,36*sy,1.05f*sx,-22f) { leaf(0,.52f) }
                    at(274*sx,20*sy,.72f*sx,26f) { leaf(1,.55f) }
                    at(326*sx,152*sy,1.38f*sx,-38f) { leaf(0,.31f) }
                }
                AppThemeStyle.MONET_LAVENDER -> translate(size.width - 180f*sx, 0f) {
                    scale(sx, sx, Offset.Zero) {
                        val angle = if (motion) sin(clock.floatValue * 1.14f) * 1.65f else 0f
                        rotate(angle, Offset(180f, 0f)) {
                            val wood = Color(0xFF4A1230)
                            drawPath(Shapes.flowerBranch, wood, .67f, style = pen(3.2f))
                            drawPath(Shapes.flowerTwig, wood, .63f, style = pen(2f))
                            at(146f,20f,.78f,14f) { blossom(palePetals[2],.75f) }
                            at(104f,24f,.60f,-18f) { blossom(palePetals[2],.66f) }
                            at(118f,48f,.50f,28f) { blossom(palePetals[2],.62f) }
                            at(64f,18f,1f,-22f) { drawPath(Shapes.bud, palePetals[1], .83f) }
                            at(35f,16f,.75f,135f) { drawPath(Shapes.bud, palePetals[1], .65f) }
                        }
                    }
                }
                AppThemeStyle.RU_CELADON -> {
                    withTransform({ scale(sx, sy, Offset.Zero) }) {
                        drawPath(Shapes.farMountain, Color(0xFFECFDF5), .15f)
                        drawPath(Shapes.nearMountain, Color(0xFF062C28), .27f)
                        drawPath(Shapes.stream, Color(0xFFA7F3D0), .16f)
                        drawPath(Shapes.streamLip, rainLight, .55f, style = pen(1.3f))
                        drawPath(Shapes.streamFlow, chalk, .40f, style = pen(1f))
                        val primaryPhase = if (motion) wrap(clock.floatValue * .42f + .27f, 1f) else .24f
                        val secondaryPhase = if (motion) wrap(primaryPhase + .51f, 1f) else .51f
                        waterRipple(278f, 164f, 38f, primaryPhase, light = true, alpha = .86f)
                        waterRipple(142f, 173f, 22f, secondaryPhase, light = true, alpha = .68f)
                    }
                    at(292*sx,54*sy,.32f*sx,8f) { raindrop(.62f,true) }
                    at(238*sx,88*sy,.25f*sx,8f) { raindrop(.56f,true) }
                    at(332*sx,92*sy,.28f*sx,8f) { raindrop(.58f,true) }
                }
                AppThemeStyle.OBSIDIAN_GOLD -> {
                    val edge = Color(0xFFE5B869)
                    drawRect(Brush.horizontalGradient(0f to edge.copy(0f), .35f to gold.copy(.9f),
                        .65f to edge.copy(.4f), 1f to edge.copy(0f)), size = Size(size.width, 2.dp.toPx()))
                    at(312*sx,44*sy,sx) { drawPath(Shapes.star, gold, .33f) }
                    at(276*sx,71*sy,.45f*sx) { drawPath(Shapes.star, edge, .28f) }
                    at(332*sx,76*sy,.15f*sx) { drawPath(Shapes.star, gold, .39f) }
                }
                AppThemeStyle.EINK_MONO -> translate(size.width - 155*sx, 0f) {
                    scale(sx, sy, Offset.Zero) {
                        drawLine(chalk.copy(.24f),Offset(126f,192f),Offset(120f,136f),5.6f,StrokeCap.Round)
                        drawLine(chalk.copy(.24f),Offset(119f,129f),Offset(114f,74f),5f,StrokeCap.Round)
                        drawLine(chalk.copy(.24f),Offset(113f,67f),Offset(109f,12f),4.4f,StrokeCap.Round)
                        drawPath(Shapes.inkJoints, chalk, .42f, style = pen(2f))
                        drawPath(Shapes.inkBranch, chalk, .31f, style = pen(1.5f))
                        at(52f,58f,.48f,158f) { drawPath(Shapes.inkLeaf, chalk, .32f) }
                        at(55f,59f,.54f,132f) { drawPath(Shapes.inkLeaf, chalk, .39f) }
                        at(58f,58f,.42f,104f) { drawPath(Shapes.inkLeaf, chalk, .28f) }
                        at(86f,59f,.42f,146f) { drawPath(Shapes.inkLeaf, chalk, .28f) }
                        at(89f,58f,.36f,116f) { drawPath(Shapes.inkLeaf, chalk, .23f) }
                    }
                }
                AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

/** Placed above the card Surface. Drawing can extend into the gap above the border at y = 0. */
@Composable
internal fun CardRimOverlay(modifier: Modifier) {
    val style = LocalThemeStyle.current
    if (!hasCardArtwork(style)) return
    val dark = LocalDarkAppearance.current
    Canvas(modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        if (style == AppThemeStyle.HYPER_GLASS) {
            scale(size.width / 360f, density, Offset.Zero) {
                translate(0f, 1.5f) { drawPath(Shapes.snowRoof, roofSnowContactShadow(dark)) }
                val snow = if (dark) darkRoofSnow else lightRoofSnow
                drawPath(Shapes.snowRoof, snow, if (dark) .94f else 1f)
            }
            return@Canvas
        }
        val width = size.width / density
        scale(density, density, Offset.Zero) {
            when (style) {
                AppThemeStyle.TURBO_CORAL -> {
                    rimGinkgo(width * .61f, 3.7f, .38f, -22f, 0)
                    rimGinkgo(width * .73f, 3.1f, .32f, 28f, 1)
                    rimGinkgo(28f, 3.2f, .25f, -14f, 2)
                }
                AppThemeStyle.MONET_LAVENDER -> {
                    at(width * .68f, 4.2f, .42f, -12f) { blossom(palePetals[2], .94f) }
                    rimPetal(width * .60f, 3f, .36f, -35f, palePetals[0])
                    rimPetal(width * .76f, 2.4f, .30f, 30f, palePetals[1])
                    rimPetal(30f, 2.2f, .26f, 48f, palePetals[0])
                }
                AppThemeStyle.RU_CELADON -> {
                    val x = width * .69f
                    waterRipple(x, 4f, 13f, .48f, light = dark, alpha = .34f)
                    at(x, 2.8f, .22f) { raindrop(.34f, light = dark) }
                }
                AppThemeStyle.OBSIDIAN_GOLD -> {
                    val edge = Brush.horizontalGradient(
                        0f to Color(0x00E5B869), .54f to Color(0xB0FDE68A), 1f to Color(0x00E5B869),
                        endX = width
                    )
                    drawLine(edge, Offset(0f, .6f), Offset(width, .6f), strokeWidth = 1.4f)
                    val starCenter = Offset(width * .69f, 2.3f)
                    drawCircle(
                        Brush.radialGradient(listOf(gold.copy(alpha = .16f), gold.copy(alpha = 0f)),
                            center = starCenter, radius = 13f),
                        radius = 13f, center = starCenter
                    )
                    at(starCenter.x, starCenter.y, .29f) { drawPath(Shapes.star, gold, .91f) }
                    at(width * .64f, 2f, .13f) { drawPath(Shapes.star, gold, .73f) }
                    at(width * .75f, 1.6f, .17f) { drawPath(Shapes.star, gold, .78f) }
                }
                AppThemeStyle.EINK_MONO -> {
                    val ink = if (dark) Color(0xFFE7E5E4) else Color(0xFF27272A)
                    translate(width - 33f, 0f) {
                        drawPath(Shapes.rimBambooStalk, ink, .32f, style = pen(1.3f))
                        drawPath(Shapes.rimBambooJoints, ink, .34f, style = pen(.8f))
                        drawPath(Shapes.rimBambooTwigs, ink, .24f, style = pen(.75f))
                        at(-23f, 4f, .25f, -22f) { bambooLeaf(ink, .34f) }
                        at(-16f, 7.8f, .24f, 12f) { bambooLeaf(ink, .27f) }
                        at(-10f, 8.7f, .18f, 34f) { bambooLeaf(ink, .22f) }
                    }
                }
                AppThemeStyle.HYPER_GLASS, AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

private fun DrawScope.rimGinkgo(x: Float, y: Float, zoom: Float, angle: Float, variant: Int) {
    at(x, y + .9f, zoom, angle) {
        drawPath(Shapes.ginkgo, amber, .06f)
        drawPath(Shapes.petiole, amber, .06f, style = pen(1.85f))
    }
    at(x, y, zoom, angle) { leaf(variant, .92f) }
}

private fun DrawScope.rimPetal(x: Float, y: Float, zoom: Float, angle: Float, tint: Color) =
    at(x, y, zoom, angle) {
        drawPath(Shapes.singlePetal, tint, .94f)
        drawPath(Shapes.petalVein, Color(0xFF9D174D), .28f, style = pen(.8f))
    }

/** Paint below text and controls. The owning Surface clips this layer to its rounded shape. */
@Composable
internal fun CardWatermark(modifier: Modifier) {
    val style = LocalThemeStyle.current
    if (!hasCardArtwork(style)) return
    val dark = LocalDarkAppearance.current
    Canvas(modifier) {
        val width = size.width / density
        val height = size.height / density
        if (width <= 0f || height <= 0f) return@Canvas
        scale(density, density, Offset.Zero) {
            when (style) {
                AppThemeStyle.HYPER_GLASS -> {
                    val tint = if (dark) Color(0xFFDBEAFE) else Color(0xFF64748B)
                    at(width - 5f, height * .72f, 1.35f, -10f) {
                        repeat(6) { axis -> rotate(axis * 60f, Offset.Zero) {
                            drawPath(Shapes.snowPrint, tint, .055f, style = pen(2.2f))
                        } }
                        drawPath(Shapes.snowCore, tint, .055f)
                    }
                }
                AppThemeStyle.TURBO_CORAL -> {
                    val tint = Color(0xFFB45309)
                    at(width - 40f, height * .82f, 1.55f, -40f) {
                        drawPath(Shapes.ginkgo, tint, .055f)
                        drawPath(Shapes.ginkgoVeins, tint, .055f, style = pen(.8f))
                        drawPath(Shapes.ginkgoForks, tint, .037f, style = pen(.55f))
                        drawPath(Shapes.petiole, tint, .055f, style = pen(1.5f))
                    }
                }
                AppThemeStyle.MONET_LAVENDER -> at(width - 32f, height * .73f, 1.75f, 17f) {
                    val tint = Color(0xFFDB2777)
                    repeat(5) { petal -> rotate(petal * 72f, Offset.Zero) { drawPath(Shapes.flowerPetal, tint, .055f) } }
                    drawCircle(tint, 3.1f, Offset.Zero, .055f)
                }
                AppThemeStyle.RU_CELADON -> rainWatermark(width, height, if (dark) rainLight else rainTeal)
                AppThemeStyle.OBSIDIAN_GOLD -> {
                    val tint = Color(0xFFE5B869)
                    at((width - 128f).coerceAtLeast(0f), height * .29f, .92f, -5f) {
                        drawPath(Shapes.starTrail, tint, .07f, style = pen(.8f))
                        at(79f, 5f, .19f) { drawPath(Shapes.star, tint, .07f) }
                        at(119f, 7f, .11f) { drawPath(Shapes.star, tint, .07f) }
                    }
                }
                AppThemeStyle.EINK_MONO -> {
                    val tint = if (dark) Color(0xFFE7E5E4) else Color(0xFF27272A)
                    at(width - 58f, height * .80f, 1.24f, -25f) { bambooLeaf(tint, .055f) }
                    at(width - 28f, height * .68f, .92f, 33f) { bambooLeaf(tint, .055f) }
                }
                AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

private fun DrawScope.rainWatermark(width: Float, height: Float, tint: Color) {
    drawRect(
        Brush.verticalGradient(listOf(tint.copy(alpha = .07f), tint.copy(alpha = 0f)), endY = 16f),
        size = Size(width, minOf(height, 16f))
    )
    translate(width * .39f, height * .48f) {
        scale(width * .61f / 360f, height * .52f / 190f, Offset.Zero) {
            val mist = tint.copy(alpha = 0f)
            drawPath(Shapes.farMountain, Brush.horizontalGradient(
                0f to mist, .36f to tint.copy(alpha = .037f), 1f to tint.copy(alpha = .037f), endX = 360f
            ))
            drawPath(Shapes.nearMountain, Brush.horizontalGradient(
                0f to mist, .38f to tint.copy(alpha = .033f), 1f to tint.copy(alpha = .033f), endX = 360f
            ))
            drawPath(Shapes.streamFlow, Brush.horizontalGradient(
                0f to mist, .4f to tint.copy(alpha = .065f), 1f to tint.copy(alpha = .065f), endX = 360f
            ), style = pen(1.1f))
        }
    }
}

/** Optical alignment for the plus glyph, in dp. Artwork itself is in the 29.2-radius SVG space. */
internal fun fabPlusOffsetDp(style: AppThemeStyle): Float = when (style) {
    AppThemeStyle.TURBO_CORAL, AppThemeStyle.MONET_LAVENDER, AppThemeStyle.EINK_MONO -> .6f
    AppThemeStyle.HYPER_GLASS, AppThemeStyle.RU_CELADON, AppThemeStyle.OBSIDIAN_GOLD,
    AppThemeStyle.DYNAMIC_WALLPAPER -> 0f
}

private val stillCrown = 0f to 0f

internal fun fabCrownSway(clockSeconds: Float): Pair<Float, Float> {
    val phase = (1f - cos(clockSeconds * (2f * Math.PI.toFloat() / 3.8f))) * .5f
    if (phase == 0f) return stillCrown
    return (-.8f * phase) to (.8f * phase)
}

// Small-size variants of the ledger illustrations. Keep their stems, highlights and
// gradients independent of the larger card artwork; paths are parsed once, never per frame.
private object FabArt {
    val fabGinkgoVeins = svg("M0,13 Q-6,3 -18,-12 M0,13 Q-2,2 -6,-18 M0,13 Q2,2 6,-18 M0,13 Q6,3 18,-12")
    val fabGinkgoPetiole = svg("M0,14.2 C-0.3,17.5 -1.2,20.5 -2.6,22.5")
    val ginkgoLight = Brush.linearGradient(
        0f to Color(0xFFFEF08A), .55f to Color(0xFFFBBF24), 1f to Color(0xFFD97706),
        start = Offset(-15f, -20f), end = Offset(15f, 12f)
    )
    val branch = svg("M-26,-12.5 C-21.5,-24 -10,-31.5 4,-31.8")
    val stem = svg("M-0.5,-31.6 C1.5,-33.2 2.8,-34.2 3.6,-34.6")
    val fabDrop = svg("M0,-8.2 C1.2,-4.6 3.4,-2.6 3.4,0 A3.4,3.4 0 0 1 -3.4,0 C-3.4,-2.6 -1.2,-4.6 0,-8.2 Z")
    private fun dew(start: Color, end: Color) = Brush.linearGradient(
        listOf(start, end), start = Offset(-3f, -8f), end = Offset(3f, 3.4f)
    )
    val dayDew = dew(Color(0xFFB9DED3), Color(0xFF3F8F7C))
    val nightDew = dew(Color(0xFFCCFBF1), Color(0xFF5EEAD4))
    val fabStar = svg("M0,-12 Q1.6,-1.6 12,0 Q1.6,1.6 0,12 Q-1.6,1.6 -12,0 Q-1.6,-1.6 0,-12 Z")
    val goldArc = Brush.horizontalGradient(
        0f to Color(0x00E5B869), .6f to Color(0xBFFDE68A), 1f to Color(0xFFFEF3C7),
        startX = -25f, endX = 16f
    )
    val starCenter = Offset(17.8f, -26.4f)
    val starGlow = Brush.radialGradient(
        listOf(gold.copy(alpha = .38f), gold.copy(alpha = 0f)), center = starCenter, radius = 8f
    )
    val bamboo = svg("M-23,-14 C-19,-24 -11,-29 -1,-30")
    val upperLeaf = svg("M-9,-28.5 C-2,-35.5 8,-36.5 15.5,-33 C8,-27.5 -1,-26 -9,-28.5 Z")
    val rightLeaf = svg("M-3,-29.6 C4,-30.2 10.5,-28.2 14.5,-24.6 C8.5,-24.4 2.5,-26.4 -3,-29.6 Z")
    val leftLeaf = svg("M-17,-22 C-14,-29.5 -8,-33.5 -1.5,-34 C-6,-28 -11,-24.5 -17,-22 Z")
}

/** Overlay on the outer rim. It deliberately paints beyond the box, without owning a hit target. */
@Composable
internal fun FabSeasonalCrown(modifier: Modifier = Modifier) {
    val style = LocalThemeStyle.current
    if (!hasCardArtwork(style)) return
    val dark = LocalDarkAppearance.current
    val motion = LocalThemeMotion.current
    val clock = LocalThemeClock.current
    Canvas(modifier) {
        val unit = (size.minDimension / 2f) / 29.2f
        if (unit <= 0f) return@Canvas
        // Read the shared clock in the draw phase only. Static crowns don't subscribe to it.
        val sway = if (motion) fabCrownSway(clock.floatValue) else stillCrown
        val origin = center
        withTransform({
            translate(origin.x, origin.y)
            scale(unit, unit, Offset.Zero)
        }) {
            when (style) {
                AppThemeStyle.HYPER_GLASS -> fabSnow(dark, sway)
                AppThemeStyle.TURBO_CORAL -> fabGinkgo(dark, sway)
                AppThemeStyle.MONET_LAVENDER -> fabSakura(dark, sway)
                AppThemeStyle.RU_CELADON -> fabDew(dark, sway)
                AppThemeStyle.OBSIDIAN_GOLD -> fabStarlight(sway)
                AppThemeStyle.EINK_MONO -> fabBamboo(dark, sway)
                AppThemeStyle.DYNAMIC_WALLPAPER -> Unit
            }
        }
    }
}

// Transform the principal motif about the bottom center of its own bounds in SVG space.
private inline fun DrawScope.swayAt(
    sway: Pair<Float, Float>, pivot: Offset, block: DrawScope.() -> Unit
) = withTransform({ translate(0f, sway.first); rotate(sway.second, pivot) }, block)

private fun DrawScope.drawFabSnowflake(
    cx: Float, cy: Float, r: Float, color: Color, strokeWidth: Float, rotDeg: Float
) = at(cx, cy, 1f, rotDeg) {
    val fork = Offset(0f, -.52f * r)
    repeat(6) { arm ->
        rotate(arm * 60f, Offset.Zero) {
            drawLine(color, Offset.Zero, Offset(0f, -r), strokeWidth, StrokeCap.Round)
            drawLine(color, fork, Offset(-.27f * r, -.78f * r), strokeWidth, StrokeCap.Round)
            drawLine(color, fork, Offset(.27f * r, -.78f * r), strokeWidth, StrokeCap.Round)
        }
    }
    drawCircle(color, .14f * r, Offset.Zero)
}

private fun DrawScope.fabSnow(dark: Boolean, sway: Pair<Float, Float>) {
    swayAt(sway, Offset(18.5f, -20.5f)) {
        drawFabSnowflake(18.5f, -28.5f, 8f, if (dark) Color(0xFF93C5FD) else Color(0xFF4C8DE6), 1.5f, 8f)
    }
    drawFabSnowflake(-12f, -33.8f, 4.8f, if (dark) Color(0xFFBFDBFE) else Color(0xFF7BAFEF), 1.2f, -12f)
    val ice = if (dark) Color(0xFFDBEAFE) else Color(0xFF93C0F2)
    drawFabSnowflake(-25.2f, -23.6f, 2.8f, ice, 1f, 20f)
    drawCircle(ice, .9f, Offset(3.6f, -36.6f))
    drawCircle(if (dark) Color(0xFFEFF6FF) else Color(0xFFA9CDF5), .8f, Offset(27.6f, -14.4f), .85f)
}

private fun DrawScope.fabGinkgo(dark: Boolean, sway: Pair<Float, Float>) {
    at(15.6f, -26.3f, .48f, 36f) {
        drawPath(Shapes.ginkgo, Color(0xFF3B1302), if (dark) .24f else .16f)
    }
    swayAt(sway, Offset(17.8f, -19.5f)) {
        at(15f, -27.5f, .48f, 36f) {
            val vein = Color(0xFFB45309)
            drawPath(Shapes.ginkgo, FabArt.ginkgoLight)
            drawPath(Shapes.ginkgo, vein, style = pen(1.5f))
            drawPath(FabArt.fabGinkgoVeins, vein, .4f, style = pen(1.1f))
            drawPath(FabArt.fabGinkgoPetiole, vein, style = pen(2.6f))
        }
    }
    at(-5f, -31.5f, .30f, -24f) {
        drawPath(Shapes.ginkgo, Color(0xFFF59E0B))
        drawPath(Shapes.ginkgo, amber, style = pen(2f))
    }
    at(-23f, -27f, .18f, -60f) { drawPath(Shapes.ginkgo, Color(0xFFFBBF24), .85f) }
}

private fun DrawScope.fabSakura(dark: Boolean, sway: Pair<Float, Float>) {
    val branch = if (dark) Color(0xFF9D4B74) else Color(0xFF581C3C)
    val pink = Color(0xFFF9A8D4)
    val heart = Color(0xFFF472B6)
    drawPath(FabArt.branch, branch, style = pen(1.9f))
    drawPath(FabArt.stem, branch, style = pen(1.1f))
    at(4.6f, -35.6f, 1f, 30f) {
        val top = Offset(-2.2f, -2.9f)
        val bounds = Size(4.4f, 5.8f)
        drawOval(pink, top, bounds)
        drawOval(Color(0xFFEC4899), top, bounds, style = pen(.5f))
    }
    swayAt(sway, Offset(-13.5f, -18.7f)) {
        at(-13.5f, -27.5f, .46f, -8f) {
            repeat(5) { n ->
                rotate(n * 72f, Offset.Zero) {
                    drawPath(Shapes.flowerPetal, Color(0xFFFCE7F3))
                    drawPath(Shapes.flowerPetal, pink, style = pen(.9f))
                }
            }
            drawCircle(heart, 3.4f, Offset.Zero)
            repeat(5) { n ->
                rotate(n * 72f, Offset.Zero) { drawCircle(Color(0xFFFDE047), 1.05f, Offset(0f, -5.4f)) }
            }
        }
    }
    at(19.5f, -27f, .34f, 40f) {
        drawPath(Shapes.singlePetal, Color(0xFFFBCFE8))
        drawPath(Shapes.singlePetal, heart, style = pen(1.2f))
    }
    at(27f, -15.5f, .24f, -25f) { drawPath(Shapes.singlePetal, pink, .8f) }
}

private fun DrawScope.fabDew(dark: Boolean, sway: Pair<Float, Float>) {
    val inner = if (dark) Color(0xFF6FC2AE).copy(alpha = .56f) else rainTeal.copy(alpha = .5f)
    val outer = if (dark) Color(0xFF99F6E4).copy(alpha = .30f) else rainTeal.copy(alpha = .26f)
    drawArc(inner, -160f, 62f, false, Offset(-32.4f, -32.4f), Size(64.8f, 64.8f), style = pen(1.4f))
    drawArc(outer, -145f, 35f, false, Offset(-35.8f, -35.8f), Size(71.6f, 71.6f), style = pen(1.1f))
    swayAt(sway, Offset(21.1f, -20f)) {
        at(21.1f, -23.4f, 1f, 20f) {
            drawPath(FabArt.fabDrop, if (dark) FabArt.nightDew else FabArt.dayDew)
            drawPath(FabArt.fabDrop, if (dark) Color(0xFF2DD4BF) else rainTeal, style = pen(.6f))
            drawCircle(Color.White, .95f, Offset(-1.2f, -.6f), .9f)
        }
    }
}

private fun DrawScope.fabStarlight(sway: Pair<Float, Float>) {
    drawArc(FabArt.goldArc, -142f, 82f, false, Offset(-31.8f, -31.8f), Size(63.6f, 63.6f), style = pen(1.5f))
    drawCircle(FabArt.starGlow, 8f, FabArt.starCenter)
    swayAt(sway, Offset(17.8f, -18.96f)) {
        at(17.8f, -26.4f, .62f) { drawPath(FabArt.fabStar, gold) }
    }
    at(-12f, -35.2f, .30f) { drawPath(FabArt.fabStar, Color(0xFFE5B869)) }
    drawCircle(gold, .9f, Offset(-22.5f, -28.5f), .8f)
}

private fun DrawScope.fabBamboo(dark: Boolean, sway: Pair<Float, Float>) {
    val ink = if (dark) Color(0xFFE4E4E7) else Color(0xFF27272A)
    val joint = if (dark) Color(0xFF18181B) else Color(0xFFFAFAFA)
    drawPath(FabArt.bamboo, ink, style = pen(2f))
    drawLine(joint, Offset(-17.6f, -22.6f), Offset(-15.2f, -20.6f), 1f, StrokeCap.Round)
    drawLine(joint, Offset(-9.6f, -28.4f), Offset(-8.4f, -25.8f), 1f, StrokeCap.Round)
    swayAt(sway, Offset(-.75f, -22f)) {
        drawPath(FabArt.upperLeaf, if (dark) Color(0xFFF4F4F5) else Color(0xFF18181B))
        drawPath(FabArt.rightLeaf, if (dark) Color(0xFFD4D4D8) else Color(0xFF3F3F46), .9f)
        drawPath(FabArt.leftLeaf, if (dark) Color(0xFFA1A1AA) else Color(0xFF71717A), .8f)
    }
    drawCircle(if (dark) Color(0xFFD4D4D8) else ink, .9f, Offset(20f, -30f), .5f)
}
