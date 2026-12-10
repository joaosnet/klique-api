package dev.joaosnet.omniflash.feature.progresso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.game.Gamification

/** Aba Progresso: domínio por matéria e causas de erro mais comuns. */
@Composable
fun ProgressoScreen(
    repository: OmniRepository,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val events by remember { repository.observeReviewEvents() }.collectAsState(initial = emptyList())
    val today = remember { repository.today() }
    val byDiscipline = Gamification.progressByDiscipline(cards, today)
    val causes = cards.groupingBy { it.cause.ifEmpty { "Sem causa anotada" } }.eachCount().entries.sortedByDescending { it.value }

    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            SectionTitle("Seu progresso")
            Text("${cards.size} erro(s) virando acerto · ${events.size} revisão(ões) feitas", style = MaterialTheme.typography.bodyLarge)
            SectionTitle("Por matéria (dominados / total)")
            if (byDiscipline.isEmpty()) Text("Importe o CSV do Gran na aba Revisar.")
        }
        items(byDiscipline, key = { it.discipline }) { p ->
            LabeledProgress(p.discipline, p.fraction, "${p.mastered}/${p.total} · ${p.due} p/ hoje")
        }
        item { if (causes.isNotEmpty()) SectionTitle("Causas dos erros") }
        items(causes, key = { it.key }) { (cause, count) ->
            LabeledProgress(cause, count.toFloat() / cards.size.coerceAtLeast(1), "$count", color = OmniColors.Wrong)
        }
        item { footer() }
    }
}
