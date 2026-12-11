package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.cards.FinalReview
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.srs.Sm2
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FinalReviewTest {
    private val today = LocalDate(2026, 3, 10)

    private fun card(
        id: String,
        wrong: Int = 1,
        lastCorrect: Boolean = false,
        easiness: Double = 2.5,
        due: LocalDate = today,
    ) = ErrorCard(
        id = id, questionId = id, discipline = "Matéria", subject = "", board = "Banca", year = null,
        cause = "", rule = "", link = "", firstWrongDate = today, attempts = wrong + 1, wrongCount = wrong,
        lastAttemptCorrect = lastCorrect, srs = SrsState(easiness = easiness, dueDate = due), updatedAtMillis = 0,
    )

    @Test
    fun diasAteAProva() {
        assertEquals(3, FinalReview.daysToExam(LocalDate(2026, 3, 13), today))
        assertEquals(0, FinalReview.daysToExam(today, today))
        assertNull(FinalReview.daysToExam(LocalDate(2026, 3, 9), today))
        assertNull(FinalReview.daysToExam(null, today))
    }

    @Test
    fun semanaFinalSoComProvaPerto() {
        assertTrue(FinalReview.isFinalWeek(LocalDate(2026, 3, 17), today))
        assertFalse(FinalReview.isFinalWeek(LocalDate(2026, 3, 18), today))
        assertFalse(FinalReview.isFinalWeek(LocalDate(2026, 3, 1), today))
        assertFalse(FinalReview.isFinalWeek(null, today))
    }

    @Test
    fun filaComOMaisFracoPrimeiroESemOsJaRevisadosHoje() {
        val cards = listOf(
            card("firme", wrong = 1, lastCorrect = true, due = LocalDate(2026, 5, 1)),
            card("muitos-erros", wrong = 4, due = LocalDate(2026, 4, 1)),
            card("dificil", wrong = 1, easiness = 1.3, due = LocalDate(2026, 4, 1)),
            card("facil", wrong = 1, easiness = 2.6, due = LocalDate(2026, 4, 1)),
            card("ja-feito", wrong = 9),
        )
        assertEquals(
            listOf("muitos-erros", "dificil", "facil", "firme"),
            FinalReview.queue(cards, reviewedToday = setOf("ja-feito")).map { it.id },
        )
    }

    @Test
    fun acertoAdiantadoNaoMexeNaAgenda() {
        val early = SrsState(easiness = 2.5, intervalDays = 15, repetitions = 3, dueDate = LocalDate(2026, 3, 25))
        assertEquals(early, FinalReview.grade(early, correct = true, today = today))
    }

    @Test
    fun erroAdiantadoVoltaAmanha() {
        val early = SrsState(easiness = 2.5, intervalDays = 15, repetitions = 3, dueDate = LocalDate(2026, 3, 25))
        val after = FinalReview.grade(early, correct = false, today = today)
        assertEquals(LocalDate(2026, 3, 11), after.dueDate)
        assertEquals(0, after.repetitions)
    }

    @Test
    fun cardVencidoSegueOSm2() {
        val due = SrsState(easiness = 2.5, intervalDays = 6, repetitions = 2, dueDate = today)
        assertEquals(Sm2.review(due, Sm2.QUALITY_RIGHT, today), FinalReview.grade(due, correct = true, today = today))
        assertEquals(Sm2.review(due, Sm2.QUALITY_WRONG, today), FinalReview.grade(due, correct = false, today = today))
    }
}
