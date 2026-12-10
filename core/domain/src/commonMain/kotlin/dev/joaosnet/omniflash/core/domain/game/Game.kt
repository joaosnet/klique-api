package dev.joaosnet.omniflash.core.domain.game

import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.plan.DefaultPlan
import dev.joaosnet.omniflash.core.domain.questoes.ExamProfiles
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Uma revisão com a matéria do card (para dar XP ao herói da matéria). */
data class GameReview(val date: LocalDate, val atMillis: Long, val correct: Boolean, val discipline: String)

/** Meta do plano marcada (ou desmarcada). */
data class GoalCheck(val date: LocalDate, val minimum: Boolean, val goal: String, val done: Boolean)

/** Tudo o que o jogo precisa saber. Montado pelo banco; aqui só há regras. */
data class GameInput(
    val today: LocalDate,
    val reviews: List<GameReview> = emptyList(),
    val rounds: List<RoundResult> = emptyList(),
    val checks: List<GoalCheck> = emptyList(),
    /** Metas mínimas de cada dia da nota do Mentor. Dias sem nota usam o plano padrão. */
    val planMinimum: Map<LocalDate, List<String>> = emptyMap(),
    val cards: List<ErrorCard> = emptyList(),
    /** Data da prova, definida pelo João no app. Nula = jornada ainda sem destino. */
    val examDate: LocalDate? = null,
    /** Respostas nas questões do jogo (campanha, chefão, sobrevivência, revisão), com a matéria. */
    val answers: List<GameReview> = emptyList(),
    /** Partidas terminadas do jogo de questões. */
    val quizRuns: List<QuizRun> = emptyList(),
)

/** Missões do dia = metas do plano mínimo. Todas feitas abrem o baú. */
data class Missions(val done: Int, val total: Int) {
    val chestOpen: Boolean get() = total > 0 && done >= total
}

data class Combo(val current: Int, val bestToday: Int)

data class StreakInfo(val current: Int, val shields: Int, val shieldsUsed: Int, val best: Int)

data class GameState(
    val player: PlayerStats,
    val missions: Missions,
    val combo: Combo,
    val heroes: List<Hero>,
    val ranks: List<SubjectRank>,
    val battles: List<BossBattle>,
    val medals: Map<Medal, Int>,
    val achievements: List<Achievement>,
    val journey: Journey?,
    val chestsOpened: Int,
) {
    companion object {
        fun empty(today: LocalDate) = GameEngine.compute(GameInput(today))
    }
}

/** As regras do jogo. Tudo é recalculado a partir do histórico: nada de pontos "soltos" para sincronizar. */
object GameEngine {
    /** Baú do dia: todas as missões (metas mínimas) feitas. */
    const val XP_CHEST = 30
    /** A cada 5 acertos seguidos no mesmo dia. */
    const val COMBO_STEP = 5
    const val XP_COMBO = 10
    /** Chefão derrotado (rodada de 20+ questões com 60%+ de acerto). */
    const val XP_BOSS = 50
    /** Um escudo a cada 7 dias seguidos de estudo; guarda no máximo 2. */
    const val SHIELD_EVERY = 7
    const val MAX_SHIELDS = 2
    /** Cada estrela da melhor partida de cada fase (repetir a fase não soma de novo). */
    const val XP_STAR = 10

