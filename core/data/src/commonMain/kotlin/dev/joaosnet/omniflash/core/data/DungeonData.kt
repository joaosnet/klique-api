package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.joaosnet.omniflash.core.data.db.Dungeon_room
import dev.joaosnet.omniflash.core.domain.cards.ObsidianCards
import dev.joaosnet.omniflash.core.domain.dungeon.Bet
import dev.joaosnet.omniflash.core.domain.dungeon.BossHit
import dev.joaosnet.omniflash.core.domain.dungeon.BossLives
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonHome
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonProgress
import dev.joaosnet.omniflash.core.domain.dungeon.ErrorBoss
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaign
import dev.joaosnet.omniflash.core.domain.dungeon.RoomLog
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.random.Random

/** Chaves da Dungeon nos ajustes. */
object DungeonSettings {
    /** Meta semanal de questões (200 semana de prova, 400 normal, 600 sprint do TCE-GO). Sincroniza. */
    const val WEEKLY_GOAL = "dungeon.weekly.goal"
    /** Campanha em foco (pesa o DOM: TI vale 2 no TCE-GO). Sincroniza. */
    const val CAMPAIGN = "dungeon.campaign"
}

/** O que a tela da Dungeon guarda de cada sala. */
data class RoomRecord(
    val runId: String,
    val questionId: String,
    val stage: String,
    val subject: String,
    val bet: Bet,
    val correct: Boolean?,
    val elapsedSeconds: Int,
    val struck: Int,
    val trap: Boolean,
    val trueFalse: Boolean,
    val hasty: Boolean,
    val perfectDefense: Boolean,
)

suspend fun OmniRepository.saveDungeonRoom(r: RoomRecord) = withContext(io) {
    val now = clock.now().toEpochMilliseconds()
    db.dungeonRoomQueries.insert(
        Dungeon_room(
            id = "room-$now-${Random.nextInt(1_000_000)}",
            run_id = r.runId,
            question_id = r.questionId,
            stage = r.stage,
            answered_at = now,
            answer_date = today().toString(),
            subject = r.subject,
            bet = r.bet.name,
            outcome = when (r.correct) { true -> 1L; false -> 0L; null -> -1L },
            elapsed_s = r.elapsedSeconds.toLong(),
            struck = r.struck.toLong(),
            trap = if (r.trap) 1 else 0,
            true_false = if (r.trueFalse) 1 else 0,
            hasty = if (r.hasty) 1 else 0,
            perfect = if (r.perfectDefense) 1 else 0,
        ),
    )
}

private fun Dungeon_room.toLog() = RoomLog(
    date = LocalDate.parse(answer_date),
    subject = subject,
    bet = Bet.entries.firstOrNull { it.name == bet } ?: Bet.PROVAVEL,
    correct = when (outcome) { 1L -> true; 0L -> false; else -> null },
    hasty = hasty != 0L,
    struck = struck.toInt(),
    trap = trap != 0L,
    trueFalse = true_false != 0L,
    perfectDefense = perfect != 0L,
)

fun OmniRepository.observeRoomLogs(): Flow<List<RoomLog>> =
    db.dungeonRoomQueries.selectSince(today().minus(DungeonProgress.WINDOW_DAYS, DateTimeUnit.DAY).toString())
        .asFlow().mapToList(io).map { rows -> rows.map { it.toLog() } }

/** Revisões de cada card, para as vidas dos Bosses. */
private fun OmniRepository.observeCardHits(): Flow<Map<String, List<BossHit>>> =
    db.reviewLogQueries.selectAll().asFlow().mapToList(io).map { rows ->
        rows.groupBy({ it.card_id }, { BossHit(LocalDate.parse(it.review_date), it.reviewed_at, it.correct != 0L) })
    }

private fun bosses(
    questions: List<Question>, attempts: List<QuestionAttempt>, cards: List<ErrorCard>, hits: Map<String, List<BossHit>>,
): List<ErrorBoss> {
    val byId = questions.associateBy { it.id }
    return BossLives.fromAttempts(attempts, byId) + BossLives.fromCards(cards, hits, byId.keys)
}

/** Todos os Bosses dos Erros: questões do jogo + cards (Gran, autópsias, Obsidian). */
fun OmniRepository.observeBosses(): Flow<List<ErrorBoss>> =
    combine(observeQuestions(), observeAttempts(), observeCards(), observeCardHits()) { q, a, c, h -> bosses(q, a, c, h) }
        .flowOn(io)

private data class HomeRows(
    val bosses: List<ErrorBoss>,
    val attempts: List<QuestionAttempt>,
    val reviewDates: List<LocalDate>,
)

private data class HomeRows2(
    val rounds: List<RoundResult>,
    val runs: List<QuizRun>,
    val rooms: List<RoomLog>,
    val settings: Map<String, String>,
)

/** Painel da Base: Escudo Diário, barra semanal, atributos e Bosses. */
fun OmniRepository.observeDungeonHome(): Flow<DungeonHome> = combine(
    combine(observeQuestions(), observeAttempts(), observeCards(), observeCardHits()) { q, a, c, h ->
        HomeRows(bosses(q, a, c, h), a, h.values.flatten().map { it.date })
    },
    combine(observeRounds(), observeQuizRuns(), observeRoomLogs(), observeSettings()) { r, ru, ro, s -> HomeRows2(r, ru, ro, s) },
) { a, b ->
    DungeonProgress.compute(
        today = today(),
        attempts = a.attempts,
        rounds = b.rounds,
        cardReviewDates = a.reviewDates,
        runs = b.runs,
        rooms = b.rooms,
        bosses = a.bosses,
        weeklyGoal = b.settings[DungeonSettings.WEEKLY_GOAL]?.toIntOrNull()?.takeIf { it > 0 } ?: DungeonProgress.WEEKLY_DEFAULT,
        campaign = ExamCampaign.of(b.settings[DungeonSettings.CAMPAIGN]),
    )
}.flowOn(io)

/**
 * Cartões de erro das notas do Obsidian (só leitura). Só entra o cartão desmarcado que o app ainda não conhece:
 * o progresso de revisão fica no app e um card apagado aqui não volta.
 */
suspend fun OmniRepository.importObsidianCards(notes: List<NoteText>): Int = withContext(io) {
    val today = today()
    val now = clock.now().toEpochMilliseconds()
    val known = db.cardQueries.selectEverything().executeAsList().mapTo(HashSet()) { it.id }
    val fresh = notes.filter { ObsidianCards.isCardNote(it.name, it.text) }
        .flatMap { n -> runCatching { ObsidianCards.parse(n.text, n.name) }.getOrDefault(emptyList()) }
        .filter { !it.done && it.id !in known }
        .distinctBy { it.id }
        .map { ObsidianCards.toErrorCard(it, today, now) }
    if (fresh.isNotEmpty()) db.transaction { fresh.forEach { db.cardQueries.upsert(it.toRow()) } }
    fresh.size
}
