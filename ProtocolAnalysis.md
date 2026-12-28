# 小米打印官方 APK 协议逆向分析报告 (`ProtocolAnalysis.md`)

> 分析目标：本机已安装的官方小米打印客户端 **`com.mi.print`**（设备：`M2007J17C` / `gauguinpro`，ADB 只读提取元信息与 DEX 字节码分析，**未**复制或向仓库提交任何原始 APK、DEX、密钥或个人凭证）。
> - 包路径：`/data/app/~~t1lOwbsCJBAzOG1w5gurjw==/com.mi.print-YItNnbVAY6CsdWTdPJ2GKQ==/base.apk`
> - 版本信息：`versionName=4.1.812`、`versionCode=470`、`minSdk=24`、`targetSdk=30`、体积 `141 MB`（含 `classes.dex`–`classes17.dex`、`libmiio.so`、`libblecipher.so`）
> - 声明规范：下方每条结论均明确标注 **`[已从 APK 实测验证]`** 或 **`[参考公开规范]`**。

---

## 1. 设备型号矩阵 `[已从 APK 实测验证]`

来源：`assets/pluginInfo.json`（v4.0.1.0）及 `assets/pluginInfo_4.1.8.json`（v4.1.7.01）。

| `model` 标识 | 中文名称 | mDNS `product` 标识 | `pid` | `protocolType` | `connectType` | `iotType` | `channelType` | AP / Wi-Fi Direct 前后缀 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `hannto.printer.ginger` | 小米米家喷墨打印一体机 | `(Mi All-in-One Inkjet Printer)` | `67915` | `0`（IPP/LEDM） | `32` | `0` | `6` | `Mi-Setup*All-in-One Inkjet` / `DIRECT-*-Mi All-in-One Inkjet` |
| `hannto.printer.lambic` | 小米激光打印机K100 | `(Mi Laser Printer K100)` | `76786` | `0`（IPP/LEDM） | `64` | `0` | `6` | `Mi-Setup*Mi Laser Printer` / `DIRECT-*-Mi Laser Printer` |
| `hannto.printer.rmy` | 小米米家连供喷墨打印一体机 | — | `3267` | `1`（MIoT/HIoT） | `16` | `1` | `1` | — |
| `hannto.printer.lager` | 小米激光打印一体机K200 | — | `4294` | `1`（MIoT/HIoT） | `16` | `1` | `3` | — |

关键 `adminUrl`（`assets/pluginInfo_4.1.8.json`）：
- `hannto.printer.ginger`: `http://Mi*.local./#hId-pgAirPrint`
- `hannto.printer.lambic`: `http://Mi*.local./sws/index.html?link=/sws/app/settings/network/AirPrint/AirPrint.html`

关键 `props`（`assets/pluginInfo_4.1.8.json`）：
- Ginger / Lambic / Rosemary：`["printer-state", "printer-sub-state", "printer-state-alerts"]`
- Lager：`["printer-state", "printer-sub-state", "printer-state-alerts", "opc-life", "firmware-revision", "serial-number"]`

---

## 2. 设备发现与传输层 `[已从 APK 实测验证]`

1. **mDNS / DNS-SD 服务发现**
   - `Lcom/hannto/hpbase/utils/HpFindDeviceManager;` (`classes15.dex`)：使用 Android `NsdManager` 搜索 `_ipp._tcp.`，在 `onServiceResolved()` 中通过服务名匹配 `(Mi Laser Printer K100)` 与 `(Mi All-in-One Inkjet Printer)`。
   - `Lcom/hp/sdd/servicediscovery/helpers/HPPrinterDiscovery;` (`classes6.dex`)：同时扫描 `_ipp._tcp`、`_ipps._tcp`、`_pdl-datastream._tcp`。
   - `Ljavax/jmdns/*` (`classes8.dex`)：内置 JmDNS 作为备选局域网发现实现。
