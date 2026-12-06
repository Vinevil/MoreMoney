# 红米 HyperOS 专项适配、GitHub 开源借鉴与技术实施方案

## 一、GitHub 优秀开源记账项目检索与借鉴矩阵

经过对 GitHub 开源生态的系统检索，以下 **8 个真实开源项目** 在架构、UI、离线隐私与 HyperOS 适配上最具参考与复用价值（需注意开源协议边界：若未来计划闭源商业化，优先参考 **Apache-2.0 / MIT** 项目设计，避免直接复制 **GPL-3.0** 源码）：

| 项目名称与仓库 | 技术栈 | 开源协议 | 核心亮点与可借鉴之处 |
| :--- | :--- | :--- | :--- |
| **GrainLedger (余粮)**<br>`HuangZhuoRui/GrainLedger` | Kotlin + Jetpack Compose + Material 3 | 开源可参考 | **小米 MIUI/HyperOS 适配标杆**：大圆角卡片、悬浮胶囊导航栏、`HorizontalPager` 120Hz 全屏丝滑联动、预算信封资金池配平、算式记账与 Excel 导入导出 |
| **OneLedger**<br>`Sirens007/OneLedger-Android` | Kotlin + Compose + Room + MVVM | 开源可参考 | **零网络权限标杆**：Manifest 彻底移除 `INTERNET` 权限，包含月度切换、按日账单、收支日历与资产聚合，结构干净极适合作为脚手架参考 |
| **Cashew**<br>`jameskokoska/Cashew` (~4.7k★) | Flutter + Drift (SQLite) | GPL-3.0 | **交互与视觉天花板**：丝滑微动效、多维预算/存钱目标卡片、极佳的首次使用引导与分类下钻体验（借鉴交互设计，不复制代码） |
| **Buckwheat**<br>`danilkinkin/buckwheat` (~850★) | Kotlin + Jetpack Compose + Room | GPL-3.0 | **极简记账键盘与“每日可用额度”算法**：超丝滑自定义数字输入面板、旅行/月度动态日均预算分配交互 |
| **Oinkoin**<br>`emavgl/oinkoin` | Flutter + SQLite | GPL-3.0 | **F-Droid 隐私纯净典范**：零追踪、零广告、纯离线备份恢复、极简周期记账逻辑 |
| **Shizhang (拾账)**<br>`pthread-t/shizhang-finance` | Kotlin + Compose | **Apache-2.0** | **宽松协议友好**：本地加密数据库、多账本、分类标签、本地离线 OCR 识别思路 |
| **AutoLedger**<br>`haixin-ye/AutoLedger` | Kotlin + Compose + Canvas | 开源可参考 | **高刷自定义图表**：Compose Canvas 绘制的双环仪表盘与类 GitHub 年度收支热力网格 |
| **MyExpenses**<br>`mtotschnig/MyExpenses` (~1.2k★) | Kotlin/Java + Android 原生 | GPL-3.0 | **专业会计模型**：严谨的复式/转账对冲、拆单记账、CSV/QIF 跨平台导入容错处理 |

---

## 二、技术选型与架构设计

### 为什么首选原生 Kotlin + Jetpack Compose（而非跨平台框架）？
针对您的明确目标——**「红米 Android 手机可用、精美主题、纯本地隐私」**：
1. **HyperOS 原生度最高**：完美兼容 Android 12+ 壁纸动态取色（Monet）、系统级 MiSans 可变字体渲染、120Hz LTPO/动态刷新率自适应、X 轴线性马达原生 Haptics API、返回键预测性手势动画（Predictive Back）。
2. **安装包体积轻巧**：开启 R8 代码混淆与资源压缩后，APK 体积仅 **4MB ~ 7MB**（Flutter 空包约 18MB+），红米手机秒装秒开，冷启动 `< 300ms`。
3. **小组件与快捷磁贴一等公民**：使用官方 `Jetpack Glance` 编写桌面小组件，直接复用 Compose 思想，内存占用极低。

### 推荐技术栈清单
- **开发语言与 UI**：Kotlin 2.1+、Jetpack Compose、Material 3 (`1.3+`)
- **架构模式**：Clean Architecture 简化版（UI Layer `MVI/StateFlow` + Domain UseCases + Data Repository）
- **本地存储**：
  - 结构化账单库：`Jetpack Room` (SQLite) + 可选 `SQLCipher for Android` (AES-256 透明加密)
  - 主题/引导状态配置：`Jetpack DataStore (Preferences)`
