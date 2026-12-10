package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.GameInput
import dev.joaosnet.omniflash.core.domain.game.GameReview
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuestionNoteParser
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlan
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import dev.joaosnet.omniflash.core.domain.quiz.QuizSession
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Notas fictícias: nada aqui vem das notas reais do João. */
class QuizTest {
    private val note = """
        ---
        title: "Caderno de Teste"
        tipo: "questoes"
        materia: "Mundo Fictício"
        ---

        # Caderno de Teste

        > [!tip] Como usar
        > Responda antes de abrir.

        ## Planetas

        **1.** Qual planeta é o maior?
        A) Marte B) Júpiter C) Vênus D) Terra E) Mercúrio

        > [!answer]- Ver resposta
        > **B.** Júpiter é o maior. → [[Sistema Solar]]

        **2. Qual destas é uma *lua* de **Saturno**?**
        A) Titã
        B) Europa
        C) Io
        D) Fobos
        E) Lua

        > [!answer]- Ver resposta
        > **A.** Titã orbita Saturno.
        > Europa e Io são de Júpiter.

        ## Contas

        **3.** O resultado de `=A1*${'$'}B${'$'}1` copiado para baixo é:
        A) 2 · 3 · B) 4 · C) 5 · D) 6 · E) 7
        > [!answer]- Ver resposta
        > **C.** Explicação com [[Nota|apelido]].

        **4.** Preencha: "Não sei ___ ele saiu".
        A) porque · por quê
        B) por que
        C) porquê
        D) por quê
        E) porque

        > > [!answer]- Ver resposta
        > > **B.** Pergunta indireta.

        **5.** Sem resposta, não entra.
        A) x B) y

        ## Notas relacionadas

        **6.** Isto não é questão.
        A) a B) b
        > [!answer]- Ver resposta
        > **A.** nada
    """.trimIndent()

    @Test
    fun parsesAllFormats() {
        val qs = QuestionNoteParser.parse(note, "Caderno de Teste.md")
        assertEquals(4, qs.size)
        val (q1, q2, q3, q4) = qs
        assertEquals("Mundo Fictício", q1.subject)
        assertEquals("Planetas", q1.topic)
        assertEquals("Qual planeta é o maior?", q1.stem)
        assertEquals(listOf("Marte", "Júpiter", "Vênus", "Terra", "Mercúrio"), q1.options)
        assertEquals(1, q1.answer)
        assertEquals("Júpiter é o maior. → Sistema Solar", q1.explanation)

        assertEquals("Qual destas é uma lua de Saturno?", q2.stem)
        assertEquals(5, q2.options.size)
        assertEquals(0, q2.answer)
        assertEquals("Titã orbita Saturno.\nEuropa e Io são de Júpiter.", q2.explanation)

        assertEquals("Contas", q3.topic)
        assertTrue(q3.stem.contains("=A1*${'$'}B${'$'}1"), q3.stem)
        assertEquals(listOf("2 · 3", "4", "5", "6", "7"), q3.options)
        assertEquals('C', q3.answerLetter)
        assertEquals("Explicação com apelido.", q3.explanation)

        assertEquals("porque · por quê", q4.options[0])
        assertEquals(1, q4.answer)
    }

    @Test
    fun sameStemDifferentOptionsGetOwnIds() {
        val md = listOf(
            "---", "materia: \"Mundo Fictício\"", "---", "## Planetas",
            "**1.** Assinale a correta.", "A) Sol é estrela", "B) Lua é planeta", "",
            "> [!answer]- Ver resposta", "> **A.** Sim.", "",
            "**2.** Assinale a correta.", "A) Marte é gasoso", "B) Terra tem uma lua", "",
            "> [!answer]- Ver resposta", "> **B.** Sim.", "",
        ).joinToString("\n")
        val parsed = QuestionNoteParser.parse(md)
        assertEquals(parsed[0].id, parsed[1].id)
        val fixed = QuestionNoteParser.uniqueIds(parsed + parsed[0])
        assertEquals(parsed[0].id, fixed[0].id)
        assertTrue(fixed[1].id != fixed[0].id)
        assertEquals(fixed[0].id, fixed[2].id) // cópia exata continua igual
        assertEquals(fixed[1].id, QuestionNoteParser.uniqueIds(parsed)[1].id) // estável
    }

