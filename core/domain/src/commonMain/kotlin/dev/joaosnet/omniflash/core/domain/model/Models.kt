package dev.joaosnet.omniflash.core.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Uma tentativa de questão registrada no CSV do Gran (data e hora já no fuso de Belém). */
data class GranAttempt(
    val uid: String,
    val date: LocalDate,
    val time: LocalTime?,
    val questionId: String,
    val discipline: String,
    val subject: String,
    val board: String,
    val year: Int?,
    val correct: Boolean,
    val cause: String,
    val device: String,
    val link: String,
    val session: String = "",
    val contest: String = "",
    val timeSeconds: Int? = null,
)

/** Estado da repetição espaçada de um card (SM-2). */
data class SrsState(
    val easiness: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val dueDate: LocalDate,
)

/** Card gerado a partir de uma questão errada. */
data class ErrorCard(
    val id: String,
    val questionId: String,
    val discipline: String,
    val subject: String,
    val board: String,
    val year: Int?,
    val cause: String,
    /** Regra de 1 linha para lembrar (preenchida depois pelo João ou pelas notas). */
    val rule: String,
    val link: String,
    val firstWrongDate: LocalDate,
    val attempts: Int,
    val wrongCount: Int,
    val lastAttemptCorrect: Boolean,
    val srs: SrsState,
    /** Data da última alteração (epoch ms). Usada no "último que grava vence" da sincronização. */
    val updatedAtMillis: Long,
) {
    fun isDue(today: LocalDate): Boolean = srs.dueDate <= today

    companion object {
        fun idFor(questionId: String) = "gran-$questionId"
    }
}
