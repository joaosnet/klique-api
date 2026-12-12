package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.cards.ObsidianCards
import dev.joaosnet.omniflash.core.domain.dungeon.Bet
import dev.joaosnet.omniflash.core.domain.dungeon.BossHit
import dev.joaosnet.omniflash.core.domain.dungeon.BossLives
import dev.joaosnet.omniflash.core.domain.dungeon.BossSource
import dev.joaosnet.omniflash.core.domain.dungeon.CampaignResult
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonProgress
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonRun
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaign
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaigns
import dev.joaosnet.omniflash.core.domain.dungeon.ExamSize
import dev.joaosnet.omniflash.core.domain.dungeon.Room
import dev.joaosnet.omniflash.core.domain.dungeon.RoomLog
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dados fictícios: nada aqui vem das notas reais do João. */
class BossCampaignTest {
    private val d0 = LocalDate(2030, 3, 1)
    private fun day(n: Int) = LocalDate.fromEpochDays(d0.toEpochDays() + n)
    private fun hit(n: Int, ok: Boolean, at: Long = n * 1000L) = BossHit(day(n), at, ok)
    private fun boss(vararg hits: BossHit) = BossLives.fold("k", BossSource.QUESTAO, "Mundo", "Tema", hits.toList())

    @Test
    fun firstErrorCreatesBossWithThreeLivesDueTomorrow() {
        val b = assertNotNull(boss(hit(0, false)))
        assertEquals(3, b.lives)
        assertEquals(day(1), b.nextDue)
        assertFalse(b.isDue(day(0)))
        assertTrue(b.isDue(day(1)))
        assertNull(boss(hit(0, true)), "Acerto sem erro não cria Boss")
    }

    @Test
    fun livesFallAtOneThreeSevenDays() {
        // Acerto no mesmo dia do erro não tira vida.
        assertEquals(3, boss(hit(0, false), hit(0, true, 5))!!.lives)
        val two = boss(hit(0, false), hit(1, true))!!
        assertEquals(2, two.lives)
        assertEquals(day(4), two.nextDue)
        // Dois dias depois ainda não vale (precisa de 3).
        assertEquals(2, boss(hit(0, false), hit(1, true), hit(3, true))!!.lives)
        val one = boss(hit(0, false), hit(1, true), hit(4, true))!!
        assertEquals(1, one.lives)
        assertEquals(day(11), one.nextDue)
        val purified = boss(hit(0, false), hit(1, true), hit(4, true), hit(11, true))!!
        assertTrue(purified.purified)
        assertNull(purified.nextDue)
        assertFalse(purified.isDue(day(30)))
    }

    @Test
    fun relapseGivesLifeBackAndTwoMakeReincidente() {
        val r1 = boss(hit(0, false), hit(1, true), hit(4, true), hit(6, false))!!
        assertEquals(2, r1.lives)
        assertEquals(1, r1.relapses)
        assertEquals(day(7), r1.nextDue, "Recaída volta o prazo para 1 dia")
        assertFalse(r1.reincidente)
        val r2 = boss(hit(0, false), hit(2, false), hit(5, false))!!
        assertEquals(3, r2.lives, "Vida não passa de 3")
        assertTrue(r2.reincidente)
        // Dois erros no mesmo dia são uma recaída só.
        assertEquals(0, boss(hit(0, false), hit(0, false, 9))!!.relapses)
        // Erro depois de purificado revive com 3/3.
        val revived = boss(hit(0, false), hit(1, true), hit(4, true), hit(11, true), hit(20, false))!!
        assertEquals(3, revived.lives)
        assertEquals(1, revived.relapses)
    }

    @Test
    fun rushQueueOrdersReincidenteThenOverdueThenToday() {
        val today = day(10)
        val todayBoss = BossLives.fold("hoje", BossSource.QUESTAO, "M", "T", listOf(hit(9, false)))!!
        val late = BossLives.fold("atrasado", BossSource.QUESTAO, "M", "T", listOf(hit(2, false)))!!
        val rein = BossLives.fold("reincidente", BossSource.CARD, "M", "T", listOf(hit(7, false), hit(8, false), hit(9, false)))!!
        val notYet = BossLives.fold("amanha", BossSource.QUESTAO, "M", "T", listOf(hit(10, false)))!!
        val q = BossLives.rushQueue(listOf(todayBoss, notYet, late, rein), today)
        assertEquals(listOf("reincidente", "atrasado", "hoje"), q.map { it.key })
    }

    @Test
    fun afterPredictsTheLifeBar() {
        val b = boss(hit(0, false))!!
        val hit = BossLives.after(b, "k", "M", "T", BossSource.QUESTAO, day(1), correct = true)!!
        assertEquals(2, hit.lives)
        val early = BossLives.after(b, "k", "M", "T", BossSource.QUESTAO, day(0), correct = true)!!
        assertEquals(3, early.lives)
        val created = BossLives.after(null, "n", "M", "T", BossSource.QUESTAO, day(0), correct = false)!!
        assertEquals(3, created.lives)
        assertNull(BossLives.after(null, "n", "M", "T", BossSource.QUESTAO, day(0), correct = true))
    }

