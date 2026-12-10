package dev.joaosnet.omniflash.desktop

import dev.joaosnet.omniflash.core.data.CsvFile
import dev.joaosnet.omniflash.core.data.GranCsvSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Properties

/**
 * Configuração local (fora do git): ~/.omniflash/config.properties
 *   gran.dir=<pasta com os gran-AAAA-MM.csv>          (só leitura)
 *   sync.dir=<pasta do Google Drive só do app>         (o app grava omniflash-sync.json)
 *   plan.note=<arquivo .md do plano diário>            (só leitura)
 * As variáveis OMNIFLASH_GRAN_DIR, OMNIFLASH_SYNC_DIR e OMNIFLASH_PLAN_NOTE têm prioridade.
 */
object DesktopConfig {
    fun granDir(home: File): File? = value(home, "OMNIFLASH_GRAN_DIR", "gran.dir")
    fun syncDir(home: File): File? = value(home, "OMNIFLASH_SYNC_DIR", "sync.dir")
    fun planNote(home: File): File? = value(home, "OMNIFLASH_PLAN_NOTE", "plan.note")

    private fun value(home: File, env: String, key: String): File? {
        System.getenv(env)?.takeIf { it.isNotBlank() }?.let { return File(it) }
        val file = File(home, "config.properties")
        if (!file.isFile) return null
        val props = Properties().apply { file.reader(Charsets.UTF_8).use { load(it) } }
        return props.getProperty(key)?.takeIf { it.isNotBlank() }?.let(::File)
    }
}

/** Lê os CSVs do Gran direto da pasta (só leitura) ou de um arquivo escolhido. */
class DesktopGranSource(private val granDir: File?) : GranCsvSource {
    override val autoLoadLabel: String? =
        granDir?.takeIf { it.isDirectory }?.let { "Lendo sozinho: ${it.name}/gran-*.csv" }

    override suspend fun autoLoad(): List<CsvFile> = withContext(Dispatchers.IO) {
        granDir?.listFiles { f -> f.isFile && f.name.startsWith("gran-") && f.name.endsWith(".csv") }
            ?.sortedBy { it.name }
            ?.map { CsvFile(it.name, it.readText(Charsets.UTF_8)) }
            .orEmpty()
    }

    override suspend fun pick(): List<CsvFile> {
        val files = withContext(Dispatchers.Main) {
            val dialog = FileDialog(null as Frame?, "Escolha os CSVs do Gran", FileDialog.LOAD).apply {
                isMultipleMode = true
                file = "*.csv"
                granDir?.takeIf { it.isDirectory }?.let { directory = it.absolutePath }
                isVisible = true
            }
            dialog.files.toList()
        }
        return withContext(Dispatchers.IO) { files.map { CsvFile(it.name, it.readText(Charsets.UTF_8)) } }
    }
}
