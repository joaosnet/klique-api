package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.dungeon.Bet
import dev.joaosnet.omniflash.core.domain.dungeon.Brake
import dev.joaosnet.omniflash.core.domain.dungeon.Dungeon
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonRun
import dev.joaosnet.omniflash.core.domain.dungeon.Room
import dev.joaosnet.omniflash.core.domain.dungeon.Traps
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dados fictícios: nada aqui vem das notas reais do João. */
class DungeonTest {
    private fun room(
        correct: Boolean?, bet: Bet = Bet.PROVAVEL, secs: Int = 60, struck: Int = 2, options: Int = 5, subject: String = "Mundo",
    ) = Room(subject, bet, correct, secs, struck, options)

    @Test
    fun findsTrapWordsWithoutAccentsAndKeepsPositions() {
        val stem = "Assinale a alternativa INCORRETA. Também não é válido o item, exceto se…"
        val ranges = Traps.find(stem)
        assertEquals(listOf("INCORRETA", "não é", "exceto"), ranges.map { stem.substring(it) })
        assertTrue(Traps.has("Marque a opção FALSA"))
        assertFalse(Traps.has("Qual planeta é o maior?"))
        // Palavra que só começa igual não conta.
        assertFalse(Traps.has("A falsificação de moeda"))
        assertFalse(Traps.has("Não era assim"))
    }

    @Test
    fun brakeLocksPortugueseLongerThanOtherSubjects() {
        assertEquals(20, Brake.lockSeconds("Língua Portuguesa", trap = true))
        assertEquals(12, Brake.lockSeconds("Informática", trap = true))
        assertEquals(15, Brake.lockSeconds("Português", trap = false))
        assertEquals(10, Brake.lockSeconds("Português", trap = false, readLock = 3))
        assertEquals(0, Brake.lockSeconds("Informática", trap = false))
        assertEquals(45, Brake.hasteFloor("Português"))
        assertEquals(25, Brake.hasteFloor("Direito"))
    }

    @Test
    fun coldReadingRaisesComboAndShield() {
        var run = DungeonRun(Dungeon.QUICK_HP)
        run = run.resolve(room(true))
        assertTrue(run.last!!.coldRead)
        assertEquals(1.25, run.multiplier)
        assertEquals(5, run.shield)
        assertEquals(12, run.points) // 10 x 1,0 x 1,2
        run = run.resolve(room(true))
        assertEquals(1.5, run.multiplier)
        assertEquals(12 + 15, run.points) // 10 x 1,25 x 1,2
        run = run.resolve(room(true)).resolve(room(true))
        assertEquals(2.0, run.multiplier)
        // Acertar sem riscar 2 alternativas não é Leitura Fria: o combo volta a 1,0x.
        run = run.resolve(room(true, struck = 1))
        assertFalse(run.last!!.coldRead)
        assertEquals(1.0, run.multiplier)
        // Acertar rápido demais também não.
        run = run.resolve(room(true, secs = 10))
        assertFalse(run.last!!.coldRead)
    }

    @Test
    fun hastyAndSureMistakesHitHarderAndShieldAbsorbsFirst() {
        var run = DungeonRun(Dungeon.QUICK_HP, shield = 5)
        run = run.resolve(room(false, secs = 60))
        assertEquals(5, run.last!!.shieldAbsorbed)
        assertEquals(45, run.hp)
        assertEquals(0, run.shield)
        run = run.resolve(room(false, secs = 10))
        assertTrue(run.last!!.hasty)
        assertEquals(30, run.hp) // 10 x 1,5
        run = run.resolve(room(false, bet = Bet.CERTEZA, secs = 60))
        assertTrue(run.last!!.critical)
        assertEquals(10, run.hp) // 10 x 2
        assertEquals(1, run.hasty)
        assertEquals(Dungeon.CAL_LIKELY_WRONG * 2 + Dungeon.CAL_SURE_WRONG, run.calibration)
    }

    @Test
    fun zeroHpEntersSobrevidaAndKeepsPlaying() {
        var run = DungeonRun(20)
        run = run.resolve(room(false, bet = Bet.CERTEZA))
        assertTrue(run.last!!.enteredSobrevida)
        assertTrue(run.sobrevida)
        assertFalse(run.approved)
        assertEquals(0, run.hp)
        // Continua: acerto conta, mas sem multiplicador.
        run = run.resolve(room(true)).resolve(room(true))
        assertEquals(1.0, run.multiplier)
        assertEquals(2, run.correct)
        assertFalse(run.resolve(room(false)).last!!.enteredSobrevida)
    }

    @Test
    fun cebraspeNetScoreAndPerfectDefense() {
        var run = DungeonRun(Dungeon.QUICK_HP)
        run = run.resolve(room(true, bet = Bet.CERTEZA, options = 2, struck = 0))
        assertEquals(1, run.net)
        assertEquals(1, run.sureRight)
        run = run.resolve(room(false, options = 2, struck = 0))
        assertEquals(0, run.net)
        run = run.resolve(room(null, bet = Bet.PULAR, options = 2, struck = 0))
        assertEquals(0, run.net)
        assertTrue(run.last!!.perfectDefense)
        assertEquals(1, run.perfectDefenses)
        assertEquals(Dungeon.CAL_SURE_RIGHT + Dungeon.CAL_LIKELY_WRONG + Dungeon.CAL_SKIP, run.calibration)
        // Na múltipla escolha, pular não dá escudo nem defesa.
        val mc = DungeonRun(Dungeon.QUICK_HP).resolve(room(null, bet = Bet.PULAR))
        assertFalse(mc.last!!.perfectDefense)
        assertEquals(0, mc.shield)
        assertEquals(1, mc.skipped)
        assertNull(mc.sureAccuracy)
    }

    @Test
    fun shieldIsCapped() {
        var run = DungeonRun(Dungeon.QUICK_HP)
        repeat(10) { run = run.resolve(room(true)) }
        assertEquals(Dungeon.MAX_SHIELD, run.shield)
    }

    @Test
    fun quickRoomsPutRecentMistakesFirstAndFilterSubject() {
        fun q(n: Int, subject: String) = Question("q$subject$n", subject, "Tema", "Pergunta $n", listOf("a", "b"), 0, "", "Teste", n)
        val qs = (1..5).map { q(it, "Mundo") } + (1..5).map { q(it, "Outro") }
        val day = LocalDate(2030, 1, 10)
        val wrong = QuestionAttempt("a1", "qMundo3", "r", QuizMode.FASE, 1, day, 1, false, "Mundo")
        val rooms = Dungeon.quickRooms(qs, listOf(wrong), rooms = 3, worldId = "mundo", random = Random(1))
        assertEquals(3, rooms.size)
        assertTrue(rooms.all { it.subject == "Mundo" })
        assertTrue(rooms.any { it.id == "qMundo3" })
        assertEquals(6, Dungeon.cutoff(10))
    }
}
