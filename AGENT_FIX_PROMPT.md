# 开发整改指令书 (AGENT_FIX_PROMPT) — 有余记账 (MoreMoney) v0.2 优化

> **致接手修改的开发 Agent**：  
> 代码已完成首轮安全审查与红米真机体验评审。整体**零联网隐私架构、Manifest 自动校验与 AES-GCM 备份加密实现非常扎实**，请完整保留。  
> 本次迭代请严格按以下 **3 大模块（P0 安全加固 → P1 默认极简纯收支模式 → P2 UI 精美度与边界重做）** 完成整改，并在全部修改后通过文末验收清单。

---

## 硬性红线（修改过程中严禁破坏）

1. **物理零联网**：`debug` 与 `release` 合并 Manifest 中仍不得出现 `INTERNET`、`ACCESS_NETWORK_STATE` 或任何白名单外权限，`verifyDebugPrivacy` / `verifyReleasePrivacy` 必须持续通过。
2. **金额精度不变**：数据库与领域层继续全部使用 `Long` 型“分（Cents）”运算与存储，严禁引入浮点金额。
3. **无损数据兼容**：**不要破坏已有 `moremoney.db` v1 表结构或清空用户现有账单**；如需新增用户偏好项，统一写入 `AppPreferences` (DataStore)。

---

## P0 · 安全与隐私细节加固

### 1. 小票图片剥离 EXIF 隐私元数据并压缩
- **位置**：`app/src/main/java/com/moremoney/app/offline/OfflineData.kt` (`storeReceiptStream`, 第 259~275 行)
- **现状问题**：当前直接将用户选择的小票原图字节流拷贝入库，若为用户用红米相机拍摄的照片，会完整保留 **GPS 经纬度、设备型号、拍摄时间** 等 EXIF 隐私信息，并随 `.mmbak` 备份打包。
- **修改要求**：
  - 导入小票（通过 Photo Picker）时，使用 `BitmapFactory` 按 `inSampleSize` 安全解码（限制最大边 ≤ `1440px`、像素总数 ≤ 4800 万，并读取/处理 `ExifInterface` 旋转方向，如不想引入额外库至少保证正确缩放），再通过 `Bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)` **重编码写入** `noBackupFilesDir/receipts/{uuid}`，彻底剥离所有 EXIF/GPS/XMP 元数据并减小存储占用。
  - 注意：从 `.mmbak` 恢复小票时也要校验图片有效性，同时防止重复重编码导致画质严重劣化（或校验/剥离 EXIF 后落盘）。

### 2. 提升 Android 11+ 生物识别强度（避免 2D 人脸弱解锁）
- **位置**：`app/src/main/java/com/moremoney/app/platform/PlatformPrivacy.kt` (第 19~20 行)
- **现状问题**：固定使用 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`，在红米非 3D 结构光机型上允许 2D 前置人脸解锁账本。
- **修改要求**：
  - `Build.VERSION.SDK_INT >= 30` 时改用 `BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL`（优先屏下指纹 + 系统锁屏凭据兜底）。
  - `API 26..29` 保持 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` 以兼容旧系统 AndroidX Biometric 限制。

### 3. 修复锁屏覆盖层可能被业务弹窗穿透的隐患
- **位置**：`app/src/main/java/com/moremoney/app/MainActivity.kt` (第 70~116 行)
- **现状问题**：开启隐私锁后，当应用切回后台再恢复（`locked == true`），`MoreMoneyApp` 仍停留在组合树中，仅靠 `Dialog` 遮挡。如果异步操作（例如 `OfflineSettings.kt` 第 222~228 行的结果 `AlertDialog`）在锁屏期间触发，新弹出的 `AlertDialog` 窗口可能覆盖在锁屏 `Dialog` 之上导致信息泄露。
- **修改要求**：
  - 当 `settings != null && locked` 时，**直接渲染全屏锁屏界面（不组合 `MoreMoneyApp`，或确保 `MoreMoneyApp` 内所有弹窗/Sheet/敏感节点不挂载且无障碍树不可读）**；
  - 若需保留切后台前的浏览 Tab/输入状态，可通过 `rememberSaveable` / `ViewModel` 保存非敏感导航状态；同时确保用户按下「解锁账本」期间如果切走取消（未收到 `BiometricPrompt` 回调），`onResume`/`onStart` 不会导致 `authenticating` 永久卡死在 `true`。

