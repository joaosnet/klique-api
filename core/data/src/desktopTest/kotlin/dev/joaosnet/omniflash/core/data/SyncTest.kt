package dev.joaosnet.omniflash.core.data

import dev.joaosnet.omniflash.core.domain.plan.PlanDay
import dev.joaosnet.omniflash.core.domain.plan.PlanMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class SyncTest {
    private class FakeClock(var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
    }

    /** "Arquivo do Drive" em memória, compartilhado pelos dois aparelhos. */
    private class MemoryTarget : SyncTarget {
        var text: String? = null
        override val label = "memória"
        override suspend fun read() = text
        override suspend fun write(text: String) { this.text = text }
    }

    private val csv = """
        uid,data,hora,questao_id,disciplina,assunto,banca,ano,acertou,causa,aparelho,link
        u1,2026-01-19,12:00,111,Português,Crase,Banca X,2025,nao,Pegadinha,pc,https://exemplo/111
    """.trimIndent()

    @Test
    fun doisAparelhosConvergemEUltimoQueGravaVence() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val clockPc = FakeClock(1_000)
        val clockCel = FakeClock(1_000)
        val pc = OmniRepository(createDesktopDriver(null), clockPc, io)
        val cel = OmniRepository(createDesktopDriver(null), clockCel, io)
        val drive = MemoryTarget()

        pc.importCsv(listOf(CsvFile("a.csv", csv)))
        val dia = LocalDate(2026, 1, 20)
        pc.importPlan(listOf(PlanDay(dia, listOf("10 questões"), listOf("Simulado"))))
        pc.sync(drive, "pc")

        val r = cel.sync(drive, "cel")
        assertNull(r.error)
        assertEquals(2, r.received) // 1 card + 1 dia do plano
        assertEquals(1, cel.observeCards().first().size)
        assertEquals(listOf("10 questões"), cel.observePlanDay(dia).first()!!.minimum)

        // Celular revisa e escreve a regra depois do PC: a versão do celular vence.
        clockCel.millis = 5_000
        val id = cel.observeCards().first().single().id
        cel.editCard(id, "Pegadinha", "Crase antes de palavra feminina")
        cel.setGoal(dia, PlanMode.MINIMO, "10 questões", true)
        cel.review(id, correct = true)
        cel.sync(drive, "cel")

        clockPc.millis = 3_000
        pc.editCard(id, "Atenção", "regra antiga do PC") // mais velha que a do celular
        pc.sync(drive, "pc")

        val card = pc.observeCards().first().single()
        assertEquals("Crase antes de palavra feminina", card.rule)
        assertEquals(1, card.srs.repetitions)
        assertEquals(true, pc.observeChecks().first()[goalId(dia, PlanMode.MINIMO, "10 questões")])
        assertTrue(pc.observeReviewEvents().first().size == 1)

        // Sincronizar de novo não muda nada.
        assertEquals(0, cel.sync(drive, "cel").received)
    }

    @Test
    fun dataDaProvaSincronizaMasSomFicaNoAparelho() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val pc = OmniRepository(createDesktopDriver(null), FakeClock(1_000), io)
        val cel = OmniRepository(createDesktopDriver(null), FakeClock(2_000), io)
        val drive = MemoryTarget()

        pc.setSetting(Settings.EXAM_DATE, "2027-03-14")
        pc.setSetting(Settings.SOUND, "0")
        pc.sync(drive, "pc")
        cel.sync(drive, "cel")

        val settings = cel.observeSettings().first()
        assertEquals("2027-03-14", settings[Settings.EXAM_DATE])
        assertNull(settings[Settings.SOUND])
        assertEquals(LocalDate(2027, 3, 14), cel.observeGame().first().journey!!.examDate)
    }

    @Test
    fun revisaoDaXpAoHeroiDaMateriaDoCard() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val repo = OmniRepository(createDesktopDriver(null), FakeClock(1_000), io)
        repo.importCsv(listOf(CsvFile("a.csv", csv)))
        repo.review(repo.observeCards().first().single().id, correct = true)
        val game = repo.observeGame().first()
        val heroi = game.heroes.single()
        assertEquals("Português", heroi.discipline)
        assertEquals("Bardo das Letras", heroi.heroClass.name)
        assertEquals(10, heroi.xp)
        assertEquals(10, game.player.xp)
        assertEquals(game.player, repo.observeStats().first())
    }
}
