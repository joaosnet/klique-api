package dev.joaosnet.omniflash.core.domain.quiz

import dev.joaosnet.omniflash.core.domain.game.Heroes

/** Questão de múltipla escolha lida de uma nota do Obsidian. [answer] é o índice da alternativa certa (0 = A). */
data class Question(
    val id: String,
    /** Matéria (vira um mundo da campanha). */
    val subject: String,
    /** Assunto (as fases do mundo saem daqui). */
    val topic: String,
    val stem: String,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    /** Título da nota de onde veio. */
    val source: String,
    /** Ordem de leitura (pasta, nota, número): define a ordem dos mundos e das fases. */
    val order: Int,
) {
    val answerLetter: Char get() = 'A' + answer
}

/**
 * Lê as questões de treino das notas Markdown do Mentor. Somente leitura: recebe o texto, nunca escreve na nota.
 *
 * Formato aceito:
 * ```
 * ## Assunto
 * **1.** Enunciado (ou **1. Enunciado todo em negrito**)
 * A) ... B) ... C) ...          (numa linha, com espaço ou " · ")
 * A) ...                         (ou uma por linha)
 * > [!answer]- Ver resposta
 * > **B.** Explicação → [[Nota]]
 * ```
 * A matéria vem do `materia:` do cabeçalho; o assunto, do `##` mais próximo (ou do título da nota).
 */
object QuestionNoteParser {
    private val stemStart = Regex("""^\*\*(\d{1,3})\.(.*)$""")
    private val optionStart = Regex("""^([A-E])\)\s*(.*)$""")
    private val answerLine = Regex("""^\*\*([A-E])[.)]?\*\*[.:]?\s*(.*)$""")
    private val wikiAlias = Regex("""\[\[([^\]|]+)\|([^\]]+)]]""")
    private val wiki = Regex("""\[\[([^\]]+)]]""")
    private val italic = Regex("""(?<![\w*])\*(?!\s)([^*]+?)(?<!\s)\*(?![\w*])""")

    /** Seções que não têm questões e encerram a anterior. */
    private val stopSections = listOf("notas relacionadas", "fontes", "referencias", "veja tambem")

    fun parse(markdown: String, fileName: String = "", fileOrder: Int = 0): List<Question> {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var body = 0
        val front = HashMap<String, String>()
        if (lines.firstOrNull()?.trim() == "---") {
            val end = (1 until lines.size).firstOrNull { lines[it].trim() == "---" }
            if (end != null) {
                for (i in 1 until end) {
                    val l = lines[i]
                    val colon = l.indexOf(':')
                    if (colon > 0 && !l.startsWith(" ") && !l.startsWith("-")) {
                        front[l.substring(0, colon).trim()] = l.substring(colon + 1).trim().trim('"', '\'').trim()
                    }
                }
                body = end + 1
            }
        }
        val title = front["title"]?.takeIf { it.isNotBlank() }
            ?: lines.drop(body).firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim()
            ?: fileName.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".md")
        val subject = front["materia"]?.takeIf { it.isNotBlank() } ?: title

        val out = mutableListOf<Question>()
        var topic = fallbackTopic(title)
        var inStop = false

        // Questão em montagem.
        var number = -1
        val stem = StringBuilder()
        val options = mutableListOf<String>()
        var answer = -1
        val explanation = StringBuilder()
        var state = 0 // 0 fora, 1 enunciado, 2 alternativas, 3 resposta (aguardando letra), 4 explicação

        fun flush() {
            if (number >= 0 && answer in options.indices && options.size >= 2 && stem.isNotBlank()) {
                val s = clean(stem.toString())
                out += Question(
                    id = idFor(subject, s),
                    subject = subject,
                    topic = topic,
                    stem = s,
                    options = options.map { clean(it) },
                    answer = answer,
                    explanation = clean(explanation.toString()),
                    source = title,
                    order = fileOrder * 1000 + out.size,
                )
            }
            number = -1; stem.clear(); options.clear(); answer = -1; explanation.clear(); state = 0
        }

