package dev.joaosnet.omniflash.desktop

import dev.joaosnet.omniflash.core.data.CsvFile
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.NoteText
import dev.joaosnet.omniflash.core.data.QuestionNoteSource
import dev.joaosnet.omniflash.core.domain.cards.ObsidianCards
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
 *   notes.dir=<pasta com as notas de questões>         (só leitura; sem ela, usa a pasta do plano)
 * As variáveis OMNIFLASH_GRAN_DIR, OMNIFLASH_SYNC_DIR, OMNIFLASH_PLAN_NOTE e OMNIFLASH_NOTES_DIR têm prioridade.
 */
object DesktopConfig {
    fun granDir(home: File): File? = value(home, "OMNIFLASH_GRAN_DIR", "gran.dir")
    fun syncDir(home: File): File? = value(home, "OMNIFLASH_SYNC_DIR", "sync.dir")
    fun planNote(home: File): File? = value(home, "OMNIFLASH_PLAN_NOTE", "plan.note")
    fun notesDir(home: File): File? = value(home, "OMNIFLASH_NOTES_DIR", "notes.dir") ?: planNote(home)?.parentFile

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

/**
 * Notas com questões de treino ("> [!answer]") dentro da pasta de concursos. Só leitura: nunca grava nada lá.
 * Pastas "_arquivo*" e ocultas ficam de fora. A ordem das pastas (01-, 02-...) vira a ordem dos mundos.
 */
class DesktopQuestionNotes(
    private val dir: File?,
    private val keep: (name: String, text: String) -> Boolean = { _, text -> "[!answer" in text },
) : QuestionNoteSource {
    override suspend fun read(): List<NoteText> = withContext(Dispatchers.IO) {
        val root = dir?.takeIf { it.isDirectory } ?: return@withContext emptyList()
        root.walkTopDown()
            .onEnter { it == root || (!it.name.startsWith("_arquivo") && !it.name.startsWith(".")) }
            .filter { it.isFile && it.extension.equals("md", ignoreCase = true) && it.length() < 2_000_000 }
            .sortedBy { it.relativeTo(root).path.lowercase() }
            .mapNotNull { f -> runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { keep(f.name, it) }?.let { NoteText(f.name, it) } }
            .toList()
    }
}
/** Notas "Cartões de erros" (só leitura): os cartões desmarcados viram Bosses no app. */
fun desktopCardNotes(dir: File?) = DesktopQuestionNotes(dir) { name, text -> ObsidianCards.isCardNote(name, text) }