package io.rustlemaples.miprint

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.TransportType

/**
 * Publishes Direct Share shortcuts to Android's System Share Sheet so WeChat ("分享")
 * and other apps show "小米打印 · 快速打印" and recently used printers directly.
 */
object ShareShortcutManager {
    const val CATEGORY_DIRECT_PRINT = "io.rustlemaples.miprint.category.DIRECT_PRINT"
    const val SHORTCUT_QUICK_PRINT = "shortcut_quick_print"
    const val EXTRA_PRINTER_HOST = "extra_printer_host"
    const val EXTRA_PRINTER_PORT = "extra_printer_port"
    const val EXTRA_PRINTER_MODEL = "extra_printer_model"
    const val EXTRA_PRINTER_NAME = "extra_printer_name"

    fun publishDefaultShortcut(context: Context) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val existing = runCatching { manager.dynamicShortcuts }.getOrDefault(emptyList())
        if (existing.any { it.id == SHORTCUT_QUICK_PRINT }) return

        val quick = buildShortcut(
            context = context,
            id = SHORTCUT_QUICK_PRINT,
            shortLabel = "小米打印",
            longLabel = "小米打印 · 快速打印",
            rank = 0,
            printer = null,
        )
        runCatching {
            val merged = (listOf(quick) + existing.filterNot { it.id == SHORTCUT_QUICK_PRINT })
                .take(manager.maxShortcutCountPerActivity.coerceAtLeast(1))
            manager.dynamicShortcuts = merged
        }
    }

    fun publishPrinterShortcut(context: Context, printer: DiscoveredPrinter) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val safeId = "shortcut_printer_${printer.host.replace(Regex("[^A-Za-z0-9_]"), "_")}_${printer.port}"
        val label = "打印到 ${printer.name}".take(25)
        val shortcut = buildShortcut(
            context = context,
            id = safeId,
            shortLabel = printer.name.take(12),
            longLabel = label,
            rank = 0,
            printer = printer,
        )
        val quick = buildShortcut(
            context = context,
            id = SHORTCUT_QUICK_PRINT,
            shortLabel = "小米打印",
            longLabel = "小米打印 · 快速打印",
            rank = 1,
            printer = null,
        )
        runCatching {
            val others = manager.dynamicShortcuts.filterNot { it.id == safeId || it.id == SHORTCUT_QUICK_PRINT }
            val merged = (listOf(shortcut, quick) + others)
                .take(manager.maxShortcutCountPerActivity.coerceAtLeast(2))
            manager.dynamicShortcuts = merged
        }
    }

    fun extractPrinterFromIntent(intent: Intent?): DiscoveredPrinter? {
        if (intent == null) return null
        val host = intent.getStringExtra(EXTRA_PRINTER_HOST)?.takeIf { it.isNotBlank() } ?: return null
        val port = intent.getIntExtra(EXTRA_PRINTER_PORT, 631)
        val modelId = intent.getStringExtra(EXTRA_PRINTER_MODEL)
        val model = PrinterModel.entries.firstOrNull { it.modelId == modelId } ?: PrinterModel.GENERIC_IPP
        val name = intent.getStringExtra(EXTRA_PRINTER_NAME).orEmpty().ifBlank { model.displayName }
        return DiscoveredPrinter(
            id = "shortcut_$host:$port",
            name = name,
            host = host,
            port = port,
            resourcePath = "/ipp/print",
            model = model,
            transport = TransportType.MANUAL_IP,
            productDescription = "$host:$port",
        )
    }

    private fun buildShortcut(
        context: Context,
        id: String,
        shortLabel: String,
        longLabel: String,
        rank: Int,
        printer: DiscoveredPrinter?,
    ): ShortcutInfo {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            if (printer != null) {
                putExtra(EXTRA_PRINTER_HOST, printer.host)
                putExtra(EXTRA_PRINTER_PORT, printer.port)
                putExtra(EXTRA_PRINTER_MODEL, printer.model.modelId)
                putExtra(EXTRA_PRINTER_NAME, printer.name)
            }
        }
        val builder = ShortcutInfo.Builder(context, id)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setCategories(setOf(CATEGORY_DIRECT_PRINT))
            .setRank(rank)
            .setIntent(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setLongLived(true)
        }
        return builder.build()
    }
}
