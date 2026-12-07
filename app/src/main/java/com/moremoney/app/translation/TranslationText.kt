package com.moremoney.app.translation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.moremoney.app.ui.EffectiveLanguage
import com.moremoney.app.ui.presetUserTranslation
import java.util.Locale

data class TranslationKey(val target: EffectiveLanguage, val source: String)

@Immutable
class TranslationSnapshot(private val results: Map<TranslationKey, String> = emptyMap()) {
    operator fun get(key: TranslationKey): String? = results[key]
}

val LocalTranslations = compositionLocalOf { TranslationSnapshot() }

internal object TranslationText {
    private val englishRun = Regex("\\p{IsLatin}[\\p{M}]*\\p{IsLatin}")
    private val han = Regex("\\p{IsHan}")
    private const val BRANDS = "Shake[ \\t]+Shack|Starbucks|Apple[ \\t]+Pay|Google[ \\t]+Pay|WeChat(?:[ \\t]+Pay)?|iCloud|iPhone|iPad|PayPal|Alipay|Huabei|Jiebei|BoCom"
    private val protectedBrand = Regex(BRANDS, RegexOption.IGNORE_CASE)
    private val latinUnit = Regex(
        """(?<![\p{IsLatin}\p{M}\p{N}])(?:$BRANDS|\p{IsLatin}[\p{IsLatin}\p{M}]*)(?![\p{IsLatin}\p{M}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )
    private val chineseToEnglish = mapOf(
        "花呗" to "Huabei", "借呗" to "Jiebei", "京东白条" to "JD Baitiao", "白条" to "JD Baitiao",
        "零钱通" to "WeChat Mini Fund", "余额宝" to "Yu'e Bao", "招商银行" to "CMB", "招行" to "CMB",
        "工商银行" to "ICBC", "工行" to "ICBC", "建设银行" to "CCB", "建行" to "CCB",
        "农业银行" to "ABC", "农行" to "ABC", "中国银行" to "BOC", "中行" to "BOC",
        "交通银行" to "BoCom", "交行" to "BoCom", "份子钱" to "Cash Gift", "随礼" to "Cash Gift",
        "平账" to "Balance Adjustment", "报销" to "Reimbursement", "生椰拿铁" to "Coconut Latte", "拿铁" to "Latte",
        "副业项目" to "Side Hustle Project",
    )
    private val englishToChinese = buildMap {
        for ((zh, en) in chineseToEnglish) {
            val key = en.lowercase(Locale.ROOT)
            if (!containsKey(key)) put(key, zh)
        }
    }

    fun dictionary(source: String, target: EffectiveLanguage): String? {
        val term = source.trim()
        val translated = when (target) {
            EffectiveLanguage.EN -> chineseToEnglish[term]
            EffectiveLanguage.ZH -> englishToChinese[term.lowercase(Locale.ROOT)]
        } ?: presetUserTranslation(term, target)
        return translated?.let { source.replaceRange(source.indexOf(term), source.indexOf(term) + term.length, it) }
    }

    fun keys(source: String): List<TranslationKey> = EffectiveLanguage.entries.mapNotNull { key(source, it) }

    fun key(source: String, target: EffectiveLanguage): TranslationKey? {
        val hasHan = han.containsMatchIn(source)
        val needsTranslation = when (target) {
            EffectiveLanguage.EN -> hasHan
            EffectiveLanguage.ZH -> englishRun.containsMatchIn(source) &&
                if (hasHan) mixedLatinSegments(source).any() else !protectsLatinOriginal(source)
        }
        return if (needsTranslation && dictionary(source, target) == null) TranslationKey(target, source) else null
    }

    fun protectsLatinOriginal(source: String): Boolean = isProtectedLatin(source.trim())

    private fun isProtectedLatin(word: String): Boolean =
        protectedBrand.matches(word) || (word.length in 2..5 && word.all(Char::isUpperCase))

    fun translate(key: TranslationKey, translateSegment: (String) -> String): String {
        val source = key.source
        if (key.target != EffectiveLanguage.ZH || !han.containsMatchIn(source)) return translateSegment(source)
        return buildString(source.length) {
            var offset = 0
            for (range in mixedLatinSegments(source)) {
                append(source, offset, range.first)
                val segment = source.substring(range)
                val translated = dictionary(segment, key.target) ?: translateSegment(segment)
                // Segments carry no punctuation at their edges. Keep the source separators around them.
                val display = translated.trim().trimEnd('。', '！', '？', '.', '!', '?')
                append(display.ifBlank { segment })
                offset = range.last + 1
            }
            append(source, offset, source.length)
        }
    }

    private fun mixedLatinSegments(source: String): Sequence<IntRange> = sequence {
        var start = -1
        var end = -1
        var hasWord = false
        for (unit in latinUnit.findAll(source)) {
            val word = unit.value
            val letters = word.count(Char::isLetter)
            val isProtected = isProtectedLatin(word)
            if (isProtected || (start >= 0 && source.subSequence(end + 1, unit.range.first).any { it != ' ' && it != '\t' })) {
                if (hasWord) yield(start..end)
                start = -1
                hasWord = false
            }
            if (!isProtected) {
                if (start < 0) start = unit.range.first
                end = unit.range.last
                hasWord = hasWord || letters >= 2
            }
        }
        if (hasWord) yield(start..end)
    }
}
