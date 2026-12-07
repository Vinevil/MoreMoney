package com.moremoney.app.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.moremoney.app.ui.LocalUiMotion
import com.moremoney.app.ui.ContentPressIndication

/**
 * 有余记账 (MoreMoney) 6+1 主题枚举
 * 针对红米 Redmi 1.5K/2K OLED 高刷直屏与 HyperOS 视觉风格调校
 */
enum class AppThemeStyle(val displayName: String, val subtitle: String) {
    HYPER_GLASS("冬日初雪", "六角枝晶 · 双层积雪"),
    TURBO_CORAL("秋日银杏", "折扇银杏 · 鸭掌双裂"),
    MONET_LAVENDER("春日落樱", "缺口五瓣樱 · 花枝摇曳"),
    RU_CELADON("宋韵听雨", "烟雨远山 · 曲水跳珠"),
    OBSIDIAN_GOLD("暗夜流金", "四角星芒 · OLED 纯黑"),
    EINK_MONO("极客松墨", "分段竹节 · 水墨飘叶"),
    DYNAMIC_WALLPAPER("壁纸取色", "Material You · 纯净无装饰")
}

/**
 * 中国本土化收支语义色配置（支持「红支绿收」与「红收绿支」一键切换）
 */
@Immutable
data class FinanceColors(
    val expense: Color,
    val expenseContainer: Color,
    val income: Color,
    val incomeContainer: Color,
    val transfer: Color,
    val warning: Color,
    val budgetDanger: Color
)

val LocalFinanceColors = staticCompositionLocalOf {
    FinanceColors(
        expense = Color(0xFFE11D48),
        expenseContainer = Color(0xFFFFE4E6),
        income = Color(0xFF059669),
        incomeContainer = Color(0xFFD1FAE5),
        transfer = Color(0xFF4F46E5),
        warning = Color(0xFFD97706),
        budgetDanger = Color(0xFFDC2626)
    )
}

val LocalDarkAppearance = staticCompositionLocalOf { false }
val LocalThemeStyle = staticCompositionLocalOf { AppThemeStyle.HYPER_GLASS }

/** These Color objects are sRGB values, identical to the palette swatches in the v0.3 showcase. */
private fun swatches(vararg rgb: Int) = rgb.map { Color(0xFF000000.toInt() or it) }
private val themePalettes = mapOf(
    AppThemeStyle.HYPER_GLASS to swatches(0x2563EB,0x0284C7,0x3B82F6,0x0EA5E9,0x4F46E5,0x0D9488,0x6366F1),
    AppThemeStyle.TURBO_CORAL to swatches(0xC2410C,0xD97706,0xB45309,0xEA580C,0x9A3412,0xA16207,0xCA8A04),
    AppThemeStyle.MONET_LAVENDER to swatches(0xBE185D,0x9333EA,0xDB2777,0xA855F7,0xE11D48,0x7C3AED,0xEC4899),
    AppThemeStyle.RU_CELADON to swatches(0x236B5B,0x0F766E,0x2E7D6B,0x3D8B78,0x115E59,0x4B7F73,0x1D6F63),
    AppThemeStyle.OBSIDIAN_GOLD to swatches(0xE5B869,0xD4A373,0xF0C97A,0xC99B4E,0xDDB979,0xB88D44,0xE9C47A),
    AppThemeStyle.EINK_MONO to swatches(0x18181B,0x27272A,0x3F3F46,0x52525B,0x35353A,0x47474D,0x606067),
    AppThemeStyle.DYNAMIC_WALLPAPER to swatches(0x475569,0x64748B,0x2563EB,0x0F766E,0x334155,0x4F46E5,0x0369A1)
)

