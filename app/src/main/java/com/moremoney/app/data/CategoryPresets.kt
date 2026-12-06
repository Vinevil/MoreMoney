package com.moremoney.app.data

internal data class CategoryPreset(
    val name: String,
    val key: String,
    val colorHex: String,
    val legacyIcon: String,
    val children: List<String> = emptyList()
) {
    val icon: String get() = "material:$key"
}

private val expensePresets = listOf(
    CategoryPreset("餐饮美食", "dining", "#966047", "🍜", listOf("早餐", "正餐", "饮品")),
    CategoryPreset("交通出行", "transit", "#506C8A", "🚇", listOf("地铁公交", "打车", "自驾")),
    CategoryPreset("日常购物", "shopping", "#7B6381", "🛍", listOf("衣物", "日用品")),
    CategoryPreset("买菜生鲜", "grocery", "#54775D", "🍓"),
    CategoryPreset("数码家电", "devices", "#597487", "📱"),
    CategoryPreset("休闲娱乐", "leisure", "#755D91", "🎬"),
    CategoryPreset("居住水电", "home", "#897042", "⌂", listOf("房租", "水电燃气")),
    CategoryPreset("医疗健康", "health", "#9C596A", "✚"),
    CategoryPreset("学习进修", "study", "#677554", "📚"),
    CategoryPreset("人情往来", "gift", "#9A635B", "🧧")
)

private val incomePresets = listOf(
    CategoryPreset("工资薪水", "salary", "#557A72", "💼"),
    CategoryPreset("奖金补贴", "bonus", "#887346", "🏆"),
    CategoryPreset("理财收益", "investment", "#606E89", "↗"),
    CategoryPreset("副业兼职", "sidework", "#8F6B56", "💡"),
    CategoryPreset("其他收入", "other_income", "#67757B", "＋")
)

internal val presetsByType = mapOf(EntryType.EXPENSE to expensePresets, EntryType.INCOME to incomePresets)

// v0.1 used emoji and v0.2 used material keys. Keep a preset's identity when its
// glyph is edited, and distinguish custom categories using the same material icon.
internal fun Category.presetAppearance(): CategoryPreset? {
    if (icon.startsWith("custom/")) return null
    val options = presetsByType[type].orEmpty()
    if (icon.startsWith("preset/")) return options.find { it.key == icon.substringAfter('/').substringBefore('/') }
    if (icon.startsWith("material:")) return options.find { it.icon == icon }
    return options.firstOrNull { preset ->
        (icon == preset.legacyIcon || colorHex.equals(preset.colorHex, true)) &&
            ((parentId == null && name == preset.name) || (parentId != null && name in preset.children))
    }
}

/**
 * v1 has no preset flag. Fresh v0.1/0.2 books inserted every preset (including
 * children) before user categories. Backup restore inserted parents first.
 * Recover those two layouts only when their type, hierarchy and surviving glyphs
 * corroborate them. A later custom row can then safely reuse a preset's exact name,
 * emoji and color. This is a display projection; reading never rewrites old rows.
 */
internal fun withCategoryOrigins(rows: List<Category>): List<Category> {
    if (rows.isEmpty() || rows.all { it.icon.startsWith("custom/") || it.icon.startsWith("preset/") }) return rows
    val order = rows.sortedBy { it.id }
    val parents = presetsByType.flatMap { (type, presets) -> presets.map { type to it } }
    val flat = parents.flatMap { (type, preset) -> List(1 + preset.children.size) { type to preset } }
    val candidates = mutableListOf<List<Pair<Category, CategoryPreset>>>()
    if (order.size >= flat.size && flat.indices.all { order[it].type == flat[it].first }) {
        candidates += flat.indices.map { order[it] to flat[it].second }
    }
    val roots = order.filter { it.parentId == null }
    if (roots.size >= parents.size && parents.indices.all { roots[it].type == parents[it].first }) {
        val grouped = order.filter { it.parentId != null }.groupBy { it.parentId }
        val sorted = parents.indices.flatMap { index ->
            val root = roots[index]
            val preset = parents[index].second
            listOf(root to preset) + grouped[root.id].orEmpty().take(preset.children.size).map { it to preset }
        }
        if (sorted.size == flat.size) candidates += sorted
    }
    fun agreement(layout: List<Pair<Category, CategoryPreset>>) = layout.count { (c, p) ->
        c.presetAppearance() == p || c.icon == p.legacyIcon && c.name in (p.children + p.name)
    }
    val layout = candidates.filter { set -> set.none { (row, _) -> row.icon.startsWith("custom/") } }
        .maxByOrNull(::agreement)?.takeIf { agreement(it) >= flat.size * 4 / 5 }
    val origins = layout?.associate { (c, p) -> c.id to p }
    return rows.map { value ->
        if (value.icon.startsWith("preset/") || value.icon.startsWith("custom/")) return@map value
        val preset = if (origins != null) origins[value.id] else value.presetAppearance()
        if (preset == null) value.copy(icon = "custom/${value.icon}")
        else value.copy(
            icon = "preset/${preset.key}/" + (if (value.icon == preset.legacyIcon) preset.icon else value.icon),
            colorHex = value.colorHex.takeUnless { it.equals(preset.colorHex, true) }.orEmpty()
        )
    }
}

internal fun Category.glyph(): String = when {
    icon.startsWith("preset/") -> icon.substringAfter('/').substringAfter('/')
    icon.startsWith("custom/") -> icon.removePrefix("custom/")
    else -> presetAppearance()?.takeIf { it.legacyIcon == icon }?.icon ?: icon
}

internal fun Category.withGlyph(value: String): String =
    presetAppearance()?.let { "preset/${it.key}/$value" } ?: "custom/$value"

private val rgbHex = Regex("#[0-9A-Fa-f]{6}")
internal fun Category.explicitColorHex(): String? = colorHex.takeIf {
    rgbHex.matches(it) &&
        (icon.startsWith("preset/") || !it.equals(presetAppearance()?.colorHex, ignoreCase = true))
}

internal fun Category.paletteIndex(): Int {
    val preset = presetAppearance()
    return if (preset != null) presetsByType[type].orEmpty().indexOf(preset) else name.hashCode()
}

internal suspend fun seedCategories(dao: LedgerDao, ledgerId: Long) {
    for ((type, presets) in presetsByType) {
        presets.forEachIndexed { index, preset ->
            val parent = dao.insertCategory(
                Category(
                    ledgerId = ledgerId, name = preset.name, type = type, icon = "preset/${preset.key}/${preset.icon}",
                    sortOrder = index
                )
            )
            preset.children.forEachIndexed { childIndex, name ->
                dao.insertCategory(
                    Category(
                        ledgerId = ledgerId, name = name, type = type, parentId = parent,
                        icon = "preset/${preset.key}/${preset.icon}", sortOrder = childIndex
                    )
                )
            }
        }
    }
    linkCategoryPresets(dao, requireNotNull(dao.readBook(ledgerId)))
}

internal suspend fun linkCategoryPresets(dao: LedgerDao, book: BookData) {
    val transportAccount = book.accounts.firstOrNull {
        it.type == AccountType.PREPAID && ("交通" in it.name || "地铁" in it.name)
    } ?: book.accounts.firstOrNull { it.type == AccountType.ALIPAY } ?: return
    book.categories.filter { it.name in setOf("交通出行", "地铁公交") && it.defaultAccountId == null }.forEach {
        dao.updateCategory(it.copy(defaultAccountId = transportAccount.id))
    }
}
