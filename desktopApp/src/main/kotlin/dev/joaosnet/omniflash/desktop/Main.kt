package dev.joaosnet.omniflash.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.createDesktopDriver
import dev.joaosnet.omniflash.shared.OmniFlashApp
import dev.joaosnet.omniflash.shared.SyncController
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

fun main() {
    val home = File(System.getProperty("user.home"), ".omniflash")
    val repository = OmniRepository(createDesktopDriver(File(home, "omniflash.db")))
    val source = DesktopGranSource(DesktopConfig.granDir(home))
    val sync = SyncController(repository, DesktopSyncTarget(DesktopConfig.syncDir(home)), DesktopPlatform.deviceName)
    val planNote = DesktopPlanNote(DesktopConfig.planNote(home))
    application {
        Window(
            onCloseRequest = {
                // Última sincronização antes de fechar (no máximo 10 s).
                if (sync.configured) runBlocking { withTimeoutOrNull(10_000) { runCatching { sync.syncNow() } } }
                exitApplication()
            },
            title = "OmniFlash",
            state = rememberWindowState(width = 480.dp, height = 900.dp),
        ) {
            OmniFlashApp(repository, source, sync, DesktopPlatform, planNote)
        }
    }
}
