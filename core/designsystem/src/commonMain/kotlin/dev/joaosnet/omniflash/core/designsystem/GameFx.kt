package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.joaosnet.omniflash.core.domain.game.Sfx
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Efeitos do jogo: som curto (respeita o ajuste) e confete na tela. */
interface GameFx {
    fun play(sfx: Sfx)
    fun celebrate()
}

val LocalGameFx = staticCompositionLocalOf<GameFx> {
    object : GameFx {
        override fun play(sfx: Sfx) {}
        override fun celebrate() {}
    }
}

/** Som + vibração juntos (vibração só no celular). */
class Feedback(private val fx: GameFx, private val haptic: (HapticFeedbackType) -> Unit) {
    fun right() { fx.play(Sfx.RIGHT); haptic(HapticFeedbackType.Confirm) }
    fun wrong() { fx.play(Sfx.WRONG); haptic(HapticFeedbackType.Reject) }
    fun tap() = haptic(HapticFeedbackType.SegmentTick)
    fun big(sfx: Sfx) { fx.play(sfx); fx.celebrate(); haptic(HapticFeedbackType.LongPress) }
    fun play(sfx: Sfx) = fx.play(sfx)

    /** Erro crítico (pressa ou Certeza errada): som de erro e vibração dupla pesada. */
    suspend fun critical() {
        fx.play(Sfx.WRONG)
        haptic(HapticFeedbackType.Reject)
        delay(110)
        haptic(HapticFeedbackType.LongPress)
    }

    /** Defesa Perfeita: vibração dupla suave. */
    suspend fun softDouble() {
        haptic(HapticFeedbackType.ToggleOn)
        delay(90)
        haptic(HapticFeedbackType.ToggleOn)
    }
}

@Composable
fun rememberFeedback(): Feedback {
    val fx = LocalGameFx.current
    val haptic = LocalHapticFeedback.current
    return remember(fx, haptic) { Feedback(fx) { haptic.performHapticFeedback(it) } }
}

/** Atalhos de teclado (Windows). No celular o fluxo fica vazio. */
enum class KeyCommand {
    TAB_1, TAB_2, TAB_3, TAB_4, FLIP, RIGHT, WRONG,
    /** Alternativas A–E (teclas A–E ou 1–5) e Enter para seguir, na tela de jogo. */
    OPT_A, OPT_B, OPT_C, OPT_D, OPT_E, NEXT,
    ;

    /** Índice da alternativa (0 = A) ou null. */
    val option: Int? get() = ordinal.minus(OPT_A.ordinal).takeIf { it in 0..4 }
}

val LocalKeyCommands = staticCompositionLocalOf<Flow<KeyCommand>> { emptyFlow() }

/** true no Windows: mostra as dicas de atalho. */
val LocalHasKeyboard = staticCompositionLocalOf { false }

private val confettiColors = listOf(
    Color(0xFFA78BFA), Color(0xFFFFB020), Color(0xFF22C55E), Color(0xFFF97316), Color(0xFF38BDF8), Color(0xFFF472B6),
)

private class Piece(val x: Float, val angle: Float, val speed: Float, val spin: Float, val color: Color, val w: Float)

/** Chuva de confete de ~1,8 s cada vez que [trigger] aumenta. */
@Composable
fun ConfettiOverlay(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger <= 0) return
    val progress = remember(trigger) { Animatable(0f) }
    val pieces = remember(trigger) {
        val rnd = Random(trigger)
        List(90) {
            Piece(
                x = rnd.nextFloat(),
                angle = (-PI / 2 + (rnd.nextFloat() - 0.5f) * 1.6).toFloat(),
                speed = 0.55f + rnd.nextFloat() * 0.6f,
                spin = (rnd.nextFloat() - 0.5f) * 1440f,
                color = confettiColors[rnd.nextInt(confettiColors.size)],
                w = 6f + rnd.nextFloat() * 6f,
            )
        }
    }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1800, easing = LinearEasing)) }
    if (progress.value >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        pieces.forEach { p ->
            // Cai do topo balançando de um lado para o outro.
            val x = p.x * size.width + sin(t * 9f + p.angle * 3f) * 24f + cos(p.angle) * 40f * t
            val y = -0.08f * size.height + p.speed * 1.4f * size.height * t
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color.copy(alpha = 1f - t * t), Offset(x, y), Size(p.w, p.w * 0.45f))
            }
        }
    }
}
