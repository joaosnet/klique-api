package dev.joaosnet.omniflash.core.domain.quiz

import dev.joaosnet.omniflash.core.domain.game.Boss
import dev.joaosnet.omniflash.core.domain.game.Bosses
import dev.joaosnet.omniflash.core.domain.game.HeroClass
import dev.joaosnet.omniflash.core.domain.game.Heroes
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.random.Random

enum class QuizMode(val key: String, val label: String) {
    FASE("fase", "Fase"),
    CHEFE("chefe", "Chefão do mundo"),
    SOBREVIVENCIA("sobrevivencia", "Sobrevivência"),
    REVISAO("revisao", "Revisão de erros"),
    DUNGEON("dungeon", "Dungeon da Aprovação"),
    ;

    companion object {
        fun of(key: String): QuizMode = entries.firstOrNull { it.key == key } ?: FASE
    }
}

/** Uma resposta dada no jogo. Só cresce (como o log de revisões). */
data class QuestionAttempt(
    val id: String,
    val questionId: String,
    val runId: String,
    val mode: QuizMode,
    val atMillis: Long,
    val date: LocalDate,
    val chosen: Int,
    val correct: Boolean,
    /** Matéria da questão, para o XP do herói. */
    val subject: String,
)

/** Uma partida terminada (fase, chefão, sobrevivência ou revisão). */
data class QuizRun(
    val id: String,
    val mode: QuizMode,
    /** Fase ou mundo jogado ("" na sobrevivência e na revisão). */
    val stage: String,
    val atMillis: Long,
    val date: LocalDate,
    val total: Int,
    val correct: Int,
) {
    val accuracy: Float get() = if (total == 0) 0f else correct.toFloat() / total
    /** Chefão vencido: 60% ou mais de acerto. */
    val bossWon: Boolean get() = mode == QuizMode.CHEFE && total > 0 && correct >= Campaigns.bossNeeded(total)
}

data class Phase(
    val id: String,
    val worldId: String,
    val topic: String,
    /** Número da fase dentro do mundo (1, 2, 3…). */
    val number: Int,
    /** Parte dentro do assunto (1, 2, 3…): a primeira de cada assunto já nasce aberta. */
    val part: Int,
    val questions: List<Question>,
    val stars: Int,
    val unlocked: Boolean,
    val played: Boolean,
) {
    val cleared: Boolean get() = stars > 0
}

data class World(
    val id: String,
    val subject: String,
    val hero: HeroClass,
    val phases: List<Phase>,
    val boss: Boss,
    val bossUnlocked: Boolean,
    val bossWon: Boolean,
    /** Melhor acerto contra o chefão (null = nunca lutou). */
    val bossBest: Float?,
    val questionCount: Int,
) {
    val stars: Int get() = phases.sumOf { it.stars }
    val maxStars: Int get() = phases.size * 3
    val cleared: Int get() = phases.count { it.cleared }
}

data class Campaign(
    val worlds: List<World>,
    val survivalBest: Int,
    /** Questões erradas que voltam hoje (revisão espaçada). */
    val reviewDue: List<Question>,
    val questionCount: Int,
    /** Questões já respondidas pelo menos uma vez. */
    val seen: Int,
) {
    val stars: Int get() = worlds.sumOf { it.stars }
    val maxStars: Int get() = worlds.sumOf { it.maxStars }
    val isEmpty: Boolean get() = questionCount == 0

    /** A próxima fase a jogar: a primeira aberta sem estrela, senão a de menos estrelas. */
    val nextPhase: Phase?
        get() = worlds.flatMap { it.phases }.let { all ->
            all.firstOrNull { it.unlocked && !it.cleared } ?: all.filter { it.stars < 3 }.minByOrNull { it.stars }
        }

    fun phase(id: String): Phase? = worlds.firstNotNullOfOrNull { w -> w.phases.firstOrNull { it.id == id } }
    fun world(id: String): World? = worlds.firstOrNull { it.id == id }
}

/**
 * Regras da campanha. Cada matéria é um mundo; cada assunto vira fases de 5 questões;
 * 1 a 3 estrelas por fase; o chefão do mundo abre quando cada assunto tem uma fase com estrela.
 */
object Campaigns {
    const val PHASE_SIZE = 5
    /** Sobra menor que isso entra na fase anterior (nada de fase de 1 questão). */
    const val MIN_PHASE = 3
    const val BOSS_QUESTIONS = 10
    const val BOSS_WIN = 0.6f
    const val SURVIVAL_LIVES = 3
    const val REVIEW_MAX = 10
    /** Erro volta hoje; depois 1 e 3 dias. Três acertos seguidos depois do erro tiram a questão da revisão. */
    private val reviewIntervals = listOf(0, 1, 3)

    /** 100% = 3 estrelas, 80% = 2, 60% = 1; abaixo disso a fase não passa. */
    fun stars(correct: Int, total: Int): Int {
        if (total <= 0) return 0
        val r = correct.toFloat() / total
        return when {
            r >= 1f -> 3
            r >= 0.8f -> 2
            r >= 0.6f -> 1
            else -> 0
        }
    }

