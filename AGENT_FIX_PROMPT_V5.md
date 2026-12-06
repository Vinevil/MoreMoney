# 视觉与交互升级指令书 v5 (AGENT_FIX_PROMPT_V5) — 有余记账 (MoreMoney) v0.5.0

> **致接手修改的开发 Agent**：  
> `v0.4.1`（`versionCode = 7`）已通过体验验收。本次 **v0.5.0** 针对用户实机体验反馈的 **4 项视觉质感问题** 做深度精修：移除主题选中角标对号、为全部 6 套氛围主题补齐“零额外留白 + 饱满卡檐堆叠 + 卡内极淡透底水印”、放开前景主题粒子全屏飘落，以及参照红米 HyperOS 文件管理器将底部悬浮导航栏重构为**无实底截断、越往下越模糊（Progressive Blur）**风格。

---

## 硬性红线（严禁破坏）

1. **零联网权限**：`debug` 与 `release` 合并 Manifest 严禁出现 `INTERNET`、`ACCESS_NETWORK_STATE` 或白名单外权限，`:app:verifyDebugPrivacy` 与 `:app:verifyReleasePrivacy` 必须全绿；严禁引入第三方模糊库以外的冗余/联网依赖（渐进模糊优先使用 Android 原生 AGSL `RuntimeShader` + `RenderEffect`）。
2. **数据与功能零回退**：不修改 Room v1 表结构，完整保留 `v0.4.1` 已有的全部功能（双语切换、年月直达、账本管理、搜索动效、无蓝边自然白雪原则）。
3. **同签名可覆盖安装**：`app/build.gradle.kts` 升级至 `versionCode = 8`、`versionName = "0.5.0"`，使用与 `0.2.0~0.4.1` **完全相同的签名证书**（SHA-256 指纹：`aa5a3dbed662c4d1eaa7d96a0d7f39bc7be603a29298fc8005268e9bb791bb62`）对齐签名并输出 **`app/build/outputs/install/MoreMoney-0.5.0-install.apk`**。

---

## 1. 删除「外观与触感」主题卡片右上角带圈对号
> 对应用户反馈 #1

- **位置**：`app/src/main/java/com/moremoney/app/ui/GuideSettings.kt`（`ThemeOptions`，第 252~255 行）
- **现状问题**：选中的主题卡片已经有 `BorderStroke(2.dp, colors.primary)` 外框高亮，右上角再叠一个 `15.dp` 圆形对号角标显得多余拥挤。
- **修改要求**：
  - **直接删除第 252~255 行的 `if (selected) Surface(...) { Icon(Icons.Rounded.Check, ...) }` 对号角标**（若 `Icons.Rounded.Check` 在 `GuideSettings.kt` 内无其他引用，顺手移除其 import）；
  - 保留清晰的 `2.dp` 主色外框高亮（可选：选中态底色微调为 `colors.primaryContainer.copy(alpha = 0.28f)`，未选中保持 `colors.surfaceVariant.copy(alpha = 0.60f)`，干脆克制）。

---

## 2. 全 6 套氛围主题卡片装饰补齐与升级：零额外留白、饱满尺寸、满铺覆雪包角 + 卡内半透水印巧思
> 对应用户反馈 #2

- **现状痛点剖析**：
  1. `v0.4.1` 为消除卡片上方空白，在 `design-tokens/ThemeArtwork.kt`（第 480~493 行）把 `秋日银杏` 和 `春日落樱` 的叶片/花瓣缩成了 `.13f~.18f * density`，变得过小；
  2. `冬日初雪` 的 `SnowRoof`（`x = 18..228`、`252..342`）中间有断口且左右两端圆角肩部没覆盖到，积雪偏单薄；且仅给 `HYPER_GLASS` 加 `padding(top = 7.dp)` 导致卡片高度与其他主题不统一；
  3. 其余 3 套氛围主题（`宋韵听雨`、`暗夜流金`、`极客松墨`）在下方按日明细卡与月历卡上完全缺少主题标志。

