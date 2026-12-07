package com.moremoney.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Category as CategoryIcon
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.*
import com.moremoney.app.ui.theme.LocalCategoryPalette
import com.moremoney.app.ui.theme.LocalDarkAppearance

enum class CategoryColorMode(val label: String) {
    HARMONIZED("随主题"), MONOCHROME("纯净单色"), CUSTOM_MULTI("固定多彩")
}

val LocalCategoryColorMode = staticCompositionLocalOf { CategoryColorMode.HARMONIZED }

internal data class CategoryIconOption(val key: String, val label: String, val vector: ImageVector)
internal val categoryIcons by lazy {
    listOf(
        CategoryIconOption("dining", "餐饮", Icons.Rounded.Restaurant),
        CategoryIconOption("tea", "奶茶", Icons.Rounded.LocalCafe),
        CategoryIconOption("pet", "宠物", Icons.Rounded.Pets),
        CategoryIconOption("fitness", "健身", Icons.Rounded.FitnessCenter),
        CategoryIconOption("game", "游戏", Icons.Rounded.SportsEsports),
        CategoryIconOption("travel", "旅行", Icons.Rounded.Flight),
        CategoryIconOption("car", "汽车", Icons.Rounded.DirectionsCar),
        CategoryIconOption("beauty", "美妆", Icons.Rounded.Brush),
        CategoryIconOption("child", "育儿", Icons.Rounded.ChildCare),
        CategoryIconOption("gift", "红包", Icons.Rounded.Redeem),
        CategoryIconOption("parcel", "快递", Icons.Rounded.LocalShipping),
        CategoryIconOption("music", "音乐", Icons.Rounded.MusicNote),
        CategoryIconOption("utility", "水电", Icons.Rounded.Bolt),
        CategoryIconOption("mortgage", "房贷", Icons.Rounded.House),
        CategoryIconOption("sidework", "兼职", Icons.Rounded.Lightbulb),
        CategoryIconOption("transit", "交通", Icons.Rounded.DirectionsSubway),
        CategoryIconOption("shopping", "购物", Icons.Rounded.ShoppingBag),
        CategoryIconOption("grocery", "生鲜", Icons.Rounded.LocalFlorist),
        CategoryIconOption("devices", "数码", Icons.Rounded.Devices),
        CategoryIconOption("leisure", "电影", Icons.Rounded.Movie),
        CategoryIconOption("home", "居住", Icons.Rounded.Home),
        CategoryIconOption("health", "医疗", Icons.Rounded.MedicalServices),
        CategoryIconOption("study", "学习", Icons.AutoMirrored.Rounded.MenuBook),
        CategoryIconOption("salary", "工资", Icons.Rounded.Work),
        CategoryIconOption("bonus", "奖金", Icons.Rounded.EmojiEvents),
        CategoryIconOption("investment", "理财", Icons.AutoMirrored.Rounded.TrendingUp),
        CategoryIconOption("other_income", "其他收入", Icons.Rounded.AddCircle),
        CategoryIconOption("bike", "骑行", Icons.AutoMirrored.Rounded.DirectionsBike),
        CategoryIconOption("park", "游乐", Icons.Rounded.Attractions),
        CategoryIconOption("camera", "摄影", Icons.Rounded.CameraAlt),
        CategoryIconOption("holiday", "度假", Icons.Rounded.BeachAccess),
        CategoryIconOption("clothes", "衣物", Icons.Rounded.Checkroom),
        CategoryIconOption("bank", "银行", Icons.Rounded.AccountBalance),
        CategoryIconOption("art", "绘画", Icons.Rounded.Palette),
        CategoryIconOption("sport", "运动", Icons.Rounded.SportsBasketball),
        CategoryIconOption("cake", "甜点", Icons.Rounded.Cake),
        CategoryIconOption("parking", "停车", Icons.Rounded.LocalParking),
        CategoryIconOption("party", "聚会", Icons.Rounded.Celebration),
        CategoryIconOption("savings", "储蓄", Icons.Rounded.Savings),
        CategoryIconOption("school", "学费", Icons.Rounded.School)
    )
}
private val byIconKey by lazy { categoryIcons.associateBy { it.key } }

internal val customSwatches = listOf(
    "#2563EB", "#0E7490", "#087B65", "#60803A", "#A66114",
    "#AD5539", "#AD4168", "#8853A3", "#595C99", "#596576"
)

internal fun hexColor(hex: String): Color = Color(0xFF000000 or hex.removePrefix("#").toLong(16))

internal fun resolveCategoryColor(category: Category?, mode: CategoryColorMode, palette: List<Color>, primary: Color): Color {
    if (category == null) return primary
    category.explicitColorHex()?.let { return hexColor(it) }
    val index = category.paletteIndex()
    return when (mode) {
        CategoryColorMode.HARMONIZED -> if (palette.isEmpty()) primary else palette[Math.floorMod(index, palette.size)]
        CategoryColorMode.MONOCHROME -> primary
        CategoryColorMode.CUSTOM_MULTI -> hexColor(category.presetAppearance()?.colorHex ?: customSwatches[Math.floorMod(index, customSwatches.size)])
    }
}

@Composable
internal fun categoryAccent(category: Category?): Color =
    resolveCategoryColor(category, LocalCategoryColorMode.current, LocalCategoryPalette.current, MaterialTheme.colorScheme.primary)

@Composable
fun CategoryMark(
    category: Category?,
    fallback: ImageVector = Icons.Rounded.CategoryIcon,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val colors = MaterialTheme.colorScheme
    val accent = categoryAccent(category)
    val dark = LocalDarkAppearance.current
    val background = lerp(colors.surface, accent, if (dark) .24f else .12f)
    val lumA = accent.luminance()
    val lumB = background.luminance()
    val contrast = (maxOf(lumA, lumB) + .05f) / (minOf(lumA, lumB) + .05f)
    val ink = if (contrast >= 3f) accent else lerp(accent, colors.onSurface, .50f)
    val glyph = category?.glyph().orEmpty()
    Box(
        modifier.size(size).background(background, RoundedCornerShape(12.dp)).clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        if (glyph.isNotBlank() && !glyph.startsWith("material:")) {
            Text(glyph, Modifier.padding(horizontal = 2.dp), color = ink,
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Clip)
        } else {
            Icon(byIconKey[glyph.removePrefix("material:")]?.vector ?: fallback, null, Modifier.size(size * .52f), tint = ink)
        }
    }
}
