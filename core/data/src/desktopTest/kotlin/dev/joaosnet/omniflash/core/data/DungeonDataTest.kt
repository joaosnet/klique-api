package dev.joaosnet.omniflash.core.data

import dev.joaosnet.omniflash.core.domain.dungeon.Bet
import dev.joaosnet.omniflash.core.domain.dungeon.BossSource
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Dados fictícios: nada aqui vem das notas reais. */
@OptIn(ExperimentalTime::class)
class DungeonDataTest {
    private class FakeClock(var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
    }

    private val questions = """
        ---
        materia: "Mundo Fictício"
        ---
        # Caderno
        ## Planetas
        **1.** Qual planeta é o maior?
        A) Marte B) Júpiter C) Vênus
        > [!answer]- Ver resposta
        > **B.** Júpiter.
    """.trimIndent()

    private val cardNote = """
        # Cartões de erros - CONCURSO X
        ## Mundo Fictício - Simulado 1
        - [ ] **1. Tema B.** Pergunta fictícia B?
        > [!check]- Resposta
        > **Resposta B.** **Regra:** regra fictícia B.

        - [x] **2. Tema C.** Pergunta fictícia C?
        > [!check]- Resposta
        > **Resposta C.**
    """.trimIndent()

    @Test
    fun bossesRoomsAndObsidianCards() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val repo = OmniRepository(createDesktopDriver(null), FakeClock(1_000_000), io)
        repo.importQuestionNotes(listOf(NoteText("c.md", questions)))
        val q = repo.observeQuiz().first().questions.single()

        // Errar cria o Boss com 3 vidas; a sala fica no registro local.
        val run = repo.newRunId()
        repo.saveAttempt(q, run, QuizMode.DUNGEON, chosen = 0)
        repo.saveDungeonRoom(RoomRecord(run, q.id, "rapida", q.subject, Bet.CERTEZA, false, 12, 1, false, false, true, false))
        val boss = repo.observeBosses().first().single { it.source == BossSource.QUESTAO }
        assertEquals(3, boss.lives)
        val logs = repo.observeRoomLogs().first()
        assertEquals(1, logs.size)
        assertTrue(logs.single().hasty)

        // Cartões do Obsidian: só os não marcados, e uma vez só (mesmo depois de apagado).
        val cardNotes = listOf(NoteText("Cartões de erros - X.md", cardNote))
        assertEquals(1, repo.importObsidianCards(cardNotes))
        assertEquals(0, repo.importObsidianCards(cardNotes))
        val card = repo.observeCards().first().single { it.id.startsWith("obs-") }
        assertEquals("regra fictícia B.", card.rule)
        repo.deleteCard(card.id)
        assertEquals(0, repo.importObsidianCards(cardNotes))
        assertTrue(repo.observeBosses().first().none { it.key == card.id })

        // Autópsia ligada à questão não cria Boss duplicado.
        repo.addManualCard(q.subject, q.topic, "", "Pressa", "regra", "", questionId = q.id)
        assertEquals(1, repo.observeBosses().first().size)

        val home = repo.observeDungeonHome().first()
        assertEquals(1, home.alive)
        assertEquals(400, home.weekly.goal)
        repo.setSetting(DungeonSettings.WEEKLY_GOAL, "600")
        assertEquals(600, repo.observeDungeonHome().first().weekly.goal)
    }
}
