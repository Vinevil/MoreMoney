# 开发整改指令书 v3 (AGENT_FIX_PROMPT_V3) — 有余记账 (MoreMoney) v0.3 全面打磨

> **致接手修改的开发 Agent**：  
> v0.2 的安全加固（零联网门禁、EXIF 剥离、流式 AES-GCM、流式 XML 防护、`BIOMETRIC_STRONG`、白名单异常映射）与极简纯收支模式完成度非常高，请完整保留。  
> 本次 **v0.3** 已由用户最终拍板视觉与交互方案，请严格按 **P0 边界修复 → P1 全站 12 处金额/收支逻辑展示修复 → P2 已定稿视觉升级（无白边 MM 图标、去顶栏眼睛、6 套精绘动/静态氛围主题、分类配色随主题联动与快捷自定义）** 完成修改。

---

## 硬性红线（严禁破坏）

1. **零联网权限**：`debug` 与 `release` 合并 Manifest 仍严禁出现 `INTERNET`、`ACCESS_NETWORK_STATE` 或白名单外权限，`verifyDebugPrivacy` / `verifyReleasePrivacy` 必须全绿。
2. **金额精度不变**：数据库与领域层继续全部使用 `Long` 型“分（Cents）”运算与存储。
3. **无损数据兼容**：不得破坏现有 `moremoney.db` v1 表结构或清空用户已有账单；新增用户偏好统一放入 `AppPreferences` (DataStore)。
4. **版本号递增**：`app/build.gradle.kts` 更新 `versionCode = 3`、`versionName = "0.3.0"`。

---

## P0 · v0.2 复审遗留的 3 个小边界修复

1. **修复已锁屏态切后台恢复可能白屏**
   - **位置**：`app/src/main/java/com/moremoney/app/MainActivity.kt` (`onStop`, 第 135~143 行)
   - **问题**：第 139 行 `if (lockEnabled) ledgerContent.disposeComposition()` 漏了 `requestLayout()`（若用户本就停在锁屏页时退后台，`onPause` 中的 `concealAuthenticatedLedger()` 因 `!authorized` 提前返回，再次切回若窗口未重新测量可能出现短暂白屏）。
   - **修复**：在 `onStop()` 调用 `disposeComposition()` 后补 `ledgerContent.requestLayout()`，并在 `onStart()` 中视情况确保组合视图恢复（`if (lockEnabled) ledgerContent.requestLayout()`）。
2. **修复开启隐私锁时“选小票”丢失未保存草稿**
   - **位置**：`app/src/main/java/com/moremoney/app/ui/QuickEntry.kt` (第 61~85 行) & `MoreMoneyApp.kt` (第 160~174 行)
   - **修复**：将 `QuickEntry` 中的 `expression`、`note`、`tags`、`categoryId`、`date`、`mode` 改为通过 `rememberSaveable` 或 `Activity` 级临时草稿状态保存（仅在主动关闭或入账成功后清空，注意不要持久化到磁盘明文），避免开启隐私锁选完小票解锁回来后金额和备注被清空。
3. **取消创建 `.mmbak` 备份时清理 0 字节占位文件**
   - **位置**：`app/src/main/java/com/moremoney/app/offline/OfflineSettings.kt` (第 119~122 行 & `PasswordDialog` 取消回调)
   - **修复**：`ACTION_CREATE_DOCUMENT` 会先在用户目录建一个 0 字节文件；若用户在随后的 `PasswordDialog` 点「取消」或关闭弹窗，尝试通过 `DocumentsContract.deleteDocument(context.contentResolver, uri)`（`runCatching` 忽略不支持删除的 Provider）清理该空文件。

---

## P1 · 全站 12 处“金额/收支语义展示”逻辑问题修复

以下问题均类似用户反馈的“收支月历无法区分收入还是支出”，请**逐项修复**并统一全站语义规范（始终同步用户的 `LocalFinanceColors` 红支绿收 / 红收绿支偏好）：

