package com.moremoney.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.moremoney.app.AppLanguage
import com.moremoney.app.data.Category
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.data.presetAppearance
import com.moremoney.app.translation.TranslationKey
import com.moremoney.app.translation.TranslationSnapshot
import com.moremoney.app.translation.TranslationText
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class EffectiveLanguage(val locale: Locale) {
    ZH(Locale.SIMPLIFIED_CHINESE), EN(Locale.US)
}

fun resolveLanguage(selected: AppLanguage, systemLocale: Locale): EffectiveLanguage = when (selected) {
    AppLanguage.ZH -> EffectiveLanguage.ZH
    AppLanguage.EN -> EffectiveLanguage.EN
    AppLanguage.SYSTEM -> if (systemLocale.language.equals("zh", ignoreCase = true)) EffectiveLanguage.ZH else EffectiveLanguage.EN
}

@Immutable
class AppStrings(
    val language: EffectiveLanguage,
    private val translations: TranslationSnapshot = TranslationSnapshot(),
) {
    val english get() = language == EffectiveLanguage.EN
    val locale get() = language.locale

    fun choose(zh: String, en: String): String = if (english) en else zh
    fun text(zh: String): String = if (english) englishUiLabels[zh] ?: presetUserNames[zh] ?: englishErrors[zh] ?: zh else zh
    fun day(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern(choose("M月d日 EEE", "MMM d, EEE"), locale))
    fun month(value: YearMonth): String = value.format(DateTimeFormatter.ofPattern(choose("uuuu 年 M 月", "MMM uuuu"), locale))

    fun ledgerName(ledger: Ledger): String = when {
        ledger.id == LedgerRepository.DEFAULT_LEDGER_ID && ledger.name == "日常账本" -> choose(ledger.name, "Daily Ledger")
        ledger.isDemo && ledger.name == "演示沙盒" -> choose(ledger.name, "Demo Sandbox")
        else -> userName(ledger.name)
    }

    fun categoryName(category: Category): String {
        val preset = category.presetAppearance() ?: return userName(category.name)
        val usesOriginalName = if (category.parentId == null) category.name == preset.name else category.name in preset.children
        return if (usesOriginalName) choose(category.name, englishCategories.getValue(category.name)) else userName(category.name)
    }

    fun userText(source: String): String = translated(source, language)

    fun userName(source: String): String = translated(source, language, capitalizeWords = english)

    fun matchesUserText(source: String, query: String): Boolean {
        val compactQuery = query.filterNot(::wordSeparator)
        fun matches(candidate: String): Boolean = candidate.contains(query, ignoreCase = true) ||
            (compactQuery.isNotEmpty() && candidate.filterNot(::wordSeparator).contains(compactQuery, ignoreCase = true))
        return matches(source) || EffectiveLanguage.entries.any {
            val candidate = translated(source, it)
            candidate != source && matches(candidate)
        }
    }

    private fun translated(source: String, target: EffectiveLanguage, capitalizeWords: Boolean = false): String {
        TranslationText.dictionary(source, target)?.let { return it }
        val cached = translations[TranslationKey(target, source)] ?: return source
        if (target == EffectiveLanguage.ZH && TranslationText.protectsLatinOriginal(source)) return source
        return if (capitalizeWords) nameWord.replace(cached) { match ->
            val word = match.value
            // Preserve acronyms and mixed-case names while capitalizing lowercase words.
            if (word.any(Char::isUpperCase)) word else word.replaceFirstChar { it.titlecase(Locale.ROOT) }
        } else cached
    }
}