2. **Wi-Fi Direct 直连通道**
   - `Lcom/hannto/device_detail_module/activity/WifiDirectPassWordActivity;` (`classes12.dex`)、`Lcom/hannto/hpbase/utils/HpInterfaceUtils$23$1$1;` (`classes15.dex`)：直连网关 IP 固定为 **`192.168.223.1`**，默认初始密码 **`12345678`**，密码正则校验为 `^[A-Za-z0-9]+$`。
3. **IPP/2.0 打印通道**
   - `Lcom/hp/library/featurediscovery/DiscoveryTree;` (`classes6.dex`)：路径 **`/ipp/print`**，内置 `com.hp.jipp.*`（`model` / `encoding` / `pdl` / `trans`）协议栈；标准端口 `631`。
4. **HP LEDM HTTP/HTTPS XML 控制通道**
   - `Lcom/hannto/hpbase/utils/HpInterfaceUtils;` (`classes15.dex`) 与 `Lcom/hannto/hpbase/okhttp/HpOkHttpRequestManger;`：直接通过局域网 HTTP/HTTPS 访问 `/DevMgmt/*.xml`、`/Calibration/Session`、`/IoMgmt/Adapters/Wifi1/Profiles/Active`，请求体 `Content-Type: text/xml`。
   - `HpOkHttpRequestManger.init()` 对设备自签名 TLS 证书使用自定义 `SSLSocketFactory` / `X509TrustManager` / `HostnameVerifier`。本客户端将其严格限定在局域网地址（`isSiteLocalAddress || isLinkLocalAddress || isLoopbackAddress`）。

---

## 3. 打印参数与枚举映射 `[已从 APK 实测验证]`

来源：`assets/pluginInfo_4.1.8.json`（`doc-print-parameter`、`image-print-parameter`）与 `Lcom/hannto/comres/plugin/model/PrintParameterModel;` (`classes12.dex`)。

### 3.1 打印质量 (`print-quality`)
| 数值 | 官方描述 | 机型支持 | 对应 IPP `print-quality` |
| --- | --- | --- | --- |
| `3` | 低精度模式（草稿） | Ginger、Rosemary、Lager | `3` (draft) |
| `4` | 正常（默认） | Ginger、Lambic、Rosemary、Lager | `4` (normal) |
| `5` | 高精度模式（高质量） | Ginger、Lambic、Lager | `5` (high) |

### 3.2 色彩模式 (`print-color-mode`)
| 数值 | 官方描述 | 对应 IPP keyword |
| --- | --- | --- |
| `3` | 彩色 | `color` |
| `5` | 黑白 | `monochrome` |

### 3.3 纸张尺寸 (`media-size`)
| 内部代码 | 官方名称 | IPP / PWG `media` 名称 `[参考公开规范]` |
| --- | --- | --- |
| `1007` | A4 | `iso_a4_210x297mm` |
| `1005` | A5 | `iso_a5_148x210mm` |
| `1004` | A6 | `iso_a6_105x148mm` |
| `2004` | 6寸（4×6） | `na_index-4x6_4x6in` |
| `2009` | 7寸（5×7） | `na_5x7_5x7in` |
| `2021` | Letter | `na_letter_8.5x11in` |
| `3005` | B5 | `jis_b5_182x257mm` |
| `3004` | B6 | `jis_b6_128x182mm` |

### 3.4 其它参数
- `orientation`（打印方向）：`-1`（自动）、`0`（竖向，IPP `orientation-requested=3`）、`90`（横向，IPP `orientation-requested=4`）
- `scale`（缩放）：`1`（Fit 适应）、`2`（Fill 填充裁剪）、`3`（Actual 原始尺寸）
- `density`（浓度）：`20`（Low 淡）、`50`（Normal 正常，默认）、`80`（High 浓）
- `copies`（份数）：文档 `1..99`，图片 `1..11`
- 布尔/开关项：`sides`（双面）、`collate`（逐份打印）、`order`（逆序打印）、`withMargin`（有边框）

---

## 4. HP LEDM XML 控制协议 `[已从 APK 实测验证]`

