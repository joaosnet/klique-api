package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.joaosnet.omniflash.core.data.db.Question as QuestionRow
import dev.joaosnet.omniflash.core.data.db.Question_attempt
import dev.joaosnet.omniflash.core.data.db.Quiz_run
import dev.joaosnet.omniflash.core.domain.quiz.Campaign
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuestionNoteParser
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizRun
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.random.Random

/** Uma nota Markdown lida do disco (só leitura). */
data class NoteText(val name: String, val text: String)

/** Onde ficam as notas com questões de treino. O celular não tem: recebe as questões pela sincronização. */
fun interface QuestionNoteSource {
    /** Notas em ordem de pasta (a ordem vira a ordem dos mundos e das fases). */
    suspend fun read(): List<NoteText>
}

/** Tudo o que as telas do jogo de questões precisam. */
data class QuizData(
    val campaign: Campaign,
    val questions: List<Question>,
    val attempts: List<QuestionAttempt>,
)

fun OmniRepository.observeQuestions(): Flow<List<Question>> =
    db.quizQueries.selectQuestions().asFlow().mapToList(io).map { rows -> rows.map { it.toDomain() } }

fun OmniRepository.observeAttempts(): Flow<List<QuestionAttempt>> =
    db.quizQueries.selectAttempts().asFlow().mapToList(io).map { rows -> rows.map { it.toDomain() } }

fun OmniRepository.observeQuizRuns(): Flow<List<QuizRun>> =
    db.quizQueries.selectRuns().asFlow().mapToList(io).map { rows -> rows.map { it.toDomain() } }

fun OmniRepository.observeQuiz(): Flow<QuizData> =
    combine(observeQuestions(), observeQuizRuns(), observeAttempts()) { q, r, a ->
        QuizData(Campaigns.build(q, r, a, today()), q, a)
    }.flowOn(io)

/** Lê as notas (cada uma com sua posição na pasta) e grava as questões. */
suspend fun OmniRepository.importQuestionNotes(notes: List<NoteText>): Int =
    importQuestions(QuestionNoteParser.uniqueIds(notes.flatMapIndexed { i, n -> runCatching { QuestionNoteParser.parse(n.text, n.name, i) }.getOrDefault(emptyList()) }))

/**
 * Grava as questões lidas das notas. Só mexe (e só muda o carimbo) no que mudou.
 * Questão que sumiu das notas sai do jogo; uma leitura vazia (Drive fora do ar) não apaga nada.
 */
suspend fun OmniRepository.importQuestions(questions: List<Question>): Int = withContext(io) {
    if (questions.isEmpty()) return@withContext 0
    val now = clock.now().toEpochMilliseconds()
    val incoming = questions.distinctBy { it.id }
    val existing = db.quizQueries.selectAllQuestions().executeAsList().associateBy { it.id }
    val changed = incoming.map { it.toRow(now) }.filter { row ->
        val e = existing[row.id]
        e == null || e.copy(updated_at = row.updated_at) != row
    }
    val ids = incoming.mapTo(HashSet()) { it.id }
    val gone = existing.values.filter { it.deleted == 0L && it.id !in ids }.map { it.copy(deleted = 1, updated_at = now) }
    db.transaction { (changed + gone).forEach { db.quizQueries.upsertQuestion(it) } }
    changed.size + gone.size
}

fun OmniRepository.newRunId(): String = "run-${clock.now().toEpochMilliseconds()}-${Random.nextInt(1_000_000)}"

/** Guarda cada resposta na hora: mesmo se a partida for abandonada, o XP e a revisão contam. */
suspend fun OmniRepository.saveAttempt(question: Question, runId: String, mode: QuizMode, chosen: Int) = withContext(io) {
    val now = clock.now().toEpochMilliseconds()
    db.quizQueries.insertAttempt(
        Question_attempt(
            id = "ans-$now-${Random.nextInt(1_000_000)}",
            question_id = question.id,
            run_id = runId,
            mode = mode.key,
            answered_at = now,
            answer_date = today().toString(),
            chosen = chosen.toLong(),
            correct = if (chosen == question.answer) 1 else 0,
            subject = question.subject,
        ),
    )
}

/** Partida terminada: dá as estrelas da fase, a vitória do chefão ou o recorde da sobrevivência. */
suspend fun OmniRepository.saveRun(runId: String, mode: QuizMode, stage: String, total: Int, correct: Int) = withContext(io) {
    if (total <= 0) return@withContext
    db.quizQueries.insertRun(
        Quiz_run(runId, mode.key, stage, clock.now().toEpochMilliseconds(), today().toString(), total.toLong(), correct.toLong()),
    )
}

internal fun QuestionRow.toDomain() = Question(
    id = id,
    subject = subject,
    topic = topic,
    stem = stem,
    options = options.split("\n"),
    answer = answer.toInt(),
    explanation = explanation,
    source = source,
    order = ord.toInt(),
)

internal fun Question.toRow(now: Long) = QuestionRow(
    id, subject, topic, stem, options.joinToString("\n") { it.replace("\n", " ") }, answer.toLong(), explanation, source,
    order.toLong(), now, 0,
)

internal fun Question_attempt.toDomain() = QuestionAttempt(
    id, question_id, run_id, QuizMode.of(mode), answered_at, LocalDate.parse(answer_date), chosen.toInt(), correct != 0L, subject,
)

internal fun Quiz_run.toDomain() = QuizRun(
    id, QuizMode.of(mode), stage, finished_at, LocalDate.parse(run_date), total.toInt(), correct.toInt(),
)
