package io.rustlemaples.miprint.platform

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.TransportType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real LAN mDNS discovery for _ipp._tcp. and _ipps._tcp. services, matching
 * HpFindDeviceManager and HPPrinterDiscovery verified from com.mi.print v4.1.812.
 */
class AndroidNsdDiscovery(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val pendingResolves = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val resolving = AtomicBoolean(false)
    private val discoveredMap = ConcurrentHashMap<String, DiscoveredPrinter>()

    @Volatile
    private var isScanning = false

    fun start(
        onPrintersUpdated: (List<DiscoveredPrinter>) -> Unit,
        onError: (String) -> Unit,
    ) {
        stop()
        val manager = nsdManager ?: run {
            onError("当前系统不支持 mDNS 服务发现")
            return
        }
        discoveredMap.clear()
        isScanning = true

        runCatching {
            val lock = wifiManager?.createMulticastLock("miprint_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }

        val serviceTypes = listOf("_ipp._tcp." to false, "_ipps._tcp." to true)
        serviceTypes.forEach { (serviceType, useTls) ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!isScanning) return
                    pendingResolves.offer(serviceInfo)
                    drainResolveQueue(useTls, onPrintersUpdated)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val key = "${serviceInfo.serviceName}_$serviceType"
                    if (discoveredMap.remove(key) != null) {
                        onPrintersUpdated(sortedPrinters())
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    if (serviceType == "_ipp._tcp.") {
                        onError("局域网扫描未能启动 (code=$errorCode)")
                    }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            runCatching {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                activeListeners.add(listener)
            }.onFailure {
                if (serviceType == "_ipp._tcp.") {
                    onError("局域网扫描异常，请确认已连接 Wi-Fi")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun drainResolveQueue(
        defaultUseTls: Boolean,
        onPrintersUpdated: (List<DiscoveredPrinter>) -> Unit,
    ) {
        if (!isScanning || !resolving.compareAndSet(false, true)) return
        val next = pendingResolves.poll()
        if (next == null) {
            resolving.set(false)
            return
        }
        val manager = nsdManager ?: run {
            resolving.set(false)
            return
        }
        val useTls = defaultUseTls || next.serviceType.contains("ipps", ignoreCase = true)
        runCatching {
            manager.resolveService(
                next,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        resolving.set(false)
                        drainResolveQueue(defaultUseTls, onPrintersUpdated)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostAddress = serviceInfo.host?.hostAddress
                        if (!hostAddress.isNullOrBlank()) {
                            val txt = extractTxt(serviceInfo)
                            val product = txt["product"].orEmpty()
                            val ty = txt["ty"].orEmpty()
                            val rp = txt["rp"].orEmpty().ifBlank { "ipp/print" }.trimStart('/')
                            val pdl = txt["pdl"].orEmpty()
                            val uuid = txt["uuid"].orEmpty()
                            val model = PrinterModel.classify(
                                serviceName = serviceInfo.serviceName,
                                product = product,
                                modelHint = ty,
                            )
                            val printer = DiscoveredPrinter(
                                id = uuid.ifBlank { "$hostAddress:${serviceInfo.port}/$rp" },
                                name = serviceInfo.serviceName.ifBlank { model.displayName },
                                host = hostAddress,
                                port = serviceInfo.port.takeIf { it > 0 } ?: 631,
                                resourcePath = "/$rp",
                                useTls = useTls,
                                model = model,
                                transport = TransportType.MDNS_LAN,
                                productDescription = product.ifBlank { ty.ifBlank { model.displayName } },
                                supportedFormats = pdl.split(",").map { it.trim() }.filter { it.isNotBlank() },
                                supportsColorHint = txt["color"]?.equals("T", ignoreCase = true),
                                supportsDuplexHint = txt["duplex"]?.equals("T", ignoreCase = true),
                                uuid = uuid,
                            )
                            discoveredMap[printer.id] = printer
                            onPrintersUpdated(sortedPrinters())
                        }
                        resolving.set(false)
                        drainResolveQueue(defaultUseTls, onPrintersUpdated)
                    }
                },
            )
        }.onFailure {
            resolving.set(false)
        }
    }

    fun stop() {
        isScanning = false
        pendingResolves.clear()
        val manager = nsdManager
        activeListeners.forEach { listener ->
            runCatching { manager?.stopServiceDiscovery(listener) }
        }
        activeListeners.clear()
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun extractTxt(info: NsdServiceInfo): Map<String, String> =
        info.attributes.entries.associate { (k, v) ->
            k.lowercase() to (v?.decodeToString().orEmpty())
        }

    private fun sortedPrinters(): List<DiscoveredPrinter> =
        discoveredMap.values.sortedWith(
            compareBy<DiscoveredPrinter> { it.model == PrinterModel.GENERIC_IPP }
                .thenBy { it.name.lowercase() },
        )
}
