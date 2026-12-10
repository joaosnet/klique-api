package dev.joaosnet.omniflash.core.domain.plan

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Plano de um dia: metas do mínimo (~2 h) e do cheio (5–6 h). */
data class PlanDay(
    val date: LocalDate,
    val minimum: List<String>,
    val full: List<String>,
)

enum class PlanMode { MINIMO, CHEIO }

/**
 * Lê as tabelas "| **Dia DD/MM** | mínimo | cheio |" de uma nota Markdown do plano.
 * Somente leitura: recebe o texto, nunca escreve na nota.
 * Notas de ajuste em itálico "*(...)*" saem; links [[nota|texto]] viram só o texto.
 */
object PlanNoteParser {
    private val dayCell = Regex("""^\*\*\s*[A-Za-zÀ-ú]{3}\.?\s+(\d{1,2})/(\d{1,2})\s*\*\*$""")
    private val italicNote = Regex("""\*\([^)]*(\([^)]*\)[^)]*)*\)\*""")
    private val wikiAlias = Regex("""\[\[([^\]|]+)\|([^\]]+)]]""")
    private val wiki = Regex("""\[\[([^\]]+)]]""")
    private val bold = Regex("""\*\*|__""")

    fun parse(markdown: String, today: LocalDate): List<PlanDay> {
        val days = linkedMapOf<LocalDate, PlanDay>()
        markdown.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (!line.startsWith("|")) return@forEach
            val cells = splitRow(line)
            if (cells.size < 3) return@forEach
            val m = dayCell.find(cells[0].trim()) ?: return@forEach
            val date = resolveDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), today) ?: return@forEach
            days[date] = PlanDay(date, goals(cells[1]), goals(cells[2]))
        }
        return days.values.toList()
    }

    /** Divide a linha da tabela respeitando "\|" (barra escapada dentro de links). */
    internal fun splitRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var i = 0
        val body = line.trim().removePrefix("|").removeSuffix("|")
        while (i < body.length) {
            val c = body[i]
            if (c == '\\' && i + 1 < body.length && body[i + 1] == '|') {
                sb.append('|'); i += 2; continue
            }
            if (c == '|') { cells += sb.toString(); sb.clear() } else sb.append(c)
            i++
        }
        cells += sb.toString()
        return cells
    }

    internal fun goals(cell: String): List<String> {
        var text = italicNote.replace(cell, " ")
        text = wikiAlias.replace(text) { it.groupValues[2] }
        text = wiki.replace(text) { it.groupValues[1].substringAfterLast('/') }
        text = bold.replace(text, "")
        return splitTopLevel(text.replace("<br/>", "<br>"))
            .map { it.trim().removePrefix("+").trim().trimEnd('.').trim() }
            .filter { it.length > 1 }
    }

    /** Separa por " · " e "<br>", mas nunca dentro de parênteses: "(10 Port · 10 Leg)" fica inteiro. */
    private fun splitTopLevel(text: String): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("<br>", i) -> {
                    parts += sb.toString(); sb.clear(); depth = 0; i += 4; continue
                }
                depth == 0 && text.startsWith(" · ", i) -> {
                    parts += sb.toString(); sb.clear(); i += 3; continue
                }
                text[i] == '(' -> depth++
                text[i] == ')' -> depth = (depth - 1).coerceAtLeast(0)
            }
            sb.append(text[i])
            i++
        }
        parts += sb.toString()
        return parts
    }

    /** O plano cobre semanas perto de hoje: escolhe o ano que deixa a data mais perto de hoje. */
    internal fun resolveDate(day: Int, month: Int, today: LocalDate): LocalDate? =
        listOf(today.year - 1, today.year, today.year + 1)
            .mapNotNull { y -> runCatching { LocalDate(y, month, day) }.getOrNull() }
            .minByOrNull { kotlin.math.abs(it.daysUntil(today)) }
}
