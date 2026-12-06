# 开发整改与升级指令书 v4 (AGENT_FIX_PROMPT_V4) — 有余记账 (MoreMoney) v0.4.0

> **致接手修改的开发 Agent**：  
> `v0.3.2`（`versionCode = 5`）已通过完整代码审查、50 项单元测试及零联网隐私门禁验收。安全与隐私底座（零网络权限、EXIF 剥离、流式 AES-GCM 备份、双重 XXE 防护、退后台销毁合成、纯内存 `LedgerEditSession`、三层个人账本越权保护）请完整保留。  
> 本次 **v0.4.0** 整合了 **v0.3.2 复审发现的 4 处细节修复** 与 **用户提出的 6 项视觉/交互新需求**。请逐项实现、补齐单元测试，并打包输出与 `0.2.0~0.3.2` 同签名的可覆盖安装 APK。

---

## 硬性红线（严禁破坏）

1. **零联网权限门禁**：`debug` 与 `release` 合并后的 `AndroidManifest.xml` 严禁出现 `INTERNET`、`ACCESS_NETWORK_STATE` 或白名单外权限；`:app:verifyDebugPrivacy` 与 `:app:verifyReleasePrivacy` 必须全绿；**严禁引入任何联网翻译 SDK 或在线资源拉取**。
2. **金额精度与无损数据兼容**：
   - 数据库与领域层继续全部使用 `Long` 型“分（Cents）”运算与存储。
   - 严禁破坏现有 `moremoney.db` Room v1 表结构或清空用户已有账单。
   - **中英文切换严禁篡改数据库已存字段**（账本名、分类名、账户名、标签、备注均保持原样，内置默认项仅做展示层映射）。
   - 新增用户偏好项统一放入 `AppPreferences`（DataStore）。
3. **同签名可覆盖安装**：`app/build.gradle.kts` 升级至 `versionCode = 6`、`versionName = "0.4.0"`，使用与 `0.2.0~0.3.2` **完全相同的签名证书**（SHA-256 指纹：`aa5a3dbed662c4d1eaa7d96a0d7f39bc7be603a29298fc8005268e9bb791bb62`）签名并输出 `app/build/outputs/install/MoreMoney-0.4.0-install.apk`。

---

## P0 · 视觉氛围精修与日历卡顶边对齐

### 1. 「冬日初雪」白色卡片顶沿积雪不明显修复 + 日历卡顶边对齐
> 对应用户需求 #1 + v0.3.2 审查项 #1

- **根因定位**：
  - `design-tokens/MoreMoneyThemes.kt`（`HyperGlassLight`，第 145~152 行）中 `surface = Color(0xFFFFFFFF)` 为纯白，而 `design-tokens/ThemeArtwork.kt`（`ListCardCap`，第 77、394~397 行）在白色卡片内部绘制纯白 `Shapes.snowList`（`chalk = Color.White`），白底画白雪对比度接近 1:1，仅剩 1.2px 浅蓝边；
  - `app/src/main/java/com/moremoney/app/ui/LedgerScreen.kt`（`CalendarCard`，第 410~411 行）将 `ListCardCap` 放在带 `16.dp` 统一内边距的 `InfoCard`（`UiComponents.kt` 第 164~176 行）内部，导致积雪/落叶被下推并左右各缩进 `16.dp`，未贴合卡片上边缘。
