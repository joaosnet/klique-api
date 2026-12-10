package dev.joaosnet.omniflash.core.domain.csv

import dev.joaosnet.omniflash.core.domain.model.GranAttempt
import dev.joaosnet.omniflash.core.domain.time.Belem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

data class GranParseResult(val attempts: List<GranAttempt>, val skippedLines: Int)

/**
 * Lê o CSV do Gran pelo cabeçalho (aceita colunas extras e em outra ordem).
 * Colunas esperadas: uid, data, hora, questao_id, disciplina, assunto, banca, ano, acertou, causa, aparelho, link
 * (+ opcionais: sessao, concurso, tempo_s). A hora vem em UTC e é convertida para Belém.
 */
object GranCsvParser {
    private val required = listOf("questao_id", "data", "acertou")

    fun parse(text: String): GranParseResult {
        val rows = CsvReader.parse(text)
        if (rows.isEmpty()) return GranParseResult(emptyList(), 0)
        val header = rows.first().map { it.trim().lowercase() }
        val index = header.withIndex().associate { it.value to it.index }
        val missing = required.filterNot { it in index }
        require(missing.isEmpty()) { "CSV sem as colunas: ${missing.joinToString()}" }

        fun List<String>.col(name: String): String =
            index[name]?.let { getOrNull(it) }?.trim().orEmpty()

        var skipped = 0
        val attempts = rows.drop(1).mapNotNull { r ->
            val questionId = r.col("questao_id")
            val rawDate = runCatching { LocalDate.parse(r.col("data")) }.getOrNull()
            val correct = parseBool(r.col("acertou"))
            if (questionId.isEmpty() || rawDate == null || correct == null) {
                skipped++
                return@mapNotNull null
            }
            val utcTime = r.col("hora").takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            val local = utcTime?.let { Belem.fromUtc(rawDate, it) }
            GranAttempt(
                uid = r.col("uid").ifEmpty { "$questionId-$rawDate-${r.col("hora")}" },
                date = local?.date ?: rawDate,
                time = local?.time,
                questionId = questionId,
                discipline = r.col("disciplina").ifEmpty { "Sem matéria" },
                subject = r.col("assunto"),
                board = r.col("banca"),
                year = r.col("ano").toIntOrNull(),
                correct = correct,
                cause = r.col("causa"),
                device = r.col("aparelho"),
                link = r.col("link"),
                session = r.col("sessao"),
                contest = r.col("concurso"),
                timeSeconds = r.col("tempo_s").toIntOrNull(),
            )
        }
        return GranParseResult(attempts, skipped)
    }

    fun parseBool(value: String): Boolean? = when (value.trim().lowercase()) {
        "sim", "s", "true", "1", "certo", "acertou" -> true
        "nao", "não", "n", "false", "0", "errado", "errou" -> false
        else -> null
    }
}
