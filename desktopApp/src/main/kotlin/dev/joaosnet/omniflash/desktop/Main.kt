package dev.joaosnet.omniflash.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.createDesktopDriver
import dev.joaosnet.omniflash.core.designsystem.KeyCommand
import dev.joaosnet.omniflash.core.designsystem.OmniIcons
import dev.joaosnet.omniflash.shared.OmniFlashApp
import dev.joaosnet.omniflash.shared.SyncController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.io.File

fun main() {
    val home = File(System.getProperty("user.home"), ".omniflash")
    val repository = OmniRepository(createDesktopDriver(File(home, "omniflash.db")))
    val source = DesktopGranSource(DesktopConfig.granDir(home))
    val sync = SyncController(repository, DesktopSyncTarget(DesktopConfig.syncDir(home)), DesktopPlatform.deviceName)
    val planNote = DesktopPlanNote(DesktopConfig.planNote(home))
    val questionNotes = DesktopQuestionNotes(DesktopConfig.notesDir(home))
    val cardNotes = desktopCardNotes(DesktopConfig.notesDir(home))
    val memory = WindowMemory(File(home, "window.properties"))
    val saved = memory.load()
    val keys = MutableSharedFlow<KeyCommand>(extraBufferCapacity = 8)
    var controlsRef: GameWindowControls? = null

    application {
        val state = rememberWindowState(
            position = saved?.let { WindowPosition(it.bounds.x.dp, it.bounds.y.dp) } ?: WindowPosition(Alignment.Center),
            size = saved?.let { DpSize(it.bounds.width.dp, it.bounds.height.dp) } ?: DpSize(1180.dp, 780.dp),
        )
        val close: () -> Unit = {
            controlsRef?.let { c -> memory.save(c.restore ?: c.bounds(), c.maximized) }
            // Última sincronização antes de fechar (no máximo 10 s).
            if (sync.configured) runBlocking { withTimeoutOrNull(10_000) { runCatching { sync.syncNow() } } }
            exitApplication()
        }
        DesktopPlatform.onQuit = close
        Window(
            onCloseRequest = close,
            title = "OmniFlash",
            icon = rememberVectorPainter(OmniIcons.Logo),
            undecorated = true,
            state = state,
            onPreviewKeyEvent = { ev ->
                if (ev.type != KeyEventType.KeyDown) return@Window false
                val tab = when (ev.key) {
                    Key.One, Key.NumPad1 -> KeyCommand.TAB_1
                    Key.Two, Key.NumPad2 -> KeyCommand.TAB_2
                    Key.Three, Key.NumPad3 -> KeyCommand.TAB_3
                    Key.Four, Key.NumPad4 -> KeyCommand.TAB_4
                    else -> null
                }
                if (ev.isCtrlPressed && tab != null) {
                    keys.tryEmit(tab)
                    return@Window true
                }
                if (ev.isCtrlPressed) return@Window false
                when (ev.key) {
                    Key.Spacebar -> keys.tryEmit(KeyCommand.FLIP)
                    Key.DirectionRight -> keys.tryEmit(KeyCommand.RIGHT)
                    Key.DirectionLeft -> keys.tryEmit(KeyCommand.WRONG)
                    Key.Enter, Key.NumPadEnter -> keys.tryEmit(KeyCommand.NEXT)
                    Key.A, Key.One, Key.NumPad1 -> keys.tryEmit(KeyCommand.OPT_A)
                    Key.B, Key.Two, Key.NumPad2 -> keys.tryEmit(KeyCommand.OPT_B)
                    Key.C, Key.Three, Key.NumPad3 -> keys.tryEmit(KeyCommand.OPT_C)
                    Key.D, Key.Four, Key.NumPad4 -> keys.tryEmit(KeyCommand.OPT_D)
                    Key.E, Key.Five, Key.NumPad5 -> keys.tryEmit(KeyCommand.OPT_E)
                }
                false
            },
        ) {
            val controls = remember { GameWindowControls(window) }
            controlsRef = controls
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(WindowMemory.MIN_W, WindowMemory.MIN_H)
                if (saved?.maximized == true) controls.toggleMaximize()
            }
            Box(Modifier.fillMaxSize()) {
                OmniFlashApp(
                    repository, source, sync, DesktopPlatform, planNote,
                    darkTheme = true,
                    keyCommands = keys,
                    hasKeyboard = true,
                    questionNotes = questionNotes,
                    cardNotes = cardNotes,
                    chrome = { GameTitleBar(controls, onClose = close) },
                )
                ResizeGrip(window, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}