### 4.1 安静模式（重要：真实标签为 `QuietPrintMode`，并非 `MUTE_MODE`）
- 类与方法：`Lcom/hannto/hpbase/utils/HpInterfaceUtils;.c()` (`classes15.dex`)、`Lcom/hannto/comres/entity/hp/HpProductConfigEntity;` (`classes12.dex`)、`Lcom/hannto/device_detail_module/Fragment/GingerFragment$3;`
- 读取：`GET http://<ip>/DevMgmt/ProductConfigDyn.xml`（解析 `fwVersion` / `serialNum` / `productNumber` / `QuietPrintMode`）
- 写入：`PUT http://<ip>/DevMgmt/ProductConfigDyn.xml`，`Content-Type: text/xml`
```xml
<prdcfgdyn2:ProductConfigDyn
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/"
  xmlns:prdcfgdyn2="http://www.hp.com/schemas/imaging/con/ledm/productconfigdyn/2009/03/16"
  xmlns:prdcfgdyn="http://www.hp.com/schemas/imaging/con/ledm/productconfigdyn/2007/11/05">
  <prdcfgdyn2:ProductSettings>
    <dd:QuietPrintMode>enabled</dd:QuietPrintMode> <!-- 或 disabled -->
  </prdcfgdyn2:ProductSettings>
</prdcfgdyn2:ProductConfigDyn>
```
> 补充：DEX 字符串中还存在 `<Quiet>true</Quiet>` / `<Quiet>false</Quiet>`，但实际绑定到 `GingerFragment` `chageQuietPrintMode` 调用链的 XML 模板是上述 `ProductConfigDyn.xml` 中的 `<dd:QuietPrintMode>`。

### 4.2 设备状态与告警
- 端点：`GET http://<ip>/DevMgmt/ProductStatusDyn.xml`
- 解析类：`Lcom/hannto/hpbase/utils/HpXmlParserUtils;.h()` (`classes15.dex`)
- XML 字段：`<Alert>` 下 `StatusCategory`、`ProductStatusAlertID`、`AlertDetailsMarkerColor`、`SequenceNumber`
- 状态值（`HpDeviceInfoUtil.a()`）：`ready`、`processing`、`initializing`、`inkSystemInitializing`、`calibrating`、`trayEmpty`、`trayEmptyOrOpen`、`closeDoorOrCover`、`cartridgeMissing`、`cartridgeLow`、`cartridgeVeryLow`、`printerError`、`shuttingDown`、`copying`、`scanProcessing`、`cancelJob`、`nonHPSupplyDetected`、`cartridgeRefilled`、`cartridgeCounterfeit`、`usedConsumable`、`genuineHP`、`sharedAddressError`、`copyJobError`

### 4.3 耗材余量
- 端点：`GET http://<ip>/DevMgmt/ConsumableConfigDyn.xml`
- 解析类：`Lcom/hannto/hpbase/utils/HpXmlParserUtils;.g()` (`classes15.dex`) 与 `DeviceAccessoryStatusHelper$1` (`classes12.dex`)
- XML 字段：`<ConsumableInfo>` 下 `ConsumableID`、`ConsumableLabelCode`（`Black`、`CyanMagentaYellow`）、`ConsumableUniqueID`、`ConsumablePercentageLevelRemaining`、`ConsumableState`（含 `missing`、`unknown` 等）、`Brand`、`IsRefilled`、`IsSETUP`、`IsTrial`

### 4.4 喷头清洗
- 端点：`POST http://<ip>/DevMgmt/InternalPrintDyn.xml`，`Content-Type: text/xml`
- 来源：`Lcom/hannto/device_detail_module/activity/quality/OptimizationToolSelectActivity;.<init>()` (`classes12.dex`)
```xml
<ipdyn:InternalPrintDyn
  xmlns:ipdyn="http://www.hp.com/schemas/imaging/con/ledm/internalprintdyn/2008/03/21"
  xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/"
  xmlns:dd3="http://www.hp.com/schemas/imaging/con/dictionaries/2009/04/06"
  xmlns:fw="http://www.hp.com/schemas/imaging/con/firewall/2011/01/05">
  <ipdyn:JobType>cleaningPage</ipdyn:JobType>
</ipdyn:InternalPrintDyn>
```

