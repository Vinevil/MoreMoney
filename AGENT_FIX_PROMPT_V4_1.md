# 视觉精修指令书 v4.1 (AGENT_FIX_PROMPT_V4_1) — 「冬日初雪」去蓝边自然积雪升级 (v0.4.1)

> **致接手修改的开发 Agent**：  
> `v0.4.0`（`versionCode = 6`）其余全部功能与视觉反馈均良好，仅需针对 **`HYPER_GLASS`（冬日初雪）** 主题的卡片积雪与雪花配色做一次轻量、彻底的视觉重构，消除「蓝色勾边 / 蓝条衬底」的生硬感。  
> **红线不变**：保持零网络权限（`:app:verifyDebugPrivacy` / `:app:verifyReleasePrivacy` 全绿）、不改动 Room v1 表结构与用户数据、使用与 `0.2.0~0.4.0` 完全相同的签名证书打包输出可覆盖安装 APK。

---

## 一、问题根因（严禁再用蓝色勾边或蓝条衬底）

在当前 `design-tokens/ThemeArtwork.kt`（第 79~81、145~147、297~301、373~376、456~473 行）中：
1. **积雪被困在卡片 `Surface` 内部**：绘制在 `1.dp` 灰色 `cardBorder()` 下方，观感像贴在白纸里面的花边条，而非落在卡片顶沿（屋檐）上的积雪；
2. **用蓝色强行描边区分白底白雪**：在 `#FFFFFF` 卡片上叠加了 `litSnowSky (#D0E3FA)` 蓝底渐变 + `translate(0f, 2.2f)` 的 `#60A5FA` 亮蓝块 + `snowListLip (#93C5FD)` `1dp` 蓝色描边 + 蓝色小雪花印章，导致视觉上出现一条明显的「蓝色波浪勾边」；
3. **飘雪与主卡残余蓝调过重**：浅色模式下背景飘雪使用了高饱和宝蓝色 `daylightSnowflake = Color(0xFF4B7BEC)`（第 147、298 行），不够像真实白雪；月度主卡 `HeroArtwork`（第 374 行）下的 `snowShade` 也使用了偏厚的 `#93C5FD` 浅蓝带。

---

## 二、自然光学替换方案：「屋檐外凸纯白积雪 + 冷调天色背景 + 无彩色微投影」（全页零蓝线）

真实积雪清晰好看的原理不是“画一条蓝线把雪框起来”，而是**让纯白 `#FFFFFF` 积雪向上堆出卡片顶沿、自然映衬在略深的冬日天色背景前**，并用**极淡的无彩色接触微阴影**表现蓬松厚度。

### 1. 调整 `HyperGlassLight` 背景与卡片明度层次
- **位置**：`design-tokens/MoreMoneyThemes.kt`（第 136~152 行）
- **修改**：
  - `background = Color(0xFFD6E3F3)`（柔和北欧冬日晴空灰蓝，给纯白屋檐积雪与纯白飘雪提供天然轮廓反差）；
  - `surface = Color(0xFFF5F8FD)`（极清透的冰瓷微冷白，肉眼仍保持干净明亮，正文 `#0F172A` 对比度约 17.8:1，同时为纯白 `#FFFFFF` 积雪留出真实的高光明度余量）；
  - `surfaceVariant = Color(0xFFE3ECF7)`。

### 2. 用屋檐积雪容器 `SeasonalCardSurface` 替代内嵌雪条
- **位置**：`design-tokens/ThemeArtwork.kt` & `app/src/main/java/com/moremoney/app/ui/LedgerScreen.kt`（按日明细卡第 155~162 行、收支月历卡 `CalendarCard` 第 463~470 行）
- **结构要求**：
  - 提供统一的季节卡片容器（如 `SeasonalCardSurface`）：
    - 当 `style == AppThemeStyle.HYPER_GLASS` 时，外层使用 `Box`：内部 `Surface`（`RoundedCornerShape(20.dp)`、`color = MaterialTheme.colorScheme.surface`、`border = cardBorder()`、`shadowElevation = if (dark) 0.dp else 1.5.dp`）增加 **`Modifier.padding(top = 7.dp)`**；在 `Box` 顶部叠放 **`Canvas(Modifier.fillMaxWidth().height(16.dp).align(Alignment.TopCenter))`**，**绘制在 `Surface` 上边框之上**。
    - 当 `style` 为 `TURBO_CORAL`（秋日银杏）或 `MONET_LAVENDER`（春日落樱）时，继续保留右上角银杏叶 / 樱花瓣装饰（无需多余顶高）。
    - 其余无顶边装饰主题（`RU_CELADON`、`OBSIDIAN_GOLD`、`EINK_MONO`、`DYNAMIC_WALLPAPER`）直接渲染普通 `Surface`，**零额外顶部间距**。
- **彻底清理旧蓝边代码**：
  - 删除 `Shapes.snowList`（六连均匀波浪）、`Shapes.snowListLip`、`litSnowSky`、`darkSnowSky` 以及 `ListCardCap` 里的蓝底渐变和角落两枚蓝色小雪花印章。