- **图表引擎**：`Vico`（专为 Jetpack Compose 打造的高性能原生图表库）+ 自绘 `Canvas`（年度热力图与双环饼图）
- **Excel/CSV 离线解析**：轻量级 CSV 流式解析器 + Apache POI 精简读取或 FastExcel（在 `Dispatchers.IO` 协程离线解析微信/支付宝账单）
- **生物识别锁**：`androidx.biometric:biometric`（兼容红米光学与超声波屏下指纹）

---

## 三、核心数据库表结构（Room Entities 概要）

1. `ledgers`（账本表）：`id`, `name`, `icon`, `theme_accent`, `currency_symbol`, `sort_order`, `is_demo_sandbox`
2. `accounts`（资产账户表）：`id`, `name`, `type` (CASH / WECHAT / ALIPAY / DEBIT / CREDIT / PREPAID), `initial_balance_cents`, `current_balance_cents`, `credit_limit_cents`, `billing_day`, `repayment_day`, `include_in_net_worth`, `icon`, `color_hex`
   - *注：所有金额字段在数据库底层统一使用 **`Long` 型“分（Cents）”** 存储（如 `¥12.50` 存为 `1250L`），彻底消灭浮点数精度丢失 Bug！*
3. `categories`（两级分类表）：`id`, `parent_id`, `type` (EXPENSE / INCOME), `name`, `icon_name`, `color_hex`, `sort_order`, `default_account_id`
4. `transactions`（核心交易流水表）：`id`, `ledger_id`, `type` (EXPENSE / INCOME / TRANSFER / REFUND / ADJUSTMENT), `amount_cents`, `category_id`, `account_id`, `target_account_id`, `related_tx_id` (退款关联原单), `occurred_at`, `note`, `receipt_local_uri`, `created_at`
5. `tags` & `transaction_tag_cross_ref`（标签多对多关联表）
6. `budgets`（预算信封表）：`id`, `ledger_id`, `year_month`, `category_id` (`null` 代表月度总预算), `limit_cents`
7. `recurring_rules`（周期记账规则表）：`id`, `template_json`, `cron_type`, `next_trigger_date`, `is_active`

---

## 四、红米 Redmi / HyperOS 专属兼容性细节清单

1. **零网络权限自证清白**：在 `build.gradle.kts` 中排查并剔除任何隐式引入 `INTERNET` 权限的第三方库（可用 Merged Manifest 视图检查），确保打包后的 APK 权限列表绝对干净。
2. **桌面小组件刷新可靠性**：HyperOS 对普通广播省电管控较严，小组件在每次 App 内新增/修改账单时通过 `GlanceAppWidgetManager` **主动触发即时刷新**，无需后台常驻服务即可保持 100% 数据实时同步！
3. **每日记账提醒存活提示**：若用户主动开启“每晚 21:00 记账提醒”或“信用卡还款提醒”，在开启开关旁弹出贴心的 **「红米 HyperOS 准时提醒小贴士」**（引导按需开启通知权限与精确闹钟 `SCHEDULE_EXACT_ALARM`）。
4. **折叠屏与大字体无障碍兼容**：针对长辈使用红米大屏手机调大系统字号（130%~150%）的场景，金额卡片支持自适应换行或字号阶梯缩放，避免文字截断。

---

## 五、四阶段敏捷开发路线图（MVP -> 完整版）

- **Phase 1 · 核心记账闭环（第 1~2 周）**：搭建工程与 `MoreMoneyThemes.kt` 6+1 主题框架 -> 完成 Room 数据库（以“分”为单位） -> 实现极速算式记账面板、明细列表、按日收支汇总、左滑撤销删除。
- **Phase 2 · 资产、预算与图表可视化（第 3~4 周）**：实现多账户与余额平账、转账与退款冲抵 -> 接入收支热力日历、双环构成图、趋势柱状图与月度信封预算。
- **Phase 3 · 首次引导、帮助系统与离线导入备份（第 5 周）**：开发 3 步欢迎页 + 聚光灯互动引导 + 演示沙盒账本 + 全局 `?` 情境帮助抽屉 -> 实现微信/支付宝 CSV 账单离线解析与 `.mmbak` 加密备份恢复。
- **Phase 4 · 红米 HyperOS 精修打磨（第 6 周）**：开发 `2×2` / `4×2` 澎湃圆角桌面小组件与控制中心快捷磁贴 -> 调校 120Hz 动效与 X 轴线性马达触感 -> 屏下指纹锁与多任务模糊遮罩测试打包。