- **统一架构方案（「外沿跨界堆叠 + 卡内极淡透底水印」，全主题 0 额外文字留白）**：
  - **位置**：`app/src/main/java/com/moremoney/app/ui/LedgerScreen.kt`（`SeasonalCardSurface`，第 453~483 行）& `design-tokens/ThemeArtwork.kt`
  - **布局机制**：
    - **所有 7 套主题保持完全一致的卡片高度与文字上边距**：取消仅针对初雪的 `Modifier.padding(top = 7.dp)`，也**不要**在 `Column` 顶部放置占高度的 `Spacer` 或 `ListCardCap` 空白条；首行文字（如 `12月6日 周日`）距离卡片上边框统一保持紧凑的 `11.dp`。
    - 巧妙借用 `LazyColumn` 原本的 `verticalArrangement = Arrangement.spacedBy(12.dp)` 卡片间隙：
      - `SeasonalCardSurface` 外层使用**不裁切**的 `Box(Modifier.fillMaxWidth())`（注意不要给外层 `Box` 加 `.clip(...)`）；
      - 中层为 `Surface(shape = RoundedCornerShape(20.dp), color = colors.surface, border = cardBorder(), shadowElevation = ...)`，内部用 `Box` 先绘**裁切在卡片圆角内的极淡水印层 `CardWatermark`**（`matchParentSize()`），再叠 `Column(content = content)`；
      - 最上层为**不裁切的卡檐跨界装饰层 `CardRimOverlay`**（`Modifier.matchParentSize()` 或顶对齐 `Canvas`），直接从 `y = -6.dp` 到 `y = +12.dp` 向上自然探入卡片上方的 `12.dp` 间隙、向下跨压在卡片上边框上——**既不撑高卡片/不推低文字，又能完整展现饱满尺寸的主题元素！**

- **6 套氛围主题逐一精绘规格**（第 7 套 `壁纸取色 DYNAMIC_WALLPAPER` 保持纯净无装饰）：

  | 主题 | ① 卡檐跨界装饰（`CardRimOverlay`，跨压 `y = 0` 上边框，向上探入间隙） | ② 卡内极淡透底水印（`CardWatermark`，融入卡片底层背景，绝不遮挡文字） |
  | :--- | :--- | :--- |
  | **1. 冬日初雪**<br>`HYPER_GLASS` | **全宽包角饱满覆雪屋檐**（模型宽 `360f`）：从**左圆角肩部（`x = 2`）连续不断裂地覆盖至右圆角肩部（`x = 358`）**，两端顺着 `20.dp` 圆角上弧自然包角挂雪：<br>上沿 `M 2,13 Q 4,1.5 22,-3.2 C 58,-6.2 98,-1.8 136,-4.4 C 178,-6.5 218,-1.6 262,-4.8 C 302,-6.4 336,-2.2 346,-0.5 Q 356,1.8 358,13`<br>下沿 `C 340,7.5 304,9.2 262,7.2 C 218,5.4 182,9.4 138,7.4 C 94,5.6 52,9.2 18,7.6 Q 7,8.5 2,13 Z`<br>完整覆盖整条顶部灰边框与左右肩角。**继续严禁任何蓝色勾边**——纯白雪体渐变（`#FFFFFF → #EEF3F9`；深色 `#F8FAFC → #CFD9E8` alpha `0.94f`）+ 下移 `1.5dp` 的 `5.5%` 中性暗岩微阴影（`#0F172A`）。 | 卡片右侧偏下背景绘制半枚微放大的六角枝晶雪花水印（浅色 `#64748B` alpha `0.055f`，深色 `#DBEAFE` alpha `0.055f`）。 |
  | **2. 秋日银杏**<br>`TURBO_CORAL` | **恢复饱满大尺寸**（`.38f` / `.32f` / `.25f * density`）：顶沿中右段（约 `x = width * 0.58 .. 0.78`，避开左侧日期与最右金额）跨压卡顶边框斜倚堆叠 **2 片大号金黄琥珀折扇银杏叶**（叶尖与叶柄向上探出卡顶 `3~4.5dp`，配 `6%` 暖褐微投影），左上肩角（约 `x = 28.dp`）轻倚 **1 片小银杏叶（`.25f`）**。 | 卡片右下角绘一片放大斜置的折扇银杏叶剪影与放射叶脉水印（`#B45309` alpha `0.055f`）。 |
  | **3. 春日落樱**<br>`MONET_LAVENDER` | **恢复饱满大尺寸**：顶沿中右段跨压边框停落 **1 朵盛放五瓣樱花（`.42f * density`）+ 2 片随风斜落的缺口单瓣（`.36f`、`.30f * density`）**，左上肩角轻落 **1 片小樱瓣（`.26f`）**，花瓣边缘探出卡顶 `3~4dp`。 | 卡片右侧背景叠一朵微放大的柔粉五瓣樱水印（`#DB2777` alpha `0.055f`）。 |
  | **4. 宋韵听雨**<br>`RU_CELADON` | 顶沿中右段压线绘 **1 颗晶莹青玉雨珠轻落卡檐并漾开半透月牙水纹**（跨 `y = -3dp .. +7dp`，alpha `0.34f`，复用真实断口 `waterRipple`）。 | 卡片顶部内侧铺 `16.dp` 极淡青绿烟雨微晕（`rainTeal` / `rainLight` alpha `0.07f → 0f`），右半侧底部融入极淡的**宋画双层远山黛影与一道曲水波纹水印**（alpha `0.065f`）。 |
  | **5. 暗夜流金**<br>`OBSIDIAN_GOLD` | 沿卡片顶部边缘绘一道渐隐**鎏金流光细脊**（`#00E5B869 → #B0FDE68A → #00E5B869`，`1.4dp`），顶沿偏右跨压边框点缀 **1 大 2 小四角鎏金星芒**（主星向上探出卡顶 `3.5dp`，配柔和金色径向光晕 alpha `0.16f`）。 | 卡片右上至中部偏右融入纤细半透明星轨弧线与微星水印（`#E5B869` alpha `0.07f`）。 |
  | **6. 极客松墨**<br>`EINK_MONO` | 从卡片右上肩角（跨 `y = -3.5dp .. +11dp`）斜探入一枝**带竹节的水墨细竹竿与 3 片浓淡相叠的竹叶**（alpha `0.22f~0.34f`，注意与首行右侧汇总金额保持克制透明度或避让，如文人笺纸题签）。 | 卡片右下背景叠 2 片极淡的远景水墨竹叶暗影（alpha `0.055f`）。 |

