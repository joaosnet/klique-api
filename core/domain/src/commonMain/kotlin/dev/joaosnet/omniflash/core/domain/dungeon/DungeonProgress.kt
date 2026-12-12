package dev.joaosnet.omniflash.core.domain.dungeon

import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlin.math.roundToInt

/** Uma sala jogada na Dungeon, com o que a nota não guarda (aposta, pressa, riscos). Fica só neste aparelho. */
data class RoomLog(
    val date: LocalDate,
    val subject: String,
    val bet: Bet,
    /** null = pulou. */
    val correct: Boolean?,
    val hasty: Boolean,
    val struck: Int,
    val trap: Boolean,
    val trueFalse: Boolean,
    val perfectDefense: Boolean,
)

/** Escudo Diário: Anel 1 (Dia Blindado) e Anel 2 (Overdrive). */
data class DailyShield(
    val bossesDue: Int,
    val bossFights: Int,
    val timed: Int,
    val questions: Int,
    val campaignDone: Boolean,
) {
    val bossesOk: Boolean get() = bossesDue == 0 || bossFights >= DungeonProgress.SHIELD_BOSSES
    val timedOk: Boolean get() = timed >= DungeonProgress.SHIELD_TIMED
    val ring1: Boolean get() = bossesOk && timedOk
    val ring2: Boolean get() = questions >= DungeonProgress.OVERDRIVE_QUESTIONS || campaignDone
}

data class WeeklyVolume(val count: Int, val goal: Int, val weekStart: LocalDate) {
    val fraction: Float get() = if (goal <= 0) 0f else (count.toFloat() / goal).coerceIn(0f, 1f)
}

/** DOM, CAL e FRE de 0 a 100 (null = ainda sem dados na janela de 14 dias). */
data class Attributes(val dom: Int?, val cal: Int?, val fre: Int?)

data class DungeonHome(
    val shield: DailyShield,
    val weekly: WeeklyVolume,
    val attributes: Attributes,
    val bosses: List<ErrorBoss>,
) {
    val alive: Int get() = bosses.count { !it.purified }
    val purified: Int get() = bosses.count { it.purified }
    val reincidentes: Int get() = bosses.count { !it.purified && it.reincidente }
}

object DungeonProgress {
    const val SHIELD_BOSSES = 10
    const val SHIELD_TIMED = 20
    const val OVERDRIVE_QUESTIONS = 60
    const val WINDOW_DAYS = 14
    const val WEEKLY_DEFAULT = 400
    val WEEKLY_CHOICES = listOf(200, 400, 600)

    fun weekStart(day: LocalDate): LocalDate = day.minus(day.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    fun compute(
        today: LocalDate,
        attempts: List<QuestionAttempt>,
        rounds: List<RoundResult>,
        cardReviewDates: List<LocalDate>,
        runs: List<QuizRun>,
        rooms: List<RoomLog>,
        bosses: List<ErrorBoss>,
        weeklyGoal: Int,
        campaign: ExamCampaign?,
    ): DungeonHome {
        val todayAttempts = attempts.filter { it.date == today }
        val todayRounds = rounds.filter { it.date == today }
        val roundQs = todayRounds.sumOf { it.right + it.wrong + it.blank }

        // Luta de Boss hoje: resposta numa questão que já tinha sido errada antes, ou revisão de card.
        val firstWrong = HashMap<String, Long>()
        attempts.filter { !it.correct }.forEach { a ->
            val prev = firstWrong[a.questionId]
            if (prev == null || a.atMillis < prev) firstWrong[a.questionId] = a.atMillis
        }
        val fights = todayAttempts.count { a -> firstWrong[a.questionId]?.let { it < a.atMillis } == true } +
            cardReviewDates.count { it == today }

        val shield = DailyShield(
            bossesDue = bosses.count { it.isDue(today) },
            bossFights = fights,
            timed = roundQs + todayAttempts.count { it.mode == QuizMode.DUNGEON },
            questions = roundQs + todayAttempts.size,
            campaignDone = runs.any { it.date == today && it.mode == QuizMode.DUNGEON && ExamCampaign.ofStage(it.stage) != null },
        )

        val start = weekStart(today)
        val weekly = WeeklyVolume(
            count = attempts.count { it.date in start..today } + rounds.filter { it.date in start..today }.sumOf { it.right + it.wrong + it.blank },
            goal = weeklyGoal,
            weekStart = start,
        )

        val from = today.minus(WINDOW_DAYS - 1, DateTimeUnit.DAY)
        return DungeonHome(
            shield, weekly,
            Attributes(
                dom = domain(attempts.filter { it.date in from..today }, rounds.filter { it.date in from..today }, bosses, campaign),
                cal = calibration(rooms.filter { it.date in from..today }),
                fre = brake(rooms.filter { it.date in from..today }),
            ),
            bosses,
        )
    }

    /** DOM: 80% acerto ponderado (TI vale 2 na campanha TCE-GO) + 20% Bosses purificados. */
    fun domain(attempts: List<QuestionAttempt>, rounds: List<RoundResult>, bosses: List<ErrorBoss>, campaign: ExamCampaign?): Int? {
        fun weight(subject: String) = if (campaign == ExamCampaign.TCE_GO && ExamCampaigns.isTi(subject)) 2.0 else 1.0
        var total = 0.0
        var right = 0.0
        attempts.forEach { a -> val w = weight(a.subject); total += w; if (a.correct) right += w }
        rounds.forEach { r -> val w = weight(r.discipline); total += w * (r.right + r.wrong + r.blank); right += w * r.right }
        if (total <= 0.0) return null
        val acc = right / total
        val purifiedRate = if (bosses.isEmpty()) acc else bosses.count { it.purified }.toDouble() / bosses.size
        return pct(0.8 * acc + 0.2 * purifiedRate)
    }

    /** CAL: acerto nas apostas Certeza; no Certo/Errado entra a taxa de Defesa Perfeita (dúvida virou branco, não erro). */
    fun calibration(rooms: List<RoomLog>): Int? {
        val sure = rooms.filter { it.bet == Bet.CERTEZA && it.correct != null }
        val sureAcc = if (sure.isEmpty()) null else sure.count { it.correct == true }.toDouble() / sure.size
        val ce = rooms.filter { it.trueFalse }
        val defenses = ce.count { it.perfectDefense }
        val ceWrong = ce.count { it.correct == false }
        val defRate = if (defenses + ceWrong == 0) null else defenses.toDouble() / (defenses + ceWrong)
        return when {
            sureAcc != null && defRate != null -> pct(0.7 * sureAcc + 0.3 * defRate)
            sureAcc != null -> pct(sureAcc)
            defRate != null -> pct(defRate)
            else -> null
        }
    }

    /** FRE: questões sem Erro por Pressa; nos comandos-armadilha conta também o uso do riscar. */
    fun brake(rooms: List<RoomLog>): Int? {
        val answered = rooms.filter { it.correct != null }
        if (answered.isEmpty()) return null
        val calm = 1.0 - answered.count { it.hasty }.toDouble() / answered.size
        val traps = answered.filter { it.trap && !it.trueFalse }
        return if (traps.isEmpty()) pct(calm) else pct(0.7 * calm + 0.3 * traps.count { it.struck > 0 }.toDouble() / traps.size)
    }

    private fun pct(x: Double): Int = (x * 100).roundToInt().coerceIn(0, 100)
}
