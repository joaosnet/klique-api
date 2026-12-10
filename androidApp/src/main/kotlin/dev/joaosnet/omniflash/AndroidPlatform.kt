package dev.joaosnet.omniflash

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import dev.joaosnet.omniflash.core.data.AppPlatform
import dev.joaosnet.omniflash.core.data.CsvFile
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.SyncTarget
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.game.SfxSynth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private const val PREFS = "omniflash"
private const val KEY_SYNC_URI = "sync.uri"
private const val KEY_GRAN_URIS = "gran.uris"

/** Seletores do sistema que só a Activity consegue abrir. */
interface DocumentPicker {
    suspend fun createDocument(name: String): Uri?
    suspend fun openDocument(): Uri?
    suspend fun openCsvs(): List<Uri>
}

private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

private fun Context.keep(uri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
        .onFailure { runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
}

private fun Context.displayName(uri: Uri): String = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment ?: "arquivo"

/**
 * Arquivo omniflash-sync.json no Google Drive, escolhido uma vez pelo seletor do sistema.
 * A permissão fica guardada, então as próximas sincronizações acontecem sozinhas.
 */
class AndroidSyncTarget(private val context: Context) : SyncTarget {
    var picker: DocumentPicker? = null

    private var uri: Uri? = context.prefs().getString(KEY_SYNC_URI, null)?.let(Uri::parse)
    private var name: String? = uri?.let { context.displayName(it) }

    override val label: String? get() = uri?.let { name ?: "omniflash-sync.json" }
    override val canConfigure: Boolean get() = true

    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        val u = uri ?: return@withContext null
        context.contentResolver.openInputStream(u)?.use { it.readBytes().decodeToString() }?.takeIf { it.isNotBlank() }
    }

    override suspend fun write(text: String) = withContext(Dispatchers.IO) {
        val u = uri ?: return@withContext
        val bytes = text.encodeToByteArray()
        val out = runCatching { context.contentResolver.openOutputStream(u, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(u, "w")
        out?.use { it.write(bytes) }
        Unit
    }

    override suspend fun configure(createNew: Boolean): Boolean {
        val p = picker ?: return false
        val chosen = if (createNew) p.createDocument("omniflash-sync.json") else p.openDocument()
        chosen ?: return false
        context.keep(chosen)
        uri = chosen
        name = context.displayName(chosen)
        context.prefs().edit().putString(KEY_SYNC_URI, chosen.toString()).apply()
        return true
    }
}

/** CSVs do Gran: escolhidos uma vez e relidos sozinhos a cada abertura. */
class AndroidGranSource(private val context: Context) : GranCsvSource {
    var picker: DocumentPicker? = null

    private fun saved(): List<Uri> =
        context.prefs().getStringSet(KEY_GRAN_URIS, emptySet()).orEmpty().map(Uri::parse)

    override val autoLoadLabel: String?
        get() = saved().size.takeIf { it > 0 }?.let { "Relendo sozinho $it arquivo(s) escolhido(s)" }

    override suspend fun autoLoad(): List<CsvFile> = read(saved())

    override suspend fun pick(): List<CsvFile> {
        val uris = picker?.openCsvs().orEmpty()
        if (uris.isEmpty()) return emptyList()
        uris.forEach { context.keep(it) }
        val all = (saved() + uris).map { it.toString() }.toSet()
        context.prefs().edit().putStringSet(KEY_GRAN_URIS, all).apply()
        return read(uris)
    }

    private suspend fun read(uris: List<Uri>): List<CsvFile> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    CsvFile(context.displayName(uri), input.readBytes().decodeToString())
                }
            }.getOrNull()
        }
    }
}

class AndroidPlatform(private val context: Context) : AppPlatform {
    override val versionName: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"

    override val deviceName: String = "cel"

    // Uma thread só para os sons (MODE_STATIC: som curto, toca de uma vez).
    private val audio = Executors.newSingleThreadExecutor { r -> Thread(r, "omniflash-sfx").apply { isDaemon = true } }

    override fun play(sfx: Sfx) {
        audio.execute {
            runCatching {
                val pcm = SfxSynth.pcm(sfx)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SfxSynth.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(pcm.size * 1000L / SfxSynth.SAMPLE_RATE + 50)
                track.release()
            }
        }
    }

    override fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "OmniFlash")
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
