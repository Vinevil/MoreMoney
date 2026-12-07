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
    private val englishRun = Regex("[A-Za-z]{2,}")
    private val han = Regex("\\p{IsHan}")
    private val chineseToEnglish = mapOf(
        "花呗" to "Huabei", "借呗" to "Jiebei", "京东白条" to "JD Baitiao", "白条" to "JD Baitiao",
        "零钱通" to "WeChat Mini Fund", "余额宝" to "Yu'e Bao", "招商银行" to "CMB", "招行" to "CMB",
        "工商银行" to "ICBC", "工行" to "ICBC", "建设银行" to "CCB", "建行" to "CCB",
        "农业银行" to "ABC", "农行" to "ABC", "中国银行" to "BOC", "中行" to "BOC",
        "交通银行" to "BoCom", "交行" to "BoCom", "份子钱" to "Cash Gift", "随礼" to "Cash Gift",
        "平账" to "Balance Adjustment", "报销" to "Reimbursement", "生椰拿铁" to "Coconut Latte",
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

    fun opposite(source: String): EffectiveLanguage? = when {
        han.containsMatchIn(source) -> EffectiveLanguage.EN
        englishRun.containsMatchIn(source) -> EffectiveLanguage.ZH
        else -> null
    }

    fun key(source: String, target: EffectiveLanguage): TranslationKey? =
        if (opposite(source) == target && dictionary(source, target) == null) TranslationKey(target, source) else null
}