| # | 位置（文件与行号） | 现状问题 | 修复要求 |
| :--- | :--- | :--- | :--- |
| **1** | `ui/LedgerScreen.kt`<br>(`CalendarCard`, 第 355~396 行) | **收支月历漏显全部收入，且支出无负号无颜色**：第 372 行仅算 `expenseImpact`（当天只有工资/收入时格子为空）；第 388 行 `MoneyText(amount)` 显示黑色正数（无 `−` 号、无语义色），净退款反显负号，大额数字还易折行。 | 每日分别汇总 `dayIncome = sumOf(incomeImpact)` 和 `dayExpense = sumOf(expenseImpact)`，格内**双行紧凑展示**（不写 `¥`、去 `.00` 尾零、≥1000 保留合理缩写如 `5.8k`/`1.2w` 防折行）：收入用 `finance.income` 色显示 **`+5.8k`**，支出用 `finance.expense` 色显示 **`−43.5`**（净退款用 `finance.transfer` 显示 `退+20`）。卡片右上角加图例 **`● 收入(+)  ● 支出(−)`**；格子底色按收支方向轻柔着色。 |
| **2** | `ui/StatsScreen.kt`<br>(`TrendCard`, 第 460~463 行) | **趋势图点击柱子后的摘要无文字标签、无正负号**：只并排显示两个裸金额 `MoneyText(bin.expense)` 和 `MoneyText(bin.income)`，色弱或水墨主题下无法分辨哪个是收哪个是支。 | 改为带清晰文字与符号的紧凑标签：`支 −¥XX.XX`（`finance.expense`）与 `收 +¥XX.XX`（`finance.income`）；净支出为负时显示 `净退 +¥XX.XX`。 |
| **3** | `ui/Assets.kt`<br>(`RulesManager`, 第 311~318 行) | **周期 / 分期规则无法区分支出还是收入**：写了备注（如“房租”“公积金”）后，标题仅显示备注，金额为默认黑色无 `+/−`，副标题也未标注 `支出`/`收入`。 | 左侧展示对应分类 `CategoryMark`，标题旁加 `[支出]` / `[收入]` 徽标，金额按 `rule.entryType` 用 `finance.expense` (`−¥...`) 或 `finance.income` (`+¥...`)。 |
| **4** | `ui/LedgerScreen.kt`<br>(按日分组头, 第 148~154 行) | **每日汇总只有默认黑色净额**：当天收 100 花 100 时只显示 `¥0.00`；纯收入无 `+` 号无颜色。 | 改为清晰分列当天非零项：**`收 +XX.XX`**（`income` 色）与 **`支 −XX.XX`**（`expense` 色），同时有收支时两项并排展示。 |
| **5** | `ui/LedgerScreen.kt`<br>(`MonthlyCard`, 第 218 行) | **本月结余缺少正负语义提示**：正结余无 `+` 号，支出大于收入（负结余）时与普通文本无区分。 | 正结余加 `+` 前缀，负结余配明显警示/亏损角标（如 `超支` 胶囊或语义色高亮）。 |
| **6** | `ui/StatsScreen.kt`<br>(收支统计卡, 第 184~193 行) | 缺少**「净结余（收入 − 净支出）」**汇总；且当期退款大于支出时，`净支出` 显示 `−¥XX` 易误解。 | 增加第 3 项「结余（收入−净支出）」（带 `+/−`）；净支出 `< 0` 时标题/提示明确写为“净退回”。 |
| **7** | `ui/StatsScreen.kt`<br>(分类排行第 386 行 & 标签汇总第 565~572 行) | 分类排行金额和「标签汇总」的净支出/收入**全为默认黑色、无 `+/−` 号**，与上方统计卡不统一。 | 分类排行按 `incomeMode` 着色并加 `+/−`；标签汇总的「净支出」用 `finance.expense` (`−`)、「收入」用 `finance.income` (`+`)。 |
| **8** | `ui/LedgerScreen.kt` (第 325~351 行) & `StatsScreen.kt` (第 631~645 行) | **退款流水无文字徽标**：退款继承原支出分类（如 `日常购物`），右侧直接 `+¥60.00`，易误认为收入或记错方向。 | 在 `EntryRow`、`EntrySummary`、`StatEntryRow` 中，为 `REFUND` 标题旁加 **`退款`** 小徽标（`TRANSFER` 加 **`转账`**，`ADJUSTMENT` 加 **`平账`**）。 |
| **9** | `ui/Assets.kt`<br>(预算第 107~111 行 & 心愿第 127~130 行) | 预算行 3 个元素缺少 `/` 分隔、百分比和“剩余/超支 ¥XX”（超支仅写“达到预算”）；心愿存钱罐左右两个裸数字无“已存 / 目标”标签和百分比。 | 预算卡显示 `已用 ¥X / 额度 ¥Y · 68%` 及 `剩余 ¥Z`（超支时红字显示 `超支 ¥Z`）；心愿卡显示 `已存 ¥X（32%）` 与 `目标 ¥Y`。 |
| **10** | `ui/Assets.kt`<br>(资产模式第 45、61、196~198 行) | 净资产卡 `总负债` 无语义色；信用卡欠款负数用默认黑字且无“待还”提示；平账预览 `将调整` 正数缺 `+` 号。 | 负债与欠款余额用 `finance.expense` 色并标注“待还”；平账预览显示 `调增 +¥X` / `调减 −¥X`。 |
| **11** | `ui/StatsScreen.kt`<br>(`大额支出 Top 10`, 第 581 行) | **全额退款的订单仍霸占大额 Top 10**：按原始 `amountCents` 排序，未扣除已关联的 `REFUND` 记录。 | 改为按**扣除关联退款后的净支出**排序；全额退款（净支出 ≤ 0）不入榜，部分退款条目注明 `退后净支`。 |
| **12** | `platform/LedgerWidgets.kt` (第 116~120、260~263 行) & `LedgerScreen.kt` (搜索第 68~69、120~123 行) | 4×2 桌面小组件近三笔全写死 `"支出"`/`"收入"`（无分类名，且收入/退款缺 `+` 号）；搜索栏**缺少收支类型筛选**、最低/最高金额对负平账直接比原值、分类下拉未区分 `[支]`/`[收]`。 | 小组件允许显示 `分类名`（若无分类则用 `type.label`），收入/退款金额加 `+` 号（并按颜色区分）；搜索栏新增 `全部 / 支出 / 收入 / 退款` 筛选胶囊、金额区间改用 `abs(entry.amountCents)`、分类下拉给支出/收入加 `[支]`/`[收]` 标注。 |