### 4. 加固 XLSX XML 解析器安全配置并降低内存峰值
- **位置**：`app/src/main/java/com/moremoney/app/offline/WorkbookReader.kt` (第 57~69 行)
- **现状问题**：仅依赖大小写敏感的子串检查 `"<!DOCTYPE" !in xml && "<!ENTITY" !in xml`，未显式关闭 `SAXParserFactory` 外部实体特性；且一次性将最高 32MB XML 全部解码为 `String`（内存占用翻倍，低内存红米机存在 OOM 风险）。
- **修改要求**：
  - 在 `SAXParserFactory` 上尽最大可能显式禁用外部实体与 DTD 特性（Android Expat 兼容性差异可通过 `runCatching` 逐项设置 `http://apache.org/xml/features/disallow-doctype-decl`、`http://xml.org/sax/features/external-general-entities`、`http://xml.org/sax/features/external-parameter-entities`、`http://xml.org/sax/features/validation`），并将 `DOCTYPE`/`ENTITY` 检查改为忽略大小写；
  - 改为直接用 `InputSource(InputStreamReader(ByteArrayInputStream(bytes), charset))` 流式喂给 SAX 解析器，避免同时持有 32MB `ByteArray` 与 64MB `String`。

### 5. 备份恢复清理、异常脱敏与依赖/构建加固
- **恢复后立即清理孤儿小票**：`OfflineData.kt` (`restoreBackup`, 第 178~204 行) 在数据库恢复事务 `committed = true` 后，立即清理不再被任何账本引用的旧小票文件（不要滞留 24 小时）。
- **大备份流式解密（防 OOM）**：`BackupCrypto.kt` (`decrypt`, 第 46~61 行) 评估改为基于 `temp` 文件 + `CipherInputStream`（注意 GCM 必须等 `doFinal()` / 完整读完验签通过后才能提交数据库，验签失败立即删除临时解密文件并报错），避免 40MB 密文 + 40MB 明文同时驻留堆内存。
- **友好中文错误映射**：检查 `MoreMoneyApp.kt` (第 111、121、356 行)、`Assets.kt` (第 248、304、337 行)、`QuickEntry.kt` (第 115、189 行)，禁止将 `SQLiteConstraintException` 等原始英文 `localizedMessage`（暴露表名/字段名）直接弹窗给用户；统一封装 `friendlyError(Throwable): String`（例如唯一索引冲突映射为“名称已存在，请更换名称”）。
- **口令输入关闭联想**：`OfflineSettings.kt` (`PasswordDialog`, 第 269 行) 将 `KeyboardOptions` 补充 `autoCorrectEnabled = false`。
- **升级旧依赖与补齐 ProGuard**：`app/build.gradle.kts` 将 `androidx.work:work-runtime-ktx` 从 `2.7.1` 升级至最新稳定版（如 `2.9.1` 或 `2.10.x`，需注意确认仍不引入被禁止的权限！）；为 `release` 添加 `proguard-rules.pro` 并验证 `assembleRelease` 混淆后 `RecurringPostingWorker`、Room、Hilt、Glance 正常工作。

---

## P1 · 产品逻辑优化：默认「极简纯收支模式」+ 可选「资产账户模式」

### 背景痛点
用户真实场景是**“只想清楚记录每天/每月花了多少、赚了多少、花在哪儿”**，且资金经常在**多张银行卡 ↔ 微信零钱通 ↔ 其他银行卡**之间互转。  
当前版本在首次引导第 2 步（`GuideSettings.kt` 第 61~77 行）**没有任何说明就强行弹出 4 个“初始余额（元）”输入框**，并在主流程中强绑定账户余额、转账与净资产，导致用户困惑且记账心智负担极高。

### 具体改造方案（零破坏底层 Schema）

1. **新增偏好开关 `trackAccounts: Boolean = false`**
   - **位置**：`app/src/main/java/com/moremoney/app/AppPreferences.kt`
   - **默认值**：`false`（即**默认启用「极简纯收支模式」**）。
   - **底层兼容策略**：**保持 Room 数据库 `accounts` 表和 `entry.accountId` 外键不变！** 在极简模式下，内部默认挂到账本的默认账户（`日常账户` 或 `默认账户` / 首个账户，初始余额 `0`），用户随时在「我的」里开启或关闭「资产与余额追踪」开关，**历史账单 100% 完整保留，无需数据迁移**。

