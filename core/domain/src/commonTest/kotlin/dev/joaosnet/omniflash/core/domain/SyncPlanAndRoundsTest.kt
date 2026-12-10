package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.plan.PlanNoteParser
import dev.joaosnet.omniflash.core.domain.questoes.ExamProfiles
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.sync.Lww
import dev.joaosnet.omniflash.core.domain.sync.Versions
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncPlanAndRoundsTest {
    private data class Rec(val id: String, val at: Long, val v: String)

    @Test
    fun lwwPegaSoONovoOuMaisRecente() {
        val local = listOf(Rec("a", 10, "local"), Rec("b", 20, "local"), Rec("c", 5, "local"))
        val remote = listOf(Rec("a", 15, "remoto"), Rec("b", 20, "remoto"), Rec("c", 1, "remoto"), Rec("d", 1, "remoto"))
        val apply = Lww.newerRemote(local, remote, { it.id }, { it.at }).associateBy { it.id }
        assertEquals(setOf("a", "d"), apply.keys) // b empata (fica o local), c é mais velho
        assertEquals("remoto", apply.getValue("a").v)
    }

    @Test
    fun lwwComIdRepetidoNoRemotoUsaOMaisRecente() {
        val remote = listOf(Rec("a", 3, "velho"), Rec("a", 9, "novo"))
        val apply = Lww.newerRemote(emptyList(), remote, { it.id }, { it.at })
        assertEquals(listOf("novo"), apply.map { it.v })
    }

    @Test
    fun comparaVersoes() {
        assertTrue(Versions.isNewer("v0.2.0", "0.1.0"))
        assertTrue(Versions.isNewer("0.10.0", "0.9.9"))
        assertFalse(Versions.isNewer("0.1.0", "0.1.0"))
        assertFalse(Versions.isNewer("0.1.0", "0.2"))
    }

    @Test
    fun lePlanoDaTabelaDaNota() {
        val nota = """
            # Plano
            | Dia | Plano mínimo (~2 h) | Plano cheio (5–6 h) |
            | :-- | :-- | :-- |
            | **Seg 07/12** | *(ajustado à noite: energia baixa (2/10))* **Primeiro bloco: comentários (~40 min)** · 15 questões de [[Pasta/Caderno X\|Caderno]] | + Simulado 15h–18h · revisar [[Nota Y]] |
            | **Ter 08/12** | 10 questões | Descanso |
            | Linha qualquer | sem data | nada |
        """.trimIndent()
        val dias = PlanNoteParser.parse(nota, LocalDate(2026, 12, 10))
        assertEquals(listOf(LocalDate(2026, 12, 7), LocalDate(2026, 12, 8)), dias.map { it.date })
        assertEquals(listOf("Primeiro bloco: comentários (~40 min)", "15 questões de Caderno"), dias[0].minimum)
        assertEquals(listOf("Simulado 15h–18h", "revisar Nota Y"), dias[0].full)
    }

    @Test
    fun pontoDentroDeParentesesNaoQuebraAMeta() {
        val nota = "| **Qui 10/12** | Revisar 5 erros · 25 questões (10 Port · 10 Leg · 5 RLM, 3,6 min/q)<br>Fechar o dia | leve |"
        val dia = PlanNoteParser.parse(nota, LocalDate(2026, 12, 10)).single()
        assertEquals(
            listOf("Revisar 5 erros", "25 questões (10 Port · 10 Leg · 5 RLM, 3,6 min/q)", "Fechar o dia"),
            dia.minimum,
        )
    }

    @Test
    fun planoNaViradaDoAnoEscolheOAnoMaisPerto() {
        val nota = "| **Sex 01/01** | leve | leve |\n| **Qui 31/12** | leve | leve |"
        val dias = PlanNoteParser.parse(nota, LocalDate(2026, 12, 20)).map { it.date }
        assertEquals(listOf(LocalDate(2027, 1, 1), LocalDate(2026, 12, 31)), dias)
    }

    @Test
    fun notaLiquidaCebraspeEXpExtra() {
        val r = RoundResult("r1", LocalDate(2026, 1, 1), "SEFAZ-AL", "", 20, right = 12, wrong = 5, blank = 3, elapsedSeconds = 600, updatedAtMillis = 1)
        assertEquals(7, r.score(ExamProfiles.SEFAZ_AL))
        assertEquals(12, r.score(ExamProfiles.ALEPA))
        assertEquals(20, r.answered)

        val hoje = LocalDate(2026, 1, 3)
        val stats = Gamification.stats(emptyList(), hoje, extraXp = 30, extraDays = setOf(LocalDate(2026, 1, 2), hoje))
        assertEquals(30, stats.xp)
        assertEquals(2, stats.streakDays)
    }
}
