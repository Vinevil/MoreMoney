# 有余记账 (MoreMoney) — 红米 Android 纯本地高颜值记账软件

> **定位**：专为红米 Redmi / 小米澎湃 HyperOS 深度适配的 **零联网、免登录、高刷丝滑、内置交互式教程** 的现代个人记账应用。  
> **核心理念**：「三秒记一笔 · 数据纯本地 · 澎湃高颜值」

## 🚀 给接手开发的 Agent：请先阅读这里

- **[AGENT_HANDOVER.md](./AGENT_HANDOVER.md)** —— **必读开发交接总纲**（含隐私红线、3 个待确认决策与默认方案、开源合规边界及启动 Prompt 模板）
- **[对话与建议存档.md](./docs/对话与建议存档.md)** —— 完整历史对话需求与产品/UI/架构建议沉淀

## 📚 完整设计文档与源码导航

1. **[完整设计蓝图 (Master Blueprint)](./docs/完整设计蓝图_MasterBlueprint.md)** —— GitHub 8 大开源项目借鉴矩阵、Mermaid 系统架构与交互时序图、ER 数据库模型与 4 阶段里程碑
2. **[产品需求与交互逻辑规范 (PRD)](./docs/PRD_与交互逻辑规范.md)** —— 全量功能矩阵、3 秒算式记账流、平账与退款逻辑、首次引导与三级 Help 帮助体系
3. **[UI 视觉规范与 6+1 主题色库](./docs/UI视觉规范与主题库.md)** —— Hyper-M3 视觉体系、大屏单手热区布局、6 套精选主题 + 动态取色参数表
4. **[红米 HyperOS 专项适配与技术架构](./docs/红米HyperOS专项适配与技术架构.md)** —— 技术栈选型、Room 表结构、HyperOS 小组件/磁贴/高刷/大字号兼容清单
5. **[Jetpack Compose 主题令牌源码](./design-tokens/MoreMoneyThemes.kt)** —— 可直接放入 Android 工程使用的 Material 3 多主题配色与中文财务语义色实现
6. **[红米 UI 交互模拟器原型](./prototype/moremoney_ui_studio.html)** —— 用浏览器直接打开即可实时切换 6 套主题、体验首次引导、算式记账与 `?` 帮助抽屉

## 核心架构速览

- **推荐技术栈**：Kotlin + Jetpack Compose + Material 3 + Room (SQLite + 可选 SQLCipher AES-256) + Hilt + Glance (桌面小组件) + Vico (120Hz 高刷图表)
- **隐私红线**：`AndroidManifest.xml` **零网络权限 (`INTERNET` 物理移除)**、免注册登录、无第三方统计 SDK、支持屏下指纹锁与多任务卡片防窥模糊
- **新手友好**：首次启动 30 秒「3+1 步交互式聚光灯引导」+ 内置「演示沙盒账本」+ 全局随时可重看的「情境式气泡帮助中心」

## 构建与检查

使用 JDK 17、Android SDK Platform 35 和 Android SDK Build Tools 35.0.0。在 Android Studio 打开项目，或在项目根目录运行以下命令。

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy
.\gradlew.bat :app:assembleDebug :app:assembleRelease
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。Gradle 在打包前自动检查合并后的 Manifest，发现联网权限、超出允许范围的权限或应用备份策略变化时会中止构建。

当前工程支持 Android 8.0（API 26）及以上，目标版本为 API 35。账本使用应用私有 Room 数据库。首次引导中的练习和示例进入演示沙盒。个人备份包含全部个人账本和小票，演示备份单独保存。桌面金额默认为隐藏，可在「我的」按需开启。本地隐私锁或一键隐藏金额开启时，小组件会隐藏财务内容。

单个加密备份包上限为 40 MiB，单张小票上限为 8 MiB。微信和支付宝单个账单文件上限为 16 MiB，最多读取 30,000 行。

从 v0.2 起默认使用极简纯收支。需要分别查看账户余额、做转账或平账时，可在「我的」开启「追踪账户与余额」。模式切换保留已有账单，数据库仍使用 v1 schema。


## v0.3 外观与金额显示

[整改清单](./AGENT_FIX_PROMPT_V3.md)和[视觉原型](./prototype/moremoney_v03_design_showcase.html)记录了六套主题的路径与配色。动态效果可在「我的 → 外观与触感」切成静态。切入省电模式或将系统动画时长设为零时，卡片装饰和徽标保留。

首页「本月结余」旁可隐藏金额。「我的 → 生物识别与防窥」同时提供总开关和桌面小部件的独立开关。要在红米桌面查看金额，请添加 4×2「预算流水」。2×2「今日速记」仅显示笔数。选择小票时，草稿仅在当前应用进程的内存中保留，进程终止后丢弃。

当前版本为 0.5.0，versionCode 为 8。六套氛围主题的卡檐装饰和水印共用原有内容间距。四个页面可滚动经过悬浮导航栏后方。Android 13 及以上采用渐进模糊，较早版本使用渐变柔雾。

首页、预算和图表的日期栏支持点击跳转。「我的 → 外观与触感」提供离线中英文切换和图标文字注释开关。

点首页左上角的账本名称，进入「管理账本」，可以重命名或删除自己新建的个人账本。重命名会保留原有流水和预算。创建和改名时会检查重名，已有的同名账本以编号区分。默认日常账本和演示沙盒均不提供改名或删除操作。

账本仍使用 Room v1。覆盖安装请使用与旧版签名相同的 APK。Gradle 默认生成的 Release 产物未签名。
