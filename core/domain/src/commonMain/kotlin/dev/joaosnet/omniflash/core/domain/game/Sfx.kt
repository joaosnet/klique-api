package dev.joaosnet.omniflash.core.domain.game

import kotlin.math.PI
import kotlin.math.sin

/** Sons curtos do jogo (sintetizados na hora: sem arquivos de áudio). */
enum class Sfx(internal val notes: List<Pair<Double, Int>>) {
    /** Acerto: duas notas subindo. */
    RIGHT(listOf(880.0 to 55, 1318.5 to 90)),
    /** Erro: duas notas descendo, graves e curtas. */
    WRONG(listOf(329.6 to 80, 246.9 to 120)),
    /** Baú aberto. */
    CHEST(listOf(523.3 to 70, 659.3 to 70, 784.0 to 70, 1046.5 to 160)),
    /** Subiu de nível. */
    LEVEL_UP(listOf(523.3 to 80, 659.3 to 80, 784.0 to 80, 1046.5 to 80, 1318.5 to 220)),
    /** Chefão derrotado. */
    BOSS_WIN(listOf(392.0 to 90, 523.3 to 90, 659.3 to 90, 784.0 to 260)),
    /** Chefão venceu. */
    BOSS_LOSE(listOf(392.0 to 120, 329.6 to 120, 261.6 to 260)),
}

object SfxSynth {
    const val SAMPLE_RATE = 22_050

    /** PCM 16 bits mono, volume baixo, com ataque e saída suaves (sem estalo). */
    fun pcm(sfx: Sfx, volume: Double = 0.22): ShortArray {
        val out = ArrayList<Short>()
        sfx.notes.forEach { (freq, ms) ->
            val n = SAMPLE_RATE * ms / 1000
            val attack = SAMPLE_RATE * 4 / 1000
            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = when {
                    i < attack -> i.toDouble() / attack
                    else -> 1.0 - (i - attack).toDouble() / (n - attack).coerceAtLeast(1) * 0.85
                }
                val wave = sin(2 * PI * freq * t) + 0.25 * sin(2 * PI * freq * 2 * t) + 0.1 * sin(2 * PI * freq * 3 * t)
                out += (wave / 1.35 * env * volume * Short.MAX_VALUE).toInt().toShort()
            }
        }
        // Pequena cauda em silêncio para o driver não cortar o fim.
        repeat(SAMPLE_RATE / 50) { out += 0 }
        return out.toShortArray()
    }
}