### 4.5 喷头校准
- 端点：`POST http://<ip>/Calibration/Session`，`Content-Type: text/xml`
- 来源：`CalibratePrintHeadActivity`、`CalibratePrintHeadUtil`、`HpDeviceXmlParserUtils` (`classes12.dex`)
- 请求体：
```xml
<cal:CalibrationState
  xmlns:cal="http://www.hp.com/schemas/imaging/con/cnx/markingagentcalibration/2009/04/08"
  xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/"
  xmlns:dd3="http://www.hp.com/schemas/imaging/con/dictionaries/2009/04/06"
  xmlns:fw="http://www.hp.com/schemas/imaging/con/firewall/2011/01/05">Printing</cal:CalibrationState>
```
- 会话轮询：读取响应头 `Location`，`GET` 该会话 URL 并解析 `JobState` 与 `CalibrationState`：
  `Printing`、`ScanRequested`、`Scanning`、`ParamsRequested`、`CalibrationRequired`、`CalibrationValid`、`Processing`、`ProcessingError`、`Completed`、`Canceled`

### 4.6 纸盒配置与用量
- `GET/PUT http://<ip>/DevMgmt/MediaHandlingDyn.xml`（`HpInterfaceUtils$22`）
- `GET http://<ip>/DevMgmt/ProductUsageDyn.xml`（`classes12.dex`）

### 4.7 Wi-Fi Direct 密码配置（三步 HTTPS 链）
- 来源：`HpInterfaceUtils.q()`、`HpInterfaceUtils$23`、`HpInterfaceUtils$23$1` (`classes15.dex`)
1. `PUT https://<ip>/DevMgmt/NetAppsDyn.xml`：`<nadyn:DirectPrint>enabled</nadyn:DirectPrint>`
2. `PUT https://<ip>/DevMgmt/NetAppsSecureDyn.xml`：`<nasdyn:WirelessDirectConfig><nasdyn:ShowPassPhrase>true</nasdyn:ShowPassPhrase><nasdyn:HideSSID>false</nasdyn:HideSSID><nasdyn:DisableSSIDBroadcast>false</nasdyn:DisableSSIDBroadcast><nasdyn:ConnectionMethod>manual</nasdyn:ConnectionMethod></nasdyn:WirelessDirectConfig>`
3. `PUT https://<ip>/IoMgmt/Adapters/Wifi1/Profiles/Active`：写入 `<wifi:SSID>`、`<wifi:EncryptionType>WPA2</wifi:EncryptionType>`、`<wifi:PassPhrase>`。

---

## 5. MIoT / HIoT JSON-RPC 协议 `[已从 APK 实测验证]`

来源：`Lcom/hannto/hiotservice/api/HiotMethodApi;` (`classes15.dex`)、`Lcom/hannto/miotservice/api/MethodSpecApi;` (`classes2.dex`)、`Lcom/hannto/miotservice/api/MethodProfileApi;` (`classes2.dex`)。

- **属性查询**：`thing.service.get_prop`（HIoT）/ `get_prop`（MIoT）
  - 属性键：`printer-state`、`printer-sub-state`、`printer-state-alerts`、`opc-life`、`toner-life`、`serial-number`、`firmware-revision`、`ip-address`、`low-humidity-mode`、`oobe-complete`、`oobe-state`
- **属性写入**：`thing.service.set_prop`
  - 可写属性：`low-humidity-mode`（激光机低湿防卷纸模式）