fun themeCategoryPalette(style: AppThemeStyle, scheme: ColorScheme? = null): List<Color> {
    val original = if (style != AppThemeStyle.DYNAMIC_WALLPAPER || scheme == null) themePalettes.getValue(style)
        else listOf(scheme.primary, scheme.secondary, scheme.tertiary,
            lerp(scheme.primary, scheme.secondary, .42f), lerp(scheme.tertiary, scheme.primary, .30f),
            lerp(scheme.secondary, scheme.tertiary, .46f), lerp(scheme.primary, scheme.onSurface, .30f))
    if (scheme == null || scheme.surface.luminance() >= .18f) return original
    // Keep the relative hue/tone spacing of all seven automatic swatches by finding one
    // common lift. Manual overrides never enter this function. The margin covers tinted icon tiles.
    val surfaceL = scheme.surface.luminance()
    fun visible(c: Color) = (c.luminance() + .05f) / (surfaceL + .05f) >= 3.55f
    if (original.all(::visible)) return original
    for (step in 1..20) {
        val lifted = original.map { lerp(it, Color.White, step / 20f) }
        if (lifted.all(::visible)) return lifted
    }
    return original
}
val LocalCategoryPalette = staticCompositionLocalOf { themeCategoryPalette(AppThemeStyle.HYPER_GLASS) }

@Immutable
data class HeroColors(val start: Color, val middle: Color, val end: Color, val stop: Float,
                      val heroText: Color, val heroSoft: Color)
private fun surfaceColors(a: Int, b: Int, c: Int, stop: Float, text: Int, glass: Color) =
    HeroColors(Color(0xFF000000.toInt() or a), Color(0xFF000000.toInt() or b),
        Color(0xFF000000.toInt() or c), stop, Color(0xFF000000.toInt() or text), glass)

// Tinted translucent glass is darkened under small white lettering on light gradient endpoints.
private val heroes = mapOf(
    AppThemeStyle.HYPER_GLASS to surfaceColors(0x1E3A8A,0x2563EB,0x60A5FA,.56f,0xFFFFFF,Color(0x730A2755)),
    AppThemeStyle.TURBO_CORAL to surfaceColors(0x92400E,0xC2410C,0xE59819,.52f,0xFFFBEB,Color(0x78512808)),
    AppThemeStyle.MONET_LAVENDER to surfaceColors(0x831843,0xBE185D,0xEC4899,.50f,0xFFF5F8,Color(0x7850082B)),
    AppThemeStyle.RU_CELADON to surfaceColors(0x134E4A,0x236B5B,0x3E8E7B,.55f,0xF0FDF9,Color(0x660B3932)),
    AppThemeStyle.OBSIDIAN_GOLD to surfaceColors(0x2D220A,0x17140E,0x0B0B0E,.54f,0xF9E8C2,Color(0x2EE5B869)),
    AppThemeStyle.EINK_MONO to surfaceColors(0x18181B,0x27272A,0x3F3F46,.62f,0xFAFAFA,Color(0x29FFFFFF))
)
fun heroColors(style: AppThemeStyle, scheme: ColorScheme): HeroColors = heroes[style] ?: run {
    val main = lerp(scheme.primary, Color.Black, .57f)
    HeroColors(main, main, main, .5f, Color.White, Color.White.copy(alpha = .13f))
}
val LocalHeroColors = staticCompositionLocalOf { heroes.getValue(AppThemeStyle.HYPER_GLASS) }

@Immutable
internal data class BudgetCapsuleColors(val container: Color, val text: Color, val rail: Color, val fill: Color)

private val budgetWarnings = mapOf(
    AppThemeStyle.HYPER_GLASS to Color(0xFF7DD3FC),
    AppThemeStyle.TURBO_CORAL to Color(0xFFFCD34D),
    AppThemeStyle.MONET_LAVENDER to Color(0xFFF9A8D4),
    AppThemeStyle.RU_CELADON to Color(0xFF5EEAD4),
    AppThemeStyle.OBSIDIAN_GOLD to Color(0xFFF59E0B),
    AppThemeStyle.EINK_MONO to Color(0xFFCBD5E1),
)

