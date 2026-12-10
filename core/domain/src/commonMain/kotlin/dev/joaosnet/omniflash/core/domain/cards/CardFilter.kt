package dev.joaosnet.omniflash.core.domain.cards

import dev.joaosnet.omniflash.core.domain.model.ErrorCard

/** Uma opção de filtro com quantos cards ela tem. */
data class FilterOption(val value: String, val count: Int)

/**
 * Filtros da aba Revisar: banca/concurso e matéria, que se combinam.
 * Serve para focar na prova da vez (ex.: só os erros da Fundação CETAP antes da ALEPA).
 */
object CardFilter {

    /** Bancas (ou concursos, quando o CSV não traz a banca) com mais cards primeiro; cards sem banca ficam de fora. */
    fun boards(cards: List<ErrorCard>): List<FilterOption> = options(cards) { it.board }

    /** Matérias dos cards já filtrados pela banca, com mais cards primeiro. */
    fun disciplines(cards: List<ErrorCard>, board: String?): List<FilterOption> =
        options(apply(cards, board = board, discipline = null)) { it.discipline }

    /** Filtro nulo (ou que não existe mais nos cards) = todos. */
    fun apply(cards: List<ErrorCard>, board: String?, discipline: String?): List<ErrorCard> =
        cards.filter { (board == null || it.board == board) && (discipline == null || it.discipline == discipline) }

    /** Banca salva que não aparece mais em nenhum card volta para "todas", para não esconder a revisão. */
    fun validBoard(cards: List<ErrorCard>, saved: String?): String? =
        saved?.takeIf { s -> s.isNotBlank() && cards.any { it.board == s } }

    private fun options(cards: List<ErrorCard>, key: (ErrorCard) -> String): List<FilterOption> =
        cards.map(key).filter { it.isNotBlank() }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { FilterOption(it.key, it.value) }
}
