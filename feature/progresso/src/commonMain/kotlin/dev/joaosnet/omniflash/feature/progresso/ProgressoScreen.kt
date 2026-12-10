package dev.joaosnet.omniflash.feature.progresso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.designsystem.AchievementTile
import dev.joaosnet.omniflash.core.designsystem.HeroCard
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.game.GameState
import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.game.Medal
import dev.joaosnet.omniflash.core.domain.game.Titles

/** Aba Progresso: heróis por matéria, patentes, medalhas, conquistas e causas de erro. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressoScreen(
    repository: OmniRepository,
    game: GameState?,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val events by remember { repository.observeReviewEvents() }.collectAsState(initial = emptyList())
    val causes = cards.groupingBy { it.cause.ifEmpty { "Sem causa anotada" } }.eachCount().entries.sortedByDescending { it.value }
    val ranks = game?.ranks.orEmpty()
    val rankByKey = ranks.associateBy { Heroes.key(it.progress.discipline) }

    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            SectionTitle("Seu progresso")
            Text("${cards.size} erro(s) virando acerto · ${events.size} revisão(ões) feitas", style = MaterialTheme.typography.bodyLarge)
            game?.player?.let { p ->
                val next = Titles.next(p.level)
                Text(
                    "Nível ${p.level} · ${p.title}" + (next?.let { (lv, t) -> " · próximo título: $t no nível $lv" } ?: " · título máximo! 👑"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (game != null) {
            item { SectionTitle("Heróis por matéria") }
            if (game.heroes.isEmpty()) {
                item { Text("Revise cards ou faça rodadas com a matéria preenchida para despertar seus heróis. ⚔️") }
            } else {
                item {
                    // 1 coluna no celular, até 3 numa janela larga.
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val cols = (maxWidth / 300.dp).toInt().coerceIn(1, 3)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            game.heroes.chunked(cols).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { h -> HeroCard(h, rankByKey[Heroes.key(h.discipline)], Modifier.weight(1f)) }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionTitle("Patentes por matéria (dominados / total)")
            if (ranks.isEmpty()) Text("Importe o CSV do Gran na aba Revisar.")
        }
        items(ranks, key = { it.progress.discipline }) { r ->
            val p = r.progress
            LabeledProgress(
                "${r.rank.emoji} ${p.discipline} · ${r.rank.label}",
                p.fraction,
                "${p.mastered}/${p.total} · ${p.due} p/ hoje" + (r.next?.let { " · ${it.emoji} em ${(it.minFraction * 100).toInt()}%" } ?: ""),
            )
        }

        if (game != null) {
            item {
                SectionTitle("Medalhas e chefões")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Medal.entries.forEach { m ->
                        Text("${m.emoji} ${game.medals[m] ?: 0}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                val won = game.battles.count { it.won }
                Text(
                    if (game.battles.isEmpty()) "Nenhum chefão enfrentado ainda: faça uma rodada de 20+ questões em Questões."
                    else "Chefões: $won vencido(s) de ${game.battles.size} · baús abertos: ${game.chestsOpened}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item {
                val unlocked = game.achievements.count { it.unlocked }
                SectionTitle("Conquistas · $unlocked/${game.achievements.size}")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    game.achievements.sortedByDescending { it.unlocked }.forEach { AchievementTile(it) }
                }
            }
        }

        item { if (causes.isNotEmpty()) SectionTitle("Causas dos erros") }
        items(causes, key = { it.key }) { (cause, count) ->
            LabeledProgress(cause, count.toFloat() / cards.size.coerceAtLeast(1), "$count", color = OmniColors.Wrong)
        }
        item { footer() }
    }
}