    fun compute(input: GameInput): GameState {
        val today = input.today
        val done = input.checks.filter { it.done }
        val doneMinimum = done.filter { it.minimum }.groupBy({ it.date }, { it.goal }).mapValues { it.value.toSet() }

        fun required(day: LocalDate) = input.planMinimum[day]?.takeIf { it.isNotEmpty() } ?: DefaultPlan.minimo
        val chestDays = doneMinimum.filter { (day, goals) -> goals.containsAll(required(day)) }.keys

        val combos = combos(input.reviews + input.answers, today)
        val quiz = QuizFacts.of(input.quizRuns)
        val battles = input.rounds.filter { Bosses.isBoss(it) }.sortedByDescending { it.updatedAtMillis }.map {
            BossBattle(it, Bosses.forRound(it), Bosses.won(it), Medals.forRound(it))
        }
        val bossesWon = battles.count { it.won }

        val xp = input.reviews.sumOf { Gamification.xpFor(it.correct) } +
            done.size * Gamification.XP_GOAL +
            input.rounds.sumOf { it.answered } * Gamification.XP_ROUND_QUESTION +
            chestDays.size * XP_CHEST +
            combos.bonusXp +
            bossesWon * XP_BOSS +
            input.answers.sumOf { Gamification.xpFor(it.correct) } +
            quiz.bestStars.values.sum() * XP_STAR +
            quiz.worldBossesWon.size * XP_BOSS

        val studyDays = input.reviews.mapTo(HashSet()) { it.date } + done.map { it.date } + input.rounds.map { it.date } +
            input.answers.map { it.date }
        val streak = streak(studyDays, today)
        val level = 1 + xp / Gamification.XP_PER_LEVEL
        val player = PlayerStats(
            xp = xp,
            level = level,
            xpInLevel = xp % Gamification.XP_PER_LEVEL,
            xpPerLevel = Gamification.XP_PER_LEVEL,
            streakDays = streak.current,
            reviewsToday = input.reviews.count { it.date == today },
            shields = streak.shields,
        )

        val todayRequired = required(today)
        val missions = Missions(todayRequired.count { it in doneMinimum[today].orEmpty() }, todayRequired.size)
        val heroes = Heroes.build(input.reviews + input.answers, input.rounds, quiz.worldBossesWon)
        val ranks = Gamification.progressByDiscipline(input.cards, today).map { SubjectRank(it, Ranks.forProgress(it)) }
        val medals = input.rounds.mapNotNull { Medals.forRound(it) }.groupingBy { it }.eachCount()
        val journey = Journeys.of(input.examDate, studyDays.minOrNull(), today)

        val achievements = Achievements.evaluate(
            Achievements.Facts(
                reviews = input.reviews.size,
                bestCombo = combos.bestEver,
                bestStreak = streak.best,
                shieldsUsed = streak.shieldsUsed,
                chests = chestDays.size,
                bossesWon = bossesWon,
                goldMedals = medals[Medal.OURO] ?: 0,
                bestHeroLevel = heroes.maxOfOrNull { it.level } ?: 0,
                diamondRanks = ranks.count { it.rank == Rank.DIAMANTE && it.progress.total >= Ranks.MIN_CARDS_FOR_DIAMOND },
                longestRound = input.rounds.maxOfOrNull { it.answered } ?: 0,
                answers = input.answers.size,
                phasesCleared = quiz.bestStars.count { it.value > 0 },
                perfectPhases = quiz.bestStars.count { it.value == 3 },
                worldBosses = quiz.worldBossesWon.size,
                survivalBest = quiz.survivalBest,
            ),
        )

        return GameState(
            player = player,
            missions = missions,
            combo = Combo(combos.currentToday, combos.bestToday),
            heroes = heroes,
            ranks = ranks,
            battles = battles,
            medals = medals,
            achievements = achievements,
            journey = journey,
            chestsOpened = chestDays.size,
        )
    }

    /** Resumo das partidas do jogo de questões que valem XP. */
    internal data class QuizFacts(
        val bestStars: Map<String, Int>,
        /** Mundo → momento da primeira vitória contra o chefão. */
        val worldBossesWon: Map<String, Long>,
        val survivalBest: Int,
    ) {
        companion object {
            fun of(runs: List<QuizRun>): QuizFacts {
                val stars = HashMap<String, Int>()
                val bosses = HashMap<String, Long>()
                runs.forEach { r ->
                    when (r.mode) {
                        QuizMode.FASE -> {
                            val s = Campaigns.stars(r.correct, r.total)
                            if (s > (stars[r.stage] ?: 0)) stars[r.stage] = s
                        }
                        QuizMode.CHEFE -> if (r.bossWon) {
                            if (r.atMillis < (bosses[r.stage] ?: Long.MAX_VALUE)) bosses[r.stage] = r.atMillis
                        }
                        else -> Unit
                    }
                }
                val survival = runs.filter { it.mode == QuizMode.SOBREVIVENCIA }.maxOfOrNull { it.correct } ?: 0
                return QuizFacts(stars, bosses, survival)
            }
        }
    }