private val nameWord = Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N}]*(?:['’][\p{L}\p{M}\p{N}]+)*""")

private fun wordSeparator(char: Char): Boolean = char.isWhitespace() || char in "-‐‑"

val LocalAppStrings = compositionLocalOf { AppStrings(EffectiveLanguage.ZH) }

@Composable
fun tr(zh: String, en: String): String = LocalAppStrings.current.choose(zh, en)

private val englishUiLabels = mapOf(
    "跟随系统" to "System", "浅色" to "Light", "深色" to "Dark",
    "随主题" to "Match Theme", "纯净单色" to "Monochrome", "固定多彩" to "Fixed Colors",
    "每周" to "Weekly", "每月" to "Monthly", "每年" to "Yearly",
    "今天" to "Today", "昨天" to "Yesterday", "前天" to "Two Days Ago", "选日期" to "Choose Date",
    "验证暂不可用，请稍后重试或使用锁屏凭据" to "Verification is temporarily unavailable. Try again or use your screen lock.",
    "请在系统设置中配置生物识别或锁屏凭据" to "Set up biometrics or a screen lock in system settings.",
    "验证未完成，请重试" to "Verification was interrupted. Try again.",
    "暂时无法打开验证，请重试" to "Verification could not start. Try again.",
    "此设备的验证方式不可用，请检查系统锁屏设置" to "Verification is unavailable. Check your screen lock settings.",
    "冬日初雪" to "First Snow", "六角枝晶 · 双层积雪" to "Snowflakes · Snowdrifts",
    "秋日银杏" to "Autumn Ginkgo", "折扇银杏 · 鸭掌双裂" to "Fan-shaped Ginkgo Leaves",
    "春日落樱" to "Cherry Blossoms", "缺口五瓣樱 · 花枝摇曳" to "Five-petal Blossoms · Swaying Branches",
    "宋韵听雨" to "Song Dynasty Rain", "烟雨远山 · 曲水跳珠" to "Misty Peaks · Raindrop Ripples",
    "暗夜流金" to "Midnight Gold", "四角星芒 · OLED 纯黑" to "Four-point Stars · OLED Black",
    "极客松墨" to "Ink Bamboo", "分段竹节 · 水墨飘叶" to "Bamboo Stems · Ink Leaves",
    "壁纸取色" to "Wallpaper Colors", "Material You · 纯净无装饰" to "Material You · No Artwork",
)

private val englishLedgerTerms = mapOf(
    "支出" to "Expense", "收入" to "Income", "转账" to "Transfer", "退款/报销" to "Refund",
    "平账" to "Adjustment", "周期/分期" to "Recurring",
    "现金" to "Cash", "微信" to "WeChat Pay", "支付宝" to "Alipay",
    "储蓄卡" to "Debit Card", "信用账户" to "Credit Account", "预付卡" to "Prepaid Card",
    "微信钱包" to "WeChat Pay", "微信零钱" to "WeChat Pay", "银行卡" to "Bank Card",
    "信用卡" to "Credit Card", "日常账户" to "Daily Account", "默认账户" to "Default Account",
    "日常账本" to "Daily Ledger", "演示沙盒" to "Demo Sandbox",
    "餐饮" to "Dining", "奶茶" to "Milk Tea", "宠物" to "Pets", "健身" to "Fitness",
    "游戏" to "Gaming", "旅行" to "Travel", "汽车" to "Car", "美妆" to "Beauty",
    "育儿" to "Childcare", "红包" to "Gifts", "快递" to "Shipping", "音乐" to "Music",
    "水电" to "Utilities", "房贷" to "Mortgage", "兼职" to "Side Job", "交通" to "Transit",
    "购物" to "Shopping", "生鲜" to "Groceries", "数码" to "Electronics", "电影" to "Movies",
    "居住" to "Housing", "医疗" to "Health", "学习" to "Study", "工资" to "Salary",
    "奖金" to "Bonus", "理财" to "Investing", "其他收入" to "Other Income", "骑行" to "Cycling",
    "游乐" to "Attractions", "摄影" to "Photography", "度假" to "Vacation", "衣物" to "Clothing",
    "银行" to "Bank", "绘画" to "Art", "运动" to "Sports", "甜点" to "Dessert",
    "停车" to "Parking", "聚会" to "Party", "储蓄" to "Savings", "学费" to "Tuition"
)

private val englishCategories = mapOf(
    "餐饮美食" to "Food & Drink", "早餐" to "Breakfast", "正餐" to "Meals", "饮品" to "Drinks",
    "交通出行" to "Transport", "地铁公交" to "Public Transit", "打车" to "Taxi", "自驾" to "Driving",
    "日常购物" to "Shopping", "衣物" to "Clothing", "日用品" to "Household Goods",
    "买菜生鲜" to "Groceries", "数码家电" to "Electronics", "休闲娱乐" to "Entertainment",
    "居住水电" to "Housing & Utilities", "房租" to "Rent", "水电燃气" to "Utilities",
    "医疗健康" to "Health", "学习进修" to "Education", "人情往来" to "Gifts",
    "工资薪水" to "Salary", "奖金补贴" to "Bonuses", "理财收益" to "Investment Income",
    "副业兼职" to "Side Jobs", "其他收入" to "Other Income"
)

private val presetUserNames = englishLedgerTerms + englishCategories
private val chinesePresetUserNames = buildMap {
    for ((zh, en) in presetUserNames) {
        val key = en.lowercase(Locale.ROOT)
        if (!containsKey(key)) put(key, zh)
    }
}

internal fun presetUserTranslation(source: String, target: EffectiveLanguage): String? = when (target) {
    EffectiveLanguage.EN -> presetUserNames[source]
    EffectiveLanguage.ZH -> chinesePresetUserNames[source.lowercase(Locale.ROOT)]
}
