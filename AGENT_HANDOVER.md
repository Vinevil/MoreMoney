# AI Agent 开发交接规范 (AGENT HANDOVER) — 有余记账 (MoreMoney)

> **致接手开发的 AI Agent / 工程师**：  
> 本目录 `d:\InstallPackages\MoreMoney` 已完成完整的产品需求（PRD）、UI 视觉与 6+1 主题库设计、GitHub 开源生态调研、红米 HyperOS 专项适配规划以及可交互 HTML 原型。请先完整阅读本文件及 `./docs/` 下的设计文档，再开始创建 Android 工程并编写代码。

---

## 一、不可妥协的核心约束（Product Redlines）

1. **零隐私采集 & 零登录**：
   - `AndroidManifest.xml` **严禁声明 `android.permission.INTERNET` 与 `ACCESS_NETWORK_STATE`**；打包前务必通过 Gradle Merged Manifest 检查，确保没有任何第三方依赖隐式注入网络权限。
   - **无登录注册**：不要求手机号、邮箱、微信授权，无账号体系，无统计/埋点/崩溃上报 SDK。
   - **最小化权限**：小票选图仅使用 Android 系统 `Photo Picker`；导入/导出账单仅使用系统 `SAF (Storage Access Framework)`；不申请定位、通讯录、设备识别码或全局存储权限。
   - **本地隐私锁**：支持红米屏下指纹/生物识别解锁（`BiometricPrompt`）、首页金额一键隐藏（`****`）以及多任务视图防窥遮罩（`FLAG_SECURE` 或退后台模糊）。
2. **首次启动教程 & 随时可用的 Help 体系**：
   - 首次启动提供 3 步零门槛引导（① 0 联网隐私宣言 -> ② 选主题/收支色与初始账户 -> ③ 主页底部 `+` 聚光灯互动试记一笔，并提供“保留示例数据”或“开启空账本”选项）。
   - 全局包含三级帮助：首页顶栏常驻 `?` 快速帮助抽屉、复杂功能（平账/退款/备份）右上角 `(?)` 情境气泡、可随时切换的「演示沙盒账本」。
3. **红米 Redmi / Xiaomi HyperOS 深度适配**：
   - 适配 6.67"~6.83" 大屏单手拇指热区（核心高频操作集中在屏幕下方 65%）。
   - 适配 120Hz 高刷流畅动画、系统 **MiSans** 字体、全局金额等宽对齐（`fontFeatureSettings = "tnum"`）、X 轴线性马达分级触感反馈。
   - 提供 `Jetpack Glance` 桌面圆角小组件（`2×2` / `4×2`）及下拉控制中心快捷记账磁贴（`TileService`），记账入库后主动触发小组件刷新。

---

## 二、工作区已有设计资产清单

| 文件路径 | 用途说明 |
| :--- | :--- |
| [README.md](./README.md) | 项目总览与文档索引 |
| [docs/完整设计蓝图_MasterBlueprint.md](./docs/完整设计蓝图_MasterBlueprint.md) | 架构全景图、交互时序图、ER 数据库模型与 4 阶段总览 |
| [docs/PRD_与交互逻辑规范.md](./docs/PRD_与交互逻辑规范.md) | 全量功能模块、3 秒算式记账、平账/退款逻辑与新手教程详情 |
| [docs/UI视觉规范与主题库.md](./docs/UI视觉规范与主题库.md) | Hyper-M3 视觉体系、圆角与字体规范、6+1 主题参数与语义色 |
| [docs/红米HyperOS专项适配与技术架构.md](./docs/红米HyperOS专项适配与技术架构.md) | 8 个 GitHub 开源项目分析、技术选型、Room 表结构与 HyperOS 兼容清单 |
| [docs/对话与建议存档.md](./docs/对话与建议存档.md) | 前序完整对话记录、产品/UI/架构建议与待确认事项存档 |
| [design-tokens/MoreMoneyThemes.kt](./design-tokens/MoreMoneyThemes.kt) | **可直接复用的 Jetpack Compose 主题代码**（6+1 主题 + `LocalFinanceColors`） |
| [prototype/moremoney_ui_studio.html](./prototype/moremoney_ui_studio.html) | **可直接在浏览器打开的交互式 UI 模拟器**（核对视觉与交互细节基准） |

