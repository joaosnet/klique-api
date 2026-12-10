package dev.joaosnet.omniflash.core.data

import dev.joaosnet.omniflash.core.data.db.App_setting
import dev.joaosnet.omniflash.core.data.db.Card
import dev.joaosnet.omniflash.core.data.db.Exam_round
import dev.joaosnet.omniflash.core.data.db.Plan_check
import dev.joaosnet.omniflash.core.data.db.Plan_day
import dev.joaosnet.omniflash.core.data.db.Question
import dev.joaosnet.omniflash.core.data.db.Question_attempt
import dev.joaosnet.omniflash.core.data.db.Quiz_run
import dev.joaosnet.omniflash.core.data.db.Review_log
import dev.joaosnet.omniflash.core.domain.sync.Lww
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Conteúdo do arquivo de sincronização: tudo o que o app guarda, com o carimbo de cada registro. */
@Serializable
data class SyncFile(
    val version: Int = 1,
    val savedAt: Long = 0,
    val savedBy: String = "",
    val cards: List<CardDto> = emptyList(),
    val reviews: List<ReviewDto> = emptyList(),
    val planDays: List<PlanDayDto> = emptyList(),
    val planChecks: List<PlanCheckDto> = emptyList(),
    val rounds: List<RoundDto> = emptyList(),
    /** Ajustes compartilhados (data da prova). Os "local.*" não entram. */
    val settings: List<SettingDto> = emptyList(),
    /** Questões das notas (o celular não lê as notas: recebe daqui). */
    val questions: List<QuestionDto> = emptyList(),
    val answers: List<AnswerDto> = emptyList(),
    val quizRuns: List<QuizRunDto> = emptyList(),
)

@Serializable
data class QuestionDto(
    val id: String, val subject: String, val topic: String, val stem: String, val options: String, val answer: Long,
    val explanation: String, val source: String, val order: Long, val updatedAt: Long, val deleted: Long = 0,
)

@Serializable
data class AnswerDto(
    val id: String, val questionId: String, val runId: String, val mode: String, val answeredAt: Long, val date: String,
    val chosen: Long, val correct: Long, val subject: String,
)

@Serializable
data class QuizRunDto(
    val id: String, val mode: String, val stage: String, val finishedAt: Long, val date: String, val total: Long, val correct: Long,
)

@Serializable
data class CardDto(
    val id: String, val questionId: String, val discipline: String, val subject: String, val board: String,
    val year: Long? = null, val cause: String, val rule: String, val link: String, val firstWrongDate: String,
    val attempts: Long, val wrongCount: Long, val lastCorrect: Long, val easiness: Double, val intervalDays: Long,
    val repetitions: Long, val dueDate: String, val updatedAt: Long, val deleted: Long = 0,
)

@Serializable
data class ReviewDto(
    val id: String, val cardId: String, val date: String, val reviewedAt: Long, val quality: Long,
    val correct: Long, val updatedAt: Long,
)

@Serializable
data class PlanDayDto(val date: String, val minimum: String, val full: String, val updatedAt: Long, val deleted: Long = 0)

@Serializable
data class PlanCheckDto(val id: String, val date: String, val goal: String, val done: Long, val updatedAt: Long)

@Serializable
data class RoundDto(
    val id: String, val date: String, val profile: String, val discipline: String, val planned: Long,
    val right: Long, val wrong: Long, val blank: Long, val elapsedS: Long, val updatedAt: Long, val deleted: Long = 0,
)

@Serializable
data class SettingDto(val key: String, val value: String, val updatedAt: Long)

data class SyncSummary(val received: Int, val totalRecords: Int, val error: String? = null) {
    fun message(): String = error?.let { "Falha ao sincronizar: $it" }
        ?: if (received == 0) "Sincronizado: nada novo de outros aparelhos ($totalRecords registros no arquivo)."
        else "Sincronizado: $received registro(s) novo(s) de outros aparelhos."
}

internal val syncJson = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }

/**
 * Sincroniza com o arquivo do Drive: lê, aplica o que for mais novo (por registro),
 * e grava de volta a união. Revisões nunca mudam: entram as que faltam.
 */