2. **重做首次启动引导（`GuideSettings.kt` -> `Welcome`）**
   - **Step 1（隐私承诺）**：保留「0 网络权限 · 0 账号注册 · 本机私有存储」承诺卡片，视觉更精致（见 P2）。
   - **Step 2（外观与记账模式二选一）**：
     - 展示带色板预览的主题选择器 + 红绿收支配色切换；
     - **移除直接弹出的 4 个“初始余额”输入框！** 替换为清晰的**「选择记账方式」**二选一卡片（带通俗解释）：
       - **卡片 A（默认选中 · 推荐）：极简纯收支模式**  
         副标题：“只记花了多少、赚了多少。银行卡转零钱通、卡间互转**不用记**，也不用填余额，最省心。”
       - **卡片 B（进阶可选）：资产与余额模式**  
         副标题：“同时统计微信、支付宝、银行卡分别剩多少钱与信用卡负债，需维护卡间转账和平账。”
     - **只有当用户主动点选「资产与余额模式」时**，才展开勾选常用账户和初始余额（默认留空为 0，并注明“可随时在资产页修改或平账”）。

3. **极简纯收支模式（`trackAccounts == false`）下的全站界面适配**
   - **底部导航 Tab 3**：文案从 `资产` 动态改为 **`预算`**（图标可用 `Savings` / `PieChartOutline` / `AccountBalanceWallet`），点进去**只展示「信封预算」和「心愿存钱罐」**，彻底隐藏「净资产卡片」与「资金账户/余额/平账」列表（页尾可放一个轻柔折叠提示卡：“需要统计各银行卡与零钱余额？可前往「我的」开启资产模式”）。
   - **记账面板（`QuickEntry.kt`）**：
     - 顶栏账目类型**隐藏 `转账`**，仅保留 `支出`、`收入`、`退款/报销`、`周期/分期`；
     - 隐藏强制性的“账户选择下拉”与“初始余额”概念（或将其弱化为可选的「支付方式」标签，不影响任何余额数字）。
   - **流水条目（`EntryRow`）与搜索筛选（`LedgerScreen.kt`）**：
     - 极简模式下流水副标题不强行显示“微信零钱”等默认账户名（除非用户开启了资产模式），让每条账单更干净；搜索面板隐藏“所有账户”下拉。
   - **离线账单导入（`OfflineSettings.kt` -> `ImportDialog`）**：
     - 极简模式下导入微信/支付宝 CSV/XLSX 时，自动静默入账到默认账户（**不再弹窗逼用户选“入账账户”**），并在导入结果提示中清楚说明：**“已自动跳过零钱通转入/转出、卡间互转等不计收支的流水。”**
   - **设置页（`GuideSettings.kt` -> `SettingsScreen`）**：
     - 新增显眼的「记账模式」卡片，带 `追踪账户与余额` 开关（附通俗说明：“开启后显示微信/支付宝/银行卡余额、净资产、转账与平账功能；关闭后专注纯收支，历史数据不丢失”）。
     - 极简模式下隐藏「信用卡账单与还款提醒」开关（避免无账户时误导）。
   - **帮助中心（`GuideSettings.kt` -> `HelpDrawer`）**：
     - 新增一篇置顶通俗问答：**《为什么默认不用填银行卡余额？钱在卡和零钱通之间互转要记吗？》**，用大白话讲透「纯收支」与「资产余额」的区别。

---

## P2 · UI 视觉精修：彻底解决“不够精美、无区分度、边界不清”

请对照 `prototype/moremoney_ui_studio.html` 的通透卡片层次与 Xiaomi HyperOS 美学，执行以下 **7 项系统性 UI 改造**：

