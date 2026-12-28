package io.rustlemaples.miprint

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import io.rustlemaples.miprint.platform.AndroidDocumentHelper
import io.rustlemaples.miprint.platform.AndroidHttpTransport
import io.rustlemaples.miprint.platform.AndroidNsdDiscovery
import io.rustlemaples.miprint.ui.MiPrintApp
import io.rustlemaples.miprint.viewmodel.MiPrintViewModel
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.ColorSchemeMode

class MainActivity : ComponentActivity() {
    private lateinit var discovery: AndroidNsdDiscovery
    private lateinit var documentHelper: AndroidDocumentHelper
    private lateinit var lastPrinterStore: LastPrinterStore
    private lateinit var viewModel: MiPrintViewModel

    private val pickImagesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        if (uris.size == 1) {
            loadSingleUri(uris.first(), fromExternalShare = false)
        } else {
            loadMultipleImages(uris, fromExternalShare = false)
        }
    }

    private val pickDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let { loadSingleUri(it, fromExternalShare = false) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        discovery = AndroidNsdDiscovery(this)
        documentHelper = AndroidDocumentHelper(this)
        lastPrinterStore = LastPrinterStore(this)

        ShareShortcutManager.publishDefaultShortcut(this)

        viewModel = MiPrintViewModel(
            httpTransport = AndroidHttpTransport(),
            startDiscoveryAction = { onUpdated, onError ->
                discovery.start(onPrintersUpdated = onUpdated, onError = onError)
            },
            stopDiscoveryAction = { discovery.stop() },
            onPrinterConnectedCallback = { printer ->
                lastPrinterStore.save(printer)
                ShareShortcutManager.publishPrinterShortcut(this, printer)
            },
        )

        lastPrinterStore.load()?.let { saved ->
            viewModel.setLastConnectedSummary("${saved.name} (${saved.host})")
        }

        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            val systemDark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val isDark = when (state.colorSchemeMode) {
                ColorSchemeMode.Light, ColorSchemeMode.MonetLight -> false
                ColorSchemeMode.Dark, ColorSchemeMode.MonetDark -> true
                ColorSchemeMode.System, ColorSchemeMode.MonetSystem -> systemDark
            }
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            MiPrintApp(
                viewModel = viewModel,
                onPickImage = { pickImagesLauncher.launch(arrayOf("image/*")) },
                onPickDocument = { pickDocumentLauncher.launch(SUPPORTED_DOCUMENT_MIMES) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action !in setOf(Intent.ACTION_VIEW, Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
            return
        }

        // Auto-connect target Direct Share printer, or fall back to last-connected printer
        val targetPrinter = ShareShortcutManager.extractPrinterFromIntent(intent) ?: lastPrinterStore.load()
        if (targetPrinter != null && viewModel.uiState.value.connectedPrinter == null) {
            viewModel.connectPrinter(targetPrinter, switchToPrint = true)
        }

        when (action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: extractClipDataUris(intent).firstOrNull() ?: return
                loadSingleUri(uri, fromExternalShare = true)
            }
            Intent.ACTION_SEND -> {
                val streamUri = parcelableExtraCompat(intent, Intent.EXTRA_STREAM)
                    ?: extractClipDataUris(intent).firstOrNull()
                    ?: intent.data
                if (streamUri != null) {
                    loadSingleUri(streamUri, fromExternalShare = true)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = parcelableArrayListCompat(intent, Intent.EXTRA_STREAM)
                    .ifEmpty { extractClipDataUris(intent) }
                if (list.isNotEmpty()) {
                    loadMultipleImages(list, fromExternalShare = true)
                }
            }
        }
    }

    private fun loadSingleUri(uri: Uri, fromExternalShare: Boolean) {
        viewModel.onDocumentLoading(true)
        lifecycleScope.launch {
            documentHelper.loadDocument(uri)
                .onSuccess { doc ->
                    if (fromExternalShare) {
                        viewModel.onExternalDocumentImported(doc)
                    } else {
                        viewModel.onDocumentPicked(doc)
                    }
                }
                .onFailure { err ->
                    viewModel.onDocumentLoadFailed(err.message ?: "无法读取文件，请确认格式受支持")
                }
        }
    }

    private fun loadMultipleImages(uris: List<Uri>, fromExternalShare: Boolean) {
        viewModel.onDocumentLoading(true)
        lifecycleScope.launch {
            documentHelper.loadMultipleImages(uris)
                .onSuccess { doc ->
                    if (fromExternalShare) {
                        viewModel.onExternalDocumentImported(doc)
                    } else {
                        viewModel.onDocumentPicked(doc)
                    }
                }
                .onFailure { err ->
                    viewModel.onDocumentLoadFailed(err.message ?: "未能合并所选图片")
                }
        }
    }

    private fun extractClipDataUris(intent: Intent): List<Uri> {
        val clip = intent.clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    private fun parcelableExtraCompat(intent: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }

    private fun parcelableArrayListCompat(intent: Intent, key: String): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }

    override fun onDestroy() {
        viewModel.dispose()
        super.onDestroy()
    }

    companion object {
        private val SUPPORTED_DOCUMENT_MIMES = arrayOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "text/plain",
            "text/markdown",
            "text/csv",
            "application/rtf",
            "text/rtf",
            "application/octet-stream",
        )
    }
}