    @Test
    fun obsidianCardsOnlyUncheckedBecomeCards() {
        val note = """
            ---
            tags: [teste]
            data: 2030-02-27
            ---
            # Cartões de erros - CONCURSO X

            ## Mundo Fictício - Simulado 1

            - [x] **1. Tema A.** Pergunta fictícia A?
            > [!check]- Resposta
            > **Resposta A.** **Regra:** regra fictícia A.

            - [ ] **2. Tema B.** Pergunta fictícia B?
            > [!check]- Resposta
            > **Resposta B.** **Gatilho:** gatilho fictício B.
            > - detalhe extra
        """.trimIndent()
        assertTrue(ObsidianCards.isCardNote("Cartões de erros - X.md", note))
        val cards = ObsidianCards.parse(note, "Cartões de erros - X.md")
        assertEquals(2, cards.size)
        val b = cards.single { !it.done }
        assertEquals("Mundo Fictício", b.discipline)
        assertEquals("Tema B", b.title)
        assertEquals("Pergunta fictícia B?", b.question)
        assertEquals("gatilho fictício B.", b.rule)
        assertEquals("CONCURSO X", b.board)
        assertEquals(LocalDate(2030, 2, 27), b.date)
        // Id estável entre leituras.
        assertEquals(b.id, ObsidianCards.parse(note, "Cartões de erros - X.md").single { !it.done }.id)
        val card = ObsidianCards.toErrorCard(b, d0, 1L)
        assertEquals("Tema B. Pergunta fictícia B?", card.subject)
        assertTrue(card.isDue(d0))
    }

    @Test
    fun cardBossesCountCsvRelapsesAndSkipLinkedQuestions() {
        val card = ObsidianCards.toErrorCard(
            ObsidianCards.parse("- [ ] **1. T.** P?\n> [!check]- R\n> **R.**", "Cartões de erros - Y.md").single(), d0, 1L,
        ).copy(wrongCount = 3)
        val bosses = BossLives.fromCards(listOf(card), mapOf(card.id to listOf(hit(1, true))), emptySet())
        val b = bosses.single()
        assertEquals(2, b.lives)
        assertTrue(b.reincidente)
        assertTrue(BossLives.fromCards(listOf(card.copy(questionId = "q1")), emptyMap(), setOf("q1")).isEmpty())
    }

    private fun q(id: String, subject: String) = Question(id, subject, "Tema", "Enunciado fictício $id", listOf("a", "b", "c", "d", "e"), 1, "", "nota", 0)

    @Test
    fun campaignPlanKeepsTiShareAndJudgesCebraspe() {
        val qs = (1..40).map { q("ti$it", "Tecnologia da Informação") } + (1..60).map { q("g$it", "Língua Portuguesa") }
        val alepa = ExamCampaigns.plan(ExamCampaign.ALEPA, qs, emptyList(), ExamSize.COMPLETA, Random(1))
        assertEquals(50, alepa.size)
        assertEquals(20, alepa.count { it.ti })
        val tce = ExamCampaigns.plan(ExamCampaign.TCE_GO, qs, emptyList(), ExamSize.METADE, Random(1))
        assertEquals(35, tce.size)
        assertEquals(23, tce.count { it.ti })
        val sefaz = ExamCampaigns.plan(ExamCampaign.SEFAZ_AL, qs, emptyList(), ExamSize.MINI, Random(1))
        assertEquals(40, sefaz.size)
        assertTrue(sefaz.all { it.question.options == listOf("Certo", "Errado") })
        assertTrue(sefaz.all { (it.part == 2) == it.ti }, "Aqui só TI é conhecimento específico")
        // Banco menor que a prova: usa o que tem.
        assertEquals(10, ExamCampaigns.plan(ExamCampaign.ALEPA, qs.take(10), emptyList(), ExamSize.COMPLETA).size)
    }