    internal data class ComboStats(val bonusXp: Int, val currentToday: Int, val bestToday: Int, val bestEver: Int)

    /** Acertos seguidos dentro de cada dia (um erro zera). */
    internal fun combos(reviews: List<GameReview>, today: LocalDate): ComboStats {
        var bonus = 0
        var currentToday = 0
        var bestToday = 0
        var bestEver = 0
        reviews.groupBy { it.date }.forEach { (day, list) ->
            var run = 0
            var best = 0
            list.sortedBy { it.atMillis }.forEach { r ->
                if (r.correct) {
                    run++
                    if (run % COMBO_STEP == 0) bonus += XP_COMBO
                } else {
                    run = 0
                }
                if (run > best) best = run
            }
            if (best > bestEver) bestEver = best
            if (day == today) {
                currentToday = run
                bestToday = best
            }
        }
        return ComboStats(bonus, currentToday, bestToday, bestEver)
    }

    /**
     * Sequência de dias com escudos: a cada 7 dias de estudo ganha um escudo (máx. 2);
     * um dia vazio gasta um escudo em vez de zerar. Hoje ainda vazio não quebra nada.
     */
    fun streak(days: Set<LocalDate>, today: LocalDate): StreakInfo {
        val first = days.minOrNull() ?: return StreakInfo(0, 0, 0, 0)
        var day = first
        var run = 0
        var best = 0
        var shields = 0
        var used = 0
        var towardShield = 0
        while (day <= today) {
            when {
                day in days -> {
                    run++
                    towardShield++
                    if (towardShield == SHIELD_EVERY) {
                        towardShield = 0
                        if (shields < MAX_SHIELDS) shields++
                    }
                }
                day == today -> Unit
                shields > 0 -> {
                    shields--
                    used++
                }
                else -> {
                    run = 0
                    towardShield = 0
                }
            }
            if (run > best) best = run
            day = day.plus(1, DateTimeUnit.DAY)
        }
        return StreakInfo(run, shields, used, best)
    }
}

// ---------- Heróis por matéria ----------

data class HeroClass(val emoji: String, val name: String)

data class Hero(
    val discipline: String,
    val heroClass: HeroClass,
    val xp: Int,
    /** XP perdido em simulados ruins. */
    val lostXp: Int,
    val bossesWon: Int,
    val bossesLost: Int,
) {
    val level: Int get() = 1 + xp / Heroes.XP_PER_LEVEL
    val xpInLevel: Int get() = xp % Heroes.XP_PER_LEVEL
    val abilities: List<String> get() = Heroes.abilities(level)
    val nextAbility: Pair<Int, String>? get() = Heroes.nextAbility(level)
}

/**
 * Cada matéria vira um herói original que sobe de nível com os acertos dela.
 * Simulado ruim (chefão que venceu) tira XP só do herói da matéria; o nível geral nunca cai.
 */
object Heroes {
    const val XP_PER_LEVEL = 150
    const val XP_LOST_BOSS = 40

