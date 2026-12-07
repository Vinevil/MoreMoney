<h1 align="center">
  <img src="docs/screenshots/moremoney-cover.webp" width="880" alt="有余记账 MoreMoney，Android 离线记账。封面展示原版 MM 应用图标、冬日初雪账本和宋韵听雨月历。">
</h1>

<h2 align="center">
  <a href="https://github.com/Vinevil/MoreMoney/releases/download/v0.6.0/MoreMoney-0.6.0-install.apk">↓ 下载 APK · v0.6.0</a>
</h2>
<p align="center">
  Android 8.0+ · ARM64 · 131.78 MB · 可覆盖安装同签名旧版
  <br>
  <a href="https://github.com/Vinevil/MoreMoney/releases/tag/v0.6.0">版本说明</a>
  · <a href="https://github.com/Vinevil/MoreMoney/releases/tag/v0.5.1">v0.5.1 轻量版</a>
  · <a href="https://github.com/Vinevil/MoreMoney/releases/tag/apk-archive">历史安装包</a>
</p>

## 记账、查账和预算

- **随手记账** · 底部「＋」打开算式键盘。可添加分类、标签和小票，也可把退款关联到原账单。
- **按月回看** · 在流水和收支月历之间切换，点年月直达历史月份，按备注、标签、分类或金额查账。
- **看清开销** · 用月度预算、分类信封和图表跟踪支出。需要余额、转账或平账时，可开启账户追踪。

首次打开可在演示沙盒练习。默认使用纯收支模式，多个个人账本可从首页左上角切换和管理。

## 功能与验证清单

- [x] 多账本、分类与子分类、标签、小票和关联退款
- [x] 收支月历、统计图表、月度预算和动态日预算
- [x] 账户追踪、转账、平账、心愿和周期记账
- [x] 六套氛围主题、壁纸取色、首次引导和帮助中心
- [x] 零网络权限、生物识别锁、本地导入与加密备份
- [x] 端侧中英互译、双语搜索和原文编辑
- [x] 自动化测试、Debug／Release 隐私门禁、同签名覆盖安装
- [ ] 红米 HyperOS 真机验收 4×2 桌面小组件的双语显示

## 切换主题

<p align="center">
  <img src="docs/screenshots/themes-preview.webp" width="880" alt="应用界面主题预览，展示春日落樱、宋韵听雨和暗夜流金的配色与装饰">
</p>

「我的 → 外观与触感」提供六套氛围主题、壁纸取色和中英文界面，可切换动静态效果。Android 13+ 的悬浮导航采用渐进模糊，旧版本使用柔雾渐变。[查看底栏近照](docs/screenshots/floating-navigation.png)

<sub>界面截图来自 Android 15 模拟器，金额为测试账目。可查看[初雪账本](docs/screenshots/ledger-winter.png)、[春樱月历](docs/screenshots/calendar-cherry.png)和[流金月历](docs/screenshots/calendar-midnight.png)原图。</sub>

## 账目留在手机

免登录，安装包不声明联网权限。账本保存在应用私有存储，并可启用生物识别锁、隐藏金额、导入微信或支付宝账单，或手动保存加密备份。

<details>
<summary>小组件、备份和导入限制</summary>

- 红米桌面可添加 4×2「预算流水」或 2×2「今日速记」。小组件金额默认隐藏。开启本地隐私锁或一键隐藏金额时，桌面仍会遮住财务信息。
- 个人备份包含个人账本和小票，演示备份单独保存。加密备份包上限为 40 MiB，单张小票为 8 MiB。
- 微信与支付宝账单支持 CSV 和 XLSX，单个文件上限为 16 MiB，最多读取 30,000 行。选择小票后的记账草稿仅在当前进程内保留。

</details>

## 构建与开发

<details>
<summary>构建命令与技术说明</summary>

使用 JDK 17、Android SDK Platform 35 和 Android SDK Build Tools 35.0.0。项目使用 Kotlin、Jetpack Compose、Room、Hilt、Glance 和 ONNX Runtime。双向模型和分词资源位于 `app/src/main/assets/nmt/`。可在 Android Studio 打开，也可在 Windows 项目根目录运行。

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy
.\gradlew.bat :app:assembleDebug :app:assembleRelease
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。打包前会检查合并后的 Manifest。数据库沿用 Room v1。默认 Release 产物未签名，覆盖安装需要与已安装版本使用相同证书签名。

</details>

[产品需求](docs/PRD_与交互逻辑规范.md) · [UI 规范](docs/UI视觉规范与主题库.md) · [HyperOS 适配](docs/红米HyperOS专项适配与技术架构.md) · [模型来源与许可](app/src/main/assets/nmt/NOTICE.txt)