- **修改要求**：
  1. **修复 `CalendarCard` 顶边贴合**（`ui/LedgerScreen.kt` 第 404~462 行）：
     - 参考按日明细卡（`LedgerScreen.kt` 第 148~155 行），改为无外层 padding 的 `Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = cardBorder(), shadowElevation = if (LocalDarkAppearance.current) 0.dp else 1.5.dp)` 包裹 `Column`；
     - `ListCardCap` 直接紧贴 `Column` 顶部全宽绘制；下方月历内容再套 `Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp))`。
  2. **重绘 `HYPER_GLASS` 的 `ListCardCap` 冰蓝衬底与三层积雪檐**（`design-tokens/ThemeArtwork.kt` 第 75~77、389~398 行 & `LedgerScreen.kt` 第 154 行）：
     - 将 `ListCardCap` 高度由 `10.dp` 提升至 `18.dp`（仅在有顶边装饰的季节主题渲染，非装饰主题不占多余空白或保持紧凑）。
     - 在浅色模式白色卡片顶部先铺一层柔和**冰川天光渐隐衬底**（高度约 `20.dp`：`Brush.verticalGradient(0f to Color(0xFFD0E3FA), 0.62f to Color(0xFFEBF3FC), 1f to Color.Transparent)`；深色模式可用 `Color(0xFF233B66).copy(alpha = 0.50f)` 渐隐），给纯白积雪提供清晰的冷调背衬。
     - 将零散断续的 `snowList` 升级为从 `y = 0` 满铺左右边缘（`0..360`）的**连续起伏双层厚积雪檐**：
       - **底层冰蓝体积阴影带**：在白雪下沿向下偏移 `2.2dp` 绘制 `#60A5FA`（alpha `0.42f`）柔和阴影坡，并沿雪坡下缘描 `1.dp` `#93C5FD` 冰晶水线，使白雪在浅色卡片上投出清晰立体边界；
       - **主层纯白蓬松雪冠**：填充 `#FFFFFF`（alpha `0.98f`）；
       - **右上角点缀 1~2 枚微缩六角冰晶暗纹**（浅色用 `#3B82F6` alpha `0.32f`，深色用 `#DBEAFE` alpha `0.32f`），与月度主卡呼应。
  3. **增强浅色背景飘雪辨识度**（`design-tokens/ThemeArtwork.kt` 第 232~234 行）：
     - 浅色模式下背景飘落雪花由偏淡的 `#8EACD1` 调整为更清晰的冰晶蓝 `#4B7BEC`（配合适度透明度约 `0.62f`），保证在 `#E4ECF6` 背景上能清晰辨认六角枝晶结构，同时不干扰数字与正文阅读。

### 2. 「宋韵听雨」水滴涟漪真实感重绘
> 对应用户需求 #2

- **根因定位**：`design-tokens/ThemeArtwork.kt`（第 108~110、169~170、250~256、347~353 行）直接使用 `drawOval` 绘制封闭等宽椭圆环（2~3 个闭合几何线圈套叠），观感偏像机械靶环而非真实水面波纹。
- **修改要求（参照宋代水图与真实流体光学）**：
  - **废除闭合 `drawOval` 线圈**，封装统一的 `private fun DrawScope.waterRipple(cx: Float, cy: Float, rx: Float, progress: Float, light: Boolean, alpha: Float)`，并同步应用于 `ThemeAtmosphere`（动态/静态水面）、`HeroArtwork`（月度主卡水波）与 `ThemeBadge`（胶囊及主题选择器微缩徽标）：
    1. **非线性物理扩散**：动态涟漪半径与衰减改用阻尼缓出 `val ease = 1f - (1f - progress) * (1f - progress)`（初触水快、向外扩散渐缓渐薄）；外波先起、内次生波延迟起步（例如 `(progress - 0.18f).coerceAtLeast(0f) / 0.82f`），消除内外圈机械同步缩放感。
    2. **透视水窝微光晕染**：在波纹区域先经纵向压扁变换 `scale(1f, 0.27f, Offset(cx, cy))` 绘制极淡径向水光环（中心微暗、波脊微亮、外缘透明的 `Brush.radialGradient`），体现水面凹陷与折射层次。
    3. **前亮后虚、左右断口的月牙弧波脊（核心特征）**：不再画 360° 闭合椭圆，改用多段 `drawArc`（`StrokeCap.Round`）：
       - **近景迎光主波唇**（下方前弧 `startAngle = 18f, sweepAngle = 144f`）：描边较实（`1.3f..1.7f`）、高光更亮；
       - **远景背光残弧**（上方两段断续细弧 `200f..252f` 与 `288f..340f`，在左右两端 `0°/180°` 及正后方留出自然呼吸缺口）：描边减细至 `0.55f..0.85f`，透明度降至前弧的 `0.42×`；
       - 外侧可配一圈更淡的尾波细弧（仅画前侧 `32f..148f`）。
    4. **初落水「跳珠」水冠细节**：在雨滴刚触水阶段（`progress in 0f..0.36f`）以及 `HeroArtwork` 静态主涟漪中心，绘制一颗向上轻跃回落的微水珠（抛物线高度 `y = cy - sin(progress / 0.36f * PI) * 6.5f`）与极细微 V 形水花托，还原「曲水跳珠」意境。

