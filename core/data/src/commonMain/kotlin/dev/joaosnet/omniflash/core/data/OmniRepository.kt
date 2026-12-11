@file:OptIn(ExperimentalTime::class)

package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.db.SqlDriver
import dev.joaosnet.omniflash.core.data.db.Card
import dev.joaosnet.omniflash.core.data.db.OmniDatabase
import dev.joaosnet.omniflash.core.data.db.Review_log
import dev.joaosnet.omniflash.core.domain.cards.ErrorCardBuilder
import dev.joaosnet.omniflash.core.domain.cards.FinalReview
import dev.joaosnet.omniflash.core.domain.csv.GranCsvParser
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.ReviewEvent
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.GranAttempt
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.srs.Sm2
import dev.joaosnet.omniflash.core.domain.time.Belem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

data class ImportSummary(
    val files: Int,
    val attempts: Int,
    val newCards: Int,
    val updatedCards: Int,
    val skippedLines: Int,
    val errors: List<String>,
) {
    fun message(): String = buildString {
        if (files == 0) {
            append("Nenhum CSV encontrado.")
        } else {
            append("$files arquivo(s), $attempts tentativa(s): $newCards card(s) novo(s), $updatedCards atualizado(s).")
            if (skippedLines > 0) append(" $skippedLines linha(s) ignorada(s).")
        }
        errors.forEach { append("\n⚠ $it") }
    }
}

/** Tudo o que o app guarda, num banco local que funciona offline. */
class OmniRepository(
    driver: SqlDriver,
    internal val clock: Clock = Clock.System,
    internal val io: CoroutineDispatcher = Dispatchers.Default,
) {
    internal val db = OmniDatabase(driver)

    fun observeCards(): Flow<List<ErrorCard>> =
        db.cardQueries.selectAll().asFlow().mapToList(io).map { rows -> rows.map { it.toDomain() } }

    fun observeReviewEvents(): Flow<List<ReviewEvent>> =
        db.reviewLogQueries.selectAll().asFlow().mapToList(io)
            .map { rows -> rows.map { ReviewEvent(LocalDate.parse(it.review_date), it.correct != 0L) } }

    /** Cards já revisados no dia (saem da fila da revisão final até amanhã). */
    fun observeReviewedOn(date: LocalDate): Flow<Set<String>> =
        db.reviewLogQueries.selectCardIdsOn(date.toString()).asFlow().mapToList(io).map { it.toSet() }

    fun today(): LocalDate = Belem.today(clock)

    suspend fun importCsv(files: List<CsvFile>): ImportSummary = withContext(io) {
        val errors = mutableListOf<String>()
        var skipped = 0
        val attempts = mutableListOf<GranAttempt>()
        files.forEach { file ->
            runCatching { GranCsvParser.parse(file.text) }
                .onSuccess { attempts += it.attempts; skipped += it.skippedLines }
                .onFailure { errors += "${file.name}: ${it.message}" }
        }
        val rows = db.cardQueries.selectEverything().executeAsList()
        // Card apagado pelo usuário não volta na próxima importação.
        val deletedIds = rows.filter { it.deleted != 0L }.mapTo(HashSet()) { it.id }
        val existing = rows.filter { it.deleted == 0L }.associate { it.id to it.toDomain() }
        val changed = ErrorCardBuilder.merge(existing, attempts, today(), clock.now().toEpochMilliseconds())
            .filter { it.id !in deletedIds }
        db.transaction { changed.forEach { db.cardQueries.upsert(it.toRow()) } }
        ImportSummary(
            files = files.size,
            attempts = attempts.size,
            newCards = changed.count { it.id !in existing },
            updatedCards = changed.count { it.id in existing },
            skippedLines = skipped,
            errors = errors,
        )
    }

    /**
     * Revisão de um card: arrastar para a direita = acertei, para a esquerda = errei.
     * Card adiantado (revisão final) acertado mantém a agenda; o resto segue o SM-2.
     */
    suspend fun review(cardId: String, correct: Boolean) = withContext(io) {
        val row = db.cardQueries.selectById(cardId).executeAsOneOrNull() ?: return@withContext
        val card = row.toDomain()
        val now = clock.now().toEpochMilliseconds()
        val today = today()
        val quality = if (correct) Sm2.QUALITY_RIGHT else Sm2.QUALITY_WRONG
        val updated = card.copy(srs = FinalReview.grade(card.srs, correct, today), updatedAtMillis = now)
        db.transaction {
            db.cardQueries.upsert(updated.toRow())
            db.reviewLogQueries.insert(
                Review_log(
                    id = "$now-${Random.nextInt(1_000_000)}",
                    card_id = cardId,
                    review_date = today.toString(),
                    reviewed_at = now,
                    quality = quality.toLong(),
                    correct = if (correct) 1 else 0,
                    updated_at = now,
                ),
            )
        }
    }

    fun xpFor(correct: Boolean) = Gamification.xpFor(correct)
}

internal fun Card.toDomain() = ErrorCard(
    id = id,
    questionId = question_id,
    discipline = discipline,
    subject = subject,
    board = board,
    year = year?.toInt(),
    cause = cause,
    rule = rule,
    link = link,
    firstWrongDate = LocalDate.parse(first_wrong_date),
    attempts = attempts.toInt(),
    wrongCount = wrong_count.toInt(),
    lastAttemptCorrect = last_correct != 0L,
    srs = SrsState(easiness, interval_days.toInt(), repetitions.toInt(), LocalDate.parse(due_date)),
    updatedAtMillis = updated_at,
)

internal fun ErrorCard.toRow() = Card(
    id = id,
    question_id = questionId,
    discipline = discipline,
    subject = subject,
    board = board,
    year = year?.toLong(),
    cause = cause,
    rule = rule,
    link = link,
    first_wrong_date = firstWrongDate.toString(),
    attempts = attempts.toLong(),
    wrong_count = wrongCount.toLong(),
    last_correct = if (lastAttemptCorrect) 1 else 0,
    easiness = srs.easiness,
    interval_days = srs.intervalDays.toLong(),
    repetitions = srs.repetitions.toLong(),
    due_date = srs.dueDate.toString(),
    updated_at = updatedAtMillis,
    deleted = 0,
)