    private val classes: List<Pair<List<String>, HeroClass>> = listOf(
        listOf("portugu", "redacao", "interpretacao", "gramatica") to HeroClass("📜", "Bardo das Letras"),
        listOf("matemat", "raciocinio", "rlm", "estatist", "logica", "aritmet") to HeroClass("🔮", "Arcanista dos Números"),
        listOf("constitucional") to HeroClass("🛡️", "Guardião da Carta"),
        listOf("direito administrativo", "administrativo") to HeroClass("⚖️", "Paladino do Erário"),
        listOf("administracao", "gestao") to HeroClass("🏰", "Arquiteto da Gestão"),
        listOf("penal") to HeroClass("🗡️", "Caçador de Delitos"),
        listOf("civil") to HeroClass("📘", "Mestre dos Contratos"),
        listOf("tribut", "fiscal") to HeroClass("🏛️", "Sentinela do Fisco"),
        listOf("contab", "auditoria", "custos") to HeroClass("🧮", "Alquimista do Balanço"),
        listOf("econom", "financ") to HeroClass("📈", "Oráculo do Mercado"),
        listOf("informatica", " ti ", "tecnologia", "dados", "computa", "programacao", "redes", "seguranca da informacao") to HeroClass("💻", "Ciber-Ronin"),
        listOf("ingles", "espanhol") to HeroClass("🌍", "Viajante Poliglota"),
        listOf("etica") to HeroClass("🕊️", "Monge da Ética"),
        listOf("legisla", "regimento", "estatuto", "lei ") to HeroClass("📚", "Escriba das Leis"),
        listOf("atualidade", "historia", "geografia", "conhecimentos gerais", "realidade") to HeroClass("🗺️", "Cronista do Mundo"),
    )
    val DEFAULT_CLASS = HeroClass("⚔️", "Aventureiro")

    private val abilityLevels = listOf(
        2 to "Golpe Rápido",
        3 to "Foco Total",
        5 to "Escudo da Regra",
        7 to "Olho de Águia",
        10 to "Forma Lendária",
    )

    fun classFor(discipline: String): HeroClass {
        val k = " ${key(discipline)} "
        return classes.firstOrNull { (words, _) -> words.any { it in k } }?.second ?: DEFAULT_CLASS
    }

    fun abilities(level: Int): List<String> = abilityLevels.filter { level >= it.first }.map { it.second }
    fun nextAbility(level: Int): Pair<Int, String>? = abilityLevels.firstOrNull { it.first > level }

    /** Chave da matéria sem acento, caixa ou espaço extra ("Língua  Portuguesa" = "lingua portuguesa"). */
    fun key(discipline: String): String =
        discipline.trim().lowercase().map { accents[it] ?: it }.joinToString("").split(Regex("\\s+")).joinToString(" ")

    private val accents: Map<Char, Char> = buildMap {
        "áàâãä".forEach { put(it, 'a') }
        "éèêë".forEach { put(it, 'e') }
        "íìîï".forEach { put(it, 'i') }
        "óòôõö".forEach { put(it, 'o') }
        "úùûü".forEach { put(it, 'u') }
        put('ç', 'c')
    }

    private class Ev(val at: Long, val gain: Int, val won: Boolean = false, val lost: Boolean = false)

    /** [worldBosses]: mundo da campanha (chave da matéria) → quando venceu o chefão. */
    fun build(reviews: List<GameReview>, rounds: List<RoundResult>, worldBosses: Map<String, Long> = emptyMap()): List<Hero> {
        val names = HashMap<String, MutableMap<String, Int>>()
        val events = HashMap<String, MutableList<Ev>>()
        fun add(discipline: String, ev: Ev) {
            if (discipline.isBlank()) return
            val k = key(discipline)
            names.getOrPut(k) { HashMap() }.let { it[discipline.trim()] = (it[discipline.trim()] ?: 0) + 1 }
            events.getOrPut(k) { mutableListOf() } += ev
        }
        reviews.forEach { add(it.discipline, Ev(it.atMillis, Gamification.xpFor(it.correct))) }
        rounds.forEach { r ->
            val boss = Bosses.isBoss(r)
            val won = boss && Bosses.won(r)
            val gain = r.answered * Gamification.XP_ROUND_QUESTION + if (won) GameEngine.XP_BOSS else 0
            add(r.discipline, Ev(r.updatedAtMillis, gain, won = won, lost = boss && !won))
        }
        worldBosses.forEach { (world, at) ->
            if (world in events) add(names.getValue(world).maxByOrNull { it.value }!!.key, Ev(at, GameEngine.XP_BOSS, won = true))
        }
        return events.map { (k, list) ->
            var xp = 0
            var lost = 0
            // Em ordem de tempo; a perda nunca deixa o herói abaixo de zero.
            list.sortedBy { it.at }.forEach { e ->
                xp += e.gain
                if (e.lost) {
                    val penalty = minOf(XP_LOST_BOSS, xp)
                    xp -= penalty
                    lost += penalty
                }
            }
            val name = names.getValue(k).maxByOrNull { it.value }!!.key
            Hero(name, classFor(name), xp, lost, list.count { it.won }, list.count { it.lost })
        }.sortedByDescending { it.xp }
    }
}

