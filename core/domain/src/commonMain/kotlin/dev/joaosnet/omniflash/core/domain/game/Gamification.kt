package dev.joaosnet.omniflash.core.domain.game

import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

data class ReviewEvent(val date: LocalDate, val correct: Boolean)

data class PlayerStats(
    val xp: Int,
    val level: Int,
    val xpInLevel: Int,
    val xpPerLevel: Int,
    val streakDays: Int,
    val reviewsToday: Int,
    /** Escudos 🛡️ guardados: cada um cobre um dia sem estudo sem quebrar a sequência. */
    val shields: Int = 0,
) {
    val title: String get() = Titles.forLevel(level)
}

/** Títulos do nível geral, da carreira do concurseiro. */
object Titles {
    private val ladder = listOf(
        50 to "Empossado",
        35 to "Nomeado",
        20 to "Aprovado",
        10 to "Classificado",
        5 to "Concurseiro",
        1 to "Candidato",
    )

    fun forLevel(level: Int): String = ladder.first { level >= it.first }.second

    /** Próximo título e o nível em que ele chega (nulo no topo). */
    fun next(level: Int): Pair<Int, String>? = ladder.reversed().firstOrNull { it.first > level }
}

data class DisciplineProgress(
    val discipline: String,
    val total: Int,
    /** Cards já lembrados pelo menos 2 vezes seguidas. */
    val mastered: Int,
    val due: Int,
) {
    val fraction: Float get() = if (total == 0) 0f else mastered.toFloat() / total
}

/** XP, nível e sequência de dias: pequenas vitórias para começar nos dias de pouca energia. */
object Gamification {
    const val XP_RIGHT = 10
    /** Errar e revisar também conta: o que vale é aparecer. */
    const val XP_WRONG = 4
    const val XP_PER_LEVEL = 100

    /** Cada meta do plano marcada. */
    const val XP_GOAL = 15
    /** Cada questão respondida numa rodada cronometrada. */
    const val XP_ROUND_QUESTION = 2

    fun xpFor(correct: Boolean) = if (correct) XP_RIGHT else XP_WRONG

    /**
     * @param extraXp XP de metas e rodadas.
     * @param extraDays dias com estudo fora da revisão (meta marcada, rodada feita): contam para a sequência.
     */
    fun stats(
        events: List<ReviewEvent>,
        today: LocalDate,
        extraXp: Int = 0,
        extraDays: Set<LocalDate> = emptySet(),
    ): PlayerStats {
        val xp = events.sumOf { xpFor(it.correct) } + extraXp
        return PlayerStats(
            xp = xp,
            level = 1 + xp / XP_PER_LEVEL,
            xpInLevel = xp % XP_PER_LEVEL,
            xpPerLevel = XP_PER_LEVEL,
            streakDays = streak(events.map { it.date }.toSet() + extraDays, today),
            reviewsToday = events.count { it.date == today },
        )
    }

    /** Dias seguidos com estudo. Se hoje ainda não teve, a sequência de ontem continua valendo. */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minus(1, DateTimeUnit.DAY)
        var count = 0
        while (day in days) {
            count++
            day = day.minus(1, DateTimeUnit.DAY)
        }
        return count
    }

    fun progressByDiscipline(cards: List<ErrorCard>, today: LocalDate): List<DisciplineProgress> =
        cards.groupBy { it.discipline }.map { (discipline, list) ->
            DisciplineProgress(
                discipline = discipline,
                total = list.size,
                mastered = list.count { it.srs.repetitions >= 2 },
                due = list.count { it.isDue(today) },
            )
        }.sortedByDescending { it.total }
}
