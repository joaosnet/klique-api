package dev.joaosnet.omniflash.core.domain.dungeon

import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import kotlin.math.roundToInt
import kotlin.random.Random

/** Aposta de confiança antes de confirmar a resposta. */
enum class Bet(val label: String, val emoji: String) {
    PULAR("Pular", "🛡️"),
    PROVAVEL("Provável", "🤔"),
    CERTEZA("Certeza", "🎯"),
}

/** Causa do erro na autópsia de 1 toque. */
enum class Cause(val label: String) {
    LACUNA("Lacuna"),
    PRESSA("Pressa"),
    PEGADINHA("Pegadinha"),
}

/**
 * Detector de comando-armadilha ("EXCETO", "INCORRETA", "NÃO É"…), sem caixa nem acento.
 * As posições devolvidas valem no texto original (a normalização troca letra por letra).
 */
object Traps {
    private val pattern = Regex(
        "\\b(EXCETO|INCORRET(A|O|AS|OS)|NAO\\s+SE\\s+PODE|NAO\\s+E|NAO\\s+ESTA(O|M)?|ERRAD(A|O|AS|OS)|FALS(A|O|AS|OS)|SALVO|MENOS)\\b",
    )

    private val accents: Map<Char, Char> = buildMap {
        "áàâãä".forEach { put(it, 'a') }
        "éèêë".forEach { put(it, 'e') }
        "íìîï".forEach { put(it, 'i') }
        "óòôõö".forEach { put(it, 'o') }
        "úùûü".forEach { put(it, 'u') }
        put('ç', 'c')
    }

    /** Mesmo tamanho do original: sem acento e em maiúsculas. */
    fun normalize(text: String): String = buildString(text.length) {
        text.forEach { c -> append((accents[c.lowercaseChar()] ?: c).uppercaseChar()) }
    }

    fun find(text: String): List<IntRange> = pattern.findAll(normalize(text)).map { it.range }.toList()

    fun has(text: String): Boolean = pattern.containsMatchIn(normalize(text))
}

/** Freio Tático: travas de leitura e piso de tempo saudável. */
object Brake {
    const val TRAP_LOCK_PT = 20
    const val TRAP_LOCK_OTHER = 12
    const val READ_LOCK_DEFAULT = 15
    const val READ_LOCK_MIN = 10
    const val HASTE_FLOOR_PT = 45
    const val HASTE_FLOOR_OTHER = 25

    fun isPortuguese(subject: String): Boolean = Heroes.key(subject).let { "portugu" in it || "interpretacao" in it }

    /** Segundos até liberar Provável/Certeza. Pular nunca trava. */
    fun lockSeconds(subject: String, trap: Boolean, readLock: Int = READ_LOCK_DEFAULT): Int {
        val pt = isPortuguese(subject)
        return when {
            trap -> if (pt) TRAP_LOCK_PT else TRAP_LOCK_OTHER
            pt -> readLock.coerceAtLeast(READ_LOCK_MIN)
            else -> 0
        }
    }

    /** Responder antes disso e errar é "Erro por Pressa". */
    fun hasteFloor(subject: String): Int = if (isPortuguese(subject)) HASTE_FLOOR_PT else HASTE_FLOOR_OTHER
}

/** Uma sala resolvida: o que o jogador fez. */
data class Room(
    val subject: String,
    val bet: Bet,
    /** null quando pulou. */
    val correct: Boolean?,
    val elapsedSeconds: Int,
    /** Alternativas riscadas antes de responder. */
    val struck: Int,
    val optionCount: Int,
    /** Campanha: TI na FCC (TCE-GO) dói 2x. */
    val damageFactor: Double = 1.0,
    /** Buff Despertar: +25% de pontos. */
    val pointsFactor: Double = 1.0,
) {
    /** Certo/Errado (Cebraspe): nota líquida com desconto. */
    val trueFalse: Boolean get() = optionCount == 2
}

/** O que a última sala causou, para a HUD. */
data class RoomOutcome(
    val bet: Bet,
    val correct: Boolean?,
    val hpDamage: Int,
    val shieldAbsorbed: Int,
    val shieldGain: Int,
    val points: Int,
    val calibration: Int,
    val coldRead: Boolean,
    val hasty: Boolean,
    val critical: Boolean,
    val perfectDefense: Boolean,
    val enteredSobrevida: Boolean,
)