---

## 3. 放开雪花等主题粒子，真正飘在页面与模块上方
> 对应用户反馈 #3

- **根因定位**：`MoreMoneyApp.kt` 第 413 行已将 `ThemeAtmosphere(Modifier.matchParentSize(), foreground = true)` 放在 `Scaffold` 之上，但 `design-tokens/ThemeArtwork.kt`（第 284~293、359 行）写了：
  ```kotlin
  val xSpace = if (foreground) (w * .055f).coerceAtMost(24f) else w
  ```
  将前景粒子死死锁在屏幕左右 `24.dp` 外边距缝隙内，且透明度压到 `.21f`、仅有 3 枚（`i % 5 == 0`），导致没有任何粒子飘过卡片与主模块表面。
- **修改要求**：
  1. **解除左右边缘限制**：前景层 `xSpace` 改为全屏宽度 **`val xSpace = w`**（`homeX = 0f`），让前景雪花、银杏叶、樱花瓣、细雨、星芒、竹叶自然飘过 `MonthlyCard`、月历卡与账单列表卡上方，形成「背景远景层 + 卡片内容层 + 前景近景层」双层立体视差；
  2. **调整前景数量与克制通透度**：
     - 粒子总数微调为 `18`（`RU_CELADON` `16`、`EINK_MONO` `12`），前景粒子设为 `i % 3 == 0`（约 5~6 枚近景粒子全屏舒缓飘落，其余 10~12 枚留在背景层）；
     - 前景透明度由 `.21f` 提升至 **`.38f ~ .46f` × `seed.opacity`**；其中 `HYPER_GLASS` 浅色前景雪花用纯白 `#FFFFFF`（alpha `0.78f * seed.opacity`）搭配 `(0f, 0.9f)` 微偏移的极淡中性底影 `Color(0xFF334155).copy(alpha = 0.14f)`，保证飘过浅色卡片时晶莹可辨、飘过深蓝月度主卡时洁白通透，且不干扰文字阅读；
  3. **保持 100% 触摸穿透**：前景 `Canvas` 严禁挂载任何 `pointerInput` / `clickable` 修饰符。

---

## 4. 底部悬浮导航栏重构为红米 HyperOS「无实底 · 越往下越模糊」风格
> 对应用户反馈 #4（参照红米文件管理器底部悬浮渐进模糊效果）

