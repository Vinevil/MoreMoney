<p align="center">
  <img src="docs/screenshots/app-icon.png" width="120" height="120" alt="有余记账的琉璃叠峰 MM 应用图标">
</p>
<h1 align="center">有余记账 · MoreMoney</h1>

<p align="center"><strong>随手记一笔，在月历上看清每一天。</strong></p>
<p align="center">Android 8.0+ · v0.5.0 · 离线记账 · 免登录</p>

<h2 align="center"><a href="https://github.com/Vinevil/MoreMoney/releases/download/v0.5.0/MoreMoney-0.5.0-install.apk">↓ 下载 APK · v0.5.0</a></h2>
<p align="center">
  <a href="https://github.com/Vinevil/MoreMoney/releases/latest">版本说明</a> ·
  <a href="https://github.com/Vinevil/MoreMoney/releases/tag/apk-archive">历史安装包 v0.2.0–v0.4.1</a>
</p>
<p align="center"><sub>已安装同签名旧版时，直接覆盖安装即可。</sub></p>

<p align="center">
  <a href="#界面预览">界面预览</a> ·
  <a href="#日常使用">日常使用</a> ·
  <a href="#构建与检查">构建与检查</a>
</p>

## 界面预览

<table>
  <tr>
    <td align="center"><a href="docs/screenshots/ledger-winter.png"><img src="docs/screenshots/ledger-winter.png" width="230" alt="冬日初雪主题下的月度收支与按日流水"></a><br><strong>冬日初雪 · 流水</strong></td>
    <td align="center"><a href="docs/screenshots/calendar-cherry.png"><img src="docs/screenshots/calendar-cherry.png" width="230" alt="春日落樱主题下的收支月历"></a><br><strong>春日落樱 · 月历</strong></td>
    <td align="center"><a href="docs/screenshots/calendar-midnight.png"><img src="docs/screenshots/calendar-midnight.png" width="230" alt="暗夜流金主题下的深色收支月历"></a><br><strong>暗夜流金 · 深色外观</strong></td>
  </tr>
</table>

截图来自 Android 15 模拟器，金额为测试账目。点击图片可查看原图。

## 日常使用

- **记账** · 底部「＋」打开算式键盘。支持自定义分类、标签、小票和关联退款。
- **查账** · 从按日流水或收支月历回看记录，点年月直达历史月份，也可按备注、标签、分类和金额筛选。
- **看预算和图表** · 用月度总预算、分类信封和收支图表了解开销。需要转账、余额与平账时，在「我的」开启追踪账户。
- **管理账本** · 首页左上角可新建、切换和管理个人账本。重命名会保留原有流水和预算。

初次打开可以用**演示沙盒**练习。右上角「教程」随时可重看。「我的 → 外观与触感」提供六套氛围主题、壁纸取色、动态或静态效果，以及中英文切换。

<p align="center">
  <a href="docs/screenshots/floating-navigation.png"><img src="docs/screenshots/floating-navigation.png" width="680" alt="在设置页滚动时，页面文字从浮动导航胶囊后方经过，越靠近屏幕底部越模糊"></a>
  <br><sub>悬浮导航 · Android 13+ 原生渐进模糊，旧版 Android 使用柔雾渐变</sub>
</p>

## 本机隐私

账目保存在应用的私有存储。应用免登录，安装包不声明联网权限。支持生物识别锁、金额隐藏、小票及账单的系统文件选择、微信与支付宝账单离线导入，以及由你选择保存位置的加密备份。

<details>
<summary>小组件、备份和导入限制</summary>

- 红米桌面可添加 4×2「预算流水」或 2×2「今日速记」。小组件金额默认隐藏。开启本地隐私锁或一键隐藏金额时，桌面仍会遮住财务信息。
- 个人备份包含个人账本和小票，演示备份单独保存。加密备份包上限为 40 MiB，单张小票为 8 MiB。
- 微信与支付宝账单支持 CSV 和 XLSX，单个文件上限为 16 MiB，最多读取 30,000 行。选择小票后的记账草稿仅在当前进程内保留。

</details>

## 构建与检查

使用 JDK 17、Android SDK Platform 35 和 Android SDK Build Tools 35.0.0。项目使用 Kotlin、Jetpack Compose、Room、Hilt 和 Glance。可在 Android Studio 打开，也可在 Windows 项目根目录运行。

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy
.\gradlew.bat :app:assembleDebug :app:assembleRelease
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。Gradle 在打包前检查合并后的 Manifest。数据库沿用 Room v1，`versionCode` 为 8。默认 Release 产物未签名，覆盖安装需要与已安装版本使用相同证书签名。

## 设计与开发文档

- [开发交接](AGENT_HANDOVER.md) · [产品需求与交互](docs/PRD_与交互逻辑规范.md) · [完整设计蓝图](docs/完整设计蓝图_MasterBlueprint.md)
- [UI 视觉规范](docs/UI视觉规范与主题库.md) · [主题配色源码](design-tokens/MoreMoneyThemes.kt) · [HyperOS 适配](docs/红米HyperOS专项适配与技术架构.md)
- [交互原型](prototype/moremoney_ui_studio.html) · [主题展示原型](prototype/moremoney_v03_design_showcase.html) · [v0.5.0 整改清单](AGENT_FIX_PROMPT_V5.md)
- [需求与设计讨论存档](docs/对话与建议存档.md)