---

## P1 · 核心交互与设置新功能

### 3. 顶部年月 / 周期栏支持点击直达任意年份与月份
> 对应用户需求 #3

- **根因定位**：`ui/LedgerScreen.kt`（第 96~105 行）、`ui/Assets.kt`（第 96~100 行）、`ui/StatsScreen.kt`（第 174~185 行）中间的日期文字均不可点击，查看跨年历史账单只能连续点击左右箭头。
- **修改要求**：
  1. **新建通用 `YearMonthPickerDialog` 组件**（放在 `ui/UiComponents.kt` 或独立 `ui/DatePickers.kt`）：
     - **顶部年份快速切换栏**：`[ ‹ ]  2026 年 ▾  [ › ]`；点击年份文字可展开**年份宫格 / 横向快选条**（范围自动覆盖「账本最早流水年份 − 1」至「当年 + 2」，且至少覆盖近 10 年，支持一键点选任意年份）。
     - **中部 4 列 × 3 行月份宫格**（中文 `1月`..`12月` / 英文 `Jan`..`Dec`）：圆角胶囊按钮，最小触控高度 `48.dp`；当前选中年月用 `primary` 高亮，今天所在年月带细描边或小圆点标记；**点击任意月份即刻选中并关闭弹窗**。
     - **底部操作栏**：左侧提供 **「回到本月 / This Month」** 快捷按钮（当前非本月时一键归位），右侧为「取消 / Cancel」。
  2. **三处时间栏全部接入点击直达**：
     - **首页 `LedgerScreen.kt`（第 96~105 行）**：将 `${month.year} 年 ${month.monthValue} 月` 改为可点击胶囊区域，文字后加轻巧下拉指示 `▾`（如 `2026 年 12 月 ▾`，`Role.Button`，`heightIn(min = 48.dp)`），点击弹出 `YearMonthPickerDialog`。
     - **预算页 `Assets.kt`（第 96~100 行）**：信封预算月份条中间文字同样改为 `2026 年 12 月 ▾` 可点击，复用 `YearMonthPickerDialog`。
     - **图表页 `StatsScreen.kt`（第 174~185 行）**：中间周期文字加 `▾` 可点击——`Period.MONTH` 弹 `YearMonthPickerDialog`；`Period.YEAR` 弹年份选择宫格；`Period.WEEK` 弹 `DateDialog` 选择任意日期所在周。

### 4. 「我的」新增中英文语言切换
> 对应用户需求 #4

- **核心设计原则**：
  - **100% 离线本机字典，零网络请求**；
  - **原地即时切换**：`MainActivity` 继承 `FragmentActivity`（第 36 行），切换语言时**不要重建 Activity**，避免开启本地隐私锁时触发 `onStop` 强制重锁或丢失 `LedgerEditSession` 草稿；
  - **绝不改写数据库已存文本**：仅在展示层按当前语言映射未改名的内置默认项（`id == DEFAULT_LEDGER_ID && name == "日常账本"` → `"Daily Ledger"`；演示沙盒 → `"Demo Sandbox"`；通过 `Category.presetAppearance()?.key` 映射内置一级分类与未改名的预设二级分类英文名；未改名的内置初始账户名可选映射）；用户自定义或改名后的账本名、分类名、标签与备注一律原样展示。
