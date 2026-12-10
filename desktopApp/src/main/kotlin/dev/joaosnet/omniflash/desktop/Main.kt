package dev.joaosnet.omniflash.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.createDesktopDriver
import dev.joaosnet.omniflash.shared.OmniFlashApp
import java.io.File

fun main() {
    val home = File(System.getProperty("user.home"), ".omniflash")
    val repository = OmniRepository(createDesktopDriver(File(home, "omniflash.db")))
    val source = DesktopGranSource(DesktopConfig.granDir(home))
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "OmniFlash",
            state = rememberWindowState(width = 480.dp, height = 900.dp),
        ) {
            OmniFlashApp(repository, source)
        }
    }
}