---

## P2 · 已定稿视觉升级方案（用户全部确认）

### 1. 彻底移除顶栏“圆框眼睛”（选定：**方案 1**）
- **位置**：`app/src/main/java/com/moremoney/app/MoreMoneyApp.kt` (第 279~281 行) & `ui/LedgerScreen.kt` (`MonthlyCard`, 第 217 行)
- **修改要求**：
  - **删除顶栏中的 `OutlinedIconButton(Visibility)`**！顶栏左侧保留 `日常账本 ▾` 紧凑胶囊，右侧仅保留 `? 教程` 胶囊，清爽克制。
  - 将金额显隐入口改为一枚**极轻柔的文字小胶囊**（**不使用眼球图标**）：放在首页 `MonthlyCard`「本月结余」标题右侧，文案为 **`••• 隐藏`** / **`显示金额`**（点击切换 `AppPreferences.HIDDEN`）。
  - **防迷路兜底**：当 `LocalHideMoney.current == true` 且用户切到「图表」或「预算/资产」页时，在页面顶部或「金额已隐藏」提示旁放一个轻巧可点的 **`点此显示金额`** 胶囊；同时在「我的 → 生物识别与防窥」保留 `隐藏金额显示` 开关。

### 2. 无白边自适应应用图标（选定：**方案 D · 琉璃叠峰 MM · 澎湃深海蓝**）
- **现状问题**：当前 `AndroidManifest.xml` 使用 `android:icon="@drawable/ic_moremoney"`（48dp 带透明四角的单圆圈），HyperOS 会自动补白色边框。
- **修改要求**：严格配置 Android 8+ **`<adaptive-icon>`**（`108×108dp` 满铺背景 + `66×66dp` 安全区居中前景 + Android 13 `<monochrome>` 单色层），彻底零白边！
  - 新建 `res/mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml`：
    ```xml
    <?xml version="1.0" encoding="utf-8"?>
    <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
        <background android:drawable="@drawable/ic_launcher_background" />
        <foreground android:drawable="@drawable/ic_launcher_foreground" />
        <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
    </adaptive-icon>
    ```
  - `res/drawable/ic_launcher_background.xml`（`108×108dp` 全幅满铺，无圆角裁切！）：
    - 线性对角渐变（`0,0` → `108,108`）：**`#1E3A8A` → `#0F172A`**（澎湃深海蓝）；
    - 叠一层左上柔光径向渐变（圆心 `30,22`，半径 `72`）：`#4760A5FA` → `#0060A5FA`。
  - `res/drawable/ic_launcher_foreground.xml`（`108×108dp` 画布，图形严格落在中央 `66×66dp` 安全区内）：
    - 后层半透折带 `M`：`M 27,68 L 27,42 C 27,38 31,36 34,39 L 47,52 L 60,39 C 63,36 67,38 67,42 L 67,68`，描边 `#5C60A5FA`（约 36% 透明），`strokeWidth="10"`，`strokeLineCap="round"`，`strokeLineJoin="round"`；
    - 前层高光折带 `M`：`M 39,70 L 39,40 L 54,56 L 69,37 L 69,70`，描边 `#F8FAFC`，`strokeWidth="8.6"`，`strokeLineCap="round"`，`strokeLineJoin="round"`；
    - 右上角增值高光圆点：圆心 `(79, 31)`，半径 `4.6`，填充 `#60A5FA`。
  - `res/drawable/ic_launcher_monochrome.xml`：同上路径（单色 `#FFFFFFFF` / 底层 `#55FFFFFF`），适配 Android 13+ 主题图标。
  - `AndroidManifest.xml` 更新为 `android:icon="@mipmap/ic_launcher"` 与 `android:roundIcon="@mipmap/ic_launcher_round"`（并同步升级锁屏页 Logo 徽标，替换纯文字 `余`）。