- **修改要求**：
  1. **偏好存储**（`app/src/main/java/com/moremoney/app/AppPreferences.kt`）：
     - 新增 `enum class AppLanguage { SYSTEM, ZH, EN }`（与同一文件中的 `Appearance` 保持对称，三项标签：`跟随系统 / System`、`中文`、`English`）；
     - 新增 DataStore key `LANGUAGE = stringPreferencesKey("language")` 与 `AppSettings.language: AppLanguage = AppLanguage.SYSTEM`（**默认「跟随系统」**：中文手机自动呈中文，英文/非中文系统手机开箱即呈英文）。
     - 提供纯函数语言解析逻辑（例如 `resolveLanguage(selected: AppLanguage, systemLocale: Locale): EffectiveLanguage`）：`ZH` 强制中文、`EN` 强制英文、`SYSTEM` 按系统首选 `Locale.language.equals("zh", ignoreCase = true)` 解析为中文，其余系统语言解析为英文。
  2. **双语文案体系**：
     - 建立类型安全的 `AppStrings` 与 `LocalAppStrings`（`staticCompositionLocalOf`），在 `MainActivity.kt`（第 70~108 行）根据 `LocalConfiguration.current`（读取系统首选 `Locale`）与 `selected.language` 实时解析出当前生效语言并注入根部，完整覆盖所有 Compose 页面文案：顶栏、底栏、首页月卡/日历/搜索/空状态、记账键盘/模式/提示、图表页全部卡片、资产与预算页、我的设置页、账本管理、分类编辑器、标签管理、离线导入导出备份弹窗、新手引导 `Welcome`、帮助中心 `HelpDrawer`、6+1 主题名与副标题、`FriendlyError` 白名单错误映射、日期星期格式（`M月d日 EEE` vs `MMM d, EEE`）、月历紧凑金额单位（中文 `5.8k / 1.2w` vs 英文 `5.8k / 12k`）。
     - 同步补齐 `app/src/main/res/values-en/strings.xml` 与 `app/src/main/res/values-en/platform.xml`。
     - 在 `PlatformWidgets`（`LedgerWidgets.kt`）、`LocalReminders`、`PlatformPrivacy.authenticate` 中按解析后的生效语言适配系统上下文：当为 `AppLanguage.SYSTEM` 时直接使用跟随系统的 `context`（或 `resources.configuration.locales[0]`）；当手动指定 `ZH` / `EN` 时通过 `context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })` 强制读取对应中/英文系统通知、生物识别弹窗与桌面小组件文案（确保「我的」手动切语言后，即使与手机系统语言不同，小组件和提醒也同步一致）；切换语言或监听 `ACTION_LOCALE_CHANGED` / 前台恢复时触发 `PlatformWidgets.refreshFrom(...)` 立即刷新桌面小组件。
  3. **设置入口**（`ui/GuideSettings.kt` `SettingsScreen` 的「外观与触感」卡片内）：
     - 在「明暗外观」上方或紧邻处新增 **「界面语言 / Language」** 三段式分段选择器（**`跟随系统` | `中文` | `English`**，与下方「明暗外观：`跟随系统 | 浅色 | 深色`」风格对称统一），点选后全站立即原地切换生效。

### 5. 支持切换是否显示应用内图标的文字注释
> 对应用户需求 #5（注：包括底部导航栏「账本」「图表」「预算/资产」「我的」以及右上角「教程」）

