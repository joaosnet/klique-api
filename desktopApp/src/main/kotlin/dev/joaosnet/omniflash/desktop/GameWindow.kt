package dev.joaosnet.omniflash.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.foundation.window.WindowDraggableArea
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.OmniIcons
import java.awt.Cursor
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Toolkit
import java.io.File
import java.util.Properties
import javax.swing.JFrame

/** Área útil da tela onde a janela está (sem cobrir a barra de tarefas). */
private fun JFrame.usableScreen(): Rectangle {
    val gc = graphicsConfiguration
    val b = gc.bounds
    val ins = Toolkit.getDefaultToolkit().getScreenInsets(gc)
    return Rectangle(b.x + ins.left, b.y + ins.top, b.width - ins.left - ins.right, b.height - ins.top - ins.bottom)
}

/** Maximizar/restaurar à mão: a janela sem moldura do Windows cobriria a barra de tarefas. */
class GameWindowControls(private val frame: JFrame) {
    var restore by mutableStateOf<Rectangle?>(null)
        private set
    val maximized: Boolean get() = restore != null

    fun bounds(): Rectangle = frame.bounds

    fun toggleMaximize() {
        val r = restore
        if (r == null) {
            restore = frame.bounds
            frame.bounds = frame.usableScreen()
        } else {
            restore = null
            frame.bounds = r
        }
    }

    fun minimize() {
        frame.extendedState = frame.extendedState or Frame.ICONIFIED
    }
}

/** Barra de título escura do cliente: logo, nome e os botões minimizar / maximizar / fechar. */
@Composable
fun FrameWindowScope.GameTitleBar(controls: GameWindowControls, onClose: () -> Unit) {
    val bg = Brush.horizontalGradient(listOf(Color(0xFF1B1240), OmniColors.ClientDark))
    Box(Modifier.fillMaxWidth().height(36.dp).background(bg)) {
        WindowDraggableArea(
            Modifier.fillMaxWidth().fillMaxHeight().pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { controls.toggleMaximize() })
            },
        ) {
            Row(Modifier.fillMaxHeight().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(rememberVectorPainter(OmniIcons.Logo), null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("OmniFlash", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.width(8.dp))
                Text("seus erros viram nível", color = Color(0xFFB9A8FF), fontSize = 11.sp)
            }
        }
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            ChromeButton(OmniIcons.Minimize, Color.White.copy(alpha = 0.10f)) { controls.minimize() }
            ChromeButton(if (controls.maximized) OmniIcons.Restore else OmniIcons.Maximize, Color.White.copy(alpha = 0.10f)) {
                controls.toggleMaximize()
            }
            ChromeButton(OmniIcons.Close, Color(0xFFE81123), onClose)
        }
    }
}

@Composable
private fun ChromeButton(icon: ImageVector, hoverColor: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.width(46.dp).fillMaxHeight()
            .background(if (hovered) hoverColor else Color.Transparent)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/** Alça no canto inferior direito para redimensionar a janela sem moldura. */
@Composable
fun ResizeGrip(frame: JFrame, modifier: Modifier = Modifier) {
    val start = remember { arrayOf<java.awt.Point?>(null) }
    val startSize = remember { arrayOf<java.awt.Dimension?>(null) }
    Box(
        modifier.size(18.dp)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.SE_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        start[0] = MouseInfo.getPointerInfo()?.location
                        startSize[0] = frame.size
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val s = start[0] ?: return@detectDragGestures
                        val sz = startSize[0] ?: return@detectDragGestures
                        val now = MouseInfo.getPointerInfo()?.location ?: return@detectDragGestures
                        val min = frame.minimumSize
                        frame.setSize(
                            (sz.width + now.x - s.x).coerceAtLeast(min.width),
                            (sz.height + now.y - s.y).coerceAtLeast(min.height),
                        )
                    },
                )
            },
    ) {
        Text("◢", color = Color.White.copy(alpha = 0.25f), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp))
    }
}

/** Lembra posição e tamanho da janela em ~/.omniflash/window.properties. */
class WindowMemory(private val file: File) {
    data class Saved(val bounds: Rectangle, val maximized: Boolean)

    fun load(): Saved? = runCatching {
        if (!file.isFile) return null
        val p = Properties().apply { file.inputStream().use { load(it) } }
        val r = Rectangle(p.getProperty("x").toInt(), p.getProperty("y").toInt(), p.getProperty("w").toInt(), p.getProperty("h").toInt())
        // Só usa se ainda cabe numa tela ligada (monitor pode ter sido desconectado).
        val visible = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any {
            it.defaultConfiguration.bounds.intersects(Rectangle(r.x + 40, r.y + 10, (r.width - 80).coerceAtLeast(1), 30))
        }
        if (!visible || r.width < MIN_W || r.height < MIN_H) null else Saved(r, p.getProperty("max") == "1")
    }.getOrNull()

    fun save(bounds: Rectangle, maximized: Boolean) {
        runCatching {
            file.parentFile?.mkdirs()
            val p = Properties()
            p["x"] = bounds.x.toString(); p["y"] = bounds.y.toString()
            p["w"] = bounds.width.toString(); p["h"] = bounds.height.toString()
            p["max"] = if (maximized) "1" else "0"
            file.outputStream().use { p.store(it, "OmniFlash: janela") }
        }
    }

    companion object {
        const val MIN_W = 400
        const val MIN_H = 600
    }
}
