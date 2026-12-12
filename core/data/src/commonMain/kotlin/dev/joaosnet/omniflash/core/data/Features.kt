package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.joaosnet.omniflash.core.data.db.App_setting
import dev.joaosnet.omniflash.core.data.db.Card
import dev.joaosnet.omniflash.core.data.db.Exam_round
import dev.joaosnet.omniflash.core.data.db.Plan_check
import dev.joaosnet.omniflash.core.data.db.Plan_day
import dev.joaosnet.omniflash.core.data.db.Question_attempt
import dev.joaosnet.omniflash.core.data.db.Quiz_run
import dev.joaosnet.omniflash.core.data.db.Review_log
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.GameInput
import dev.joaosnet.omniflash.core.domain.game.GameReview
import dev.joaosnet.omniflash.core.domain.game.GameState
import dev.joaosnet.omniflash.core.domain.game.GoalCheck
import dev.joaosnet.omniflash.core.domain.game.PlayerStats
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.plan.PlanDay
import dev.joaosnet.omniflash.core.domain.plan.PlanMode
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.sync.Versions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random

// ---------- Plano do dia ----------

fun OmniRepository.observePlanDay(date: LocalDate): Flow<PlanDay?> =
    db.planQueries.selectDay(date.toString()).asFlow().mapToOneOrNull(io).map { it?.toDomain() }

/** Metas marcadas: id da meta -> feita. */
fun OmniRepository.observeChecks(): Flow<Map<String, Boolean>> =
    db.planQueries.selectAllChecks().asFlow().mapToList(io).map { rows -> rows.associate { it.id to (it.done != 0L) } }

fun goalId(date: LocalDate, mode: PlanMode, goal: String) = "$date|${mode.name}|$goal"

suspend fun OmniRepository.setGoal(date: LocalDate, mode: PlanMode, goal: String, done: Boolean) = withContext(io) {
    db.planQueries.upsertCheck(
        Plan_check(goalId(date, mode, goal), date.toString(), goal, if (done) 1 else 0, clock.now().toEpochMilliseconds()),
    )
}

/** Grava os dias lidos da nota. Só mexe (e só muda o carimbo) no que mudou de verdade. */
suspend fun OmniRepository.importPlan(days: List<PlanDay>): Int = withContext(io) {
    val existing = db.planQueries.selectAllDays().executeAsList().associateBy { it.date }
    val now = clock.now().toEpochMilliseconds()
    val changed = days.filter { d ->
        val e = existing[d.date.toString()]
        e == null || e.deleted != 0L || e.minimum != d.minimum.joinToString("\n") || e.full_plan != d.full.joinToString("\n")
    }
    db.transaction {
        changed.forEach {
            db.planQueries.upsertDay(Plan_day(it.date.toString(), it.minimum.joinToString("\n"), it.full.joinToString("\n"), now, 0))
        }
    }
    changed.size
}

private fun Plan_day.toDomain() = PlanDay(
    LocalDate.parse(date),
    minimum.split("\n").filter { it.isNotBlank() },
    full_plan.split("\n").filter { it.isNotBlank() },
)

// ---------- Rodadas ----------

fun OmniRepository.observeRounds(): Flow<List<RoundResult>> =
    db.examRoundQueries.selectAll().asFlow().mapToList(io).map { rows -> rows.map { it.toDomain() } }

suspend fun OmniRepository.saveRound(
    profileName: String, discipline: String, planned: Int, right: Int, wrong: Int, blank: Int, elapsedSeconds: Int,
) = withContext(io) {
    val now = clock.now().toEpochMilliseconds()
    db.examRoundQueries.upsert(
        Exam_round(
            "round-$now-${Random.nextInt(1_000_000)}", today().toString(), profileName, discipline.trim(),
            planned.toLong(), right.toLong(), wrong.toLong(), blank.toLong(), elapsedSeconds.toLong(), now, 0,
        ),
    )
}

private fun Exam_round.toDomain() = RoundResult(
    id, LocalDate.parse(date), profile, discipline, planned.toInt(), right_count.toInt(), wrong_count.toInt(),
    blank_count.toInt(), elapsed_s.toInt(), updated_at,
)

// ---------- Cards ----------

/** Erro anotado à mão (simulado, livro, prova antiga): vira card e entra na revisão amanhã. */
suspend fun OmniRepository.addManualCard(
    discipline: String, subject: String, board: String, cause: String, rule: String, link: String,
    /** Autópsia da Dungeon: liga o card à questão (o Boss fica um só e a regra volta pré-preenchida). */
    questionId: String = "",
) = withContext(io) {
    val now = clock.now().toEpochMilliseconds()
    val today = today()
    val card = ErrorCard(
        id = "manual-$now-${Random.nextInt(1_000)}",
        questionId = questionId,
        discipline = discipline.trim().ifBlank { "Sem matéria" },
        subject = subject.trim(),
        board = board.trim(),
        year = null,
        cause = cause.trim(),
        rule = rule.trim(),
        link = link.trim(),
        firstWrongDate = today,
        attempts = 1,
        wrongCount = 1,
        lastAttemptCorrect = false,
        srs = SrsState(dueDate = today),
        updatedAtMillis = now,
    )
    db.cardQueries.upsert(card.toRow())
}

suspend fun OmniRepository.editCard(id: String, cause: String, rule: String) = withContext(io) {
    val row = db.cardQueries.selectById(id).executeAsOneOrNull() ?: return@withContext
    db.cardQueries.upsert(row.copy(cause = cause.trim(), rule = rule.trim(), updated_at = clock.now().toEpochMilliseconds()))
}