// ---------- Chefões (simulados) e medalhas ----------

data class Boss(val emoji: String, val name: String)

data class BossBattle(val round: RoundResult, val boss: Boss, val won: Boolean, val medal: Medal?)

object Bosses {
    const val MIN_QUESTIONS = 20
    const val WIN_ACCURACY = 0.6f

    private val all = listOf(
        Boss("🗿", "Golem da Pegadinha"),
        Boss("🐉", "Dragão do Gabarito"),
        Boss("🦂", "Escorpião da Exceção"),
        Boss("🐙", "Polvo dos Prazos"),
        Boss("🦉", "Esfinge do Enunciado"),
        Boss("👹", "Titã da Lei Seca"),
    )

    fun seed(profileName: String, discipline: String, planned: Int) = "$profileName|${Heroes.key(discipline)}|$planned"
    fun forSeed(seed: String): Boss = all[(seed.hashCode() and Int.MAX_VALUE) % all.size]
    fun forRound(r: RoundResult): Boss = forSeed(seed(r.profileName, r.discipline, r.planned))

    /** Rodada de 20+ questões respondidas é uma luta de chefão. */
    fun isBoss(r: RoundResult) = r.answered >= MIN_QUESTIONS
    fun won(r: RoundResult) = r.accuracy >= WIN_ACCURACY
}

enum class Medal(val emoji: String, val label: String) {
    OURO("🥇", "Ouro"),
    PRATA("🥈", "Prata"),
    BRONZE("🥉", "Bronze"),
}

/** Medalha de rodada cronometrada pelo ritmo (tempo da prova) e pelo acerto. */
object Medals {
    fun forRound(r: RoundResult): Medal? {
        if (r.answered == 0) return null
        val budget = ExamProfiles.byName(r.profileName).secondsPerQuestion * r.answered
        val pace = r.elapsedSeconds / budget
        return when {
            pace <= 1.0 && r.accuracy >= 0.8f -> Medal.OURO
            pace <= 1.1 && r.accuracy >= 0.6f -> Medal.PRATA
            else -> Medal.BRONZE
        }
    }
}

// ---------- Patentes por matéria ----------

enum class Rank(val emoji: String, val label: String, val minFraction: Float) {
    BRONZE("🟤", "Bronze", 0f),
    PRATA("⚪", "Prata", 0.25f),
    OURO("🟡", "Ouro", 0.5f),
    DIAMANTE("💎", "Diamante", 0.8f),
}

data class SubjectRank(val progress: DisciplineProgress, val rank: Rank) {
    val next: Rank? get() = Rank.entries.getOrNull(rank.ordinal + 1)
}

object Ranks {
    const val MIN_CARDS_FOR_DIAMOND = 5
    fun forProgress(p: DisciplineProgress): Rank = Rank.entries.last { p.fraction >= it.minFraction }
}

// ---------- Jornada até a prova ----------