### 3. 升级 6 套「精绘自然形态氛围主题」（支持 **动态 / 静态** 自由切换！）

> **核心美学要求（用户特别强调）**：  
> **严禁**用简单圆点、椭圆、斜直线或“同一个图形改色”来敷衍！每套主题必须有**独立、逼真、精致的自然/植物矢量 `Path` 绘画**，包含 **① 专属粒子 ② 卡片边缘立体装饰 ③ 模式胶囊专属徽标** 三位一体。  
> 📐 **精确矢量路径参考**：同目录下已同步最新视觉原型 [prototype/moremoney_v03_design_showcase.html](./prototype/moremoney_v03_design_showcase.html)，可直接参考其中的 `BADGE_SVGS`、`buildHeroEdgeDecor`、`buildListCardCap` 以及 `drawSnowflake` / `drawGinkgo` / `drawSakura` / `drawRaindrop` / `drawStar` / `drawBambooLeaf` 贝塞尔曲线坐标！

- **新增偏好项**：`AppPreferences.THEME_MOTION: Boolean = true`（`动态` / `静态` 分段切换条，放在「我的 → 外观与触感」主题选择器旁）。
  - **动态模式**：轻量 Compose `Canvas` 粒子（10~16 枚，低透明度，分层绘制在背景层与极稀疏前景层，不遮挡数字、不拦截触摸 `pointerInput`）；自动检测系统 `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` 或 `PowerManager.isPowerSaveMode`，低电量/减少动画时自动降级为静态。
  - **静态模式**：停止粒子下落动画（可保留几枚定格的淡雅背景元素），**完整保留所有卡片边缘立体装饰（积雪、银杏落叶、樱花枝、水珠流水、竹枝等）与胶囊徽标！**

- **6 套主题逐一工艺规格**（另保留第 7 套 `Material You 壁纸取色` 为纯净无装饰现代主题）：

