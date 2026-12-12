package dev.joaosnet.omniflash.core.domain.cards

import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.model.SrsState
import dev.joaosnet.omniflash.core.domain.quiz.QuestionNoteParser
import kotlinx.datetime.LocalDate

/** Cartão de erro escrito numa nota do Obsidian ("- [ ] **1. Título.** pergunta" + "> [!check]- Resposta"). */
data class ObsidianCard(
    val id: String,
    val discipline: String,
    val title: String,
    val question: String,
    val answer: String,
    val rule: String,
    /** Marcado `[x]`: acertou de primeira, não vira Boss. */
    val done: Boolean,
    val date: LocalDate?,
    val board: String,
)

/**
 * Lê os cartões de erro das notas. Somente leitura: recebe o texto, nunca escreve na nota.
 * Só os cartões ainda desmarcados (`[ ]`) viram card no app; o progresso da revisão fica no app.
 */
object ObsidianCards {
    private val cardLine = Regex("""^\s*-\s*\[([ xX])]\s+(.*)$""")
    private val boldHead = Regex("""^\*\*(.+?)\*\*\s*(.*)$""")
    private val number = Regex("""^\d{1,3}[.)]\s*""")
    private val ruleMark = Regex("""\*\*(Regra|Gatilho|Teste|Dica):\*\*\s*(.*)""", RegexOption.IGNORE_CASE)
    private val frontDate = Regex("""^data:\s*(\d{4}-\d{2}-\d{2})""")

    fun isCardNote(fileName: String, text: String): Boolean =
        "[!check]" in text && Heroes.key(fileName).let { "cart" in it && "erro" in it }

    fun parse(markdown: String, fileName: String): List<ObsidianCard> {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var date: LocalDate? = null
        var title = fileName.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".md")
        var discipline = ""
        val out = mutableListOf<ObsidianCard>()

        var open: Triple<Boolean, String, String>? = null // done, título, pergunta
        val answer = StringBuilder()
        var inAnswer = false

        fun flush() {
            val (done, head, question) = open ?: return
            val ans = QuestionNoteParser.clean(answer.toString())
            val ruleRaw = ruleMark.find(answer.toString())?.groupValues?.get(2)
            val rule = QuestionNoteParser.clean(ruleRaw ?: ans.lineSequence().firstOrNull().orEmpty()).take(240)
            val board = title.substringAfterLast(" - ", "").trim()
            val disc = discipline.ifBlank { board.ifBlank { "Cartões do Obsidian" } }
            out += ObsidianCard(
                id = "obs-" + QuestionNoteParser.idFor(fileName, "$disc|$head|$question").removePrefix("q"),
                discipline = disc,
                title = head,
                question = question,
                answer = ans,
                rule = rule,
                done = done,
                date = date,
                board = board,
            )
            open = null
            answer.clear()
            inAnswer = false
        }

        lines.forEachIndexed { i, raw ->
            val line = raw.trimEnd()
            if (i > 0 && date == null) frontDate.find(line.trim())?.let { date = runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }
            when {
                line.startsWith("# ") -> title = line.removePrefix("# ").trim()
                line.startsWith("## ") -> {
                    flush()
                    discipline = line.removePrefix("## ").substringBefore(" - ").trim()
                }
                cardLine.matches(line) -> {
                    flush()
                    val m = cardLine.find(line)!!
                    val body = m.groupValues[2].trim()
                    val b = boldHead.find(body)
                    val head = QuestionNoteParser.clean((b?.groupValues?.get(1) ?: body).replace(number, "")).trim().removeSuffix(".")
                    val q = QuestionNoteParser.clean(b?.groupValues?.get(2).orEmpty())
                    open = Triple(m.groupValues[1] != " ", head, q)
                }
                open != null && line.trimStart().startsWith(">") -> {
                    val content = line.trimStart().removePrefix(">").trim()
                    if (content.startsWith("[!")) inAnswer = true
                    else if (inAnswer) answer.append(content).append('\n')
                }
                open != null && line.isBlank() -> Unit
                open != null && !line.startsWith(" ") -> flush()
            }
        }
        flush()
        return out.distinctBy { it.id }
    }

    /** Cartão desmarcado vira card de erro (vence hoje na primeira leitura). */
    fun toErrorCard(card: ObsidianCard, today: LocalDate, nowMillis: Long) = ErrorCard(
        id = card.id,
        questionId = "",
        discipline = card.discipline,
        subject = listOf(card.title, card.question).filter { it.isNotBlank() }.joinToString(". ").take(400),
        board = card.board,
        year = null,
        cause = "Cartão do Obsidian",
        rule = card.rule,
        link = "",
        firstWrongDate = card.date?.takeIf { it <= today } ?: today,
        attempts = 1,
        wrongCount = 1,
        lastAttemptCorrect = false,
        srs = SrsState(dueDate = today),
        updatedAtMillis = nowMillis,
    )
}