data class Journey(val examDate: LocalDate, val start: LocalDate, val daysLeft: Int, val fraction: Float) {
    val stage: String
        get() = when {
            daysLeft < 0 -> "Prova feita 🏁"
            daysLeft == 0 -> "Dia da prova! 🏆"
            fraction < 0.25f -> "Partida 🏕️"
            fraction < 0.5f -> "Estrada 🛤️"
            fraction < 0.75f -> "Montanha ⛰️"
            else -> "Reta final 🏁"
        }
}

object Journeys {
    fun of(examDate: LocalDate?, firstStudyDay: LocalDate?, today: LocalDate): Journey? {
        examDate ?: return null
        val start = minOf(firstStudyDay ?: today, today)
        val total = start.daysUntil(examDate)
        val walked = start.daysUntil(today)
        val fraction = if (total <= 0) 1f else (walked.toFloat() / total).coerceIn(0f, 1f)
        return Journey(examDate, start, today.daysUntil(examDate), fraction)
    }
}

// ---------- Conquistas ----------

data class Achievement(val emoji: String, val name: String, val description: String, val unlocked: Boolean)

object Achievements {
    data class Facts(
        val reviews: Int,
        val bestCombo: Int,
        val bestStreak: Int,
        val shieldsUsed: Int,
        val chests: Int,
        val bossesWon: Int,
        val goldMedals: Int,
        val bestHeroLevel: Int,
        val diamondRanks: Int,
        val longestRound: Int,
        val answers: Int = 0,
        val phasesCleared: Int = 0,
        val perfectPhases: Int = 0,
        val worldBosses: Int = 0,
        val survivalBest: Int = 0,
    )

    fun evaluate(f: Facts): List<Achievement> = listOf(
        Achievement("👣", "Primeiro passo", "Fazer a primeira revisão", f.reviews >= 1),
        Achievement("🃏", "Cem revisões", "Revisar 100 cards", f.reviews >= 100),
        Achievement("🏔️", "Mil revisões", "Revisar 1.000 cards", f.reviews >= 1000),
        Achievement("⚡", "Combo 10", "Acertar 10 seguidas no mesmo dia", f.bestCombo >= 10),
        Achievement("🔥", "Semana de fogo", "Estudar 7 dias seguidos", f.bestStreak >= 7),
        Achievement("🌋", "Mês de ferro", "Estudar 30 dias seguidos", f.bestStreak >= 30),
        Achievement("🛡️", "Salvo pelo escudo", "Um escudo segurou a sequência", f.shieldsUsed >= 1),
        Achievement("🎁", "Baú aberto", "Cumprir todas as missões de um dia", f.chests >= 1),
        Achievement("🗝️", "Colecionador", "Abrir 10 baús", f.chests >= 10),
        Achievement("⚔️", "Caçador de chefões", "Vencer um simulado de 20+ questões", f.bossesWon >= 1),
        Achievement("👑", "Lenda dos simulados", "Vencer 10 chefões", f.bossesWon >= 10),
        Achievement("🥇", "Ouro no relógio", "Medalha de ouro numa rodada", f.goldMedals >= 1),
        Achievement("🦸", "Herói nível 5", "Levar um herói ao nível 5", f.bestHeroLevel >= 5),
        Achievement("💎", "Diamante", "Dominar 80% dos cards de uma matéria", f.diamondRanks >= 1),
        Achievement("🏃", "Maratona", "Fazer uma rodada de 50+ questões", f.longestRound >= 50),
        Achievement("🗺️", "Primeira fase", "Passar uma fase da campanha", f.phasesCleared >= 1),
        Achievement("⭐", "Três estrelas", "Gabaritar uma fase da campanha", f.perfectPhases >= 1),
        Achievement("🏰", "Senhor do mundo", "Vencer o chefão de um mundo", f.worldBosses >= 1),
        Achievement("❤️", "Sobrevivente", "Fazer 15 pontos na sobrevivência", f.survivalBest >= 15),
        Achievement("🎯", "Cem questões", "Responder 100 questões no jogo", f.answers >= 100),
    )
}
