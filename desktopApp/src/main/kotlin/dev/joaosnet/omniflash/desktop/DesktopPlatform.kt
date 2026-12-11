package dev.joaosnet.omniflash.desktop

import dev.joaosnet.omniflash.core.data.AppPlatform
import dev.joaosnet.omniflash.core.data.AppUpdate
import dev.joaosnet.omniflash.core.data.PlanNoteSource
import dev.joaosnet.omniflash.core.data.SyncTarget
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.game.SfxSynth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

const val DESKTOP_VERSION = "0.5.0"

/** Arquivo omniflash-sync.json numa pasta do Google Drive espelhada no PC (pasta só do app). */
class DesktopSyncTarget(private val dir: File?) : SyncTarget {
    private val file get() = dir?.let { File(it, SYNC_FILE) }

    override val label: String? = dir?.let { File(it, SYNC_FILE).absolutePath }

    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        file?.takeIf { it.isFile }?.readText(Charsets.UTF_8)
    }

    override suspend fun write(text: String) = withContext(Dispatchers.IO) {
        val target = file ?: return@withContext
        target.parentFile.mkdirs()
        // Grava num temporário e troca de uma vez: o Drive nunca vê arquivo pela metade.
        val tmp = File(target.parentFile, "$SYNC_FILE.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        runCatching {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.getOrElse {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        Unit
    }

    companion object {
        const val SYNC_FILE = "omniflash-sync.json"
    }
}

/** Nota do plano diário, lida sem nunca gravar nada na pasta das notas. */
class DesktopPlanNote(private val file: File?) : PlanNoteSource {
    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        file?.takeIf { it.isFile }?.readText(Charsets.UTF_8)
    }
}

object DesktopPlatform : AppPlatform {
    override val versionName: String = DESKTOP_VERSION
    override val deviceName: String = "pc"
    /** No Windows a atualização é o zip portátil do release. */
    override val updateAssetSuffix: String = "-windows.zip"

    // Uma thread só para os sons: nunca trava a tela e não sobrepõe dois sons.
    private val audio = Executors.newSingleThreadExecutor { r -> Thread(r, "omniflash-sfx").apply { isDaemon = true } }

    override fun play(sfx: Sfx) {
        audio.execute {
            runCatching {
                val pcm = SfxSynth.pcm(sfx)
                val bytes = ByteArray(pcm.size * 2)
                pcm.forEachIndexed { i, s ->
                    bytes[2 * i] = (s.toInt() and 0xFF).toByte()
                    bytes[2 * i + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                }
                val format = AudioFormat(SfxSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false)
                val line = AudioSystem.getSourceDataLine(format)
                line.open(format)
                line.start()
                line.write(bytes, 0, bytes.size)
                line.drain()
                line.close()
            }
        }
    }

    /** Fecha a janela pelo caminho normal (salva a janela e sincroniza). O Main liga isto. */
    var onQuit: () -> Unit = {}

    /** Pasta do app instalado (a do OmniFlash.exe). Nulo quando roda pelo Gradle. */
    private val installDir: File? get() {
        val exe = System.getProperty("jpackage.app-path") ?: ProcessHandle.current().info().command().orElse(null)
        return exe?.let { File(it).absoluteFile.parentFile }
            ?.takeIf { File(it, "OmniFlash.exe").isFile && File(it, "app").isDirectory && File(it, "runtime").isDirectory }
    }

    override val canSelfUpdate: Boolean get() = installDir != null

    override fun quit() = onQuit()

    /**
     * Baixa o zip da release, extrai numa pasta temporária e deixa um script curto do PowerShell esperando
     * o app fechar para copiar por cima e abrir de novo. Os dados (~/.omniflash) não são tocados.
     */
    override suspend fun installUpdate(update: AppUpdate): Boolean = withContext(Dispatchers.IO) {
        val target = installDir ?: return@withContext false
        if (!update.downloadUrl.endsWith(updateAssetSuffix)) return@withContext false
        val work = File(System.getProperty("java.io.tmpdir"), "omniflash-update")
        work.deleteRecursively()
        work.mkdirs()
        val zip = File(work, "OmniFlash.zip")
        download(update.downloadUrl, zip)
        val staged = File(work, "new")
        UpdateZip.extract(zip, staged)
        val root = UpdateZip.appRoot(staged) ?: return@withContext false
        val script = File(work, "update.ps1")
        script.writeText(UpdateZip.script(root, target, work), Charsets.UTF_8)
        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", script.absolutePath,
        ).redirectErrorStream(true).redirectOutput(File(work, "update.log")).start()
        true
    }

    private fun download(url: String, to: File) {
        var current = url
        repeat(5) {
            val conn = URI(current).toURL().openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("User-Agent", "OmniFlash")
            try {
                when (conn.responseCode) {
                    in 300..399 -> current = conn.getHeaderField("Location") ?: error("redirecionamento sem destino")
                    in 200..299 -> {
                        conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
                        return
                    }
                    else -> error("HTTP ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        }
        error("redirecionamentos demais")
    }

    override fun openUrl(url: String) {
        runCatching { Desktop.getDesktop().browse(URI(url)) }
    }

    override suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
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
