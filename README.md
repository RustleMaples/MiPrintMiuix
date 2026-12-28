# MiPrintMiuix

基于 **Compose Multiplatform** 与 **Miuix (`top.yukonga.miuix.kmp:0.9.5-rc06`)** 构建的第三方小米打印 Android 客户端，协议参数与控制接口依据本机官方 `com.mi.print` (v4.1.812) 静态逆向结果实现。

## 主要特性
- **设备发现与连接**：局域网 mDNS (`_ipp._tcp.` / `_ipps._tcp.`)、Wi-Fi Direct (`192.168.223.1`)、手动 IP。
- **完整打印链路**：图片/PDF 预览、份数、纸张尺寸、色彩模式、方向、缩放、浓度、双面/逐份/逆序、任务发送/轮询/取消。
- **进阶设备控制**：
  - 打印质量（`print-quality`: `3` 草稿 / `4` 标准 / `5` 高质量，校验后应用）
  - 安静模式（LEDM `QuietPrintMode` 读写与状态回显）
  - 耗材余量（LEDM `ConsumableConfigDyn.xml`，自动回退 IPP `marker-*`）
  - 喷头清洗（`InternalPrintDyn.xml`）与喷头校准（`/Calibration/Session` 向导）
  - Wi-Fi Direct 热点密码读取与更新（HTTPS 三步 LEDM 链路）
- **HyperOS 设计体验**：100% 原生 Miuix 组件，自适应底栏/侧栏与双栏布局，平滑进度动画，克制中性异常态。

## 文档
- [ProtocolAnalysis.md](ProtocolAnalysis.md)：官方 `com.mi.print` APK 逆向分析报告
- [MiuixUsageAudit.md](MiuixUsageAudit.md)：Miuix 组件审计与零 Material 混用确认

> 本项目仅用于本地互操作研究与学习，仓库内不包含任何官方 APK、DEX、签名密钥或个人凭证。