private val budgetOverages = mapOf(
    AppThemeStyle.HYPER_GLASS to Color(0xFFFF8E8E),
    AppThemeStyle.TURBO_CORAL to Color(0xFFFF9494),
    AppThemeStyle.MONET_LAVENDER to Color(0xFFFF8A8A),
    AppThemeStyle.RU_CELADON to Color(0xFFFF8A8A),
    AppThemeStyle.OBSIDIAN_GOLD to Color(0xFFF87171),
    AppThemeStyle.EINK_MONO to Color(0xFFF87171),
)

internal fun budgetCapsuleColors(
    theme: AppThemeStyle, hero: HeroColors, primary: Color, overMonth: Boolean, warning: Boolean,
): BudgetCapsuleColors {
    val container = if (overMonth) Color(0x6B7F1D1D).compositeOver(hero.heroSoft) else hero.heroSoft
    fun readable(color: Color, minimum: Float): Boolean = listOf(hero.start, hero.middle, hero.end).all { backdrop ->
        textContrast(color, container.compositeOver(backdrop)) >= minimum
    }
    val fill = when {
        overMonth -> budgetOverages[theme] ?: Color(0xFFF87171).takeIf { readable(it, 3.2f) } ?: Color(0xFFFF8E8E)
        warning -> budgetWarnings[theme] ?: run {
            val base = lerp(primary, Color.White, .58f)
            if (readable(base, 3.6f)) base else {
                (1..20).asSequence().map { step -> lerp(base, Color.White, step / 20f) }
                    .firstOrNull { readable(it, 3.6f) } ?: Color.White
            }
        }
        else -> hero.heroText.copy(alpha = .92f)
    }
    return BudgetCapsuleColors(
        container = container,
        text = if (overMonth) Color(0xFFFFE4E6) else hero.heroText,
        rail = hero.heroText.copy(alpha = .20f),
        fill = fill,
    )
}

private fun textContrast(first: Color, second: Color): Float {
    val a = first.luminance() + .05f
    val b = second.luminance() + .05f
    return maxOf(a, b) / minOf(a, b)
}

@Immutable
data class ThemePreview(val background: Color, val primary: Color)

private val DefaultTypography = Typography()
private val LedgerTypography = DefaultTypography.copy(
    displaySmall = DefaultTypography.displaySmall.copy(
        fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"
    ),
    titleLarge = DefaultTypography.titleLarge.copy(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = DefaultTypography.titleMedium.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodySmall = DefaultTypography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.1.sp)
)

// ==================== 1. 澎湃琉璃 (Hyper Glass) ====================
internal val HyperGlassLight = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFD6E3F3),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF5F8FD),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE3ECF7),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

private val WallpaperFallbackLight = HyperGlassLight.copy(
    background = Color(0xFFE4ECF6), surface = Color.White, surfaceVariant = Color(0xFFE4EAF3)
)

private val HyperGlassDark = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B2559),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF151E32),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF596B84)
)

// ==================== 2. 宋韵汝窑 (Ru Kiln Celadon) ====================
private val RuCeladonLight = lightColorScheme(
    primary = Color(0xFF236B5B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5EDE6),
    onPrimaryContainer = Color(0xFF113D33),
    secondary = Color(0xFF5B8A72),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFE4EBE6),
    onBackground = Color(0xFF1F2926),
    surface = Color(0xFFFFFEFA),
    onSurface = Color(0xFF1F2926),
    surfaceVariant = Color(0xFFE5E2D9),
    onSurfaceVariant = Color(0xFF52605B),
    outline = Color(0xFFCFD4CE)
)

private val RuCeladonDark = darkColorScheme(
    primary = Color(0xFF6FC2AE),
    onPrimary = Color(0xFF08352B),
    primaryContainer = Color(0xFF1A4F42),
    onPrimaryContainer = Color(0xFFD5EDE6),
    background = Color(0xFF0F1715),
    onBackground = Color(0xFFE6ECE9),
    surface = Color(0xFF182420),
    onSurface = Color(0xFFE6ECE9),
    surfaceVariant = Color(0xFF22312C),
    onSurfaceVariant = Color(0xFF9AB0A8),
    outline = Color(0xFF607B71)
)