- **修改要求**：
  1. **偏好存储与设置开关**：
     - `AppPreferences.kt` 新增 `SHOW_ICON_LABELS = booleanPreferencesKey("show_icon_labels")` 与 `AppSettings.showIconLabels: Boolean = true`（默认开启，兼顾新用户上手）。
     - 在 `SettingsScreen`（「外观与触感」卡片内）新增 `SettingSwitch`：**「显示图标文字注释」 / "Show Icon Labels"**（副标题说明：显示底部导航与顶栏「教程」等图标旁的文字标签，关闭后仅保留纯图标极简模式）。
     - 通过 `LocalShowIconLabels`（`staticCompositionLocalOf { true }`）下发。
  2. **受控组件适配与无障碍语义兜底（关键）**：
     - **底部导航栏 `NavButton`**（`MoreMoneyApp.kt` 第 314~330、544~557 行）：
       - `showIconLabels == true`：保持现有「图标 + 底部文字」布局；
       - `showIconLabels == false`：隐藏 `Text(label)`，将 `Icon`（`22.dp`）在胶囊内垂直居中（激活态胶囊 `padding(horizontal = 14.dp, vertical = 7.dp)`，底栏更纤巧）；
       - **必须补齐无障碍语义**：当前第 551 行 `Icon(target.icon, contentDescription = null)` 依赖下方文字提供语义；隐藏文字时**必须设置 `contentDescription = label`**（并建议配合 Material 3 `TooltipBox` 支持长按显示名称提示），避免读屏软件与 UI 测试失去节点描述。
     - **顶栏右上角「教程」按钮**（`MoreMoneyApp.kt` 第 279~284 行）：
       - `showIconLabels == true`：保持 `[ ? 教程 ]` 胶囊按钮；
       - `showIconLabels == false`：切换为 `48.dp` 圆形 `FilledTonalIconButton`（仅展示 `HelpOutline` 图标，`contentDescription` 设为「教程与帮助 / Tutorial & Help」）。
  3. **作用边界**：仅隐藏导航/工具栏级图标注释，**切勿隐藏**记账面板分类名、账单明细分类名或顶栏左侧当前账本名称。

### 6. 右上方放大镜「搜索」点击激活态与展开动画强化
> 对应用户需求 #6

- **根因定位**（`ui/LedgerScreen.kt` 第 107、123~139 行）：
  1. 搜索按钮始终是静态 `FilledTonalIconButton`，`search == true` 与 `false` 外观完全相同；
  2. 搜索面板 `if (search) item { InfoCard { ... } }` 位于第 123 行（隔着 `MonthlyCard` 和 `按日明细 | 收支月历` 切换条），点击右上角放大镜时手指附近毫无反馈，卡片却在半屏外突兀闪现。
- **修改要求**：
  1. **搜索按钮高区分度双态视觉 + 弹性微动效**：
     - 定义 `val hasActiveFilter = query.isNotBlank() || selectedType != null || selectedCategory != null || selectedAccount != null || minimum.isNotBlank() || maximum.isNotBlank()`。
     - 结合 `animateColorAsState(tween(200))` 与 `animateFloatAsState(spring(dampingRatio = Spring.DampingRatioMediumBouncy))`：
       - **未激活态（`!search && !hasActiveFilter`）**：与左侧月份条一致的 `colors.surface` 背景 + `cardBorder()` 描边，`Icons.Outlined.Search`（`colors.onSurface`）；
       - **展开激活态（`search == true`）**：平滑过渡为实心高亮 **`colors.primary`** 背景 + **`colors.onPrimary`** 前景 + 外圈柔和主色描边，点击瞬间触发轻快缩放回弹，图标通过 `AnimatedContent`（旋转 + 淡入淡出）切换为带收起语义的图标（如 `Icons.Rounded.SearchOff` 或 `Icons.Rounded.Close`）；
       - **收起但仍有筛选条件生效时（`!search && hasActiveFilter`）**：按钮保持 `colors.primaryContainer` 高亮并在右上角绘制一枚醒目的 `finance.expense` / `colors.primary` 状态小圆点，提示当前流水处于过滤状态。
  2. **搜索面板上移 + 顺滑展开收起动画**：
     - 将搜索面板**上移至顶部 `[月份条 + 搜索按钮]` 正下方**（位于 `MonthlyCard` 之上），点击放大镜后直接在按钮下方推开；
     - 使用 `AnimatedVisibility(visible = search, enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(), exit = shrinkVertically() + fadeOut())` 包裹搜索 `InfoCard`；
     - 当 `hasActiveFilter == true` 时，在搜索卡片内显示一键 **「清空筛选 / Clear Filters」** 按钮，快速恢复全部流水。

