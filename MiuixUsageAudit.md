# Miuix 使用审计报告 (`MiuixUsageAudit.md`) — v2.0

## 1. 依赖与版本说明

- **Maven Group**: `top.yukonga.miuix.kmp`
- **实际使用版本**: **`0.9.5-rc06`**（Maven Central 截至 2026-12-28 的最新可解析 HyperOS 4 时代模块化版本；`4.0.0` 在 Maven Central 不存在，`v0.9.5-rc07` 仅在 Git Tag 尚未发布至 Maven Central）。
- **显式声明模块**（`gradle/libs.versions.toml` + `shared/build.gradle.kts`）：
  - `miuix-ui`、`miuix-preference`、`miuix-nav`、`miuix-icons-symbol`、`miuix-squircle`、`miuix-blur`、`miuix-glass`
- **参考的社区深度 Miuix 实践**：
  - `tiann/KernelSU`：`GlassTopAppBar(progressiveBlur = true)`、`GlassNavigationRail` 动态 `RailInsets`、`HomeMiuix` 水印 Hero 状态卡 + `PressFeedbackType.Tilt`、`scrollEndHaptic()` + `overscrollEffect = null`
  - `univers629/XMillet`：`ThemeController` + 动态 `enableEdgeToEdge` 系统栏配色同步、无分割线分组卡片、Bento 快捷动作卡
  - `compose-miuix-ui/miuix` 官方示例：`rememberLayerBackdrop` + `layerBackdrop`、`PullToRefresh`、`GlassDialog` + `GlassDialogButton`、`GlassTabRow`、`navTransitionSource` 容器展开转场
- **兼容策略**：`AndroidManifest.xml` 声明 `<uses-sdk tools:overrideLibrary="top.yukonga.miuix.kmp.blur" />`，运行时通过 `isRuntimeShaderSupported()` 自动判断；Android 13+ 呈现原生液态玻璃实时模糊，低版本自动降级为纯色表面，保留 `minSdk = 26`。
- **Material 混用计数**: **0**（全工程零 `androidx.compose.material*`、零 `org.jetbrains.compose.material*`、零 `AlertDialog`、零硬编码 `fontSize`）。

---

## 2. 逐页面 Miuix 组件与源码映射

### 2.1 应用外壳与液态玻璃导航（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/MiPrintApp.kt`）
- `MiuixTheme(controller = ThemeController(...))`（支持跟随系统 / 浅色 / 深色 / 莫奈取色）
- `NavDisplay` / `NavController` / `rememberNavBackStack`（`miuix-nav`）
- `Scaffold`（根级承载 `MiuixPopupHost()` 与 `SnackbarHost`；各子页 `popupHost = {}` 保证弹窗渲染在最顶层）
- `HorizontalPager` + `springAnimateToPage`（原生弹簧切页）
- `GlassNavigationBar` / `GlassNavigationItem`（手机竖屏 `< 640.dp` 悬浮玻璃胶囊底栏）
- `GlassNavigationRail` / `rememberGlassNavigationRailState`（平板/横屏 `>= 640.dp` 可折叠液态玻璃侧栏 + 动态 `DynamicRailInsets`）
- `rememberLayerBackdrop` / `Modifier.layerBackdrop`（`miuix-blur`）

### 2.2 公共组件（`MiuixChrome.kt`, `MiPrintComponents.kt`）
- `SmoothProgressBar`：`LinearProgressIndicator` + `animateFloatAsState` 平滑过渡
- `StatusPill`：`Text` + `Modifier.squircleBackground`（中性次要色，克制异常态）
- `BentoActionCard`：`Card(pressFeedbackType = PressFeedbackType.Tilt)` + `squircleBackground` 图标底块
- `ConsumableLevelRow`：`Text` + `SmoothProgressBar`

### 2.3 设备页（`DevicesScreen.kt`）
- `GlassTopAppBar(progressiveBlur = true)` + `GlassIconButton` + `MiuixScrollBehavior`
- `PullToRefresh`（下拉扫描局域网打印机）
- `LazyColumn(overscrollEffect = null)` + `scrollEndHaptic()` + `overScrollVertical()`
- Hero 状态卡：`Card(pressFeedbackType = PressFeedbackType.Tilt)` + 低透明度水印 `Symbol(MiuixIcons.Symbol.Printer)` + `StatusPill` + `SmoothProgressBar` + `TextButton`
- 双列 Bento 快捷卡：`Wi-Fi Direct` / `手动添加 IP`
- 手动添加弹窗：`GlassDialog` + `TextField` + `GlassDropdownPreference` + `GlassDialogButton`（`Normal` / `Primary`）

### 2.4 打印预览页（`PrintPreviewScreen.kt`）
- `GlassTopAppBar(progressiveBlur = true)` + `LazyColumn(overscrollEffect = null)` + `scrollEndHaptic()` + `overScrollVertical()`
- 多页预览卡：`Card` + `squircleClip` + `InfiniteProgressIndicator`（排版加载中）+ `GlassIconButton` 翻页 + `StatusPill` 格式标签（`DOCX`/`DOC`/`PDF`/`XLSX`/`PPTX`/`图片`/`TXT`）+ `SmoothProgressBar` + `TextButton(colors = ButtonDefaults.textButtonColorsPrimary())`
- 双列 Bento 选择卡：`选择图片`（支持多选合并 PDF）/ `选择文档`（PDF / DOC / DOCX / XLSX / PPTX / TXT / MD / CSV / RTF）
- 打印质量：`GlassTabRow`（`print-quality` `3`/`4`/`5`）
- 无分割线参数卡片：`SliderPreference`、`GlassDropdownPreference`（纸张/色彩/方向/缩放/浓度）、`SwitchPreference`（双面）、`CheckboxPreference`（逐份/逆序）

### 2.5 设置与维护页（`DeviceSettingsScreen.kt`）
- `GlassTopAppBar(progressiveBlur = true)` + `GlassIconButton` + 无分割线分组 `Card`
- 耗材余量：`ConsumableLevelRow` + `ArrowPreference`
- 进阶设置：`SwitchPreference`（安静模式 `QuietPrintMode`、低湿防卷纸）、`GlassDropdownPreference`（默认打印质量）
- 外观与显示：`GlassDropdownPreference`（色彩主题 `ColorSchemeMode`）、`SwitchPreference`（液态玻璃模糊开关）
- 维护与诊断：`ArrowPreference` + `navTransitionSource`（容器展开跳至喷头校准/协议日志）、`GlassDialog` + `GlassDialogButton`（清洗确认、Wi-Fi Direct 密码修改）
- 快捷分享说明：`BasicComponent`（说明微信/系统 Direct Share 快捷方式）

### 2.6 二级页面（`CalibrationWizardScreen.kt`, `ProtocolDiagnosticsScreen.kt`）
- `GlassTopAppBar(progressiveBlur = true)` + `GlassIconButton` 返回 + `LazyColumn(overscrollEffect = null)` + `scrollEndHaptic()` + `overScrollVertical()` + `BasicComponent` + `SmoothProgressBar` + `StatusPill` + `TextButton`