| 主题 | 主色调 & 月度主卡渐变 | ① 专属 Canvas 粒子（真实矢量 `Path`） | ② 卡片边缘与背景意境装饰 | ③ 「纯收支/资产」胶囊后专属徽标 |
| :--- | :--- | :--- | :--- | :--- |
| **1. 冬日初雪** *(原澎湃琉璃升级)* | 冰川浅蓝 `#E4ECF6`；主卡 `#1E3A8A → #2563EB → #60A5FA` | **真实六角树枝状晶莹雪花**（6 条主轴 + 内外双层 V 形枝晶分叉 + 中心圆核，缓缓旋转飘落） | 主卡顶部紧贴**圆润蓬松双层柔白积雪坡**（纯白主雪坡 + `#93C5FD` 柔蓝底影，**不要画生硬尖刺三角形**）+ 右下角六角雪花暗纹；日流水卡顶部带轻微柔白雪堆 | **六角枝晶雪花**矢量图标 |
| **2. 秋日银杏** *(原红米燃橙升级)* | 暖杏纸色 `#F2E7DB`；主卡 `#92400E → #C2410C → #E59819` | **植物学真实折扇银杏叶（严禁画成圆底心形/豆形！）**：底部必须是 **~115° 内凹楔形窄叶基** `M(0,15) C(-5.5,6.5 -14.5,0.5 -25.5,-5)`，外弧为**微波形双瓣扇缘**并在正中央带**窄深鸭掌裂口 `(0,-9.2)`**，配 8 条自叶基发散的二叉放射扇脉与细弯叶柄，浅金至琥珀渐变 | 主卡右上与右下角**叠落 2~3 片同款折扇银杏叶**；日流水卡右上沿停落 2 片小银杏叶 | **楔基折扇银杏叶**矢量图标 |
| **3. 春日落樱** *(原莫奈睡莲升级)* | 柔雾粉紫 `#F3EAF5`；主卡 `#831843 → #BE185D → #EC4899` | **完整五瓣樱花（含花瓣顶端 V 形缺口 + 放射花丝金点花蕊）**与**单片缺口樱花瓣**随微风斜飘 | 主卡右上角**探出的纤细樱花枝桠 + 盛开五瓣樱花与花苞**（动态模式极轻微摇曳）；日流水卡右上沿停落 2 片花瓣 | **五瓣缺口樱花**矢量图标 |
| **4. 宋韵听雨** *(原宋韵汝窑升级)* | 宣纸天青 `#E4EBE6`；主卡 `#134E4A → #236B5B → #3E8E7B` | **流线型晶莹高光雨滴**（上端尖细渐隐尾、下端圆润饱满水滴肚 + 白色月牙高光点，微斜 8° 下落，**严禁画乱飘直线！**）落至底部化作**向外扩散消散的双层同心椭圆水波涟漪** | **严禁在卡片顶沿悬挂水滴！** 主卡采用宋画意境：**远山如黛**（平滑过渡至底边的双层青绿远山剪影）+ 底部**双层潺潺曲水波纹** + **三圈同心水纹微澜与跃起的小水珠（大珠小珠落玉盘）** | **高光雨滴 + 同心水纹**矢量图标 |
| **5. 暗夜流金** *(原暗夜黑金升级)* | AMOLED **真纯黑 `#000000`**；主卡 `#2D220A → #17140E → #0B0B0E` | **多尺寸精致四角星芒**（二次贝塞尔内凹星形，缓慢上浮并带呼吸明暗闪烁） | 主卡顶部**香槟流金渐变高光细边** + 右侧淡雅星芒暗纹 | **四角星芒**矢量图标 |
| **6. 极客松墨** *(原极客水墨升级)* | 电纸灰白 `#E8E8E1`；主卡 `#18181B → #27272A → #3F3F46` | **国画尖尾修长墨竹叶**（前窄后尖柳叶形 `Path`，深浅墨色层次）缓慢飘落 | 主卡右侧**留白分段水墨竹竿 + 微弧竹节横棱 + 细旁枝 + 传统国画「个/介」字形尖尾竹叶簇** | **双竹叶**矢量图标 |

*(兼容性提醒：`AppThemeStyle` 枚举名请尽量保留或做好 `AppPreferences` 历史值兼容映射，防止老用户升级后主题设置丢失！同时月度主卡改为深色饱和渐变后，内部文字统一使用高对比度 `heroText` 与半透明 `heroSoft` 子卡容器，确保 WCAG 对比度清晰易读。)*

