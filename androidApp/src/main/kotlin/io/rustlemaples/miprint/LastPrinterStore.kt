package io.rustlemaples.miprint

import android.content.Context
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.TransportType

class LastPrinterStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("miprint_last_printer", Context.MODE_PRIVATE)

    fun save(printer: DiscoveredPrinter) {
        prefs.edit()
            .putString(KEY_ID, printer.id)
            .putString(KEY_NAME, printer.name)
            .putString(KEY_HOST, printer.host)
            .putInt(KEY_PORT, printer.port)
            .putString(KEY_PATH, printer.resourcePath)
            .putBoolean(KEY_TLS, printer.useTls)
            .putString(KEY_MODEL, printer.model.modelId)
            .putString(KEY_TRANSPORT, printer.transport.name)
            .apply()
    }

    fun load(): DiscoveredPrinter? {
        val host = prefs.getString(KEY_HOST, null)?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_NAME, null).orEmpty().ifBlank { "上次连接的打印机" }
        val port = prefs.getInt(KEY_PORT, 631)
        val path = prefs.getString(KEY_PATH, "/ipp/print").orEmpty().ifBlank { "/ipp/print" }
        val tls = prefs.getBoolean(KEY_TLS, false)
        val modelId = prefs.getString(KEY_MODEL, PrinterModel.GENERIC_IPP.modelId)
        val model = PrinterModel.entries.firstOrNull { it.modelId == modelId } ?: PrinterModel.GENERIC_IPP
        val transportName = prefs.getString(KEY_TRANSPORT, TransportType.MANUAL_IP.name)
        val transport = TransportType.entries.firstOrNull { it.name == transportName } ?: TransportType.MANUAL_IP
        val id = prefs.getString(KEY_ID, "saved_$host:$port").orEmpty().ifBlank { "saved_$host:$port" }
        return DiscoveredPrinter(
            id = id,
            name = name,
            host = host,
            port = port,
            resourcePath = path,
            useTls = tls,
            model = model,
            transport = transport,
            productDescription = "$host:$port",
        )
    }

    companion object {
        private const val KEY_ID = "id"
        private const val KEY_NAME = "name"
        private const val KEY_HOST = "host"
        private const val KEY_PORT = "port"
        private const val KEY_PATH = "path"
        private const val KEY_TLS = "tls"
        private const val KEY_MODEL = "model"
        private const val KEY_TRANSPORT = "transport"
    }
}
