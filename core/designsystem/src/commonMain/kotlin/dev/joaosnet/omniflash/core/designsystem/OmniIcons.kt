package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Ícones desenhados do OmniFlash (vetor: nítidos em qualquer tamanho, sem depender de emoji do sistema). */
object OmniIcons {
    private fun icon(name: String, block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.stroke(width: Float = 2f, pathBuilder: PathBuilder.() -> Unit) = path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = pathBuilder,
    )

    private fun ImageVector.Builder.fill(color: Color = Color.Black, pathBuilder: PathBuilder.() -> Unit) =
        path(fill = SolidColor(color), pathBuilder = pathBuilder)

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx - r, y1 = cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx + r, y1 = cy)
        close()
    }

    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t)
        lineTo(r - rad, t)
        arcTo(rad, rad, 0f, false, true, r, t + rad)
        lineTo(r, b - rad)
        arcTo(rad, rad, 0f, false, true, r - rad, b)
        lineTo(l + rad, b)
        arcTo(rad, rad, 0f, false, true, l, b - rad)
        lineTo(l, t + rad)
        arcTo(rad, rad, 0f, false, true, l + rad, t)
        close()
    }

    /** Aba Base: castelo. */
    val Base: ImageVector by lazy {
        icon("base") {
            fill {
                moveTo(3f, 21f); lineTo(3f, 7f); lineTo(6f, 7f); lineTo(6f, 9.5f); lineTo(8f, 9.5f); lineTo(8f, 7f)
                lineTo(10.5f, 7f); lineTo(10.5f, 4f); lineTo(13.5f, 4f); lineTo(13.5f, 7f)
                lineTo(16f, 7f); lineTo(16f, 9.5f); lineTo(18f, 9.5f); lineTo(18f, 7f); lineTo(21f, 7f); lineTo(21f, 21f)
                lineTo(14.5f, 21f); lineTo(14.5f, 16f)
                curveTo(14.5f, 14.6f, 13.4f, 13.5f, 12f, 13.5f)
                curveTo(10.6f, 13.5f, 9.5f, 14.6f, 9.5f, 16f)
                lineTo(9.5f, 21f); close()
            }
        }
    }

    /** Aba Jogar: espada. */
    val Play: ImageVector by lazy {
        icon("play") {
            stroke(2.2f) {
                moveTo(19.5f, 4.5f); lineTo(19.5f, 7.5f); lineTo(9f, 18f)
                moveTo(19.5f, 4.5f); lineTo(16.5f, 4.5f); lineTo(6f, 15f)
                moveTo(4.5f, 13.5f); lineTo(10.5f, 19.5f)
                moveTo(7.5f, 16.5f); lineTo(4f, 20f)
            }
        }
    }

    /** Aba Hoje: sol nascendo. */
    val Today: ImageVector by lazy {
        icon("today") {
            fill { circle(12f, 12f, 4.2f) }
            stroke {
                moveTo(12f, 2.5f); lineTo(12f, 4.5f)
                moveTo(12f, 19.5f); lineTo(12f, 21.5f)
                moveTo(2.5f, 12f); lineTo(4.5f, 12f)
                moveTo(19.5f, 12f); lineTo(21.5f, 12f)
                moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f)
                moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
                moveTo(5.3f, 18.7f); lineTo(6.7f, 17.3f)
                moveTo(17.3f, 6.7f); lineTo(18.7f, 5.3f)
            }
        }
    }

    /** Aba Revisar: dois cards. */
    val Review: ImageVector by lazy {
        icon("review") {
            stroke {
                moveTo(5.5f, 17f); lineTo(5.5f, 3f); lineTo(15f, 3f)
            }
            stroke { roundRect(8.5f, 7f, 20.5f, 21f, 2f) }
            fill {
                moveTo(15.5f, 9.5f); lineTo(12f, 14.6f); lineTo(14.4f, 14.6f); lineTo(13.4f, 18.6f)
                lineTo(17.2f, 13f); lineTo(14.8f, 13f); close()
            }
        }
    }

    /** Aba Questões: cronômetro. */
    val Timer: ImageVector by lazy {
        icon("timer") {
            stroke { circle(12f, 13.5f, 7.5f) }
            stroke {
                moveTo(9.5f, 2.5f); lineTo(14.5f, 2.5f)
                moveTo(12f, 2.5f); lineTo(12f, 6f)
                moveTo(12f, 13.5f); lineTo(12f, 9.5f)
                moveTo(12f, 13.5f); lineTo(15f, 15.5f)
                moveTo(18.5f, 5.5f); lineTo(20f, 7f)
            }
        }
    }

    /** Aba Progresso: troféu. */
    val Trophy: ImageVector by lazy {
        icon("trophy") {
            fill {
                moveTo(7f, 3f); lineTo(17f, 3f); lineTo(17f, 9f)
                curveTo(17f, 12f, 14.8f, 14f, 12f, 14f)
                curveTo(9.2f, 14f, 7f, 12f, 7f, 9f); close()
            }
            fill { roundRect(10.8f, 13.5f, 13.2f, 18f, 0.4f) }
            fill { roundRect(7.5f, 18f, 16.5f, 21f, 1f) }
            stroke(1.8f) {
                moveTo(7f, 5f); lineTo(4f, 5f); lineTo(4f, 7f)
                curveTo(4f, 9f, 5.5f, 10.5f, 7.3f, 10.5f)
                moveTo(17f, 5f); lineTo(20f, 5f); lineTo(20f, 7f)
                curveTo(20f, 9f, 18.5f, 10.5f, 16.7f, 10.5f)
            }
        }
    }

    val Minimize: ImageVector by lazy { icon("minimize") { stroke(1.5f) { moveTo(6f, 12f); lineTo(18f, 12f) } } }
    val Maximize: ImageVector by lazy { icon("maximize") { stroke(1.5f) { roundRect(6.5f, 6.5f, 17.5f, 17.5f, 1f) } } }
    val Restore: ImageVector by lazy {
        icon("restore") {
            stroke(1.5f) {
                roundRect(5.5f, 8.5f, 15.5f, 18.5f, 1f)
                moveTo(8.5f, 5.5f); lineTo(18.5f, 5.5f); lineTo(18.5f, 15.5f)
            }
        }
    }
    val Close: ImageVector by lazy {
        icon("close") { stroke(1.5f) { moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f); moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f) } }
    }

    /** Logo colorido (janela, barra de tarefas, tela de carregamento): mesmo desenho do ícone do Android. */
    val Logo: ImageVector by lazy {
        ImageVector.Builder("logo", 48.dp, 48.dp, 108f, 108f).apply {
            fill(Color(0xFF6C4DFF)) { roundRect(4f, 4f, 104f, 104f, 24f) }
            fill(Color(0xFFB9A8FF)) { roundRect(32f, 22f, 74f, 72f, 6f) }
            fill(Color.White) { roundRect(28f, 28f, 70f, 80f, 6f) }
            fill(Color(0xFFFFB020)) {
                moveTo(55f, 34f); lineTo(38f, 58f); lineTo(49f, 58f); lineTo(44f, 76f)
                lineTo(62f, 50f); lineTo(51f, 50f); close()
            }
        }.build()
    }
}
