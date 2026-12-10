package dev.joaosnet.omniflash.core.domain

import dev.joaosnet.omniflash.core.domain.game.Bosses
import dev.joaosnet.omniflash.core.domain.game.DisciplineProgress
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.GameInput
import dev.joaosnet.omniflash.core.domain.game.GameReview
import dev.joaosnet.omniflash.core.domain.game.GoalCheck
import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.game.Journeys
import dev.joaosnet.omniflash.core.domain.game.Medal
import dev.joaosnet.omniflash.core.domain.game.Medals
import dev.joaosnet.omniflash.core.domain.game.Rank
import dev.joaosnet.omniflash.core.domain.game.Ranks
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.game.SfxSynth
import dev.joaosnet.omniflash.core.domain.game.Titles
import dev.joaosnet.omniflash.core.domain.plan.DefaultPlan
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Dados fictícios.
class GameEngineTest {
    private val hoje = LocalDate(2026, 3, 10)
    private fun dia(n: Int) = LocalDate(2026, 3, 1).plus(n - 1, DateTimeUnit.DAY)

    private fun round(
        discipline: String, right: Int, wrong: Int, elapsed: Int = 100, at: Long = 1_000, profile: String = "ALEPA",
    ) = RoundResult("r$at", hoje, profile, discipline, right + wrong, right, wrong, 0, elapsed, at)

    @Test
    fun escudoSeguraUmDiaVazioDepoisDeSeteDias() {
        val dias = (1..7).map { dia(it) }.toSet() + dia(9)
        val s = GameEngine.streak(dias, dia(9))
        assertEquals(8, s.current)
        assertEquals(1, s.shieldsUsed)
        assertEquals(0, s.shields)

        val semEscudo = GameEngine.streak((1..6).map { dia(it) }.toSet() + dia(8), dia(8))
        assertEquals(1, semEscudo.current)
        assertEquals(6, semEscudo.best)
    }

    @Test
    fun hojeVazioNaoGastaEscudo() {
        val s = GameEngine.streak((1..7).map { dia(it) }.toSet(), dia(8))
        assertEquals(7, s.current)
        assertEquals(1, s.shields)
    }

    @Test
    fun comboDaBonusACadaCincoAcertosEZeraNoErro() {
        val reviews = (1..10).map { GameReview(hoje, it.toLong(), true, "Português") } +
            GameReview(hoje, 11, false, "Português")
        val g = GameEngine.compute(GameInput(hoje, reviews = reviews))
        assertEquals(0, g.combo.current)
        assertEquals(10, g.combo.bestToday)
        assertEquals(10 * 10 + 4 + 2 * GameEngine.XP_COMBO, g.player.xp)
    }

    @Test
    fun missoesCompletasAbremOBau() {
        val checks = DefaultPlan.minimo.map { GoalCheck(hoje, minimum = true, goal = it, done = true) }
        val g = GameEngine.compute(GameInput(hoje, checks = checks))
        assertTrue(g.missions.chestOpen)
        assertEquals(1, g.chestsOpened)
        assertEquals(DefaultPlan.minimo.size * 15 + GameEngine.XP_CHEST, g.player.xp)

        val metade = GameEngine.compute(GameInput(hoje, checks = checks.drop(1)))
        assertEquals(false, metade.missions.chestOpen)
        assertEquals(0, metade.chestsOpened)
    }

    @Test
    fun baúUsaAsMetasDaNotaQuandoExistem() {
        val plano = mapOf(hoje to listOf("Meta A", "Meta B"))
        val checks = listOf(GoalCheck(hoje, true, "Meta A", true), GoalCheck(hoje, true, "Meta B", true))
        val g = GameEngine.compute(GameInput(hoje, checks = checks, planMinimum = plano))
        assertEquals(2, g.missions.total)
        assertTrue(g.missions.chestOpen)
    }

    @Test
    fun simuladoRuimTiraXpSoDoHeroiDaMateria() {
        val reviews = (1..5).map { GameReview(hoje, it.toLong(), true, "Português") }
        val perdeu = round("Português", right = 10, wrong = 10, at = 100)
        val g = GameEngine.compute(GameInput(hoje, reviews = reviews, rounds = listOf(perdeu)))
        val heroi = g.heroes.single()
        // 50 das revisões + 40 das questões − 40 do chefão.
        assertEquals(50, heroi.xp)
        assertEquals(40, heroi.lostXp)
        assertEquals(1, heroi.bossesLost)
        // O nível geral não perde nada: 50 + 40 + combo de 5.
        assertEquals(90 + GameEngine.XP_COMBO, g.player.xp)
        assertEquals(false, g.battles.single().won)
    }