- **根因定位**：`app/src/main/java/com/moremoney/app/MoreMoneyApp.kt`（第 262~350 行）使用 `Scaffold(bottomBar = { ... })` 并给内容区加了 `Box(Modifier.fillMaxSize().padding(padding))`；`bottom padding`（约 `84.dp`）将全部滚动列表在胶囊导航栏上方硬生生截断，导致胶囊背后与四周露出整块页面纯色背景（初雪主题下即一整块浅蓝色实底）。
- **修改要求**：
  1. **内容全屏延伸至屏幕最底端（彻底消除实色底块）**：
     - 取消 `Scaffold` 的 `bottomBar` 占位截断：内容容器 `Box` **仅应用顶部内边距** `Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())`，让四个 Tab 的滚动内容直接延伸到屏幕最底像素（`y = screenHeight`），自然从悬浮胶囊后方滚过。
     - 为确保滚到底部时最后一项不被胶囊遮挡，将底部可滚动留白移入各页面自身的滚动 `contentPadding`（统一定义常量或通过 `CompositionLocal` 传入 `bottomBarScrollPadding = 104.dp + navigationBarsBottomPadding`）：
       - `ui/LedgerScreen.kt`（第 97 行 `LazyColumn` `contentPadding` `bottom`）
       - `ui/StatsScreen.kt`（第 170 行 `LazyColumn` `contentPadding` `bottom`）
       - `ui/Assets.kt`（第 40 行 `LazyColumn` `contentPadding` `bottom`）
       - `ui/GuideSettings.kt`（第 293 行 `SettingsScreen` `Column` 底部留白）
     - `SnackbarHost(snackbar)` 悬浮锚定在胶囊导航栏正上方（`Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp)`），防止撤销提示条被胶囊遮挡。
  2. **实现真正的「越往下越模糊（Progressive Blur）」渐进雾化过渡**：
     - 作用区域：屏幕底部约 **`96.dp + navigationBarHeight`** 的过渡带，**上边缘必须 0 模糊、无任何水平硬切线**，越靠近底边模糊半径越大、雾化越柔和：
     - **Android 13+（API 33+，覆盖所有红米 HyperOS 机型）**：在内容容器 `Box` 的 `Modifier.graphicsLayer` 上挂载原生硬件加速 **`android.graphics.RuntimeShader` + `RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()`**（零第三方依赖、零权限）：
       - `fragCoord.y < blurStart` 的上方区域直接返回 `content.eval(fragCoord)`（零开销、100% 锐利）；
       - `fragCoord.y >= blurStart` 区域计算归一化深度 `t = smoothstep(blurStart, resolution.y, fragCoord.y)`，模糊采样半径按二次曲线递增 **`radius = t * t * maxRadiusPx`**（顶部 `0dp` → 底部约 `16.dp` 多方向圆盘/高斯采样），并随 `t` 柔和混入轻薄雾面色 `mix(blurred, mistColor, t * t * 0.52)`（浅色用清透白雾/浅卡面色，深色用暗色薄雾）；注意当组件宽高 `<= 0` 时安全跳过 `renderEffect` 避免异常。
     - **Android 8~12（API 26~32 兼容回退）**：在底部叠加不拦截触摸的多段非线性缓入柔雾渐变遮罩（`0f → Transparent`、`0.35f → surface@0.18f`、`0.70f → surface@0.55f`、`1f → surface@0.84f`）。
  3. **精修悬浮玻璃胶囊质感**（`MoreMoneyApp.kt` 第 323~345 行）：
     - 将底部胶囊放在主 `Box` 的 `Alignment.BottomCenter`（带 `navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)`），确保触摸交互优先级正常；
     - 胶囊底色采用轻盈半透磨砂质感（浅色 `Color.White.copy(alpha = 0.88f)` 或 `colors.surface.copy(alpha = 0.88f)`，深色 `colors.surface.copy(alpha = 0.86f)`），配细腻高光描边 `BorderStroke(0.8.dp, if (dark) colors.outline.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.85f))` 与柔和 `shadowElevation = 6.dp`；完整保留中间 `+` 记账按钮与新手引导 `onGloballyPositioned { fabBounds = it.boundsInRoot() }` 坐标采集。

---

## 5. 测试与打包交付清单

1. **新增 / 更新单元测试**（`app/src/test/java/com/moremoney/app/ui/ThemeArtworkTest.kt` 等）：
   - 校验全部 6 套氛围主题（`HYPER_GLASS`、`TURBO_CORAL`、`MONET_LAVENDER`、`RU_CELADON`、`OBSIDIAN_GOLD`、`EINK_MONO`）均启用卡片装饰，仅 `DYNAMIC_WALLPAPER` 为纯净无装饰；
   - 校验 `ThemeAtmosphere` 前景粒子横向分布范围覆盖全屏宽度 `w`（不再被限制在 `24.dp` 页边）；
   - 校验渐进模糊参数计算边界（`t = 0` 时半径为 `0`、随 `y` 单调递增、`height <= 0` 安全返回无异常）。
2. **执行并通过**：
   - `.\gradlew.bat :app:testDebugUnitTest`
   - `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy`
   - `.\gradlew.bat :app:assembleRelease`，使用原 `debug.keystore` 对齐签名生成 **`app/build/outputs/install/MoreMoney-0.5.0-install.apk`**。
3. **交付核验**：
   - 用 `aapt2 dump badging` 确认 `package='com.moremoney.app'`、`versionCode='8'`、`versionName='0.5.0'`；
   - 用 `apksigner verify --verbose --print-certs` 确认校验通过且 Signer #1 证书 SHA-256 指纹仍为 `aa5a3dbed662c4d1eaa7d96a0d7f39bc7be603a29298fc8005268e9bb791bb62`；
   - 附上修改摘要、测试通过统计与 APK 路径。
