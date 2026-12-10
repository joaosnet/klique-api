package dev.joaosnet.omniflash.core.domain.questoes

import kotlin.math.roundToInt

/** Tempo de prova de um concurso (para cronometrar as rodadas no mesmo ritmo). */
data class ExamProfile(
    val name: String,
    val board: String,
    val questions: Int,
    val minutes: Int,
) {
    val secondsPerQuestion: Double get() = minutes * 60.0 / questions
}

object ExamProfiles {
    val ALEPA = ExamProfile("ALEPA", "CETAP", questions = 50, minutes = 180)
    val all = listOf(ALEPA)
}

enum class PaceStatus { ADIANTADO, NO_RITMO, ATRASADO }

/** Uma rodada de N questões no ritmo da prova. */
data class RoundPlan(val profile: ExamProfile, val questionCount: Int) {
    val budgetSeconds: Int get() = (profile.secondsPerQuestion * questionCount).roundToInt()

    /** Compara o tempo gasto com o esperado para as questões já respondidas (tolerância de 10%). */
    fun status(elapsedSeconds: Int, answered: Int): PaceStatus {
        if (answered == 0) {
            return if (elapsedSeconds > profile.secondsPerQuestion * 1.1) PaceStatus.ATRASADO else PaceStatus.NO_RITMO
        }
        val expected = profile.secondsPerQuestion * answered
        return when {
            elapsedSeconds < expected * 0.9 -> PaceStatus.ADIANTADO
            elapsedSeconds > expected * 1.1 -> PaceStatus.ATRASADO
            else -> PaceStatus.NO_RITMO
        }
    }
}

fun formatClock(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    fun two(n: Int) = n.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(sec)}" else "${two(m)}:${two(sec)}"
}