---

## 三、待用户拍板的 3 个工程决策（及推荐默认值）

在初始化 Gradle 工程前，**请先向用户确认以下 3 项选择**；若用户让你自行决定，请采用括号内的**推荐默认值**：

1. **自动化记账边界**：
   - 选项 A（**推荐 MVP 默认**）：纯手动算式速记 + 澎湃桌面小组件/控制中心磁贴 + 微信/支付宝 CSV 账单离线导入（零敏感权限）。
   - 选项 B：在选项 A 基础上增加“通知栏/无障碍自动识屏记账”（需引导用户在 HyperOS 开启自启动、后台加锁和无障碍权限）。
2. **数据库文件加密级别**：
   - 选项 A（**推荐默认**）：Android 应用私有目录原生 SQLite（Room）+ 屏下指纹锁，APK 体积仅约 5MB、性能最快；导出 `.mmbak` 备份包时使用 AES-256 加密。
   - 选项 B：集成 `SQLCipher for Android` 对本地数据库全库透明加密（APK 体积增加约 3~4MB）。
3. **最低 Android 版本目标**：
   - 推荐设置 `minSdk = 26`（或 `29`），`targetSdk = 35`，对 Android 12+（`Build.VERSION_CODES.S`）启用澎湃壁纸动态取色（Material You），对 Android 13+ 启用无权限 `Photo Picker`（低版本降级兼容）。

---

## 四、技术实施护栏与开源合规要求

1. **技术栈**：`Kotlin` + `Jetpack Compose` + `Material 3` + `Room` + `DataStore Preferences` + `Hilt` + `Jetpack Glance` + `Vico` / 自绘 `Canvas`。
2. **金额精度铁律**：数据库和领域层**严禁使用 `Float`/`Double` 存储金额**，必须全程以 `Long` 型**“分（Cents）”**运算（如 `¥18.50` -> `1850L`），仅在 UI 展示时格式化为两位小数，且 `Text` 必须配置 `fontFeatureSettings = "tnum"`。
3. **开源协议合规（关键）**：
   - `GrainLedger`、`OneLedger`、`AutoLedger`、`Shizhang`（Apache-2.0）等项目可用于查阅结构与 HyperOS 适配思路；
   - `Buckwheat`、`Cashew`、`Oinkoin`、`MyExpenses` 为 **GPL-3.0** 协议——**仅可借鉴其产品思路与交互体验（如每日可花额度、图表下钻），严禁直接复制其源代码**。
4. **开发阶段划分**：严格按 `./docs/红米HyperOS专项适配与技术架构.md` 中的 **Phase 1 -> Phase 4** 渐进交付，每完成一个阶段运行单元测试（特别是算式引擎、平账差额、退款冲抵与 Merged Manifest 无网络权限检查）并构建可安装的 Debug APK。

---

## 五、可直接发送给下一个开发 Agent 的启动指令（Prompt 模板）

> 如果你要把本项目交给新的 AI 编程助手开发，可以直接复制下面这段话发给它：
>
> ```text
> 请阅读当前工作区 d:\InstallPackages\MoreMoney 下的 AGENT_HANDOVER.md、README.md 以及 docs/ 目录中的全部设计文档、design-tokens/MoreMoneyThemes.kt 和 prototype/moremoney_ui_studio.html。
> 请严格遵守其中「零隐私采集、免登录、物理移除 INTERNET 权限、红米 HyperOS 适配、内置首次引导与 Help 帮助系统」的全部要求。
> 先向我确认 AGENT_HANDOVER.md 第三节的 3 个工程决策（或说明默认方案），确认后立即按 Phase 1 ~ Phase 4 搭建 Kotlin + Jetpack Compose Android 工程并逐步实现。
> ```