    fun worldId(subject: String) = Heroes.key(subject)
    fun bossFor(worldId: String): Boss = Bosses.forSeed("mundo|$worldId")

    fun build(questions: List<Question>, runs: List<QuizRun>, attempts: List<QuestionAttempt>, today: LocalDate): Campaign {
        val bestStars = HashMap<String, Int>()
        val played = HashSet<String>()
        val bossBest = HashMap<String, Float>()
        val bossWins = runs.filter { it.bossWon }.mapTo(HashSet()) { it.stage }
        runs.forEach { r ->
            when (r.mode) {
                QuizMode.FASE -> {
                    played += r.stage
                    val s = stars(r.correct, r.total)
                    if (s > (bestStars[r.stage] ?: 0)) bestStars[r.stage] = s
                }
                QuizMode.CHEFE -> if (r.accuracy > (bossBest[r.stage] ?: -1f)) bossBest[r.stage] = r.accuracy
                else -> Unit
            }
        }

        val worlds = questions.groupBy { worldId(it.subject) }
            .entries.sortedBy { (_, qs) -> qs.minOf { it.order } }
            .map { (wid, qs) ->
                val subject = qs.groupingBy { it.subject }.eachCount().maxByOrNull { it.value }!!.key
                val chunks = qs.groupBy { Heroes.key(it.topic) }
                    .entries.sortedBy { (_, list) -> list.minOf { it.order } }
                    .flatMap { (topicKey, list) ->
                        chunk(list.sortedBy { it.order }).mapIndexed { i, c -> Triple("$wid#$topicKey#${i + 1}", i + 1, c) }
                    }
                // A primeira fase de cada assunto já abre (dá para ir direto no assunto fraco);
                // as seguintes abrem quando a anterior do mesmo assunto ganha estrela.
                var previousCleared = true
                val phases = chunks.mapIndexed { i, (id, part, list) ->
                    val stars = bestStars[id] ?: 0
                    val open = part == 1 || previousCleared || stars > 0
                    previousCleared = stars > 0
                    Phase(id, wid, list.first().topic, i + 1, part, list, stars, unlocked = open, played = id in played)
                }
                val best = bossBest[wid]
                // O chefão abre quando cada assunto do mundo tem pelo menos uma fase com estrela.
                val topicsDone = phases.groupBy { it.topic }.values.all { ps -> ps.any { it.cleared } }
                World(
                    id = wid,
                    subject = subject,
                    hero = Heroes.classFor(subject),
                    phases = phases,
                    boss = bossFor(wid),
                    bossUnlocked = topicsDone || best != null,
                    bossWon = wid in bossWins,
                    bossBest = best,
                    questionCount = qs.size,
                )
            }

        val byId = questions.associateBy { it.id }
        val due = reviewDue(attempts, today).mapNotNull { byId[it] }.take(REVIEW_MAX)
        val survival = runs.filter { it.mode == QuizMode.SOBREVIVENCIA }.maxOfOrNull { it.correct } ?: 0
        val seen = attempts.mapTo(HashSet()) { it.questionId }.count { it in byId }
        return Campaign(worlds, survival, due, questions.size, seen)
    }

    /** Fatia o assunto em fases de 5; uma sobra pequena entra na fase anterior. */
    internal fun chunk(list: List<Question>): List<List<Question>> {
        val chunks = list.chunked(PHASE_SIZE).toMutableList()
        if (chunks.size > 1 && chunks.last().size < MIN_PHASE) {
            val tail = chunks.removeAt(chunks.lastIndex)
            chunks[chunks.lastIndex] = chunks.last() + tail
        }
        return chunks
    }

    /**
     * Revisão espaçada só das questões que já errou: o erro volta no mesmo dia, depois em 1 e 3 dias.
     * Três acertos seguidos depois do último erro tiram a questão da fila.
     */
    fun reviewDue(attempts: List<QuestionAttempt>, today: LocalDate): List<String> =
        attempts.groupBy { it.questionId }.mapNotNull { (id, list) ->
            val sorted = list.sortedBy { it.atMillis }
            val lastWrong = sorted.indexOfLast { !it.correct }
            if (lastWrong < 0) return@mapNotNull null
            val box = sorted.size - 1 - lastWrong
            if (box >= reviewIntervals.size) return@mapNotNull null
            val last = sorted.last()
            val dueOn = last.date.plus(reviewIntervals[box], DateTimeUnit.DAY)
            if (dueOn <= today) id to last.atMillis else null
        }.sortedBy { it.second }.map { it.first }

    /** Fila do chefão: até 10 questões do mundo, primeiro as que errou por último, depois as nunca vistas. */
    fun bossQuestions(world: World, attempts: List<QuestionAttempt>, random: Random): List<Question> =
        prioritized(world.phases.flatMap { it.questions }, attempts, random).take(BOSS_QUESTIONS).shuffled(random)

