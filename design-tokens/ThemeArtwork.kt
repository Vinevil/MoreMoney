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

private fun DrawScope.waterRipple(cx: Float, cy: Float, rx: Float, progress: Float, light: Boolean, alpha: Float) {
    val phase = progress.coerceIn(0f, 1f)
    val opacity = alpha * (1f - phase * phase)
    if (opacity <= 0f || rx <= 0f) return
    val center = Offset(cx, cy)
    val tint = if (light) rainLight else rainTeal
    val radius = rx * (.14f + .86f * rippleExpansion(phase))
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
