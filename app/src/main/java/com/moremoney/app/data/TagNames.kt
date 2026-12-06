package com.moremoney.app.data

internal fun validTagName(input: String): String {
    val name = input.trim().trimStart('#').trim()
    require(name.length in 1..48 && name.none { it.isISOControl() }) {
        "标签名须为 1 至 48 个字符，不能含控制字符"
    }
    return name
}