// ==================== 3. 暗夜黑金 (Obsidian Gold - AMOLED 纯黑省电) ====================
private val ObsidianGoldDark = darkColorScheme(
    primary = Color(0xFFE5B869),
    onPrimary = Color(0xFF2B1D00),
    primaryContainer = Color(0xFF3F2E0C),
    onPrimaryContainer = Color(0xFFFDE6B6),
    secondary = Color(0xFFD4A373),
    onSecondary = Color(0xFF2A1805),
    background = Color(0xFF000000), // OLED 像素级纯黑关闭发光
    onBackground = Color(0xFFF5F3EF),
    surface = Color(0xFF141417),
    onSurface = Color(0xFFF5F3EF),
    surfaceVariant = Color(0xFF1C1C20),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF66616B)
)

// ==================== 4. 红米燃橙 (Turbo Coral) ====================
private val TurboCoralLight = lightColorScheme(
    primary = Color(0xFFC2410C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = Color(0xFFF97316),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF2E7DB),
    onBackground = Color(0xFF27150C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF27150C),
    surfaceVariant = Color(0xFFF2E4D9),
    onSurfaceVariant = Color(0xFF6B4C3B),
    outline = Color(0xFFEED6C4)
)

private val TurboCoralDark = darkColorScheme(
    primary = Color(0xFFFB923C),
    onPrimary = Color(0xFF4A1800),
    primaryContainer = Color(0xFF7C2D12),
    onPrimaryContainer = Color(0xFFFFEDD5),
    background = Color(0xFF140D09),
    onBackground = Color(0xFFFAEDE6),
    surface = Color(0xFF211610),
    onSurface = Color(0xFFFAEDE6),
    surfaceVariant = Color(0xFF2E2018),
    onSurfaceVariant = Color(0xFFB89E8E),
    outline = Color(0xFF866652)
)

// ==================== 5. 莫奈睡莲 (Monet Lavender) ====================
private val MonetLavenderLight = lightColorScheme(
    primary = Color(0xFFBE185D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCE7F3),
    onPrimaryContainer = Color(0xFF831843),
    secondary = Color(0xFFDB2777),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF3EAF5),
    onBackground = Color(0xFF1E162B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E162B),
    surfaceVariant = Color(0xFFE7E0F5),
    onSurfaceVariant = Color(0xFF5A4E6E),
    outline = Color(0xFFD8D0E8)
)

private val MonetLavenderDark = darkColorScheme(
    primary = Color(0xFFF9A8D4),
    onPrimary = Color(0xFF500724),
    primaryContainer = Color(0xFF831843),
    onPrimaryContainer = Color(0xFFFCE7F3),
    background = Color(0xFF110D1A),
    onBackground = Color(0xFFF3EEFA),
    surface = Color(0xFF1B1528),
    onSurface = Color(0xFFF3EEFA),
    surfaceVariant = Color(0xFF271F38),
    onSurfaceVariant = Color(0xFFA79BBF),
    outline = Color(0xFF74638E)
)

// ==================== 6. 极客水墨 (E-Ink Mono) ====================
private val EinkMonoLight = lightColorScheme(
    primary = Color(0xFF18181B),
    onPrimary = Color(0xFFFAFAFA),
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF52525B),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFE8E8E1),
    onBackground = Color(0xFF18181B),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF18181B),
    surfaceVariant = Color(0xFFDFDFD8),
    onSurfaceVariant = Color(0xFF52525B),
    outline = Color(0xFFD4D4CE)
)

private val EinkMonoDark = darkColorScheme(
    primary = Color(0xFFE4E4E7),
    onPrimary = Color(0xFF18181B),
    primaryContainer = Color(0xFF3F3F46),
    onPrimaryContainer = Color(0xFFFAFAFA),
    background = Color(0xFF09090B),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF18181B),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF27272A),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF676773)
)

@Composable
fun themePreview(style: AppThemeStyle, darkTheme: Boolean): ThemePreview {
    val colors = resolveColorScheme(LocalContext.current, style, darkTheme)
    return ThemePreview(background = colors.background, primary = colors.primary)
}

