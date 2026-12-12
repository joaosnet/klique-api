package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.cards.CardFilter
import dev.joaosnet.omniflash.core.domain.cards.ErrorCardBuilder
import dev.joaosnet.omniflash.core.domain.cards.FilterOption
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.GranAttempt
import dev.joaosnet.omniflash.core.domain.model.SrsState
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardFilterTest {
    private val day = LocalDate(2026, 1, 10)

    private fun card(id: String, discipline: String, board: String) = ErrorCard(
        id = id, questionId = id, discipline = discipline, subject = "", board = board, year = null,
        cause = "", rule = "", link = "", firstWrongDate = day, attempts = 1, wrongCount = 1,
        lastAttemptCorrect = false, srs = SrsState(dueDate = day), updatedAtMillis = 0,
    )

    private val cards = listOf(
        card("1", "Português", "Banca A"),
        card("2", "Português", "Banca A"),
        card("3", "TI", "Banca A"),
        card("4", "TI", "Banca B"),
        card("5", "Direito", ""),
    )

    @Test
    fun bancasComMaisCardsPrimeiroESemVazias() {
        assertEquals(listOf(FilterOption("Banca A", 3), FilterOption("Banca B", 1)), CardFilter.boards(cards))
    }

    @Test
    fun materiasSeguemABancaEscolhida() {
        assertEquals(listOf(FilterOption("Português", 2), FilterOption("TI", 1)), CardFilter.disciplines(cards, "Banca A"))
        assertEquals(3, CardFilter.disciplines(cards, null).size)
    }

    @Test
    fun filtrosSeCombinam() {
        assertEquals(listOf("3"), CardFilter.apply(cards, "Banca A", "TI").map { it.id })
        assertEquals(listOf("3", "4"), CardFilter.apply(cards, null, "TI").map { it.id })
        assertEquals(5, CardFilter.apply(cards, null, null).size)
    }

    @Test
    fun bancaSalvaQueSumiuVoltaParaTodas() {
        assertEquals("Banca B", CardFilter.validBoard(cards, "Banca B"))
        assertNull(CardFilter.validBoard(cards, "Banca Z"))
        assertNull(CardFilter.validBoard(cards, ""))
        assertNull(CardFilter.validBoard(cards, null))
    }

    @Test
    fun erroDaRodadaUsaABancaQueJaEstaNosCards() {
        val withFull = cards + card("6", "TI", "Fundação Exemplo") + card("7", "TI", "Fundação Exemplo")
        assertEquals("Fundação Exemplo", CardFilter.boardFor(withFull, "exemplo"))
        assertEquals("Banca A", CardFilter.boardFor(withFull, "banca a"))
        assertEquals("Outra", CardFilter.boardFor(withFull, " Outra "))
        assertEquals("", CardFilter.boardFor(withFull, ""))
    }

    @Test
    fun semBancaNoCsvUsaOConcurso() {
        fun attempt(uid: String, q: String, board: String, contest: String) = GranAttempt(
            uid = uid, date = day, time = null, questionId = q, discipline = "Português", subject = "Crase",
            board = board, year = null, correct = false, cause = "", device = "importado", link = "", contest = contest,
        )
        val built = ErrorCardBuilder.merge(
            emptyMap(),
            listOf(attempt("1", "A", "", "Concurso X"), attempt("2", "B", "Banca A", "Concurso X"), attempt("3", "C", "", "")),
            day, 1,
        ).associate { it.questionId to it.board }
        assertEquals(mapOf("A" to "Concurso X", "B" to "Banca A", "C" to ""), built)
    }
}