- **替换为两朵不对称、圆润蓬松的屋檐雪堆路径**（模型宽度 `360f`，横向按 `size.width / 360f` 缩放，纵向按 `density` 缩放，`y = 7f` 恰好对齐 `Surface` 的顶边框线；左右主动避开 `20.dp` 圆角肩部，避免悬空或生硬裁切）：
  - **主雪堆 `snowRoofMain`（左中屋檐 `x = 18..228`）**：
    ```text
    M18,7.2 C28,2.6 54,0.8 88,1.2 C118,1.5 136,3.4 162,2.4 C190,1.4 214,3.6 228,7.2 C214,9.8 188,10.8 156,9.8 C126,8.9 98,11.2 64,10.4 C38,9.8 24,8.6 18,7.2 Z
    ```
  - **副雪堆 `snowRoofSide`（右侧屋檐 `x = 252..342`，中间 `228..252` 自然露出一小段干净卡沿，打破死板满铺条）**：
    ```text
    M252,7.2 C264,3.4 286,1.8 308,2.2 C326,2.5 336,4.4 342,7.2 C334,9.2 316,10.4 294,9.9 C272,9.4 259,8.5 252,7.2 Z
    ```
- **绘制层次（严格禁止任何 `Stroke` 描边与蓝色填充！）**：
  1. **第 1 层 · 极淡无彩色接触微阴影**：将两朵雪堆向下平移 `translate(0f, 1.5f)`，填充低透明度中性暗岩色 `Color(0xFF0F172A).copy(alpha = if (dark) 0.26f else 0.055f)`（浅色 5.5% 中性微阴影，只呈现柔和立体蓬松感，绝不产生脏边或蓝边）。
  2. **第 2 层 · 纯白蓬松雪体**：直接覆盖在卡片 `y = 7f` 上边框之上（自然遮住雪堆压住的那段灰色卡边框）：
     - **浅色模式**：`Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.74f to Color(0xFFFFFFFF), 1f to Color(0xFFEEF3F9), startY = 0f, endY = 11.5f)`；
     - **深色模式**：`Brush.verticalGradient(0f to Color(0xFFF8FAFC), 0.72f to Color(0xFFE5ECF6), 1f to Color(0xFFCFD9E8), startY = 0f, endY = 11.5f)`，配合 `alpha = 0.94f`。

### 3. 浅色模式飘落雪花与月度主卡同步去蓝边
- **位置**：`design-tokens/ThemeArtwork.kt`
  1. **飘落雪花（第 297~301 行）**：移除宝蓝色 `daylightSnowflake (#4B7BEC)`。浅色模式下同样绘制**纯白 `#FFFFFF` 六角雪花**（背景层 alpha 约 `0.86f * seed.opacity`），在雪花本体前先以微偏移 `(0f, 1.1f)` 绘制极淡冷灰底影 `Color(0xFF334155).copy(alpha = 0.13f)`，在 `#D6E3F3` 冬日天色背景上呈现自然晶莹的白雪质感。
  2. **月度主卡 `HeroArtwork`（第 373~376 行）**：将原本偏厚的 `#93C5FD` 浅蓝带 `snowShade` 改为柔和半透明白霜过渡 `Color.White.copy(alpha = 0.22f)`（并缩小下偏移至约 `1.8f`），使月度主卡与下方列表卡的积雪风格完全统一，全页面零蓝色勾边。

---

## 三、测试更新与覆盖安装打包

1. **更新单元测试**（`app/src/test/java/com/moremoney/app/ui/ThemeArtworkTest.kt`）：
   - 移除已废弃的 `litSnowSky`、`darkSnowSky`、`daylightSnowflake` 蓝调断言；
   - 改为验证 `HyperGlassLight` 下纯白积雪 `#FFFFFF` 相对冬日天色背景 `#D6E3F3` 与冰瓷卡面 `#F5F8FD` 具备自然明度层次（`white.luminance() > surface.luminance() > background.luminance()` 且 `#FFFFFF` 与 `#D6E3F3` 有清晰对比度），以及雪堆接触阴影为低饱和中性色（不含高饱和蓝偏）。
2. **版本号递增**（`app/build.gradle.kts`）：
   - `versionCode = 7`、`versionName = "0.4.1"`。
3. **验证与打包**：
   - 运行并全绿通过：
     - `.\gradlew.bat :app:testDebugUnitTest`
     - `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy`
   - 执行 `.\gradlew.bat :app:assembleRelease`，使用与 `0.2.0~0.4.0` 相同的 `debug.keystore` 对齐签名输出 **`app/build/outputs/install/MoreMoney-0.4.1-install.apk`**；
   - 用 `aapt2 dump badging` 与 `apksigner verify --verbose --print-certs` 验证 `package='com.moremoney.app'`、`versionCode='7'`、`versionName='0.4.1'`，且证书 SHA-256 指纹仍为 `aa5a3dbed662c4d1eaa7d96a0d7f39bc7be603a29298fc8005268e9bb791bb62`。