private fun resolveColorScheme(context: Context, style: AppThemeStyle, dark: Boolean): ColorScheme {
    if (style == AppThemeStyle.DYNAMIC_WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    val colors = when (style) {
        AppThemeStyle.DYNAMIC_WALLPAPER -> if (dark) HyperGlassDark else WallpaperFallbackLight
        AppThemeStyle.HYPER_GLASS -> if (dark) HyperGlassDark else HyperGlassLight
        AppThemeStyle.OBSIDIAN_GOLD -> ObsidianGoldDark
        AppThemeStyle.RU_CELADON -> if (dark) RuCeladonDark else RuCeladonLight
        AppThemeStyle.TURBO_CORAL -> if (dark) TurboCoralDark else TurboCoralLight
        AppThemeStyle.MONET_LAVENDER -> if (dark) MonetLavenderDark else MonetLavenderLight
        AppThemeStyle.EINK_MONO -> if (dark) EinkMonoDark else EinkMonoLight
    }
    return colors.copy(
        secondaryContainer = lerp(colors.primaryContainer, colors.surfaceVariant, 0.24f),
        onSecondaryContainer = colors.onPrimaryContainer,
        surfaceTint = colors.primary,
        surfaceContainerLowest = colors.background,
        surfaceContainerLow = colors.surface,
        surfaceContainer = lerp(colors.surface, colors.surfaceVariant, 0.40f),
        surfaceContainerHigh = lerp(colors.surface, colors.surfaceVariant, 0.62f),
        surfaceContainerHighest = colors.surfaceVariant,
        outlineVariant = lerp(colors.surfaceVariant, colors.outline, 0.68f)
    )
}

@Composable
fun MoreMoneyTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.HYPER_GLASS,
    darkTheme: Boolean = isSystemInDarkTheme(),
    redAsIncome: Boolean = false, // false = 红支绿收(现代记账主流), true = 红收绿支(传统金融习惯)
    themeMotion: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = darkTheme || themeStyle == AppThemeStyle.OBSIDIAN_GOLD
    val colorScheme = resolveColorScheme(LocalContext.current, themeStyle, useDark)
    val redColor = if (useDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    val redBg = if (useDark) Color(0xFF4C0519) else Color(0xFFFFE4E6)
    val greenColor = if (useDark) Color(0xFF34D399) else Color(0xFF059669)
    val greenBg = if (useDark) Color(0xFF064E3B) else Color(0xFFD1FAE5)

    val financeColors = if (redAsIncome) {
        FinanceColors(
            expense = greenColor,
            expenseContainer = greenBg,
            income = redColor,
            incomeContainer = redBg,
            transfer = if (useDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
            warning = Color(0xFFF59E0B),
            budgetDanger = Color(0xFFEF4444)
        )
    } else {
        FinanceColors(
            expense = redColor,
            expenseContainer = redBg,
            income = greenColor,
            incomeContainer = greenBg,
            transfer = if (useDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
            warning = Color(0xFFF59E0B),
            budgetDanger = Color(0xFFEF4444)
        )
    }

    val uiMotion = systemAllowsMotion(true)
    val motion = uiMotion && themeMotion && themeStyle != AppThemeStyle.DYNAMIC_WALLPAPER
    val clock = remember(themeStyle, motion) { mutableFloatStateOf(0f) }
    val hero = remember(themeStyle, colorScheme) { heroColors(themeStyle, colorScheme) }
    val palette = remember(themeStyle, colorScheme) { themeCategoryPalette(themeStyle, colorScheme) }
    CompositionLocalProvider(LocalUiMotion provides uiMotion, LocalFinanceColors provides financeColors, LocalDarkAppearance provides useDark,
        LocalThemeStyle provides themeStyle, LocalHeroColors provides hero, LocalCategoryPalette provides palette,
        LocalThemeMotion provides motion, LocalThemeClock provides clock, LocalRippleConfiguration provides null) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LedgerTypography
        ) {
            CompositionLocalProvider(LocalIndication provides ContentPressIndication, content = content)
        }
    }
}


