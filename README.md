<div align="center">

<img src="docs/screenshots/v062/zh/cover.webp" width="880" alt="有余记账图标、账本和收支月历" />

# 有余记账 · MoreMoney

> 随手记下收支，在月历上看清每一天。

**简体中文** · [English](README_EN.md)

<p>
  <a href="https://github.com/Vinevil/MoreMoney/releases/tag/v0.6.2"><img src="https://img.shields.io/badge/Release-v0.6.2-2F6F4E?style=flat-square" alt="Release v0.6.2" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(ARM64)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+ ARM64" />
  <img src="https://img.shields.io/badge/Kotlin-2.1%20%7C%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin & Compose" />
  <img src="https://img.shields.io/badge/Privacy-Zero%20Network-1F2937?style=flat-square" alt="Zero Network Permission" />
</p>

</div>

一款面向日常生活的 Android 离线记账应用。免登录、零网络权限、无云端同步，数据完全留在手机本地；内置端侧中英互译模型与六套氛围主题，默认以纯净收支模式上手，也支持按需开启多账本、账户追踪与分类预算。

## 下载

- **标准版（含端侧离线中英互译）**：[下载 MoreMoney-0.6.2-install.apk](https://github.com/Vinevil/MoreMoney/releases/download/v0.6.2/MoreMoney-0.6.2-install.apk)（Android 8.0+ · ARM64 · 131.98 MB · 支持同签名覆盖安装）
- **轻量版**：[v0.5.1 轻量版](https://github.com/Vinevil/MoreMoney/releases/tag/v0.5.1)（不含离线翻译模型，体积更小）
- **更多版本**：[v0.6.2 版本说明](https://github.com/Vinevil/MoreMoney/releases/tag/v0.6.2) · [历史安装包归档](https://github.com/Vinevil/MoreMoney/releases/tag/apk-archive)

> 首次打开可在**演示沙盒**中直接体验。默认进入纯收支模式，多个个人账本可从首页左上角切换和管理。

## 功能概览

| 模块 | 核心能力 |
| :--- | :--- |
| **随手记账** | 底部「+」唤起算式键盘，支持分类/子分类、标签、附带小票，以及将退款关联到原账单。 |
| **按月回看** | 流水与收支月历自由切换，点击年月直达历史月份，支持按备注、标签、分类或金额检索。 |
| **预算与规划** | 月度预算、分类信封、动态日预算、统计图表、心愿清单与周期记账；需要余额管理时可开启账户追踪、转账与平账。 |
| **端侧中英双语** | 内置 ONNX Runtime 端侧神经机器翻译，离线完成中英互译、双语搜索与原文编辑。 |
| **账单导入与备份** | 支持本地导入微信/支付宝账单（CSV / XLSX），以及基于 BouncyCastle 的本地加密备份。 |
| **隐私与防窥** | 零网络权限、应用私有存储、生物识别锁、一键隐藏金额，桌面小组件默认隐藏财务数字。 |
| **氛围主题** | 6 套氛围主题、壁纸取色、中英文界面与动静态效果开关；Android 13+ 悬浮底栏支持渐进模糊。 |

v0.6.2 新增悬浮玻璃岛算式键盘、可独立关闭的「＋」季节顶饰、按住横滑切换底栏，以及按账本设置货币符号。离线翻译模型和缓存可在设置中查看占用并清理。

## 界面预览

| 账本首页 | 玻璃岛计算器 | 收支月历 | 图表统计 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/v062/zh/ledger.webp" width="210" alt="账本首页" /> | <img src="docs/screenshots/v062/zh/quick-entry.webp" width="210" alt="玻璃岛计算器" /> | <img src="docs/screenshots/v062/zh/calendar.webp" width="210" alt="收支月历" /> | <img src="docs/screenshots/v062/zh/charts.webp" width="210" alt="图表统计" /> |

| 信封预算 | 账单搜索 | 外观与设置 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v062/zh/budget.webp" width="210" alt="信封预算" /> | <img src="docs/screenshots/v062/zh/search.webp" width="210" alt="账单搜索" /> | <img src="docs/screenshots/v062/zh/settings.webp" width="210" alt="外观与设置" /> |

### 七套主题

| 冬日初雪 | 秋日银杏 | 春日落樱 | 宋韵听雨 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/v062/zh/theme-hyper_glass.webp" width="210" alt="冬日初雪" /> | <img src="docs/screenshots/v062/zh/theme-turbo_coral.webp" width="210" alt="秋日银杏" /> | <img src="docs/screenshots/v062/zh/theme-monet_lavender.webp" width="210" alt="春日落樱" /> | <img src="docs/screenshots/v062/zh/theme-ru_celadon.webp" width="210" alt="宋韵听雨" /> |

| 暗夜流金 | 极客松墨 | 壁纸取色 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v062/zh/theme-obsidian_gold.webp" width="210" alt="暗夜流金" /> | <img src="docs/screenshots/v062/zh/theme-eink_mono.webp" width="210" alt="极客松墨" /> | <img src="docs/screenshots/v062/zh/theme-dynamic_wallpaper.webp" width="210" alt="壁纸取色" /> |

截图来自 Android 15 的中文界面，使用示例数据。暗夜流金固定为 OLED 深色。「＋」季节顶饰可在 **我的 → 外观与触感** 独立关闭。

## 架构分层

```mermaid
flowchart TB
    subgraph UI["界面与桌面入口 (ui/ · platform/)"]
        A["MoreMoneyApp / MainActivity<br/>Jetpack Compose · Material 3 · 6 套主题"]
        B["Glance AppWidget<br/>4×2 预算流水 · 2×2 今日速记"]
    end

    subgraph DOMAIN["业务与会话层 (domain/)"]
        C["账本与预算领域逻辑<br/>多账本 · 分类信封 · 动态日预算 · 账户追踪"]
        D["LedgerEditSession<br/>算式键盘 · 关联退款 · 小票草稿"]
    end

    subgraph CORE["本地数据与端侧引擎 (零网络权限)"]
        E["data/ · 本地持久化<br/>Room (SQLite v1) · DataStore"]
        F["translation/ · 端侧 AI<br/>ONNX Runtime 中英互译 · 双语搜索"]
        G["offline/ · 导入与加密备份<br/>微信/支付宝 CSV·XLSX · BouncyCastle"]
        H["platform/ · 安全与系统能力<br/>Biometric 生物识别锁 · WorkManager"]
    end

    A --> C
    A --> D
    B --> C
    C --> E
    D --> E
    C --> F
    C --> G
    A --> H
    B --> H
```

## 技术栈

- **语言与界面**：Kotlin `2.1.21` + Jetpack Compose（BOM `2025.05.01`，Material 3）+ Activity Compose `1.10.1`，集成 Edge-to-Edge 沉浸布局
- **桌面小组件**：Jetpack Glance AppWidget `1.1.1`，提供 4×2「预算流水」与 2×2「今日速记」
- **架构与持久化**：Hilt `2.56.2` 依赖注入 · Room `2.7.1`（本地 SQLite，KSP 编译，Schema v1）· DataStore Preferences `1.1.4` · Lifecycle / ViewModel `2.8.7` · WorkManager `2.12.0`
- **端侧离线翻译**：ONNX Runtime Android `1.20.0`，双向神经机器翻译模型与分词资源打包在 `app/src/main/assets/nmt/`，全程离线推理
- **安全与加密**：AndroidX Biometric `1.1.0`（生物识别锁）· BouncyCastle `1.87`（本地加密备份包）
- **本地测试**：JUnit 4 · `kotlinx-coroutines-test` · ONNX Runtime JVM · SQLite JDBC，支持脱离真机验证翻译与存储逻辑

## 目录结构

核心业务代码位于 `app/src/main/java/com/moremoney/app/`：

```text
app/src/main/java/com/moremoney/app/
├── data/                   # 数据层（Room 持久化、LedgerRepository 等）
├── domain/                 # 领域层业务逻辑（预算、统计、账本规则）
├── offline/                # 离线数据处理与本地导入/备份（OfflineData 等）
├── platform/               # 平台能力封装（本地提醒、桌面小组件、生物识别）
├── translation/            # 端侧 ONNX 中英双向翻译与双语搜索
├── ui/                     # Jetpack Compose 页面、主题与视觉组件
├── AppPreferences.kt       # 应用偏好设置
├── LedgerEditSession.kt    # 记账编辑会话状态管理
├── LedgerSystemPickers.kt  # 系统文件与图片选择器封装
├── MainActivity.kt         # 主入口（Edge-to-Edge、BiometricPrompt、Compose）
├── MoreMoneyApp.kt         # 顶层应用容器与导航
└── MoreMoneyApplication.kt # Application 入口（Hilt 初始化）
```

仓库根目录补充说明：`design-tokens/` 存放设计令牌，`docs/` 存放产品需求、UI 规范与 HyperOS 适配文档，`app/schemas/` 存放 Room 数据库 Schema 导出文件。

## 构建与校验

**环境要求**：JDK 17 · Android SDK Platform 35（`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`）· Android SDK Build Tools `35.0.0` · AGP `8.9.2` · `applicationId = com.moremoney.app`

可在 Android Studio 中直接打开，或在 Windows 仓库根目录运行：

```powershell
# 运行本地单元测试（含离线翻译与数据库测试）
.\gradlew.bat :app:testDebugUnitTest

# 隐私权限门禁：打包前检查合并后的 AndroidManifest.xml，确保不引入联网权限
.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy

# 构建 Debug / Release APK（Debug 产物位于 app/build/outputs/apk/debug/app-debug.apk）
.\gradlew.bat :app:assembleDebug :app:assembleRelease
```

Release 签名可选。在根目录的 `local.properties` 中填写对应属性，或设置环境变量。非空环境变量优先。四项都未设置时，Release 产物保持未签名，Debug 继续使用默认调试签名。相对密钥库路径以仓库根目录为准。密钥库和口令应保留在本地或 CI 秘密变量中。

| `local.properties` | 环境变量 |
| --- | --- |
| `moremoney.release.storeFile` | `MOREMONEY_RELEASE_STORE_FILE` |
| `moremoney.release.storePassword` | `MOREMONEY_RELEASE_STORE_PASSWORD` |
| `moremoney.release.keyAlias` | `MOREMONEY_RELEASE_KEY_ALIAS` |
| `moremoney.release.keyPassword` | `MOREMONEY_RELEASE_KEY_PASSWORD` |

## 隐私机制与规格边界

- **零网络权限门禁**：安装包不声明 `INTERNET` 权限，且通过 `:app:verifyDebugPrivacy` 与 `:app:verifyReleasePrivacy` 任务在构建期自动检查合并后的 Manifest，防止第三方依赖悄悄引入联网权限。
- **小组件防窥**：红米桌面支持 4×2「预算流水」与 2×2「今日速记」，默认隐藏金额；开启生物识别锁或一键隐藏金额时，桌面同步遮罩财务信息。
- **加密备份边界**：个人备份包含个人账本与小票，演示沙盒备份独立保存；单个加密备份包上限 `40 MiB`，单张小票上限 `8 MiB`。
- **账单导入边界**：微信与支付宝账单支持 `.csv` 和 `.xlsx`，单文件上限 `16 MiB`，最多读取 `30,000` 行。
- **草稿与签名说明**：选择小票后的未保存记账草稿仅在当前进程内保留；默认 Release 产物未签名，覆盖安装需使用与已安装版本一致的签名证书。

## 当前进度

- [x] 多账本、分类与子分类、标签、小票和关联退款
- [x] 收支月历、统计图表、月度预算和动态日预算
- [x] 账户追踪、转账、平账、心愿和周期记账
- [x] 六套氛围主题、壁纸取色、首次引导和帮助中心
- [x] 零网络权限、生物识别锁、本地导入与加密备份
- [x] 端侧中英互译、双语搜索和原文编辑
- [x] 自动化测试、Debug／Release 隐私门禁、同签名覆盖安装
- [ ] 红米 HyperOS 真机验收 4×2 桌面小组件的双语显示

## 文档与许可

[产品需求与交互规范](docs/PRD_与交互逻辑规范.md) · [UI 视觉规范与主题库](docs/UI视觉规范与主题库.md) · [红米 HyperOS 专项适配](docs/红米HyperOS专项适配与技术架构.md) · [端侧翻译模型来源与许可](app/src/main/assets/nmt/NOTICE.txt)
