# MiPrintMiuix v2.0

基于 **Compose Multiplatform** 与 **Miuix (`top.yukonga.miuix.kmp:0.9.5-rc06`)** 构建的第三方小米打印 Android 客户端，参考 `KernelSU`、`XMillet` 及官方 Miuix 示例实现原生 HyperOS 液态玻璃交互。

## 主要特性
- **原生 HyperOS 液态玻璃体验**：
  - `GlassTopAppBar`（渐进式模糊）+ 手机悬浮 `GlassNavigationBar` / 平板可折叠 `GlassNavigationRail`
  - `HorizontalPager` 弹簧切页、`PullToRefresh` 下拉扫描、`scrollEndHaptic()` + `overScrollVertical()`
  - `GlassDialog` / `GlassDropdownPreference` / `GlassTabRow` / `navTransitionSource` 容器展开转场
  - 水印 Hero 状态卡 + 双列 Bento 快捷卡 + 无分割线分组 `Card`
  - 支持 `ColorSchemeMode`（跟随系统 / 浅色 / 深色 / 莫奈取色）与液态玻璃开关
- **全格式离线文档排版与打印**：
  - 原生支持 **PDF、单/多张图片（自动合并 PDF）、DOCX、DOC（OLE2 Word 97–2003 二进制 Piece Table / RTF / HTML-DOC / 误命名 DOCX）、XLSX、PPTX、TXT、MD、CSV、RTF**
  - 本机 `PdfDocument` + `StaticLayout` 中文自动换行排版，内置多页 `PdfRenderer` 翻页预览
- **微信 / 系统分享直连 (Direct Share)**：
  - 注册完整 `ACTION_SEND` / `ACTION_SEND_MULTIPLE` / `ACTION_VIEW`（含 `application/octet-stream` 兼容微信 `FileProvider`）
  - 通过 `shortcuts.xml` + `ShortcutManager` 在分享面板发布「小米打印 · 快速打印」及最近连接打印机直达快捷方式
  - 在微信选择「用其他应用打开」或「分享 → 小米打印」后自动排版、跳转打印预览页并重连目标打印机
- **真实打印协议与进阶控制**：
  - 基于本机 `com.mi.print` v4.1.812 静态逆向验证的 IPP/2.0、HP LEDM XML（`QuietPrintMode`、`ConsumableConfigDyn.xml`、`InternalPrintDyn.xml`、`/Calibration/Session`、Wi-Fi Direct HTTPS 三步配置）与 MIoT/HIoT JSON-RPC

## 文档
- [ProtocolAnalysis.md](ProtocolAnalysis.md)：官方 `com.mi.print` APK 逆向分析报告
- [MiuixUsageAudit.md](MiuixUsageAudit.md)：Miuix v2.0 液态玻璃组件审计与零 Material 混用确认

> 本项目仅用于本地互操作研究与学习，仓库内不包含任何官方 APK、DEX、签名密钥或个人凭证。