### 1. 拉开“页面底色 ↔ 卡片表面 ↔ 嵌套区块”三层对比度
- **位置**：`design-tokens/MoreMoneyThemes.kt` & `app/src/main/java/com/moremoney/app/ui/UiComponents.kt`
- **浅色主题背景微调**（解决 `#F6F8FC` 与 `#FFFFFF` 在红米 OLED 屏上几乎看不出区别的问题）：
  - `HyperGlassLight.background`：`#F6F8FC` → **`#EDF1F7`**，`surfaceVariant` → **`#E4EAF3`**，`outline` → **`#CBD5E1`**
  - `RuCeladonLight.background`：`#F7F6F1` → **`#EFEDE6`**，`surfaceVariant` → **`#E5E2D9`**
  - `TurboCoralLight.background`：`#FFF9F5` → **`#F8EFE8`**，`surfaceVariant` → **`#F2E4D9`**
  - `MonetLavenderLight.background`：`#FAF8FF` → **`#F1ECFA`**，`surfaceVariant` → **`#E7E0F5`**
  - `EinkMonoLight.background`：`#F4F4F0` → **`#E9E9E3`**，`surfaceVariant` → **`#DFDFD8`**
  - 深色主题保持原有低亮舒适度，但确保 `outline` 描边在深色和 `ObsidianGold`（`#000000` 纯黑底 + `#141417` 卡片）上清晰可见。
- **统一 `InfoCard` 边界规范**（`UiComponents.kt` 第 101~110 行）：
  - **所有顶层卡片**必须同时具备：**`border = BorderStroke(1.dp, colors.outline.copy(alpha = if (isDark) 0.55f else 0.50f))`** + **`shadowElevation = if (isDark) 0.dp else 1.5.dp`** + 圆角 `20.dp`。
  - **严禁“白底卡片套白底卡片”！** 新增 `InnerPanel` / `NestedCard`（使用 `surfaceVariant.copy(alpha = 0.65f)` 底色 + `14.dp` 圆角 + `0.5.dp` 描边），修复：
    - `StatsScreen.kt` (第 504~528 行) `Top 10` 内嵌 `EntryRow` 无边界问题 → 改为列表项 + `HorizontalDivider(color = outline.copy(alpha = 0.35f))`；
    - `Assets.kt` (第 290~293 行) `Sheet` 内嵌套 `InfoCard` 白套白问题 → 改用 `InnerPanel`；
    - `OfflineSettings.kt` (第 123 行) 移除突兀的单独 `OutlinedCard`，统一改用新版 `InfoCard`，让「我的」页面所有卡片视觉完全一致！

### 2. 建立严格的“四级按钮与可点击行”规范（全面替换裸 `TextButton`）
**禁止再把核心功能入口、卡片操作项和列表菜单写成光秃秃的纯文字 `TextButton`！** 按交互权重统一替换为：
1. **主操作（唯一突出）**：`Button`（实心 `primary` 底色 + 全圆角或 `14.dp` 圆角 + 最小高度 `48.dp`）。
2. **次级操作（清晰可点）**：`FilledTonalButton`（浅色 `primaryContainer` / `secondaryContainer` 胶囊底色，如「+ 添加预算」「+ 添加心愿」「余额平账」「更新进度」「调整」「+ 记一笔」「查看流水」「试记一笔」）。
3. **辅助/切换操作**：`OutlinedButton` 或带 `1.dp` 描边的圆角分段切换条（如月份切换、按日明细 / 收支月历 **SegmentedButton** 双段滑块、账本切换胶囊）。
4. **设置页 / 弹窗菜单行（HyperOS 风格 `ActionRow` 组件）**：
   - 在 `UiComponents.kt` 新增通用组件 `ActionRow(icon, title, subtitle?, trailingText?, tint?, onClick)`：左侧带圆角浅色图标底盒（`36.dp`）、中间主标题（加粗）+ 可选副标题、右侧 `Icons.AutoMirrored.Outlined.KeyboardArrowRight` 箭头，行间用缩进 `HorizontalDivider` 分隔，点击带水波纹反馈。
   - **全量替换以下位置的纯 `TextButton`**：
     - `OfflineSettings.kt` (第 133~143 行)：导入账单、创建加密备份、恢复加密备份、导出 CSV；
     - `GuideSettings.kt` (第 212~214 行)：分类管理、周期/分期规则、教程与演示沙盒；
     - `MoreMoneyApp.kt` (第 389~404 行)：账单详情 Sheet 里的「查看小票 / 编辑 / 复制 / 关联退款 / 删除（红色警示底/字）」；
     - `MoreMoneyApp.kt` (第 369~371 行)：切换账本 Sheet 列表（带当前选中对勾 ✓）。