suspend fun OmniRepository.deleteCard(id: String) = withContext(io) {
    val row = db.cardQueries.selectById(id).executeAsOneOrNull() ?: return@withContext
    db.cardQueries.upsert(row.copy(deleted = 1, updated_at = clock.now().toEpochMilliseconds()))
}

// ---------- Ajustes ----------

object Settings {
    /** Data da prova (AAAA-MM-DD). Sincroniza entre os aparelhos. */
    const val EXAM_DATE = "exam.date"
    /** Som do jogo ligado ("1") ou desligado ("0"). Só deste aparelho. */
    const val SOUND = "local.sound"
    /** Banca/concurso em foco na aba Revisar (vazio = todas). Sincroniza: o foco vale no PC e no celular. */
    const val CARD_BOARD = "cards.board"
    /** Versão que João mandou deixar para depois: o aviso some até sair uma mais nova. Só deste aparelho. */
    const val UPDATE_SKIPPED = "local.update.skipped"
    /** Trava de leitura da Dungeon em Português sem armadilha, em segundos (10 a 20). Só deste aparelho. */
    const val DUNGEON_READ_LOCK = "local.dungeon.readlock"
    const val LOCAL_PREFIX = "local."
}

fun OmniRepository.observeSettings(): Flow<Map<String, String>> =
    db.appSettingQueries.selectAll().asFlow().mapToList(io).map { rows -> rows.associate { it.key to it.setting_value } }

suspend fun OmniRepository.setSetting(key: String, value: String) = withContext(io) {
    db.appSettingQueries.upsert(App_setting(key, value, clock.now().toEpochMilliseconds()))
}

/** Data da prova (vazia = sem data). Sincroniza entre os aparelhos. */
suspend fun OmniRepository.setExamDate(date: LocalDate?) = setSetting(Settings.EXAM_DATE, date?.toString() ?: "")

// ---------- Jogo: XP, sequência, missões, heróis, chefões (revisões + metas + rodadas) ----------

private data class GameRows(
    val cards: List<Card>,
    val reviews: List<Review_log>,
    val checks: List<Plan_check>,
)

private data class GameRows2(
    val rounds: List<Exam_round>,
    val days: List<Plan_day>,
    val settings: List<App_setting>,
)

private data class GameRows3(
    val attempts: List<Question_attempt>,
    val runs: List<Quiz_run>,
)

fun OmniRepository.observeGame(): Flow<GameState> = combine(
    combine(
        db.cardQueries.selectEverything().asFlow().mapToList(io),
        db.reviewLogQueries.selectAll().asFlow().mapToList(io),
        db.planQueries.selectAllChecks().asFlow().mapToList(io),
    ) { c, r, k -> GameRows(c, r, k) },
    combine(
        db.examRoundQueries.selectAll().asFlow().mapToList(io),
        db.planQueries.selectAllDays().asFlow().mapToList(io),
        db.appSettingQueries.selectAll().asFlow().mapToList(io),
    ) { r, d, s -> GameRows2(r, d, s) },
    combine(
        db.quizQueries.selectAttempts().asFlow().mapToList(io),
        db.quizQueries.selectRuns().asFlow().mapToList(io),
    ) { at, ru -> GameRows3(at, ru) },
) { a, b, q ->
    val disciplineOf = a.cards.associate { it.id to it.discipline }
    val examDate = b.settings.firstOrNull { it.key == Settings.EXAM_DATE }?.setting_value
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    GameEngine.compute(
        GameInput(
            today = today(),
            reviews = a.reviews.map {
                GameReview(LocalDate.parse(it.review_date), it.reviewed_at, it.correct != 0L, disciplineOf[it.card_id].orEmpty())
            },
            rounds = b.rounds.map { it.toDomain() },
            checks = a.checks.map {
                GoalCheck(LocalDate.parse(it.date), it.id.split("|").getOrNull(1) == PlanMode.MINIMO.name, it.goal, it.done != 0L)
            },
            planMinimum = b.days.filter { it.deleted == 0L }.associate { d ->
                LocalDate.parse(d.date) to d.minimum.split("\n").filter { it.isNotBlank() }
            },
            cards = a.cards.filter { it.deleted == 0L }.map { it.toDomain() },
            examDate = examDate,
            answers = q.attempts.map { GameReview(LocalDate.parse(it.answer_date), it.answered_at, it.correct != 0L, it.subject) },
            quizRuns = q.runs.map { it.toDomain() },
        ),
    )
}.flowOn(io)

fun OmniRepository.observeStats(): Flow<PlayerStats> = observeGame().map { it.player }

// ---------- Atualização do app (GitHub Releases) ----------

data class AppUpdate(val version: String, val downloadUrl: String, val pageUrl: String)

const val RELEASES_API = "https://api.github.com/repos/joaosnet/klique-api/releases/latest"

/** Nova versão no GitHub, ou nulo se já estiver na última. */
suspend fun checkForUpdate(platform: AppPlatform, assetSuffix: String = platform.updateAssetSuffix): AppUpdate? {
    val json = Json.parseToJsonElement(platform.httpGet(RELEASES_API)).jsonObject
    val tag = json["tag_name"]?.jsonPrimitive?.content ?: return null
    if (!Versions.isNewer(tag, platform.versionName)) return null
    val page = json["html_url"]?.jsonPrimitive?.content ?: ""
    val asset = json["assets"]?.jsonArray
        ?.map { it.jsonObject }
        ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(assetSuffix) == true }
        ?.get("browser_download_url")?.jsonPrimitive?.content
    return AppUpdate(tag.removePrefix("v"), asset ?: page, page)
}
