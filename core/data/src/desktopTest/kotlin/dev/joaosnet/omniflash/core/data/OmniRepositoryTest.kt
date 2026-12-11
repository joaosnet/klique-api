@file:OptIn(ExperimentalTime::class)

package dev.joaosnet.omniflash.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Dados fictícios.
class OmniRepositoryTest {
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-01-20T15:00:00Z")
    }
    private val csv = CsvFile(
        "teste.csv",
        """
        uid,data,hora,questao_id,disciplina,assunto,banca,ano,acertou,causa,aparelho,link
        u1,2026-01-19,12:00,111,Português,Crase,Banca X,2025,nao,Pegadinha,pc,https://exemplo/111
        u2,2026-01-19,12:05,222,Informática,SQL,Banca X,2025,sim,,pc,https://exemplo/222
        u3,2026-01-19,12:10,333,Informática,Redes,Banca X,2025,nao,,pc,https://exemplo/333
        """.trimIndent(),
    )

    private fun repo() = OmniRepository(createDesktopDriver(null), clock)

    @Test
    fun importaErrosEReimportarNaoDuplica() = runTest {
        val repo = repo()
        val first = repo.importCsv(listOf(csv))
        assertEquals(2, first.newCards)
        val second = repo.importCsv(listOf(csv))
        assertEquals(0, second.newCards)
        assertEquals(0, second.updatedCards)
        assertEquals(listOf("gran-111", "gran-333"), repo.observeCards().first().map { it.id }.sorted())
    }

    @Test
    fun revisarAtualizaSrsEGeraHistorico() = runTest {
        val repo = repo()
        repo.importCsv(listOf(csv))
        repo.review("gran-111", correct = true)
        repo.review("gran-333", correct = false)
        val cards = repo.observeCards().first().associateBy { it.id }
        assertEquals(LocalDate(2026, 1, 21), cards.getValue("gran-111").srs.dueDate)
        assertEquals(1, cards.getValue("gran-111").srs.repetitions)
        assertEquals(0, cards.getValue("gran-333").srs.repetitions)
        val events = repo.observeReviewEvents().first()
        assertEquals(2, events.size)
        assertTrue(events.all { it.date == LocalDate(2026, 1, 20) })
    }

    @Test
    fun revisaoFinalAdiantadaNaoInflaAAgendaEMarcaComoFeitoHoje() = runTest {
        val repo = repo()
        repo.importCsv(listOf(csv))
        repo.review("gran-111", correct = true) // vence amanhã (21/01)
        val before = repo.observeCards().first().first { it.id == "gran-111" }.srs
        repo.review("gran-111", correct = true) // adiantado: agenda igual
        assertEquals(before, repo.observeCards().first().first { it.id == "gran-111" }.srs)
        assertEquals(setOf("gran-111"), repo.observeReviewedOn(LocalDate(2026, 1, 20)).first())
        assertEquals(emptySet(), repo.observeReviewedOn(LocalDate(2026, 1, 21)).first())
        assertEquals(2, repo.observeReviewEvents().first().size) // as duas revisões contam XP
    }

    @Test
    fun csvInvalidoViraAvisoSemQuebrar() = runTest {
        val summary = repo().importCsv(listOf(CsvFile("ruim.csv", "a,b\n1,2")))
        assertEquals(1, summary.errors.size)
        assertEquals(0, summary.newCards)
    }
}
