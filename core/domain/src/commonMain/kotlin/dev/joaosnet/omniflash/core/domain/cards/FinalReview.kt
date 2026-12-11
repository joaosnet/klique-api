package dev.joaosnet.omniflash.core.domain.cards

import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.srs.Sm2
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * Revisão final (véspera da prova) ou "adiantar": passa por todos os erros do filtro, não só os que vencem hoje,
 * dos mais fracos para os mais firmes. O SM-2 manda muitos cards para depois da prova; aqui eles voltam antes.
 */
object FinalReview {
    /** A revisão vira "final" quando a prova está a esta distância (ou menos). */
    const val WINDOW_DAYS = 7

    /** Dias até a prova (0 = hoje), ou nulo sem data ou com a prova já passada. */
    fun daysToExam(examDate: LocalDate?, today: LocalDate): Int? =
        examDate?.let { today.daysUntil(it) }?.takeIf { it >= 0 }

    fun isFinalWeek(examDate: LocalDate?, today: LocalDate): Boolean =
        daysToExam(examDate, today)?.let { it <= WINDOW_DAYS } ?: false

    /**
     * Fila: cards ainda não revisados hoje, o mais fraco primeiro
     * (última tentativa errada, mais erros, mais difícil no SM-2, vencido há mais tempo).
     */
    fun queue(cards: List<ErrorCard>, reviewedToday: Set<String>): List<ErrorCard> =
        cards.filter { it.id !in reviewedToday }.sortedWith(
            compareBy<ErrorCard> { it.lastAttemptCorrect }
                .thenByDescending { it.wrongCount }
                .thenBy { it.srs.easiness }
                .thenBy { it.srs.dueDate }
                .thenBy { it.id },
        )

    /**
     * Nota de um card revisado antes da hora: acertar um card que ainda não venceu não mexe na agenda
     * (não infla o intervalo); errar volta para amanhã como no SM-2. Card vencido segue o SM-2 normal.
     */
    fun grade(state: SrsState, correct: Boolean, today: LocalDate): SrsState =
        if (correct && state.dueDate > today) state
        else Sm2.review(state, if (correct) Sm2.QUALITY_RIGHT else Sm2.QUALITY_WRONG, today)
}
