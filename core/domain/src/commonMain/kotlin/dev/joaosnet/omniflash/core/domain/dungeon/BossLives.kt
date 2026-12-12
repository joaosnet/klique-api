package dev.joaosnet.omniflash.core.domain.dungeon

import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Um encontro com o Boss: uma resposta (questão) ou uma revisão (card), com data. */
data class BossHit(val date: LocalDate, val atMillis: Long, val correct: Boolean)

/** De onde veio o erro. */
enum class BossSource { QUESTAO, CARD }

/**
 * Boss de um erro: 3 vidas que caem em 1, 3 e 7 dias.
 * [nextDue] é quando o próximo acerto tira vida (null = purificado).
 */
data class ErrorBoss(
    val key: String,
    val source: BossSource,
    val subject: String,
    val topic: String,
    val lives: Int,
    val relapses: Int,
    val nextDue: LocalDate?,
    val lastError: LocalDate,
) {
    val purified: Boolean get() = lives <= 0
    val reincidente: Boolean get() = relapses >= BossLives.REINCIDENTE
    fun isDue(today: LocalDate): Boolean = !purified && nextDue != null && nextDue <= today
    /** Dias de atraso (0 = vence hoje). */
    fun overdueDays(today: LocalDate): Int = nextDue?.daysUntil(today)?.coerceAtLeast(0) ?: 0
}

/** Regras do Boss Fight dos Erros. */
object BossLives {
    const val MAX = 3
    const val REINCIDENTE = 2
    const val RUSH_MAX = 20

    /** Dias até o próximo golpe valer: depois de um erro sempre 1; depois de vencer, 3 (ficou com 2) ou 7 (ficou com 1). */
    fun gapAfterWin(livesLeft: Int): Int = if (livesLeft >= 2) 3 else 7

    /**
     * Passa os encontros em ordem. O primeiro erro cria o Boss com 3/3.
     * Acerto antes do prazo não tira vida (só treina). Erro com o Boss vivo é recaída: +1 vida (máx. 3)
     * e o prazo volta a 1 dia; erro depois de purificado revive com 3/3. Erros no mesmo dia contam uma recaída só.
     */
    fun fold(
        key: String, source: BossSource, subject: String, topic: String, hits: List<BossHit>, extraRelapses: Int = 0,
    ): ErrorBoss? {
        var lives = -1
        var relapses = extraRelapses.coerceAtLeast(0)
        var anchor: LocalDate? = null
        var gap = 1
        var lastError: LocalDate? = null
        for (h in hits.sortedWith(compareBy({ it.date }, { it.atMillis }))) {
            if (!h.correct) {
                when {
                    lives < 0 -> lives = MAX
                    lastError != null && h.date <= lastError -> Unit
                    lives == 0 -> { lives = MAX; relapses++ }
                    else -> { lives = minOf(MAX, lives + 1); relapses++ }
                }
                anchor = h.date
                lastError = h.date
                gap = 1
            } else if (lives > 0) {
                val a = anchor ?: continue
                if (a.daysUntil(h.date) >= gap) {
                    lives--
                    anchor = h.date
                    gap = gapAfterWin(lives)
                }
            }
        }
        if (lives < 0 || lastError == null) return null
        val due = if (lives == 0) null else anchor!!.plus(gap, DateTimeUnit.DAY)
        return ErrorBoss(key, source, subject, topic, lives, relapses, due, lastError)
    }

    /** Bosses das questões do jogo (cada resposta errada cria ou revive um). Questão que saiu das notas fica de fora. */
    fun fromAttempts(attempts: List<QuestionAttempt>, questions: Map<String, Question>): List<ErrorBoss> =
        attempts.groupBy { it.questionId }.mapNotNull { (id, list) ->
            val q = questions[id] ?: return@mapNotNull null
            fold(id, BossSource.QUESTAO, q.subject, q.topic, list.map { BossHit(it.date, it.atMillis, it.correct) })
        }

    /**
     * Bosses dos cards (CSV do Gran, autópsias e cartões do Obsidian): o erro de origem e depois cada revisão.
     * Erros a mais no CSV contam como recaídas. Card ligado a uma questão do jogo fica com o Boss da questão.
     */
    fun fromCards(cards: List<ErrorCard>, reviews: Map<String, List<BossHit>>, questionIds: Set<String>): List<ErrorBoss> =
        cards.filter { it.questionId.isEmpty() || it.questionId !in questionIds }.mapNotNull { c ->
            val origin = BossHit(c.firstWrongDate, 0L, false)
            fold(
                c.id, BossSource.CARD, c.discipline, c.subject.ifBlank { c.discipline },
                listOf(origin) + reviews[c.id].orEmpty(),
                extraRelapses = (c.wrongCount - 1).coerceAtLeast(0),
            )
        }

    /** Fila do Boss Rush: só os que vencem até hoje. REINCIDENTE primeiro, depois os atrasados (mais antigos antes), depois os de hoje. */
    fun rushQueue(bosses: List<ErrorBoss>, today: LocalDate, max: Int = RUSH_MAX): List<ErrorBoss> =
        bosses.filter { it.isDue(today) }
            .sortedWith(
                compareByDescending<ErrorBoss> { it.reincidente }
                    .thenByDescending { it.overdueDays(today) }
                    .thenByDescending { it.relapses }
                    .thenBy { it.key },
            )
            .take(max)

    /** Como o Boss fica depois de um encontro hoje (para a barra de vida animar na hora). */
    fun after(boss: ErrorBoss?, key: String, subject: String, topic: String, source: BossSource, today: LocalDate, correct: Boolean): ErrorBoss? {
        if (boss == null) return if (correct) null else ErrorBoss(key, source, subject, topic, MAX, 0, today.plus(1, DateTimeUnit.DAY), today)
        if (!correct) {
            val sameDay = boss.lastError >= today
            val lives = when {
                sameDay -> boss.lives
                boss.purified -> MAX
                else -> minOf(MAX, boss.lives + 1)
            }
            return boss.copy(lives = lives, relapses = boss.relapses + if (sameDay) 0 else 1, nextDue = today.plus(1, DateTimeUnit.DAY), lastError = today)
        }
        if (!boss.isDue(today)) return boss
        val lives = boss.lives - 1
        return boss.copy(lives = lives, nextDue = if (lives == 0) null else today.plus(gapAfterWin(lives), DateTimeUnit.DAY))
    }
}