    @Test
    fun keepsCodeBlocksWithIndentation() {
        val f = "```"
        val md = listOf(
            "---", "materia: \"Mundo Fictício\"", "---",
            "## Laços",
            "**1.** Qual é a saída do código abaixo?",
            "${f}python",
            "# comentário que não é título",
            "s = 0",
            "for k in range(3):",
            "    s += *k*",
            "",
            "A) não é alternativa",
            "print(s)",
            f,
            "Escolha *uma*:",
            "A) 3", "B) 0", "C) erro",
            "",
            "> [!answer]- Ver resposta",
            "> **A.** 0 + 1 + 2 = 3.",
            "",
            "## Notas relacionadas",
            "- [[Outra nota]]",
        ).joinToString("\n")
        val qs = QuestionNoteParser.parse(md)
        assertEquals(1, qs.size)
        val q = qs.single()
        assertEquals("Laços", q.topic)
        assertEquals(listOf("3", "0", "erro"), q.options)
        val seg = QuestionNoteParser.segments(q.stem)
        assertEquals(3, seg.size, q.stem)
        assertEquals(false to "Qual é a saída do código abaixo?", seg[0])
        assertEquals(
            true to "# comentário que não é título\ns = 0\nfor k in range(3):\n    s += *k*\n\nA) não é alternativa\nprint(s)",
            seg[1],
        )
        assertEquals(false to "Escolha uma:", seg[2])
    }

    @Test
    fun topicFallsBackToTitleAndIdsAreStable() {
        val md = """
            # Lei Imaginária
            ## Questões de treino
            **1.** Pergunta?
            A) um B) dois
            > [!answer]- Ver resposta
            > **A.** Porque sim.
        """.trimIndent()
        val q = QuestionNoteParser.parse(md, "pasta/Lei Imaginária.md").single()
        assertEquals("Lei Imaginária", q.subject)
        assertEquals("Lei Imaginária", q.topic)
        // Mesmo enunciado com outra formatação = mesmo id.
        val again = QuestionNoteParser.parse(md.replace("**1.** Pergunta?", "**7. Pergunta?**"), "outra/Lei Imaginária.md").single()
        assertEquals(q.id, again.id)
    }

    private fun q(n: Int, subject: String = "Mundo", topic: String = "Tema") = Question(
        id = "q$subject$topic$n", subject = subject, topic = topic, stem = "Pergunta $n", options = listOf("a", "b", "c"),
        answer = 0, explanation = "", source = "Teste", order = n,
    )

    private val day = LocalDate(2030, 1, 10)

    @Test
    fun starsAndPhaseChunks() {
        assertEquals(3, Campaigns.stars(5, 5))
        assertEquals(2, Campaigns.stars(4, 5))
        assertEquals(1, Campaigns.stars(3, 5))
        assertEquals(0, Campaigns.stars(2, 5))
        // 12 questões = 5 + 7 (sobra de 2 entra na fase anterior); 13 = 5 + 5 + 3.
        assertEquals(listOf(5, 7), Campaigns.chunk((1..12).map { q(it) }).map { it.size })
        assertEquals(listOf(5, 5, 3), Campaigns.chunk((1..13).map { q(it) }).map { it.size })
    }

    @Test
    fun unlockOrderAndBoss() {
        val questions = (1..10).map { q(it) } + (11..13).map { q(it, subject = "Outro") }
        var c = Campaigns.build(questions, emptyList(), emptyList(), day)
        assertEquals(listOf("mundo", "outro"), c.worlds.map { it.id })
        val w = c.worlds.first()
        assertEquals(2, w.phases.size)
        assertTrue(w.phases[0].unlocked)
        assertFalse(w.phases[1].unlocked)
        assertFalse(w.bossUnlocked)
        assertEquals(w.phases[0].id, c.nextPhase?.id)

        val runs = listOf(
            QuizRun("r1", QuizMode.FASE, w.phases[0].id, 1, day, 5, 3),
            QuizRun("r2", QuizMode.FASE, w.phases[0].id, 2, day, 5, 5),
            QuizRun("r3", QuizMode.FASE, w.phases[1].id, 3, day, 5, 4),
        )
        c = Campaigns.build(questions, runs, emptyList(), day)
        val w2 = c.worlds.first()
        assertEquals(listOf(3, 2), w2.phases.map { it.stars })
        assertTrue(w2.bossUnlocked)
        assertFalse(w2.bossWon)
        val boss = QuizRun("b", QuizMode.CHEFE, w2.id, 4, day, 10, 6)
        assertTrue(Campaigns.build(questions, runs + boss, emptyList(), day).worlds.first().bossWon)
    }