    @Test
    fun heroiNuncaFicaNegativoEChefaoVencidoDaBonus() {
        val perdeu = round("Direito Penal", right = 5, wrong = 15, at = 1)
        assertEquals(0, GameEngine.compute(GameInput(hoje, rounds = listOf(perdeu))).heroes.single().xp)

        val venceu = round("Direito Penal", right = 16, wrong = 4, at = 2)
        val g = GameEngine.compute(GameInput(hoje, rounds = listOf(venceu)))
        assertEquals(40 + GameEngine.XP_BOSS, g.heroes.single().xp)
        assertEquals(40 + GameEngine.XP_BOSS, g.player.xp)
        assertTrue(g.achievements.first { it.name == "Caçador de chefões" }.unlocked)
    }

    @Test
    fun rodadaCurtaNaoEChefao() {
        assertEquals(false, Bosses.isBoss(round("RLM", right = 2, wrong = 8)))
        assertEquals(0, GameEngine.compute(GameInput(hoje, rounds = listOf(round("RLM", 2, 8)))).heroes.single().lostXp)
    }

    @Test
    fun heroisPorMateriaComNomesOriginais() {
        assertEquals("Bardo das Letras", Heroes.classFor("Língua Portuguesa").name)
        assertEquals("Paladino do Erário", Heroes.classFor("Direito Administrativo").name)
        assertEquals("Arquiteto da Gestão", Heroes.classFor("Administração Pública").name)
        assertEquals("Sentinela do Fisco", Heroes.classFor("Legislação Tributária").name)
        assertEquals("Escriba das Leis", Heroes.classFor("Lei 8.112/90").name)
        assertEquals("Arcanista dos Números", Heroes.classFor("Aritmética").name)
        assertEquals(Heroes.DEFAULT_CLASS, Heroes.classFor("Assunto Novo"))
        val reviews = listOf(
            GameReview(hoje, 1, true, "Língua Portuguesa"),
            GameReview(hoje, 2, true, "lingua  portuguesa"),
        )
        assertEquals(1, Heroes.build(reviews, emptyList()).size)
    }

    @Test
    fun titulosPatentesMedalhasEJornada() {
        assertEquals("Candidato", Titles.forLevel(1))
        assertEquals("Concurseiro", Titles.forLevel(5))
        assertEquals("Classificado", Titles.forLevel(12))
        assertEquals("Empossado", Titles.forLevel(60))
        assertEquals(10 to "Classificado", Titles.next(7))

        assertEquals(Rank.DIAMANTE, Ranks.forProgress(DisciplineProgress("X", 10, 8, 0)))
        assertEquals(Rank.PRATA, Ranks.forProgress(DisciplineProgress("X", 10, 3, 0)))
        assertEquals(Rank.BRONZE, Ranks.forProgress(DisciplineProgress("X", 0, 0, 0)))

        // ALEPA: 216 s por questão.
        assertEquals(Medal.OURO, Medals.forRound(round("X", 9, 1, elapsed = 2000)))
        assertEquals(Medal.PRATA, Medals.forRound(round("X", 7, 3, elapsed = 2300)))
        assertEquals(Medal.BRONZE, Medals.forRound(round("X", 3, 7, elapsed = 2000)))

        val j = Journeys.of(hoje.plus(10, DateTimeUnit.DAY), hoje.plus(-10, DateTimeUnit.DAY), hoje)!!
        assertEquals(10, j.daysLeft)
        assertEquals(0.5f, j.fraction)
        assertNull(Journeys.of(null, null, hoje))
    }

    @Test
    fun somCurtoEDentroDoVolume() {
        Sfx.entries.forEach { s ->
            val pcm = SfxSynth.pcm(s)
            assertTrue(pcm.size in 1..SfxSynth.SAMPLE_RATE)
            assertTrue(pcm.all { it in -12_000..12_000 })
        }
    }
}