    @Test
    fun campaignScoresFollowTheBoard() {
        fun res(n: Int, ok: Boolean?, ti: Boolean = false, part: Int = 1) = List(n) { CampaignResult(ti, part, ok) }
        val alepa = ExamCampaigns.score(ExamCampaign.ALEPA, res(25, true) + res(5, true, ti = true) + res(20, false), 50, 20)
        assertTrue(alepa.passed)
        assertEquals("Nota 6,0/10 · 30/50", alepa.headline)
        assertFalse(ExamCampaigns.score(ExamCampaign.ALEPA, res(29, true) + res(21, false), 50, 20).passed)

        // SEFAZ-AL inteira: P1 >= 12, P2 >= 30, total >= 48 (líquida: erro anula acerto).
        val ok = res(20, true) + res(5, false) + res(35, true, part = 2) + res(4, false, part = 2) + res(10, null, part = 2)
        val sefaz = ExamCampaigns.score(ExamCampaign.SEFAZ_AL, ok, 160, 50)
        assertEquals("Líquida 46 · P1 15 · P2 31", sefaz.headline)
        assertFalse(sefaz.passed, "Total 46 < 48")
        assertTrue(ExamCampaigns.score(ExamCampaign.SEFAZ_AL, ok + res(2, true, part = 2), 160, 50).passed)
        // Run de 40 itens: cortes proporcionais (3, 8, 12).
        assertEquals("Corte P1≥3 · P2≥8 · Total≥12", ExamCampaigns.score(ExamCampaign.SEFAZ_AL, emptyList(), 40, 13).cutoffLine)

        // TCE-GO: 25 gerais + 45 TI x2 = 115; meta 75% = 87.
        val tce = ExamCampaigns.score(ExamCampaign.TCE_GO, res(20, true) + res(5, false) + res(34, true, ti = true) + res(11, false, ti = true), 70, 45)
        assertEquals("88/115 pts (TI vale 2)", tce.headline)
        assertTrue(tce.passed)
        assertFalse(ExamCampaigns.score(ExamCampaign.TCE_GO, res(18, true) + res(34, true, ti = true), 70, 45).passed, "86 < 87")
    }

    @Test
    fun tiDamageAndMorningBuff() {
        val run = DungeonRun(100)
        val hurt = run.resolve(Room("TI", Bet.PROVAVEL, false, 60, 0, 5, damageFactor = ExamCampaigns.TI_DAMAGE))
        assertEquals(80, hurt.hp)
        val buffed = run.resolve(Room("TI", Bet.PROVAVEL, true, 5, 0, 5, pointsFactor = ExamCampaigns.BUFF_FACTOR))
        assertEquals(13, buffed.points)
        assertTrue(ExamCampaigns.buff(ExamCampaign.TCE_GO, LocalTime(8, 30)))
        assertFalse(ExamCampaigns.buff(ExamCampaign.TCE_GO, LocalTime(12, 0)))
        assertFalse(ExamCampaigns.buff(ExamCampaign.ALEPA, LocalTime(8, 30)))
    }

    private fun att(id: String, qid: String, n: Int, ok: Boolean, mode: QuizMode = QuizMode.FASE, at: Long = n * 1000L, subject: String = "Mundo") =
        QuestionAttempt(id, qid, "r", mode, at, day(n), if (ok) 1 else 0, ok, subject)

    @Test
    fun shieldWeeklyAndAttributes() {
        val today = day(10)
        val attempts = listOf(att("a1", "q1", 3, false)) +
            (1..20).map { att("d$it", "x$it", 10, true, QuizMode.DUNGEON, at = 10_000L + it) } +
            listOf(att("b1", "q1", 10, true, at = 20_000L))
        val rounds = listOf(RoundResult("r1", today, "ALEPA", "Mundo", 40, 30, 8, 2, 600, 0L))
        val bosses = BossLives.fromAttempts(attempts, mapOf("q1" to q("q1", "Mundo")))
        val runs = listOf(QuizRun("c", QuizMode.DUNGEON, ExamCampaign.ALEPA.stage, 0L, today, 50, 30))
        val rooms = listOf(
            RoomLog(today, "Mundo", Bet.CERTEZA, true, false, 2, true, false, false),
            RoomLog(today, "Mundo", Bet.CERTEZA, false, true, 0, true, false, false),
            RoomLog(today, "Mundo", Bet.PULAR, null, false, 0, false, true, true),
        )
        val home = DungeonProgress.compute(today, attempts, rounds, listOf(today), runs, rooms, bosses, 400, null)
        assertEquals(0, home.shield.bossesDue)
        assertEquals(2, home.shield.bossFights, "1 questão já errada + 1 card revisado")
        assertEquals(60, home.shield.timed)
        assertTrue(home.shield.ring1)
        assertTrue(home.shield.ring2)
        assertEquals(61, home.weekly.count)
        assertEquals(LocalDate(2030, 3, 11), home.weekly.weekStart, "Semana começa na segunda")
        // CAL: Certeza 1/2 = 0,5 e Defesa Perfeita 1/1 -> 0,7*0,5 + 0,3*1 = 65.
        assertEquals(65, home.attributes.cal)
        // FRE: 1 de 2 com pressa = 0,5; armadilhas riscadas 1/2 -> 0,7*0,5 + 0,3*0,5 = 50.
        assertEquals(50, home.attributes.fre)
        assertNotNull(home.attributes.dom)
        val empty = DungeonProgress.compute(today, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 400, null)
        assertEquals(null, empty.attributes.dom)
        assertFalse(empty.shield.ring1, "Sem 20 cronometradas não blinda")
        assertFalse(empty.shield.ring2)
    }
}
