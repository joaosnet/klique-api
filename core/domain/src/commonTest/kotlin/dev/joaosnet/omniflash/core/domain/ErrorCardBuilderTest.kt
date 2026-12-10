package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.cards.ErrorCardBuilder
import dev.joaosnet.omniflash.core.domain.model.GranAttempt
import dev.joaosnet.omniflash.core.domain.model.SrsState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ErrorCardBuilderTest {
    private val today = LocalDate(2026, 1, 20)

    private fun attempt(uid: String, q: String, correct: Boolean, day: Int, cause: String = "") = GranAttempt(
        uid = uid, date = LocalDate(2026, 1, day), time = LocalTime(10, 0), questionId = q,
        discipline = "Português", subject = "Crase", board = "Banca X", year = 2025,
        correct = correct, cause = cause, device = "pc", link = "https://exemplo/$q",
    )

    @Test
    fun soQuestoesErradasViramCards() {
        val cards = ErrorCardBuilder.merge(
            existing = emptyMap(),
            attempts = listOf(attempt("1", "A", true, 1), attempt("2", "B", false, 2, "Pegadinha")),
            today = today, nowMillis = 1,
        )
        assertEquals(listOf("gran-B"), cards.map { it.id })
        assertEquals("Pegadinha", cards.single().cause)
        assertEquals(today, cards.single().srs.dueDate)
    }

    @Test
    fun agrupaTentativasDaMesmaQuestao() {
        val card = ErrorCardBuilder.merge(
            emptyMap(),
            listOf(attempt("1", "A", false, 1), attempt("2", "A", true, 3), attempt("2", "A", true, 3)),
            today, 1,
        ).single()
        assertEquals(2, card.attempts)
        assertEquals(1, card.wrongCount)
        assertTrue(card.lastAttemptCorrect)
        assertEquals(LocalDate(2026, 1, 1), card.firstWrongDate)
    }

    @Test
    fun reimportarNaoMudaNadaENaoPerdeProgresso() {
        val attempts = listOf(attempt("1", "A", false, 1))
        val first = ErrorCardBuilder.merge(emptyMap(), attempts, today, 1).single()
        val reviewed = first.copy(rule = "Crase: a + a", srs = SrsState(2.6, 6, 2, LocalDate(2026, 2, 1)))
        val again = ErrorCardBuilder.merge(mapOf(reviewed.id to reviewed), attempts, today, 2)
        assertTrue(again.isEmpty())

        val withNewError = ErrorCardBuilder.merge(
            mapOf(reviewed.id to reviewed), attempts + attempt("9", "A", false, 5, "Lacuna"), today, 3,
        ).single()
        assertEquals("Crase: a + a", withNewError.rule)
        assertEquals(reviewed.srs, withNewError.srs)
        assertEquals(2, withNewError.wrongCount)
        assertEquals(3, withNewError.updatedAtMillis)
    }
}