    @Test
    fun firstPhaseOfEachTopicStartsOpen() {
        val questions = (1..10).map { q(it, topic = "Alfa") } + (11..15).map { q(it, topic = "Beta") }
        val w = Campaigns.build(questions, emptyList(), emptyList(), day).worlds.single()
        assertEquals(listOf(true, false, true), w.phases.map { it.unlocked })
        assertEquals(listOf(1, 2, 1), w.phases.map { it.part })
        // Uma fase com estrela em cada assunto já abre o chefão.
        val runs = listOf(w.phases[0], w.phases[2]).mapIndexed { i, p -> QuizRun("r$i", QuizMode.FASE, p.id, i.toLong(), day, 5, 3) }
        assertTrue(Campaigns.build(questions, runs, emptyList(), day).worlds.single().bossUnlocked)
    }

    private fun attempt(qid: String, at: Long, correct: Boolean, date: LocalDate = day) =
        QuestionAttempt("a$at", qid, "run", QuizMode.FASE, at, date, if (correct) 0 else 1, correct, "Mundo")

    @Test
    fun wrongAnswersComeBackForReview() {
        val qs = (1..3).map { q(it) }
        val attempts = listOf(
            attempt(qs[0].id, 1, correct = false),
            attempt(qs[1].id, 2, correct = true),
            attempt(qs[2].id, 3, correct = false),
            attempt(qs[2].id, 4, correct = true),
        )
        // Errou hoje: volta hoje. Errou e depois acertou hoje: volta amanhã.
        assertEquals(listOf(qs[0].id), Campaigns.reviewDue(attempts, day))
        assertEquals(listOf(qs[0].id, qs[2].id), Campaigns.reviewDue(attempts, LocalDate(2030, 1, 11)))
        val healed = attempts + attempt(qs[2].id, 5, true) + attempt(qs[2].id, 6, true)
        assertFalse(qs[2].id in Campaigns.reviewDue(healed, LocalDate(2030, 2, 1)))
    }

    @Test
    fun survivalPutsWeakAndNewFirst() {
        val qs = (1..6).map { q(it) }
        val attempts = listOf(attempt(qs[0].id, 1, true), attempt(qs[1].id, 2, false))
        val order = Campaigns.survivalQuestions(qs, attempts, Random(1))
        assertEquals(qs[1].id, order.first().id)
        assertEquals(qs[0].id, order.last().id)
        assertEquals(6, order.size)
    }

    @Test
    fun sessionWithLives() {
        var s = QuizSession(QuizPlan(QuizMode.SOBREVIVENCIA, "", "Sobrevivência", (1..10).map { q(it) }, lives = 3))
        s = s.answer(0)
        assertTrue(s.lastCorrect)
        assertEquals(1, s.combo)
        s = s.answer(2) // já respondida: nada muda
        assertEquals(1, s.answered)
        s = s.next()
        repeat(3) { s = s.answer(1); if (it < 2) s = s.next() }
        assertEquals(0, s.lives)
        assertTrue(s.isLast)
        s = s.next()
        assertTrue(s.finished)
        assertEquals(1, s.correct)
        assertEquals(4, s.answered)
        assertNull(s.current)
    }

    @Test
    fun bossNeedsSixtyPercent() {
        var s = QuizSession(QuizPlan(QuizMode.CHEFE, "mundo", "Chefão", (1..10).map { q(it) }))
        assertEquals(6, s.bossHp)
        repeat(10) { i -> s = s.answer(if (i < 6) 0 else 1).next() }
        assertTrue(s.finished)
        assertEquals(0, s.bossHp)
        assertTrue(s.won)
    }

    @Test
    fun quizGivesXpToPlayerAndHero() {
        val answers = (1..5).map { GameReview(day, it.toLong(), correct = true, discipline = "TI") }
        val runs = listOf(
            QuizRun("r1", QuizMode.FASE, "ti#tema#1", 10, day, 5, 5),
            QuizRun("r2", QuizMode.FASE, "ti#tema#1", 11, day, 5, 5),
            QuizRun("b", QuizMode.CHEFE, "ti", 12, day, 10, 7),
        )
        val g = GameEngine.compute(GameInput(today = day, answers = answers, quizRuns = runs))
        val expected = 5 * Gamification.XP_RIGHT + GameEngine.XP_COMBO + 3 * GameEngine.XP_STAR + GameEngine.XP_BOSS
        assertEquals(expected, g.player.xp)
        assertEquals(1, g.player.streakDays)
        val hero = g.heroes.single()
        assertEquals("💻", hero.heroClass.emoji)
        assertEquals(5 * Gamification.XP_RIGHT + GameEngine.XP_BOSS, hero.xp)
        assertTrue(g.achievements.first { it.name == "Três estrelas" }.unlocked)
        assertTrue(g.achievements.first { it.name == "Senhor do mundo" }.unlocked)
    }
}