    /** Fila da sobrevivência: todas as questões, as fracas e as novas primeiro. */
    fun survivalQuestions(questions: List<Question>, attempts: List<QuestionAttempt>, random: Random): List<Question> =
        prioritized(questions, attempts, random)

    private fun prioritized(questions: List<Question>, attempts: List<QuestionAttempt>, random: Random): List<Question> {
        val last = attempts.groupBy { it.questionId }.mapValues { (_, l) -> l.maxBy { it.atMillis }.correct }
        val (weak, rest) = questions.shuffled(random).partition { last[it.id] == false }
        val (fresh, known) = rest.partition { it.id !in last }
        return weak + fresh + known
    }

    /** Acertos para vencer o chefão: 60% arredondado para cima, em conta inteira (sem erro de ponto flutuante). */
    fun bossNeeded(total: Int): Int = ((total * 3 + 4) / 5).coerceAtLeast(1)
}

/** O que vai ser jogado agora. */
data class QuizPlan(
    val mode: QuizMode,
    val stage: String,
    val title: String,
    val questions: List<Question>,
    /** Vidas da sobrevivência (null = sem vidas). */
    val lives: Int? = null,
    val boss: Boss? = null,
)

/** Monta as partidas de cada modo. */
object QuizPlans {
    fun phase(campaign: Campaign, phase: Phase, random: Random = Random): QuizPlan {
        val world = campaign.world(phase.worldId)
        return QuizPlan(
            mode = QuizMode.FASE,
            stage = phase.id,
            title = "${world?.hero?.emoji ?: "🗺️"} ${world?.subject ?: ""} · Fase ${phase.number}: ${phase.topic}".trim(),
            questions = phase.questions.shuffled(random),
        )
    }

    fun boss(world: World, attempts: List<QuestionAttempt>, random: Random = Random) = QuizPlan(
        mode = QuizMode.CHEFE,
        stage = world.id,
        title = "${world.boss.emoji} Chefão de ${world.subject}: ${world.boss.name}",
        questions = Campaigns.bossQuestions(world, attempts, random),
        boss = world.boss,
    )

    fun survival(questions: List<Question>, attempts: List<QuestionAttempt>, random: Random = Random) = QuizPlan(
        mode = QuizMode.SOBREVIVENCIA,
        stage = "",
        title = "❤️ Sobrevivência",
        questions = Campaigns.survivalQuestions(questions, attempts, random),
        lives = Campaigns.SURVIVAL_LIVES,
    )

    fun review(campaign: Campaign, random: Random = Random) = QuizPlan(
        mode = QuizMode.REVISAO,
        stage = "",
        title = "🔁 Revisão de erros",
        questions = campaign.reviewDue.shuffled(random),
    )

    /** Mesma partida de novo, com a ordem embaralhada. */
    fun again(plan: QuizPlan, random: Random = Random) = plan.copy(questions = plan.questions.shuffled(random))
}

/** Estado de uma partida. Imutável: cada resposta devolve um novo estado. */
data class QuizSession(
    val plan: QuizPlan,
    val index: Int = 0,
    /** Alternativa escolhida na questão atual (null = esperando a resposta). */
    val chosen: Int? = null,
    val correct: Int = 0,
    val answered: Int = 0,
    val lives: Int? = plan.lives,
    val combo: Int = 0,
    val bestCombo: Int = 0,
) {
    val current: Question? get() = plan.questions.getOrNull(index)
    val total: Int get() = plan.questions.size
    val revealed: Boolean get() = chosen != null
    val lastCorrect: Boolean get() = chosen != null && chosen == current?.answer
    /** Acabou depois desta resposta (vidas zeradas ou última questão). */
    val isLast: Boolean get() = lives == 0 || index >= total - 1
    val finished: Boolean get() = total == 0 || index >= total || (lives == 0 && chosen == null)

    /** Vida do chefão: acertos que ainda faltam para vencer. */
    val bossHp: Int get() = (Campaigns.bossNeeded(total) - correct).coerceAtLeast(0)

    fun answer(option: Int): QuizSession {
        val q = current ?: return this
        if (chosen != null || finished) return this
        val ok = option == q.answer
        val newCombo = if (ok) combo + 1 else 0
        return copy(
            chosen = option,
            correct = correct + if (ok) 1 else 0,
            answered = answered + 1,
            lives = lives?.let { if (ok) it else (it - 1).coerceAtLeast(0) },
            combo = newCombo,
            bestCombo = maxOf(bestCombo, newCombo),
        )
    }

    fun next(): QuizSession {
        if (chosen == null) return this
        return if (lives == 0) copy(chosen = null, index = total) else copy(chosen = null, index = index + 1)
    }

    val stars: Int get() = Campaigns.stars(correct, answered)
    val won: Boolean
        get() = when (plan.mode) {
            QuizMode.FASE -> stars > 0
            QuizMode.CHEFE -> answered > 0 && correct >= Campaigns.bossNeeded(total)
            QuizMode.SOBREVIVENCIA, QuizMode.REVISAO, QuizMode.DUNGEON -> correct > 0
        }
}