### 3. 打造首页视觉焦点（`LedgerScreen.kt` & `MoreMoneyApp.kt`）
- **顶栏**（`MoreMoneyApp.kt` 第 213~230 行）：账本切换按钮改为**左对齐紧凑胶囊**（`Surface` + `surfaceVariant` 浅底 + 细描边 + 下拉箭头 `▾`），不要再用撑满居中对齐的 `TextButton`。右侧「显隐金额」与「? 教程」采用统一的圆角描边/Tonal 图标按钮（建议给帮助按钮加上短文字 `? 教程` 胶囊或清晰高亮底色，新手一眼可见）。
- **月度总览主卡 `MonthlyCard`**（`LedgerScreen.kt` 第 134~176 行）：
  - 使用**精致微渐变背景**（如浅色模式以 `primary` 柔和渐变或 `surface` 顶部主色微光边框，配 `24.dp` 大圆角 + `3.dp` 阴影 + 细描边），与下方普通白色流水卡形成强烈主次区分；
  - 支出/收入双子卡各自带 `1.dp` 同色系柔和描边（如 `expense.copy(alpha = 0.22f)`）；
  - 预算进度条旁用独立圆角徽章突出显示**「今日还可花 ¥XX」**，进度条高度增至 `8.dp` 且设圆角端帽（`StrokeCap.Round`）；未设置预算时用清晰的 `FilledTonalButton` / 虚线提示条引导设置。
- **流水卡片 `EntryRow`**（`LedgerScreen.kt` 第 179~238 行）：
  - **推荐按日成组打包**：同一天的多笔账单包在**同一张带描边的 `20.dp` 白色大卡片**内，内部用细 `HorizontalDivider` 分隔（比每笔单独散落白块更像 HyperOS / 钱迹 / 余粮的精致账本感！），日期头（`12月6日 周日` + 当日净收支）清晰置于卡片顶部或上方；
  - 修复 `MoreMoneyApp.kt` 第 388 行：账单详情弹窗顶部改用静态只读摘要卡（**不要**复用带死 `SwipeToDismissBox` 和无响应 `...` 图标的 `EntryRow`）。
- **底部悬浮胶囊导航栏**（`MoreMoneyApp.kt` 第 247~265 行）：
  - 增加 `1.dp` 描边（`outline.copy(alpha = 0.5f)`）与 `8.dp` 阴影；
  - 居中 `+` 按钮增加微阴影与主色光环层次，选中 Tab 的 `primaryContainer` 胶囊背景与未选中态对比鲜明；
  - 为 `LazyColumn` 增加充足底部内边距，确保滚动到最后一条不被悬浮栏贴死。

### 4. 重做主题选择器为“可视化双色预览卡片”（`GuideSettings.kt`）
- 替换 `ThemeOptions`（第 141~155 行）的纯文字 `FilterChip`：
  - 2 列网格，每个主题是一张 `16.dp` 圆角卡片：左侧是**双层圆形色卡**（外圈为该主题实际 `background` 色，内圈为实际 `primary` 主色，外加 1dp 边框），右侧显示**主题名称（加粗）+ 副标题**（`theme.subtitle`，单行省略）；
  - 选中态显示 `2.dp` 主色粗边框 + 右上角 ✓ 小徽章。

### 5. 统一分类图标风格与单行网格排版（`CategoryPresets.kt` & `QuickEntry.kt`）
- **位置**：`app/src/main/java/com/moremoney/app/data/CategoryPresets.kt` (第 5~21 行)
- 消除彩色 Emoji 与黑白字符（`⌂ ✚ ↗ ＋`）混搭的割裂感：**统一全部改用 Material Rounded 矢量图标**（工程已引入 `material-icons-extended`！）或统一风格的高颜值图标映射表，并为每个预设一级分类分配专属低饱和莫兰迪色（`colorHex`），渲染在 `40.dp` 圆角柔彩底盒里（同时向下兼容用户自定义输入的 Emoji 文本）。
- **分类网格**（`QuickEntry.kt` 第 248~268 行）：
  - 每个分类块加 `1.dp` 选中态 `primary` 描边与未选中态极淡描边；
  - 分类名称统一设置 `maxLines = 1, overflow = TextOverflow.Ellipsis`（4~5 列在大字号下不挤压换行）。

