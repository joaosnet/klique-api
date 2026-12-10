package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.ReviewEvent
import dev.joaosnet.omniflash.core.domain.questoes.ExamProfiles
import dev.joaosnet.omniflash.core.domain.questoes.PaceStatus
import dev.joaosnet.omniflash.core.domain.questoes.RoundPlan
import dev.joaosnet.omniflash.core.domain.questoes.formatClock
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ExamPaceAndGamificationTest {
    @Test
    fun alepaDaTresVirgulaSeisMinutosPorQuestao() {
        assertEquals(216.0, ExamProfiles.ALEPA.secondsPerQuestion)
        assertEquals(10_800, RoundPlan(ExamProfiles.ALEPA, 50).budgetSeconds)
        assertEquals(2_160, RoundPlan(ExamProfiles.ALEPA, 10).budgetSeconds)
    }

    @Test
    fun ritmoDaRodada() {
        val plan = RoundPlan(ExamProfiles.ALEPA, 10)
        assertEquals(PaceStatus.ADIANTADO, plan.status(elapsedSeconds = 300, answered = 2))
        assertEquals(PaceStatus.NO_RITMO, plan.status(elapsedSeconds = 432, answered = 2))
        assertEquals(PaceStatus.ATRASADO, plan.status(elapsedSeconds = 600, answered = 2))
        assertEquals(PaceStatus.ATRASADO, plan.status(elapsedSeconds = 300, answered = 0))
    }

    @Test
    fun formataRelogio() {
        assertEquals("03:36", formatClock(216))
        assertEquals("3:00:00", formatClock(10_800))
    }

    @Test
    fun xpNivelESequencia() {
        val today = LocalDate(2026, 1, 10)
        val events = listOf(
            ReviewEvent(LocalDate(2026, 1, 7), true),
            ReviewEvent(LocalDate(2026, 1, 8), true),
            ReviewEvent(LocalDate(2026, 1, 9), false),
        ) + List(9) { ReviewEvent(LocalDate(2026, 1, 9), true) }
        val stats = Gamification.stats(events, today)
        assertEquals(10 + 10 + 4 + 90, stats.xp)
        assertEquals(2, stats.level)
        assertEquals(14, stats.xpInLevel)
        assertEquals(3, stats.streakDays) // hoje ainda não estudou: a sequência de ontem continua
        assertEquals(0, stats.reviewsToday)
        assertEquals(0, Gamification.streak(setOf(LocalDate(2026, 1, 5)), today))
    }
}
