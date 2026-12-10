package dev.joaosnet.omniflash.core.domain.cards

import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.GranAttempt
import dev.joaosnet.omniflash.core.domain.model.SrsState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Transforma tentativas em cards de erro. Cada questão errada pelo menos uma vez vira um card.
 * Reimportar o mesmo CSV não duplica nada e não perde o progresso da revisão (SRS e regra).
 */
object ErrorCardBuilder {

    /** Devolve só os cards novos ou que mudaram. */
    fun merge(
        existing: Map<String, ErrorCard>,
        attempts: List<GranAttempt>,
        today: LocalDate,
        nowMillis: Long,
    ): List<ErrorCard> {
        val distinct = attempts.distinctBy { it.uid }
        return distinct.groupBy { it.questionId }.mapNotNull { (questionId, list) ->
            val sorted = list.sortedWith(compareBy({ it.date }, { it.time ?: LocalTime(0, 0) }))
            val wrong = sorted.filterNot { it.correct }
            val id = ErrorCard.idFor(questionId)
            val old = existing[id]
            if (wrong.isEmpty() && old == null) return@mapNotNull null
            val last = sorted.last()
            fun pick(f: (GranAttempt) -> String) = sorted.lastOrNull { f(it).isNotBlank() }?.let(f).orEmpty()
            val candidate = ErrorCard(
                id = id,
                questionId = questionId,
                discipline = pick { it.discipline }.ifEmpty { old?.discipline.orEmpty() },
                subject = pick { it.subject }.ifEmpty { old?.subject.orEmpty() },
                // Sem banca no CSV (histórico de simulados), o concurso serve para filtrar.
                board = pick { it.board }.ifEmpty { pick { it.contest } }.ifEmpty { old?.board.orEmpty() },
                year = sorted.lastOrNull { it.year != null }?.year ?: old?.year,
                // A causa escrita/editada no app vale mais que a do CSV.
                cause = old?.cause?.takeIf { it.isNotBlank() } ?: wrong.lastOrNull { it.cause.isNotBlank() }?.cause.orEmpty(),
                rule = old?.rule.orEmpty(),
                link = pick { it.link }.ifEmpty { old?.link.orEmpty() },
                firstWrongDate = listOfNotNull(wrong.firstOrNull()?.date, old?.firstWrongDate).minOrNull() ?: last.date,
                attempts = maxOf(sorted.size, old?.attempts ?: 0),
                wrongCount = maxOf(wrong.size, old?.wrongCount ?: 0),
                lastAttemptCorrect = last.correct,
                srs = old?.srs ?: SrsState(dueDate = today),
                updatedAtMillis = nowMillis,
            )
            candidate.takeIf { old == null || it.copy(updatedAtMillis = old.updatedAtMillis) != old }
        }
    }
}
