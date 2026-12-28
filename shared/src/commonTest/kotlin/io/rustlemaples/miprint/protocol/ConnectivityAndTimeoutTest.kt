package io.rustlemaples.miprint.protocol

import io.rustlemaples.miprint.device.IppLedmPrinterDevice
import io.rustlemaples.miprint.device.MiotRpcPrinterDevice
import io.rustlemaples.miprint.device.ProtocolLogger
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.formatUrlHost
import io.rustlemaples.miprint.protocol.transport.HttpResponseData
import io.rustlemaples.miprint.protocol.transport.HttpTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConnectivityAndTimeoutTest {
    @Test
    fun formatUrlHostHandlesIpv4Ipv6AndScopeId() {
        assertEquals("192.168.1.25", formatUrlHost("192.168.1.25"))
        assertEquals("printer.local", formatUrlHost("printer.local"))
        assertEquals("[fe80::1]", formatUrlHost("fe80::1"))
        assertEquals("[fe80::1]", formatUrlHost("[fe80::1]"))
        assertEquals("[fe80::1%25wlan0]", formatUrlHost("fe80::1%wlan0"))

        val ipv6Printer = DiscoveredPrinter(
            id = "p6",
            name = "IPv6 Printer",
            host = "fe80::1234%wlan0",
            port = 631,
            resourcePath = "/ipp/print",
        )
        assertEquals("ipp://[fe80::1234%25wlan0]:631/ipp/print", ipv6Printer.ippUri)
        assertEquals("http://[fe80::1234%25wlan0]:631/ipp/print", ipv6Printer.ippHttpUrl)
        assertEquals("http://[fe80::1234%25wlan0]/DevMgmt/ProductStatusDyn.xml", ipv6Printer.ledmHttpUrl("/DevMgmt/ProductStatusDyn.xml"))
    }

    @Test
    fun ippLedmDeviceSkipsRepeatedDeadLedmCalls() = runTest {
        val urls = mutableListOf<String>()
        val fakeHttp = object : HttpTransport {
            override suspend fun request(
                method: String,
                url: String,
                contentType: String?,
                body: ByteArray?,
                headers: Map<String, String>,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
                onUploadProgress: ((Float) -> Unit)?,
            ): Result<HttpResponseData> {
                urls.add(url)
                return if ("/DevMgmt/" in url) {
                    Result.failure(IllegalStateException("连接超时 (192.168.1.50:80)"))
                } else {
                    // Valid minimal IPP successful-ok response with printer-state=3 (idle)
                    Result.success(
                        HttpResponseData(
                            code = 200,
                            headers = emptyMap(),
                            body = byteArrayOf(
                                2, 0, 0, 0, 0, 0, 0, 1,
                                0x04,
                                0x23, 0, 13,
                                *("printer-state".encodeToByteArray()),
                                0, 4,
                                0, 0, 0, 3,
                                0x03,
                            ),
                        ),
                    )
                }
            }
        }
        val printer = DiscoveredPrinter(
            id = "p1",
            name = "Test Printer",
            host = "192.168.1.50",
            model = PrinterModel.GENERIC_IPP,
        )
        val device = IppLedmPrinterDevice(printer, fakeHttp, ProtocolLogger { _, _, _, _ -> })

        val probe = device.probeDevice()
        assertTrue(probe.isSuccess)
        val ledmCallsAfterProbe = urls.count { "/DevMgmt/" in it }
        assertEquals(1, ledmCallsAfterProbe)

        // Subsequent status & consumable polls must NOT retry dead LEDM endpoints
        device.fetchStatus()
        device.fetchConsumables()
        val ledmCallsAfterPolls = urls.count { "/DevMgmt/" in it }
        assertEquals(1, ledmCallsAfterPolls)
    }

    @Test
    fun miotRpcDeviceSkipsRepeatedUnreachableRpcCalls() = runTest {
        val urls = mutableListOf<String>()
        val fakeHttp = object : HttpTransport {
            override suspend fun request(
                method: String,
                url: String,
                contentType: String?,
                body: ByteArray?,
                headers: Map<String, String>,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
                onUploadProgress: ((Float) -> Unit)?,
            ): Result<HttpResponseData> {
                urls.add(url)
                return if (":8080/rpc" in url) {
                    Result.failure(IllegalStateException("连接超时 (192.168.1.60:8080)"))
                } else {
                    Result.failure(IllegalStateException("HTTP 404"))
                }
            }
        }
        val printer = DiscoveredPrinter(
            id = "m1",
            name = "K200",
            host = "192.168.1.60",
            model = PrinterModel.LAGER,
        )
        val device = MiotRpcPrinterDevice(printer, fakeHttp, ProtocolLogger { _, _, _, _ -> })

        device.fetchStatus()
        device.fetchStatus()
        device.fetchConsumables()

        val rpcCalls = urls.count { ":8080/rpc" in it }
        assertEquals(1, rpcCalls)
    }
}
