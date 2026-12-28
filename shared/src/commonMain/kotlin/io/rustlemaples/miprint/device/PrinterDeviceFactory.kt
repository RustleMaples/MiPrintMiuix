package io.rustlemaples.miprint.device

import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.ProtocolFamily
import io.rustlemaples.miprint.protocol.transport.HttpTransport

object PrinterDeviceFactory {
    fun create(
        printer: DiscoveredPrinter,
        httpTransport: HttpTransport,
        logger: ProtocolLogger,
    ): PrinterDevice = when (printer.model.protocolFamily) {
        ProtocolFamily.IPP_LEDM -> IppLedmPrinterDevice(printer, httpTransport, logger)
        ProtocolFamily.MIOT_RPC -> MiotRpcPrinterDevice(printer, httpTransport, logger)
    }
}