### 6. 重做算式记账键盘分区（`QuickEntry.kt` 第 331~375 行）
- 将孤立飘在键盘上方的 `×` 和 `÷`（第 346~349 行）整合进规范的**紧凑键盘矩阵**（例如标准 4 列 × 5 行，或 4 列并把 `× ÷` 规整为顶部工具运算符行，带统一键帽高度与圆角）；
- **三色清晰分层**（每个键帽带 `1.dp` 细描边与明确按压水波纹）：
  - **数字键 (`0-9`, `.`)**：`surface` 亮底 + `outline` 细描边；
  - **运算符/功能键 (`+ − × ÷ ⌫ 清空`)**：`surfaceVariant` 或 `primaryContainer.copy(alpha = 0.55f)` 浅底 + 主色文字；
  - **完成键 (`完成`)**：实心 `primary` 主色 + `onPrimary` 粗体字；「再记一笔」改为 `FilledTonalButton` / 独立次按钮，与「完成」并排或紧贴，边界明确。
- **金额与备注输入区**：合并为一个带 `1.dp` 描边和浅色底的 `16.dp` 圆角输入面板，实时算式行（如 `16.5 + 8 =`）右对齐小字清晰显示在 `¥24.50` 上方。

### 7. 图表页与排版细节完善（`StatsScreen.kt` & `MoreMoneyThemes.kt`）
- `StatsScreen.kt`：时间范围 `按周/按月/按年/自定义` 改用圆角分段条；「上期 / 下期」改用带左右箭头 `FilledTonalIconButton`；支出/收入切换用清晰的双段胶囊；分类排行每行增加**细长横向占比进度条**与右侧 `>` 箭头提示可点击下钻；热力图底部增加“少 □□□□□ 多”图例。
- `MoreMoneyThemes.kt`：补充定制 `Typography`（拉大 `displaySmall` 金额、`titleLarge` 页标题、`titleMedium` 模块标题、`bodySmall` 辅助说明之间的字号与字重对比），并导出各主题预览色供 `ThemeOptions` 双圆点色卡使用。

---

## P3 · 顺手修复的小体验问题

1. **帮助中心手风琴卡片**（`GuideSettings.kt` 第 105 行）：右侧添加展开/收起箭头图标（`ExpandMore` / `ExpandLess`）+ 细描边，让用户一眼知道标题可以点击展开。
2. **弹窗内嵌套滚动手感**（`StatsScreen.kt` 第 545 行）：`StatDetails` 的 `Sheet` 已带 `verticalScroll`，内部又套了 `LazyColumn`，可优化为独立 `LazyColumn`（数据较少时直接 `Column` 渲染）避免双层滑动卡顿。
3. **主题空态引导**：当某月无账单时，空态卡片放一个居中的图标 + 一句温暖提示 + 清晰的 `FilledTonalButton("+ 记下第一笔")`。

---

## 最终验收与构建检查清单（完成后请逐项确认并汇报）

- [ ] **单元测试全绿**：运行 `.\gradlew.bat :app:testDebugUnitTest`（补充 EXIF 剥离、极简模式默认值、友好异常映射等测试）。
- [ ] **隐私门禁全绿**：运行 `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy`，确认合并 Manifest 依然**零 `INTERNET` / `ACCESS_NETWORK_STATE` 权限**。
- [ ] **Debug & Release 双构建验证**：运行 `.\gradlew.bat :app:assembleDebug :app:assembleRelease`（提醒用户日常真机记账安装签名后的 Release 包，勿长期使用 `debuggable=true` 的 Debug 包）。
- [ ] **交互核对**：
  - 首次启动默认选中「极简纯收支模式」，不强行弹出 4 个“初始余额”输入框；
  - 在「我的」里开关「追踪账户与余额」可平滑切换极简/资产模式，已有账单不丢失；
  - 浅色（澎湃琉璃、宋韵汝窑）、深色及暗夜黑金（AMOLED 纯黑）主题下，**所有卡片、底栏、键盘键帽、设置行与按钮均有清晰可见的边界与主次区分**，无“白底套白底”与裸 `TextButton` 堆砌。
