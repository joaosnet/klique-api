package dev.joaosnet.omniflash.core.domain.questoes

import kotlin.math.roundToInt

/** Tempo de prova de um concurso (para cronometrar as rodadas no mesmo ritmo). */
data class ExamProfile(
    val name: String,
    val board: String,
    val questions: Int,
    val minutes: Int,
    /** Cebraspe: itens Certo/Errado em que um erro anula um acerto (pode deixar em branco). */
    val wrongCancelsRight: Boolean = false,
) {
    val secondsPerQuestion: Double get() = minutes * 60.0 / questions
}

object ExamProfiles {
    val ALEPA = ExamProfile("ALEPA", "CETAP", questions = 50, minutes = 180)
    val SEFAZ_AL = ExamProfile("SEFAZ-AL", "Cebraspe", questions = 160, minutes = 270, wrongCancelsRight = true)
    val all = listOf(ALEPA, SEFAZ_AL)

    fun byName(name: String): ExamProfile = all.firstOrNull { it.name == name } ?: ALEPA
}

/** Uma rodada terminada (salva no banco e sincronizada). */
data class RoundResult(
    val id: String,
    val date: kotlinx.datetime.LocalDate,
    val profileName: String,
    val discipline: String,
    val planned: Int,
    val right: Int,
    val wrong: Int,
    val blank: Int,
    val elapsedSeconds: Int,
    val updatedAtMillis: Long,
) {
    val answered: Int get() = right + wrong + blank

    /** Nota líquida: na Cebraspe, certo − errado; nas outras, só os acertos. */
    fun score(profile: ExamProfile): Int = if (profile.wrongCancelsRight) right - wrong else right

    val accuracy: Float get() = if (right + wrong == 0) 0f else right.toFloat() / (right + wrong)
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
