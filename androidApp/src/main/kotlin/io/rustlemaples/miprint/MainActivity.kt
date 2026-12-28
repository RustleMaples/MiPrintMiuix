package io.rustlemaples.miprint

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.rustlemaples.miprint.platform.AndroidDocumentHelper
import io.rustlemaples.miprint.platform.AndroidHttpTransport
import io.rustlemaples.miprint.platform.AndroidNsdDiscovery
import io.rustlemaples.miprint.ui.MiPrintApp
import io.rustlemaples.miprint.viewmodel.MiPrintViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var discovery: AndroidNsdDiscovery
    private lateinit var documentHelper: AndroidDocumentHelper
    private lateinit var viewModel: MiPrintViewModel

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let(::loadPickedUri)
    }

    private val pickPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let(::loadPickedUri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        discovery = AndroidNsdDiscovery(this)
        documentHelper = AndroidDocumentHelper(this)
        viewModel = MiPrintViewModel(
            httpTransport = AndroidHttpTransport(),
            startDiscoveryAction = { onUpdated, onError ->
                discovery.start(onPrintersUpdated = onUpdated, onError = onError)
            },
            stopDiscoveryAction = { discovery.stop() },
        )

        handleIncomingIntent(intent)

        setContent {
            MiPrintApp(
                viewModel = viewModel,
                onPickImage = { pickImageLauncher.launch(arrayOf("image/*")) },
                onPickPdf = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        uri?.let(::loadPickedUri)
    }

    private fun loadPickedUri(uri: Uri) {
        lifecycleScope.launch {
            documentHelper.loadDocument(uri)
                .onSuccess { doc -> viewModel.onDocumentPicked(doc) }
        }
    }

    override fun onDestroy() {
        viewModel.dispose()
        super.onDestroy()
    }
}