- **子状态 (`PrinterSubStateEntity`)**：`UNKNOWN`、`SHUTTING_DOWN`、`NOT_REAL_OFF`、`ENTERING_OFF`、`EXITING_SLEEP`、`SILENT`（静音模式）、`NORMAL`、`ENTERING_SLEEP`、`RENDERING`、`COPY_WAITING`、`SCAN_WAITING`、`PRINTER_SUB_STATE_NOZZLE_CLEANING`
- **告警 (`PrinterStateAlertEntity`)**：`PFS_PAPER_OUT`、`PFS_PAPER_JAM`、`PFS_PAPER_JAM_STAY_ON_FUSER`、`PFS_PAPER_JAM_STAY_ON_EXIT_SENSOR`、`PFS_PAPER_JAM_NO_REACH_EXIT_SENSOR`、`PFS_PAPER_JAM_STAY_ON_REGIST_SENSOR`、`PFS_NO_PICK`、`PFS_NO_PICK_BYPASS`、`PFS_PAPER_SHORT`、`PFS_PAPER_MISMATCH`、`PFS_INVALID_ALIGNMENT_*`
- **服务/动作**：
  - `thing.service.print_job` / `print-job`（字段：`job_url`、`document_format`、`print_quality`、`document_name`、`hash_value`、`user_account`、`page_ranges`、`copies`、`file_size`、`hash_method`、`media_size`、`linkage_type`、`job_type`、`media_type`、`order`、`orientation`、`scale`、`collate`、`rotation`、`density`、`feed_edge`、`job-send-time`）
  - `thing.service.cancel_job` / `cancel-job`（参数：`job_id` / `job-id`）
  - `thing.service.get_job_info` / `get-job-info`（参数：`job_id` / `job-id`）
  - `thing.service.get_job_id_list` / `get-job-id-list`、`get-job-id-list-act`
  - `thing.service.start_maintenance` / `start-maintenance`（参数：`maintenance_type` / `maintenance-type`）
  - `thing.service.start_alignment` / `start-alignment`（参数：`alignment_type` / `alignment-type`）
  - `thing.service.continue_alignment` / `continue-alignment`
  - `thing.service.cancel_alignment` / `cancel-alignment`
  - `thing.service.get_alignment_completion` / `get-alignment-compl`
  - `thing.service.set_alignment_value` / `set-alignment-value`
  - `thing.service.resume_printer` / `resume-printer`

---

## 6. 公开规范补全 `[参考公开规范]`

1. **IPP/2.0 二进制帧格式（RFC 8010 / RFC 8011）**
   - 请求头：`version(2B: 0x02 0x00)` + `operation-id(2B)` + `request-id(4B)` + 属性组（`0x01` operation-attributes、`0x02` job-attributes）+ 结束标记 `0x03` + 可选文档载荷字节流。
   - 操作码：`Print-Job=0x0002`、`Validate-Job=0x0004`、`Create-Job=0x0005`、`Send-Document=0x0006`、`Cancel-Job=0x0008`、`Get-Job-Attributes=0x0009`、`Get-Printer-Attributes=0x000B`。
   - 值类型标记：`integer=0x21`、`boolean=0x22`、`enum=0x23`、`textWithoutLanguage=0x41`、`nameWithoutLanguage=0x42`、`keyword=0x44`、`uri=0x45`、`charset=0x47`、`naturalLanguage=0x48`、`mimeMediaType=0x49`。
   - 通用耗材回退属性（当非 HP LEDM 打印机返回 404 时）：`marker-names`、`marker-levels`、`marker-colors`、`marker-types`。
2. **MIoT-Spec-V2（`home.miot-spec.com`）与云端鉴权边界**
   - `hannto.printer.rmy` / `hannto.printer.lager` 的云端 HIoT/MIoT 接口需要小米账号 OAuth / token 签名及服务端文件中转（`job_url`）。本客户端不内置官方私密签名密钥，局域网场景优先走 IPP/2.0，同时完整保留 `HanntoRpcCodec` 与 `MiotRpcPrinterDevice` 接口实现，当设备未提供本地 RPC 端时以冷静克制的文案提示。
3. **便携 Zink 照片打印机备注（`fliptheweb/mi-portable-photo-printer`）**
   - 本机 `com.mi.print` APK 中未包含 `hannto.printer.mint` / `anise` 便携照片机的蓝牙 SPP 帧协议；该系列走独立蓝牙 SPP / BLE 自定义帧通道，如需后续扩展可新增 `PrinterDevice` 实现类接入。
