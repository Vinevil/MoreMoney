# 《有余记账 (MoreMoney)》完整产品、UI 主题与研发方案

> **核心设计信条：「三秒记一笔 · 数据纯本地 · 澎湃高颜值」**  
> 本方案专为 **红米 Redmi（Xiaomi HyperOS 澎湃系统）** 硬件与系统生态量身打造。在 `AndroidManifest.xml` 中**物理剔除 `INTERNET` 联网权限**，无需注册登录、不采集任何设备指纹与个人隐私，开箱即带**交互式新手引导与沙盒演练帮助中心**。

---

## 一、GitHub 开源记账生态深度检索与借鉴指南

通过对 GitHub 上主流 Android 记账项目的检索与筛选，以下 **8 款真实开源软件** 在架构设计、交互细节与小米/红米系统适配上最具借鉴价值：

| 开源项目 | GitHub 仓库 | 技术栈 | 开源协议 | 核心亮点与借鉴价值 |
| :--- | :--- | :--- | :--- | :--- |
| **余粮 GrainLedger** | `HuangZhuoRui/GrainLedger` | Kotlin + Compose + M3 | 开源参考 | **HyperOS 视觉适配标杆**：大圆角通透卡片、悬浮胶囊底栏、`HorizontalPager` 120Hz 连续滑动、信封预算池、算式键盘与 Excel 双向导入导出 |
| **OneLedger** | `Sirens007/OneLedger-Android` | Kotlin + Compose + Room | 开源参考 | **零网络权限标杆**：不声明 `INTERNET` 权限的纯离线架构，具备月度看板、按日流水、收支日历与资产聚合 |
| **拾账 Shizhang** | `pthread-t/shizhang-finance` | Kotlin + Compose | **Apache-2.0** | **商业/闭源最友好协议**：本地加密数据库、多账本、分类标签体系、本地离线小票 OCR 思路 |
| **Buckwheat** | `danilkinkin/buckwheat` (~850★) | Kotlin + Compose + Room | GPL-3.0 | **“今日可花额度”核心算法**：将冰冷的月度总预算转化为动态每日可用消费额，数字输入动效极其丝滑 |
| **Cashew** | `jameskokoska/Cashew` (~4.7k★) | Flutter + Drift SQL | GPL-3.0 | **交互体验天花板**：优雅的新手引导流程、分类层级下钻饼图、心愿存钱罐与周期账单设计 |
| **AutoLedger** | `haixin-ye/AutoLedger` | Kotlin + Compose + Canvas | 开源参考 | **高刷自绘图表参考**：双环形构成仪表盘与类 GitHub 贡献图的 365 天年度消费热力网格 |
| **Oinkoin** | `emavgl/oinkoin` | Flutter + SQLite | GPL-3.0 | **F-Droid 极简隐私典范**：零遥测、零追踪、极简离线备份恢复与多账户切换 |
| **MyExpenses** | `mtotschnig/MyExpenses` (~1.2k★) | Kotlin/Java 原生 | GPL-3.0 | **严谨财务模型**：转账对冲、拆单记账、退款冲抵及跨平台 CSV 账单容错解析 |

> **开源协议合规提示**：`Cashew`、`Buckwheat`、`Oinkoin`、`MyExpenses` 采用传染性较强的 **GPL-3.0** 协议——**可借鉴其产品交互逻辑与视觉灵感，但切勿直接拷贝其源代码文件**（除非您的项目也打算以 GPL-3.0 开源）。代码层建议基于官方 **Jetpack Compose + Material 3** 自研，或参考 `Apache-2.0` / `MIT` 协议组件库。

---

## 二、产品功能全景与使用交互逻辑（PM 视角）

### 1. 系统功能模块全景架构

