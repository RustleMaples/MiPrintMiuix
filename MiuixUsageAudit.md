# Miuix 使用审计报告 (`MiuixUsageAudit.md`)

## 1. 依赖与版本说明

- **Maven Group**: `top.yukonga.miuix.kmp`
- **实际使用版本**: **`0.9.5-rc06`**（Maven Central 截至 2026-12-28 的最新可解析 HyperOS 4 时代模块化版本；说明：`4.0.0` 版本号在 Maven Central 尚不存在，`v0.9.5-rc07` 仅存在于 Git Tag 尚未发布至 Maven Central，`miuix-icons-symbol` 自 `0.9.5-rc03` 起提供）。
- **显式声明模块**（`gradle/libs.versions.toml` + `shared/build.gradle.kts`）：
  - `miuix-ui`
  - `miuix-preference`
  - `miuix-nav`
  - `miuix-icons-symbol`
  - `miuix-squircle`
- **Material 混用计数**: **0**（全工程零 `androidx.compose.material*`、零 `org.jetbrains.compose.material*`、零 `AlertDialog`、零硬编码 `fontSize`）。

---

## 2. 逐页面 Miuix 组件与源码映射

### 2.1 应用外壳与自适应导航（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/MiPrintApp.kt`）
| UI 元素 | Miuix 组件 | 所属模块 / 包 |
| --- | --- | --- |
| 根主题 | `MiuixTheme(colors = darkColorScheme()/lightColorScheme())` | `miuix-ui` (`top.yukonga.miuix.kmp.theme`) |
| 页面路由与返回栈 | `NavDisplay`, `NavController`, `rememberNavBackStack` | `miuix-nav` (`top.yukonga.miuix.kmp.nav.core`) |
| 主外壳 | `Scaffold`（内置 `MiuixPopupHost()` 宿主） | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 顶部栏与折叠滚动 | `TopAppBar`, `MiuixScrollBehavior` | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 手机竖屏底栏（`< 640.dp`） | `NavigationBar`, `NavigationBarItem` | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 平板/横屏侧栏（`>= 640.dp`） | `NavigationRail`, `NavigationRailItem`, `rememberNavigationRailState` | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 提示条宿主 | `SnackbarHost`, `SnackbarHostState` | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 顶部操作按钮 | `IconButton` | `miuix-ui` (`top.yukonga.miuix.kmp.basic`) |
| 图标 | `Symbol`, `MiuixIcons.Symbol.*`, `toImageVector` | `miuix-icons-symbol` (`top.yukonga.miuix.kmp.symbol`) |

### 2.2 公共组件（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/components/MiPrintComponents.kt`）
| UI 元素 | Miuix 组件 | 特性说明 |
| --- | --- | --- |
| 平滑进度条 (`SmoothProgressBar`) | `LinearProgressIndicator` + `ProgressIndicatorDefaults` | 通过 `animateFloatAsState` 平滑过渡打印/传输/耗材进度 |
| 中性状态胶囊 (`StatusPill`) | `Text` + `Modifier.squircleBackground` | `miuix-squircle` 连续曲率圆角 + 次要中性色，避免刺眼红框 |
| 耗材余量行 (`ConsumableLevelRow`) | `Text` + `SmoothProgressBar` | 统一走 `MiuixTheme.textStyles` |

### 2.3 页面 1：设备发现与连接（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/screens/DevicesScreen.kt`）
- 分组与容器：`SmallTitle`、`Card`（开启 `PressFeedbackType.Tilt` 倾斜反馈）、`HorizontalDivider`
- 列表与设置项：`BasicComponent`、`ArrowPreference`（扫描、Wi-Fi Direct、手动添加 IP）
- 表单与按钮：`Button`（含 `ButtonDefaults.buttonColorsPrimary()`）、`TextButton`、`TextField`、`Text`
- 弹窗宿主：`OverlayDialog`（手动 IP 添加弹窗，内部使用 `OverlayDropdownPreference` 选择机型）
- 物理滚动：`Modifier.overScrollVertical()`；`>= 840.dp` 自动切换双栏布局

### 2.4 页面 2：打印预览与参数设置（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/screens/PrintPreviewScreen.kt`）
- 预览容器：`Card(pressFeedbackType = PressFeedbackType.Tilt)` + `squircleBackground` / `squircleClip`
- 打印质量（`print-quality`）：`RadioButtonPreference`（草稿 `3` / 标准 `4` / 高质量 `5`）
- 打印份数：`SliderPreference`
- 纸张尺寸 / 色彩模式 / 方向 / 缩放 / 浓度：`OverlayDropdownPreference`
- 排版开关：双面打印使用 `SwitchPreference`，逐份与逆序使用 `CheckboxPreference`
- 离线提示：`BasicComponent`
- 物理滚动：`Modifier.overScrollVertical()`；`>= 840.dp` 自动切换左预览右参数双栏布局

### 2.5 页面 3：设备设置与进阶维护（`shared/src/commonMain/kotlin/io/rustlemaples/miprint/ui/screens/DeviceSettingsScreen.kt`）
- 耗材卡片：`Card` + `ConsumableLevelRow` + `ArrowPreference`（刷新）
- 安静模式（`QuietPrintMode`）：`SwitchPreference`
- 默认打印质量：`OverlayDropdownPreference`
- 低湿防卷纸模式（MIoT）：`SwitchPreference`
- 喷头校准与清洗：`ArrowPreference` + `OverlayDialog` 二次确认
- 设备信息（型号 / 固件 / 序列号 / IP）：`BasicComponent`
- Wi-Fi Direct 密码修改：`ArrowPreference` + `OverlayDialog` + `TextField`
- 协议日志入口：`ArrowPreference`（跳转至二级页面，主界面保持干净）

### 2.6 二级页面（`miuix-nav` 子路由）
- `CalibrationWizardScreen.kt`：`Scaffold`、`TopAppBar`、`MiuixScrollBehavior`、`IconButton`、`SmallTitle`、`Card`、`BasicComponent`、`HorizontalDivider`、`SmoothProgressBar`、`StatusPill`、`Button`、`Modifier.overScrollVertical()`
- `ProtocolDiagnosticsScreen.kt`：`Scaffold`、`TopAppBar`、`MiuixScrollBehavior`、`IconButton`、`SmallTitle`、`Card`、`BasicComponent`、`HorizontalDivider`、`StatusPill`、`Text`、`Modifier.overScrollVertical()`

---

## 3. 排版与静态规范自检

所有界面文字样式统一来源于 `MiuixTheme.textStyles`（`headline1`、`body1`、`body2`、`button`、`footnote1`、`footnote2`），未硬编码 `fontSize`；所有交互卡片使用 Miuix 内置 `TiltFeedback` 与 `overScrollVertical()` 弹性越界效果。
