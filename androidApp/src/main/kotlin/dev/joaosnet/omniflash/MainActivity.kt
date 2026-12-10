package dev.joaosnet.omniflash

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import dev.joaosnet.omniflash.core.data.CsvFile
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.shared.OmniFlashApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var pending: CompletableDeferred<List<Uri>>? = null

    // Seletor do sistema: abre também o Google Drive, onde fica o CSV do Gran.
    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pending?.complete(uris)
        pending = null
    }

    private val source = object : GranCsvSource {
        override val autoLoadLabel: String? = null

        override suspend fun autoLoad(): List<CsvFile> = emptyList()

        override suspend fun pick(): List<CsvFile> {
            val result = CompletableDeferred<List<Uri>>()
            pending = result
            picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
            val uris = result.await()
            return withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    contentResolver.openInputStream(uri)?.use { input ->
                        CsvFile(uri.lastPathSegment ?: "gran.csv", input.readBytes().decodeToString())
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as OmniApp).repository
        setContent { OmniFlashApp(repository, source) }
    }
}