```mermaid
flowchart TD
    App["有余记账 MoreMoney (零联网权限 · 免登录)"]
    
    App --> Onboard["首次启动 & 全场景帮助体系"]
    App --> Ledger["Tab 1: 账本首页"]
    App --> QuickAdd["核心动作: 3秒极速记账面板"]
    App --> Stats["Tab 2: 多维图表洞察"]
    App --> Assets["Tab 3: 资产与信封预算"]
    App --> Settings["Tab 4: 主题库与离线数据中心"]

    Onboard --> O1["3步零隐私欢迎引导 + 聚光灯互动试记"]
    Onboard --> O2["顶栏常驻 ? 帮助抽屉 + 情境微提示"]
    Onboard --> O3["内置『演示沙盒账本』安全演练模式"]

    Ledger --> L1["月度结余 + 今日还可花额度 + 金额脱敏小眼睛"]
    Ledger --> L2["时光轴按日流水 / 收支热力月历双视图"]
    Ledger --> L3["左滑复制/退款冲抵/删除(5秒Undo撤销)"]

    QuickAdd --> Q1["支出 / 收入 / 内部转账 / 退款报销 / 周期分期"]
    QuickAdd --> Q2["内置实时算式键盘 (如 18.5+6=24.5)"]
    QuickAdd --> Q3["今天/昨天胶囊 + 账户胶囊 + #标签 + 小票选图"]

    Stats --> S1["分类构成双环图 (点击扇区二级下钻)"]
    Stats --> S2["周/月/年趋势柱状图 (含均值参考线)"]
    Stats --> S3["365天年度消费热力图 + Top10大额榜单"]

    Assets --> A1["本土账户(微信/支付宝/储蓄卡/信用卡花呗)"]
    Assets --> A2["一键余额平账(自动补齐漏记差额)"]
    Assets --> A3["总预算 + 分类信封限额(70%/100%变色预警)"]

    Settings --> T1["6套高定主题 + 澎湃壁纸动态取色 + 红绿收支反转"]
    Settings --> T2["微信/支付宝CSV离线导入(智能归类去重)"]
    Settings --> T3["AES-256本地加密库 + 屏下指纹锁 + .mmbak打包备份"]
```

### 2. 核心高频交互流：从首次打开到日常 3 秒记账

```mermaid
sequenceDiagram
    actor User as 红米手机用户
    participant App as 有余记账 UI
    participant DB as 本地加密 Room 库

    Note over User,DB: 首次安装启动（全程无需联网、无需手机号登录）
    User->>App: 首次点击桌面图标
    App->>User: 屏1：展示「0网络权限·100%本地存储」透明承诺卡
    User->>App: 屏2：一键选定主题色 & 勾选常用账户(微信/支付宝/招行)
    App->>User: 屏3：聚光灯高亮底部 [+] 按钮，引导试按「15+8」记首笔
    User->>App: 选择「清空演示开始记账」或「保留示例账单体验图表」

    Note over User,DB: 日常 3 秒极速记账闭环（或从澎湃桌面小组件一键唤起）
    User->>App: 点击底部悬浮 [+] (或桌面 2x2 小组件「记一笔」)
    App->>User: 200ms 弹出半屏记账面板 (默认选中上次高频分类 & 今天)
    User->>App: 点选「餐饮」-> 按算式「18.5 + 4」-> 点击「完成」(触发X轴马达清脆振感)
    App->>DB: 以整数“分”(2250L)写入流水并联动扣减微信零钱余额
    DB-->>App: Flow 响应式刷新首页结余、预算进度条与澎湃桌面小组件
```

### 3. 解决记账半途而废的三大产品巧思
1. **退款/报销关联冲抵**：网购 ¥200 退货或出差垫付 ¥800 报销时，支持关联原支出流水直接冲减，避免“本月支出虚高 ¥1,000、收入也虚高 ¥1,000”导致统计图表失真。
2. **无感「一键平账」**：半个月忙忘了记账导致微信零钱对不上时，输入当前真实余额，系统自动生成一条「差额平账」记录，无需痛苦回忆每一笔流水即可重新轻装上阵。
3. **「今日还可花」正向引导**：将月度剩余预算除以本月剩余天数，每天打开红米手机小组件就能看到「今日建议可花 ¥86」，比月底才提示超支有效十倍。

