package dev.joaosnet.omniflash

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import dev.joaosnet.omniflash.shared.OmniFlashApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), DocumentPicker {
    private var pendingMany: CompletableDeferred<List<Uri>>? = null
    private var pendingOne: CompletableDeferred<Uri?>? = null

    // Seletores do sistema: abrem também o Google Drive.
    private val csvPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingMany?.complete(uris); pendingMany = null
    }
    private val openPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingOne?.complete(uri); pendingOne = null
    }
    private val createPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        pendingOne?.complete(uri); pendingOne = null
    }

    override suspend fun openCsvs(): List<Uri> {
        val result = CompletableDeferred<List<Uri>>().also { pendingMany = it }
        csvPicker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        return result.await()
    }

    override suspend fun openDocument(): Uri? {
        val result = CompletableDeferred<Uri?>().also { pendingOne = it }
        openPicker.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
        return result.await()
    }

    override suspend fun createDocument(name: String): Uri? {
        val result = CompletableDeferred<Uri?>().also { pendingOne = it }
        createPicker.launch(name)
        return result.await()
    }

    private val app get() = application as OmniApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.syncTarget.picker = this
        app.granSource.picker = this
        setContent { OmniFlashApp(app.repository, app.granSource, app.sync, app.platform) }
    }

    // Ao sair do app, manda o que mudou para o Drive.
    override fun onStop() {
        super.onStop()
        if (app.sync.configured) app.scope.launch { runCatching { app.sync.syncNow() } }
    }

    override fun onDestroy() {
        if (app.syncTarget.picker === this) app.syncTarget.picker = null
        if (app.granSource.picker === this) app.granSource.picker = null
        super.onDestroy()
    }
}