### 4. 分类图标颜色随主题联动 + 快捷新增自定义分类 / 标签
- **现状根因**：`data/CategoryPresets.kt` (第 13~32 行) 写死了固定 `colorHex`（如餐饮 `#966047`），`ui/CategoryVisuals.kt` (第 69~76 行) 直接渲染而不随主题变色；`StatsScreen.kt` (第 302~306 行) 饼图色板也硬编码了固定色。
- **配色联动改造**：
  - 在 `MoreMoneyThemes.kt` 中为**每套主题**定义 `categoryPalette: List<Color>`（7 个与该主题高度和谐的同色系/邻近色阶），通过 `CompositionLocal` 暴露；
  - 在 `AppPreferences` 中新增 `categoryColorMode`（默认 **`HARMONIZED` 跟随主题和谐色**；可选 `MONOCHROME` 纯净单色主调、`CUSTOM_MULTI` 固定多彩色）；
  - `CategoryMark` 与 `StatsScreen` 饼图/排行条默认按 `categoryPalette` 渲染（对于历史 v0.2 已写入数据库的预设 `colorHex`，若其值等于 `preset.colorHex` 则视为“未手动改色”，**自动跟随当前主题色板**；只有用户手动选过自定义颜色的分类才固定保留！）。
- **快捷新增与管理改造**：
  - **记账面板 `QuickEntry.kt` (第 318~352 行)**：
    - 一级分类网格末尾直接放一个虚线边框 **`+ 自定义`** 格子，点击原地弹出新建分类弹窗，创建后**自动选中该新分类**；
    - 二级子分类横滑行末放 **`+ 子分类`** 胶囊，可快速给当前一级分类添加子项。
  - **可视化图标库 & 颜色圆点选择器**（替换 `Assets.kt` 第 294~298 行让用户手敲 `#RRGGBB` 的简陋输入框）：
    - 内置 **30+ 精选 Material Rounded 矢量图标网格**（覆盖餐饮/奶茶/宠物/健身/游戏/旅行/汽车/美妆/育儿/红包/快递/音乐/水电/房贷/兼职等）+ 可选手动输入自定义 Emoji；
    - 配色改为**圆点色板**（首项为 **`✨ 随主题自动`**，后接 8~10 个精选色点，保留可选折叠高级 `#RRGGBB` 输入）；
  - **支持删除自定义分类**（`CategoryManager` 内加删除确认弹窗，因外键已设 `onDelete = ForeignKey.SET_NULL`，删除前提示“已关联的账单会保留并变为未分类”）。
  - **改善 `#标签` 新增体验**：在 `QuickEntry` 点击 `# 标签` 后，增加显眼的 `输入新标签名 + [添加]` 胶囊交互，并在「我的 → 账本与帮助」提供标签重命名/清理入口。

---

## 最终验收与构建检查清单（完成后请逐项汇报）

- [ ] `.\gradlew.bat :app:testDebugUnitTest` 全部通过（补充收支月历双色汇总、Top 10 扣除退款净支出、主题色板跟随与预设 `colorHex` 兼容、搜索 `abs` 金额与类型筛选等单元测试）。
- [ ] `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy` 全部通过（零 `INTERNET` / `ACCESS_NETWORK_STATE`）。
- [ ] `.\gradlew.bat :app:assembleDebug :app:assembleRelease` 均成功构建，汇报最新 APK 体积与 `versionName = 0.3.0`。
- [ ] 核对 4 项用户重点体验：
  1. 桌面图标已为 `<adaptive-icon>`（`琉璃叠峰 MM · 澎湃深海蓝`），红米 HyperOS 桌面零白边；
  2. 顶栏无眼睛图标，月度主卡内有柔和 `••• 隐藏` 胶囊，图表/预算页隐藏态可一键恢复；
  3. 6 套主题各有独立精绘矢量粒子 + 卡片边缘装饰（积雪/银杏叶/樱花枝/悬垂水珠流水/流金边/水墨竹竿竹叶）+ 胶囊徽标，且支持 **动态 / 静态** 自由切换；
  4. 切换主题时预设分类图标颜色与统计饼图同步变色，记账页可直接点 **`+ 自定义`** 选图标新建分类；收支月历及其余 11 处金额展示均可一眼分辨收入（`+`）与支出（`−`）。