---

## P2 · v0.3.2 代码审查遗留细节修复

1. **禁止同名账本 & 切换账本弹窗消歧**（`data/LedgerRepository.kt` 第 39~46 行 & `MoreMoneyApp.kt` 第 442~451 行）：
   - `createLedger` 与 `renamePersonalLedger` 增加重名校验（`trim()` 后不得与现有任何账本同名，否则抛出白名单 `IllegalArgumentException("已存在同名账本")` 并接入 `FriendlyError` 双语映射）；
   - 左上角「切换账本」弹窗（`switchBooks`）复用 `LedgerManager` 的同名 `（#id）` 兜底消歧（兼容历史可能已存在的重名数据），并为每行补充简短副标题（`默认账本` / `演示沙盒` / `x 笔流水`）。
2. **首页历史月份预算超支展示对称**（`ui/LedgerScreen.kt` 第 272~275 行）：
   - 当 `budget != null && expense > budget` 时，不再将非当月的「预算剩余」通过 `coerceAtLeast(0)` 截断显示为 `¥0.00`，改为与资产页（`Assets.kt` 第 125~127 行）一致地明确展示 **`超支 ¥...`**（语义警示色高亮）。
3. **表单按钮与主题设置提示细节统一**：
   - `MoreMoneyApp.kt`（第 468~476 行）「新建账本」弹窗对齐「重命名账本」体验：输入为空或超长时禁用确认按钮，并显示字数/错误辅助说明；`LedgerManager.kt`（第 62~72、119 行）操作按钮与取消按钮风格与全站通用弹窗 `FormDialog`（`Assets.kt` 第 384~390 行）对齐；
   - `ui/GuideSettings.kt`（第 305~312 行）：选中「暗夜流金」时在「明暗外观」下方提示“暗夜流金固定使用 OLED 纯黑深色外观”（或禁用浅色选项）；选中「壁纸取色」时在「氛围效果」下方提示“壁纸取色为纯净无装饰主题”。

---

## 测试与打包交付清单

1. **新增 / 更新单元测试**：
   - `PersonalLedgerManagerTest`：覆盖新建/重命名同名账本拦截（含与「日常账本」重名及前后空格归一化）。
   - 年月选择器与多语言测试：覆盖跨年跳转与回到本月逻辑边界；覆盖 `AppLanguage` 语言解析（`SYSTEM` 在 `zh-CN` / `en-US` / 其他语言下正确回落，手动 `ZH`/`EN` 优先于系统）；校验 `AppStrings` 中英文键值无遗漏、预设分类与默认账本展示层映射不污染原始数据库实体字段。
   - `ThemeArtworkTest`：确认初雪与宋韵听雨重绘后主题配置、暗色对比度及动/静态降级逻辑无退化。
2. **必须执行并通过以下命令**：
   - `.\gradlew.bat :app:testDebugUnitTest`
   - `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy`
   - `.\gradlew.bat :app:assembleRelease` 并使用原 `debug.keystore` 对齐签名生成 **`app/build/outputs/install/MoreMoney-0.4.0-install.apk`**。
3. **交付校验**：
   - 使用 `aapt2 dump badging` 确认 `package='com.moremoney.app'`、`versionCode='6'`、`versionName='0.4.0'`；
   - 使用 `apksigner verify --verbose --print-certs` 确认校验通过且 Signer #1 证书 SHA-256 仍为 `aa5a3dbed662c4d1eaa7d96a0d7f39bc7be603a29298fc8005268e9bb791bb62`；
   - 附上变更摘要、测试通过统计及 APK 路径。