        var inFence = false
        for (i in body until lines.size) {
            val raw = lines[i]
            val line = raw.trim()
            // Bloco de código (```python ... ```): fica no enunciado com a indentação, sem virar título ou alternativa.
            if (line.startsWith(FENCE)) {
                inFence = !inFence
                if (state == 1) stem.append('\n').append(FENCE)
                continue
            }
            if (inFence) {
                if (state == 1) stem.append('\n').append(raw.trimEnd())
                continue
            }
            if (line.startsWith("## ") || line.startsWith("# ")) {
                flush()
                val heading = line.trimStart('#').trim()
                val k = Heroes.key(heading)
                inStop = stopSections.any { k.startsWith(it) }
                topic = if (line.startsWith("# ") || k.startsWith("questoes")) fallbackTopic(title) else heading.replace("**", "")
                continue
            }
            if (inStop) continue

            val quoted = line.startsWith(">")
            val unquoted = if (quoted) line.trimStart('>', ' ', '\t') else line

            val start = stemStart.find(line)
            if (start != null) {
                flush()
                number = start.groupValues[1].toInt()
                stem.append(start.groupValues[2])
                state = 1
                continue
            }

            when (state) {
                1, 2 -> when {
                    quoted && unquoted.startsWith("[!answer", ignoreCase = true) -> state = 3
                    !quoted && optionStart.matches(line) -> {
                        options += splitOptions(line)
                        state = 2
                    }
                    line.isEmpty() -> Unit
                    // Texto de apoio citado ("> trecho") faz parte do enunciado.
                    quoted -> if (state == 1 && !unquoted.startsWith("[!")) stem.append('\n').append(unquoted)
                    state == 1 -> stem.append('\n').append(line)
                    // Continuação de uma alternativa longa.
                    options.isNotEmpty() -> options[options.lastIndex] = options.last() + " " + line
                }
                3 -> when {
                    !quoted && line.isNotEmpty() -> flush()
                    quoted -> answerLine.find(unquoted)?.let { m ->
                        answer = m.groupValues[1][0] - 'A'
                        explanation.append(m.groupValues[2])
                        state = 4
                    }
                }
                4 -> when {
                    quoted && unquoted.startsWith("[!") -> flush()
                    quoted -> if (unquoted.isNotEmpty()) explanation.append('\n').append(unquoted)
                    else -> flush()
                }
            }
        }
        flush()
        return out
    }

    /**
     * Uma linha pode trazer uma alternativa ("A) texto") ou várias ("A) x B) y" ou "A) x · B) y").
     * Só corta na próxima letra esperada, então "A) porque · por quê" continua inteira.
     */
    internal fun splitOptions(line: String): List<String> {
        val m = optionStart.find(line) ?: return emptyList()
        var letter = m.groupValues[1][0]
        var rest = m.groupValues[2]
        val out = mutableListOf<String>()
        while (true) {
            val next = letter + 1
            if (next > 'E') { out += rest; break }
            val cut = Regex("""\s+(?:·\s+)?${next}\)\s""").find(rest)
                ?: Regex("""\s+(?:·\s+)?${next}\)$""").find(rest)
            if (cut == null) { out += rest; break }
            out += rest.substring(0, cut.range.first)
            rest = rest.substring(cut.range.last + 1)
            letter = next
        }
        return out.map { it.trim().removeSuffix("·").trim() }
    }

    /** Marca de bloco de código. Fica no enunciado para a tela mostrar o código em fonte fixa. */
    const val FENCE = "```"

    /**
     * Tira a marcação do Markdown que não faz sentido no jogo: negrito, itálico, crases e links do Obsidian.
     * Blocos de código ficam intactos (com indentação) entre linhas [FENCE].
     */
    fun clean(text: String): String {
        val parts = text.split(FENCE)
        if (parts.size < 3) return cleanInline(text)
        val sb = StringBuilder()
        parts.forEachIndexed { i, p ->
            if (i % 2 == 1) {
                val code = p.split('\n').dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.joinToString("\n") { it.trimEnd() }
                sb.append('\n').append(FENCE).append('\n').append(code).append('\n').append(FENCE).append('\n')
            } else {
                sb.append(cleanInline(p))
            }
        }
        return sb.toString().trim()
    }

    /** Divide o enunciado em trechos de texto (false) e de código (true), para a tela. */
    fun segments(stem: String): List<Pair<Boolean, String>> =
        stem.split(FENCE).mapIndexedNotNull { i, p ->
            val t = if (i % 2 == 1) p.trim('\n') else p.trim()
            if (t.isBlank()) null else (i % 2 == 1) to t
        }

    private fun cleanInline(text: String): String {
        var t = wikiAlias.replace(text) { it.groupValues[2] }
        t = wiki.replace(t) { it.groupValues[1].substringAfterLast('/').substringBefore('#') }
        // Trechos de código (`=A1*$B$1`) ficam como estão, só sem as crases.
        val parts = t.split('`')
        t = parts.mapIndexed { i, p ->
            if (i % 2 == 1) p else italic.replace(p.replace("**", "").replace("__", "")) { it.groupValues[1] }
        }.joinToString("")
        return t.lines().joinToString("\n") { it.trim() }.trim()
    }

    /** Nota sem "##" de assunto: usa o título; "Questões de X" vira "Treino misto". */
    private fun fallbackTopic(title: String): String =
        if (Heroes.key(title).startsWith("questoes")) "Treino misto" else title

    /**
     * Enunciados iguais com alternativas diferentes ("Assinale a alternativa correta.") ganham id próprio,
     * senão uma questão apagaria a outra. Cópia exata (mesmas alternativas) continua com o mesmo id.
     */
    fun uniqueIds(questions: List<Question>): List<Question> {
        val seen = HashMap<String, List<String>>()
        return questions.map { q ->
            val prev = seen[q.id]
            when {
                prev == null -> q.also { seen[q.id] = q.options }
                prev == q.options -> q
                else -> {
                    var n = 1
                    var id: String
                    do {
                        id = idFor(q.subject, q.stem + "|" + q.options.joinToString("|") + if (n > 1) "|$n" else "")
                        n++
                    } while (seen[id].let { it != null && it != q.options })
                    seen[id] = q.options
                    q.copy(id = id)
                }
            }
        }
    }

    /** Id estável: a mesma questão tem o mesmo id no PC e no celular, mesmo se a nota mudar de pasta. */
    fun idFor(subject: String, stem: String): String {
        val norm = Heroes.key(subject) + "|" + Heroes.key(stem).filter { it.isLetterOrDigit() }
        var h = -0x340d631b7bdddcdbL // FNV-1a 64
        for (c in norm) {
            h = h xor c.code.toLong()
            h *= 0x100000001b3L
        }
        return "q" + h.toULong().toString(16).padStart(16, '0')
    }
}