### 4. 首次引导（Onboarding）与三级 Help 帮助体系专项设计

| 触发时机 | 交互形态 | 核心教程内容 |
| :--- | :--- | :--- |
| **第一次打开软件** | **30秒沉浸式三步曲 + 聚光灯实操** | ① 零联网隐私宣言 -> ② 选主题/收支色习惯 -> ③ 聚光灯镂空引导亲手用算式键盘记一笔，零学习成本上手 |
| **首页顶栏点击 `[?]`** | **底部滑出卡片式快速帮助抽屉** | 提供 4 个高频图文胶囊：《3秒算式与手势速成》《微信/支付宝账单离线导入步骤》《红米澎湃小组件与快捷磁贴添加教程》《一键重播新手聚光灯引导》 |
| **复杂功能右上角 `(?)`** | **情境式微提示气泡（不跳出当前页）** | 在「余额平账」「退款冲抵」「信用卡账单日」「加密备份恢复」旁点击即看通俗案例说明 |
| **怕操作错不敢试时** | **「演示沙盒账本」一键切换开关** | 帮助中心内置含 30 天丰富数据的沙盒账本，用户可放心练习删改、导入、平账，随时一键切回真实账本 |

---

## 三、UI 视觉系统与 6+1 精选主题色库（UI 设计师视角）

### 1. 红米 Redmi / HyperOS 专属视觉细节
- **Hyper-M3 超椭圆卡片语言**：融合 Material Design 3 与小米澎湃 OS 通透卡片层次，采用 `24dp` 主看板圆角、`18dp` 列表容器圆角与底部**悬浮毛玻璃胶囊导航栏**。
- **修长大屏单手拇指热区**：针对红米 6.67"~6.83" 屏幕，将顶栏操作收敛，高频分类网格与定制算式键盘严格布局在屏幕下半区，单手握持大拇指轻松覆盖全键盘。
- **MiSans 等宽数字排版**：调用红米内置 **MiSans** 字体，金额全局强制开启 `tnum`（表格等宽数字），小数点纵向严丝合缝对齐。
- **本土收支色自定义**：内置 **「红支绿收」（现代主流：珊瑚红 `#E11D48` / 翡翠绿 `#059669`）** 与 **「红收绿支」（传统账房/金融习惯）** 一键反转开关。

### 2. 6+1 精选主题色库矩阵（均含浅色 / 深色双模态）

> 完整 Jetpack Compose 代码令牌位于 [MoreMoneyThemes.kt](../design-tokens/MoreMoneyThemes.kt)，可直接导入 Android Studio 使用。可交互 HTML 预览原型位于 [moremoney_ui_studio.html](../prototype/moremoney_ui_studio.html)。

1. **澎湃琉璃（默认旗舰）**：晴空蓝 `#2563EB` + 冰川微冷白 `#F6F8FC`，契合澎湃 OS 原生清爽质感。
2. **宋韵汝窑（东方人文）**：汝窑天青 `#2E7D6B` + 宣纸暖米白 `#F7F6F1`，温润低饱和，缓解记账与看账单时的焦虑。
3. **暗夜黑金（AMOLED 省电专享）**：`#000000` 像素级真纯黑背景（红米 OLED 屏黑色像素完全不发光）+ `#121214` 碳灰卡 + 香槟流金 `#E5B869`。
4. **红米燃橙（元气性能）**：活力暖橙 `#EA580C` + 暖杏白 `#FFF9F5`，致敬 Redmi K / Turbo 年轻张力。
5. **莫奈睡莲（治愈雾紫）**：薰衣草紫 `#7C3AED` + 丁香粉白 `#FAF8FF`，柔和细腻、高级耐看。
6. **极客水墨（电纸书护眼）**：水墨炭黑 `#18181B` + 纸感灰白 `#F4F4F0`，剥离色彩干扰，极致克制。
7. **壁纸动态取色（Material You）**：自动吸取用户红米手机当前桌面/锁屏壁纸生成专属配色。

