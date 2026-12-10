package dev.joaosnet.omniflash.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.joaosnet.omniflash.core.data.db.Exam_round
import dev.joaosnet.omniflash.core.data.db.Plan_check
import dev.joaosnet.omniflash.core.data.db.Plan_day
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.PlayerStats
import dev.joaosnet.omniflash.core.domain.game.ReviewEvent
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.plan.PlanDay
import dev.joaosnet.omniflash.core.domain.plan.PlanMode
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
import dev.joaosnet.omniflash.core.domain.sync.Versions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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
) = withContext(io) {
    val now = clock.now().toEpochMilliseconds()
    val today = today()
    val card = ErrorCard(
        id = "manual-$now-${Random.nextInt(1_000)}",
        questionId = "",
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

// ---------- XP e sequência (revisões + metas + rodadas) ----------

fun OmniRepository.observeStats(): Flow<PlayerStats> = combine(
    db.reviewLogQueries.selectAll().asFlow().mapToList(io),
    db.planQueries.selectAllChecks().asFlow().mapToList(io),
    db.examRoundQueries.selectAll().asFlow().mapToList(io),
) { reviews, checks, rounds ->
    val done = checks.filter { it.done != 0L }
    val events = reviews.map { ReviewEvent(LocalDate.parse(it.review_date), it.correct != 0L) }
    val extraXp = done.size * Gamification.XP_GOAL +
        rounds.sumOf { (it.right_count + it.wrong_count + it.blank_count).toInt() } * Gamification.XP_ROUND_QUESTION
    val extraDays = done.map { LocalDate.parse(it.date) }.toSet() + rounds.map { LocalDate.parse(it.date) }
    Gamification.stats(events, today(), extraXp, extraDays)
}

// ---------- Atualização do app (GitHub Releases) ----------

data class AppUpdate(val version: String, val downloadUrl: String, val pageUrl: String)

const val RELEASES_API = "https://api.github.com/repos/joaosnet/klique-api/releases/latest"

/** Nova versão no GitHub, ou nulo se já estiver na última. */
suspend fun checkForUpdate(platform: AppPlatform, assetSuffix: String = ".apk"): AppUpdate? {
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
