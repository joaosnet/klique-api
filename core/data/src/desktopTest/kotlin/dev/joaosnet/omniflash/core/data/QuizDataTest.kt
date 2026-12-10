package dev.joaosnet.omniflash.core.data

import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Notas fictícias: nada aqui vem das notas reais. */
@OptIn(ExperimentalTime::class)
class QuizDataTest {
    private class FakeClock(var millis: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
    }

    private class MemoryTarget : SyncTarget {
        var text: String? = null
        override val label = "memória"
        override suspend fun read() = text
        override suspend fun write(text: String) { this.text = text }
    }

    private fun note(extra: String = "") = """
        ---
        materia: "Mundo Fictício"
        ---
        # Caderno
        ## Planetas
        **1.** Qual planeta é o maior?
        A) Marte B) Júpiter C) Vênus
        > [!answer]- Ver resposta
        > **B.** Júpiter.

        **2.** Qual planeta é vermelho?
        A) Marte B) Júpiter C) Vênus
        > [!answer]- Ver resposta
        > **A.** Marte.
        $extra
    """.trimIndent()

    @Test
    fun importPlaySyncToPhone() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val clockPc = FakeClock(1_000)
        val pc = OmniRepository(createDesktopDriver(null), clockPc, io)
        val cel = OmniRepository(createDesktopDriver(null), FakeClock(2_000), io)
        val drive = MemoryTarget()

        assertEquals(2, pc.importQuestionNotes(listOf(NoteText("c.md", note()))))
        // Ler de novo sem mudança não mexe em nada; leitura vazia não apaga nada.
        assertEquals(0, pc.importQuestionNotes(listOf(NoteText("c.md", note()))))
        assertEquals(0, pc.importQuestionNotes(emptyList()))

        val quiz = pc.observeQuiz().first()
        val phase = quiz.campaign.worlds.single().phases.single()
        assertEquals(2, phase.questions.size)
        val run = pc.newRunId()
        phase.questions.forEach { pc.saveAttempt(it, run, QuizMode.FASE, chosen = it.answer) }
        pc.saveRun(run, QuizMode.FASE, phase.id, total = 2, correct = 2)
        assertEquals(3, pc.observeQuiz().first().campaign.worlds.single().phases.single().stars)
        assertEquals(1, pc.observeGame().first().player.streakDays)

        pc.sync(drive, "pc")
        val r = cel.sync(drive, "cel")
        assertNull(r.error)
        assertEquals(2 + 2 + 1, r.received)
        val celQuiz = cel.observeQuiz().first()
        assertEquals(3, celQuiz.campaign.worlds.single().phases.single().stars)
        assertEquals(2, celQuiz.attempts.size)

        // Questão que sai da nota sai do jogo, também no celular.
        clockPc.millis = 9_000
        val shorter = note().substringBefore("**2.**")
        assertEquals(1, pc.importQuestionNotes(listOf(NoteText("c.md", shorter))))
        pc.sync(drive, "pc")
        cel.sync(drive, "cel")
        assertEquals(1, cel.observeQuestions().first().size)
    }
}