---

## 四、软件制作与工程落地方案（架构师视角）

### 1. 推荐技术栈（100% 原生高性能离线栈）
- **核心框架**：`Kotlin 2.1` + `Jetpack Compose` + `Material 3`（安装包仅 ~5MB，120Hz 满帧流畅度远超混合开发框架）
- **架构分层**：`UI (Compose + ViewModel StateFlow)` -> `Domain (UseCases + 算式引擎)` -> `Data (Room SQLite + DataStore)`
- **数据安全与精度保障**：
  - **零浮点误差**：所有金额在数据库底层一律采用 `Long` 整数**“分（Cents）”**存储（如 `¥19.90` 存储为 `1990L`），展示层统一格式化。
  - **可选 SQLCipher 加密**：支持开启 AES-256 数据库级加密 + `BiometricPrompt` 红米屏下指纹锁 + `WindowManager.LayoutParams.FLAG_SECURE` 后台多任务卡片防偷窥模糊。
- **红米桌面与系统集成**：
  - `Jetpack Glance` 桌面圆角小组件（`2×2` 今日速记卡、`4×2` 预算与近三笔流水卡），每次记账后主动即时刷新。
  - `TileService` 控制中心快捷磁贴：下拉红米右上角控制中心，一键呼出记账弹窗。
  - `Photo Picker`（Android 13+ 免存储权限选小票图）+ `Storage Access Framework`（免全局文件权限导入 CSV / 导出 `.mmbak` 备份包）。

### 2. 核心本地数据库 ER 关系图

```mermaid
erDiagram
    LEDGERS ||--o{ TRANSACTIONS : contains
    LEDGERS ||--o{ BUDGETS : sets
    ACCOUNTS ||--o{ TRANSACTIONS : funds
    CATEGORIES ||--o{ TRANSACTIONS : classifies
    CATEGORIES ||--o{ CATEGORIES : parent_of
    TRANSACTIONS ||--o{ TX_TAG_REF : tagged_with
    TAGS ||--o{ TX_TAG_REF : applies_to

    LEDGERS {
        long id PK
        string name
        boolean is_demo_sandbox
    }
    ACCOUNTS {
        long id PK
        string name
        string type "WECHAT/ALIPAY/DEBIT/CREDIT/CASH"
        long current_balance_cents
        boolean include_in_net_worth
    }
    CATEGORIES {
        long id PK
        long parent_id FK
        string type "EXPENSE/INCOME"
        string name
        string icon_name
    }
    TRANSACTIONS {
        long id PK
        long ledger_id FK
        string type "EXPENSE/INCOME/TRANSFER/REFUND/ADJUST"
        long amount_cents
        long account_id FK
        long target_account_id FK
        long related_tx_id FK
        long occurred_at
        string note
    }
    BUDGETS {
        long id PK
        long ledger_id FK
        string year_month
        long category_id FK
        long limit_cents
    }
```

### 3. 分阶段研发里程碑（共 4 阶段，可直接在此工作区推进开发）
1. **阶段一：脚手架与三秒记账核心闭环** —— 初始化 Gradle 工程（锁死无网络权限）、接入 `MoreMoneyThemes.kt` 6+1 主题引擎、完成 Room 表结构、实现首页明细流与算式记账半屏键盘。
2. **阶段二：多账户资产、信封预算与高刷图表** —— 实现本土账户管理、一键平账、转账与退款冲抵、收支热力日历、双环饼图与趋势柱状图。
3. **阶段三：新手引导、三级帮助中心与账单导入备份** —— 完成首次启动 3 步引导 + 聚光灯互动漫游、演示沙盒账本、全局 `?` 帮助抽屉、微信/支付宝 CSV 离线解析器及 `.mmbak` 备份恢复。
4. **阶段四：红米 HyperOS 专属精修打包** —— 开发澎湃圆角桌面小组件、控制中心快捷磁贴、X 轴马达分级触感、屏下指纹锁与 Release R8 签名构建 APK。
