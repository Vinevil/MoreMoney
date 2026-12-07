package com.moremoney.app.domain

const val DEFAULT_CURRENCY_SYMBOL = "¥"

internal enum class LedgerCurrency(val symbol: String, val chineseName: String, val englishName: String) {
    CNY(DEFAULT_CURRENCY_SYMBOL, "人民币", "Chinese Yuan"),
    USD("$", "美元", "US Dollar"),
    EUR("€", "欧元", "Euro"),
    HKD("HK$", "港元", "Hong Kong Dollar"),
    GBP("£", "英镑", "British Pound"),
    JPY("JP¥", "日元", "Japanese Yen"),
    TWD("NT$", "新台币", "New Taiwan Dollar"),
    SGD("S$", "新加坡元", "Singapore Dollar"),
    AUD("A$", "澳元", "Australian Dollar"),
    CAD("C$", "加拿大元", "Canadian Dollar"),
    KRW("₩", "韩元", "South Korean Won")
}

internal fun normalizeCurrencySymbol(symbol: String) = symbol.trim().ifEmpty { DEFAULT_CURRENCY_SYMBOL }

internal fun formatLedgerMoney(cents: Long, symbol: String): String {
    val number = Money.format(cents)
    val currency = normalizeCurrencySymbol(symbol)
    return if (cents < 0) "−$currency${number.removePrefix("-")}" else "$currency$number"
}