/** Estado da Run. Imutável: cada sala devolve uma Run nova. */
data class DungeonRun(
    val maxHp: Int,
    val hp: Int = maxHp,
    val shield: Int = 0,
    /** Acertos seguidos com Leitura Fria (sobe o multiplicador). */
    val coldStreak: Int = 0,
    /** HP chegou a zero: segue jogando, mas sem selo e sem multiplicador. */
    val sobrevida: Boolean = false,
    val points: Int = 0,
    /** Nota líquida: +1 certo; no Certo/Errado, -1 errado. */
    val net: Int = 0,
    val calibration: Int = 0,
    val answered: Int = 0,
    val correct: Int = 0,
    val skipped: Int = 0,
    val hasty: Int = 0,
    val coldReads: Int = 0,
    val perfectDefenses: Int = 0,
    val sureTotal: Int = 0,
    val sureRight: Int = 0,
    val bestStreak: Int = 0,
    val last: RoomOutcome? = null,
) {
    val multiplier: Double get() = if (sobrevida) 1.0 else Dungeon.multiplier(coldStreak)
    val approved: Boolean get() = !sobrevida
    /** Acerto nas apostas Certeza (meta: 85%). */
    val sureAccuracy: Float? get() = if (sureTotal == 0) null else sureRight.toFloat() / sureTotal

    fun resolve(room: Room): DungeonRun {
        val floor = Brake.hasteFloor(room.subject)
        return when (room.correct) {
            null -> skip(room)
            true -> hit(room, floor)
            false -> miss(room, floor)
        }
    }

    private fun skip(room: Room): DungeonRun {
        // No Certo/Errado deixar em branco é defesa: não perde ponto e ganha escudo.
        val defense = room.trueFalse
        val gain = if (defense) minOf(Dungeon.SHIELD_GAIN, Dungeon.MAX_SHIELD - shield).coerceAtLeast(0) else 0
        val cal = if (defense) Dungeon.CAL_SKIP else 0
        return copy(
            shield = shield + gain,
            coldStreak = 0,
            calibration = calibration + cal,
            answered = answered + 1,
            skipped = skipped + 1,
            perfectDefenses = perfectDefenses + if (defense) 1 else 0,
            last = RoomOutcome(room.bet, null, 0, 0, gain, 0, cal, false, false, false, defense, false),
        )
    }

    private fun hit(room: Room, floor: Int): DungeonRun {
        val sure = room.bet == Bet.CERTEZA
        val cold = room.elapsedSeconds >= floor && (room.trueFalse || room.struck >= 2)
        var pts = Dungeon.BASE_POINTS * multiplier
        if (cold) pts *= 1.2
        if (sure) pts *= 2
        pts *= room.pointsFactor
        val gain = if (cold) minOf(Dungeon.SHIELD_GAIN, Dungeon.MAX_SHIELD - shield).coerceAtLeast(0) else 0
        val cal = if (sure) Dungeon.CAL_SURE_RIGHT else Dungeon.CAL_LIKELY_RIGHT
        val streak = if (cold) coldStreak + 1 else 0
        return copy(
            shield = shield + gain,
            coldStreak = streak,
            points = points + pts.roundToInt(),
            net = net + 1,
            calibration = calibration + cal,
            answered = answered + 1,
            correct = correct + 1,
            coldReads = coldReads + if (cold) 1 else 0,
            sureTotal = sureTotal + if (sure) 1 else 0,
            sureRight = sureRight + if (sure) 1 else 0,
            bestStreak = maxOf(bestStreak, streak),
            last = RoomOutcome(room.bet, true, 0, 0, gain, pts.roundToInt(), cal, cold, false, sure, false, false),
        )
    }

    private fun miss(room: Room, floor: Int): DungeonRun {
        val sure = room.bet == Bet.CERTEZA
        val rushed = room.elapsedSeconds < floor
        var dmg = Dungeon.BASE_DAMAGE.toDouble()
        if (sure) dmg *= 2
        if (rushed) dmg *= 1.5
        dmg *= room.damageFactor
        val total = dmg.roundToInt()
        val absorbed = minOf(shield, total)
        val hpLoss = if (sobrevida) 0 else minOf(hp, total - absorbed)
        val newHp = hp - hpLoss
        val falls = !sobrevida && newHp <= 0
        val cal = if (sure) Dungeon.CAL_SURE_WRONG else Dungeon.CAL_LIKELY_WRONG
        return copy(
            hp = newHp,
            shield = shield - absorbed,
            coldStreak = 0,
            sobrevida = sobrevida || falls,
            net = net - if (room.trueFalse) 1 else 0,
            calibration = calibration + cal,
            answered = answered + 1,
            hasty = hasty + if (rushed) 1 else 0,
            sureTotal = sureTotal + if (sure) 1 else 0,
            last = RoomOutcome(room.bet, false, hpLoss, absorbed, 0, 0, cal, false, rushed, sure || rushed, false, falls),
        )
    }
}

/** Constantes e montagem das Runs. */
object Dungeon {
    const val QUICK_HP = 50
    const val CAMPAIGN_HP = 100
    const val BASE_DAMAGE = 10
    const val BASE_POINTS = 10
    const val SHIELD_GAIN = 5
    const val MAX_SHIELD = 30
    const val CAL_SURE_RIGHT = 20
    const val CAL_SURE_WRONG = -15
    const val CAL_LIKELY_RIGHT = 10
    const val CAL_LIKELY_WRONG = -5
    const val CAL_SKIP = 15
    val ROOM_CHOICES = listOf(10, 15, 20)

    /** 1,0x → 1,25x → 1,5x → 2,0x com acertos seguidos de Leitura Fria. */
    fun multiplier(coldStreak: Int): Double = when {
        coldStreak <= 0 -> 1.0
        coldStreak == 1 -> 1.25
        coldStreak == 2 -> 1.5
        else -> 2.0
    }

    /** Linha de corte da Run Rápida: 60% das salas (como a ALEPA, 30 de 50). */
    fun cutoff(rooms: Int): Int = Campaigns.bossNeeded(rooms)

    /**
     * Salas da Run Rápida: as que errou por último primeiro, depois as nunca vistas.
     * [worldId] filtra uma matéria (null = todas).
     */
    fun quickRooms(
        questions: List<Question>,
        attempts: List<QuestionAttempt>,
        rooms: Int,
        worldId: String? = null,
        random: Random = Random,
    ): List<Question> {
        val pool = if (worldId == null) questions else questions.filter { Campaigns.worldId(it.subject) == worldId }
        return Campaigns.survivalQuestions(pool, attempts, random).take(rooms).shuffled(random)
    }
}