suspend fun OmniRepository.sync(target: SyncTarget, device: String): SyncSummary = withContext(io) {
    if (target.label == null) return@withContext SyncSummary(0, 0, "arquivo de sincronização não configurado")
    try {
        val remote = target.read()?.takeIf { it.isNotBlank() }?.let { syncJson.decodeFromString<SyncFile>(it) } ?: SyncFile()
        val local = snapshot(device)
        val cards = Lww.newerRemote(local.cards, remote.cards, { it.id }, { it.updatedAt })
        val days = Lww.newerRemote(local.planDays, remote.planDays, { it.date }, { it.updatedAt })
        val checks = Lww.newerRemote(local.planChecks, remote.planChecks, { it.id }, { it.updatedAt })
        val rounds = Lww.newerRemote(local.rounds, remote.rounds, { it.id }, { it.updatedAt })
        val settings = Lww.newerRemote(
            local.settings, remote.settings.filter { !it.key.startsWith(Settings.LOCAL_PREFIX) }, { it.key }, { it.updatedAt },
        )
        val localReviewIds = local.reviews.mapTo(HashSet()) { it.id }
        val reviews = remote.reviews.filter { it.id !in localReviewIds }.distinctBy { it.id }
        val questions = Lww.newerRemote(local.questions, remote.questions, { it.id }, { it.updatedAt })
        val localAnswerIds = local.answers.mapTo(HashSet()) { it.id }
        val answers = remote.answers.filter { it.id !in localAnswerIds }.distinctBy { it.id }
        val localRunIds = local.quizRuns.mapTo(HashSet()) { it.id }
        val quizRuns = remote.quizRuns.filter { it.id !in localRunIds }.distinctBy { it.id }
        db.transaction {
            cards.forEach { db.cardQueries.upsert(it.toRow()) }
            days.forEach { db.planQueries.upsertDay(it.toRow()) }
            checks.forEach { db.planQueries.upsertCheck(it.toRow()) }
            rounds.forEach { db.examRoundQueries.upsert(it.toRow()) }
            reviews.forEach { db.reviewLogQueries.insertIfAbsent(it.toRow()) }
            settings.forEach { db.appSettingQueries.upsert(App_setting(it.key, it.value, it.updatedAt)) }
            questions.forEach { db.quizQueries.upsertQuestion(it.toRow()) }
            answers.forEach { db.quizQueries.insertAttempt(it.toRow()) }
            quizRuns.forEach { db.quizQueries.insertRun(it.toRow()) }
        }
        val merged = snapshot(device)
        target.write(syncJson.encodeToString(SyncFile.serializer(), merged))
        val total = merged.cards.size + merged.reviews.size + merged.planDays.size + merged.planChecks.size + merged.rounds.size +
            merged.settings.size + merged.questions.size + merged.answers.size + merged.quizRuns.size
        SyncSummary(
            cards.size + days.size + checks.size + rounds.size + reviews.size + settings.size +
                questions.size + answers.size + quizRuns.size,
            total,
        )
    } catch (e: Exception) {
        SyncSummary(0, 0, e.message ?: e::class.simpleName)
    }
}

internal fun OmniRepository.snapshot(device: String) = SyncFile(
    savedAt = clock.now().toEpochMilliseconds(),
    savedBy = device,
    cards = db.cardQueries.selectEverything().executeAsList().map { it.toDto() },
    reviews = db.reviewLogQueries.selectAll().executeAsList().map { it.toDto() },
    planDays = db.planQueries.selectAllDays().executeAsList().map { it.toDto() },
    planChecks = db.planQueries.selectAllChecks().executeAsList().map { it.toDto() },
    rounds = db.examRoundQueries.selectEverything().executeAsList().map { it.toDto() },
    settings = db.appSettingQueries.selectAll().executeAsList()
        .filter { !it.key.startsWith(Settings.LOCAL_PREFIX) }
        .map { SettingDto(it.key, it.setting_value, it.updated_at) },
    questions = db.quizQueries.selectAllQuestions().executeAsList().map { it.toDto() },
    answers = db.quizQueries.selectAttempts().executeAsList().map { it.toDto() },
    quizRuns = db.quizQueries.selectRuns().executeAsList().map { it.toDto() },
)

private fun Question.toDto() = QuestionDto(id, subject, topic, stem, options, answer, explanation, source, ord, updated_at, deleted)
private fun QuestionDto.toRow() = Question(id, subject, topic, stem, options, answer, explanation, source, order, updatedAt, deleted)
private fun Question_attempt.toDto() = AnswerDto(id, question_id, run_id, mode, answered_at, answer_date, chosen, correct, subject)
private fun AnswerDto.toRow() = Question_attempt(id, questionId, runId, mode, answeredAt, date, chosen, correct, subject)
private fun Quiz_run.toDto() = QuizRunDto(id, mode, stage, finished_at, run_date, total, correct)
private fun QuizRunDto.toRow() = Quiz_run(id, mode, stage, finishedAt, date, total, correct)

private fun Card.toDto() = CardDto(
    id, question_id, discipline, subject, board, year, cause, rule, link, first_wrong_date, attempts, wrong_count,
    last_correct, easiness, interval_days, repetitions, due_date, updated_at, deleted,
)

private fun CardDto.toRow() = Card(
    id, questionId, discipline, subject, board, year, cause, rule, link, firstWrongDate, attempts, wrongCount,
    lastCorrect, easiness, intervalDays, repetitions, dueDate, updatedAt, deleted,
)

private fun Review_log.toDto() = ReviewDto(id, card_id, review_date, reviewed_at, quality, correct, updated_at)
private fun ReviewDto.toRow() = Review_log(id, cardId, date, reviewedAt, quality, correct, updatedAt)
private fun Plan_day.toDto() = PlanDayDto(date, minimum, full_plan, updated_at, deleted)
private fun PlanDayDto.toRow() = Plan_day(date, minimum, full, updatedAt, deleted)
private fun Plan_check.toDto() = PlanCheckDto(id, date, goal, done, updated_at)
private fun PlanCheckDto.toRow() = Plan_check(id, date, goal, done, updatedAt)
private fun Exam_round.toDto() = RoundDto(
    id, date, profile, discipline, planned, right_count, wrong_count, blank_count, elapsed_s, updated_at, deleted,
)
private fun RoundDto.toRow() = Exam_round(id, date, profile, discipline, planned, right, wrong, blank, elapsedS, updatedAt, deleted)
