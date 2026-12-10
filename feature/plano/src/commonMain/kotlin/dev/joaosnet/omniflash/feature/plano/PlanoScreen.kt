package dev.joaosnet.omniflash.feature.plano

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.SectionTitle

data class PlanItem(val id: String, val title: String, val minutes: Int)

/** Plano padrão (genérico). Próxima etapa: ler o plano do dia das notas do Obsidian. */
object DefaultPlan {
    val minimo = listOf(
        PlanItem("cards", "Revisar os cards vencidos (aba Revisar)", 20),
        PlanItem("questoes10", "10 questões cronometradas da matéria mais fraca", 40),
        PlanItem("resumo", "Ler 1 resumo ou mapa mental", 30),
        PlanItem("causas", "Anotar a causa de cada erro no Gran", 30),
    )
    val cheio = minimo + listOf(
        PlanItem("teoria", "Teoria da matéria de maior peso", 90),
        PlanItem("questoes30", "30 questões da banca no ritmo da prova", 110),
        PlanItem("leiseca", "Revisão ativa / lei seca", 60),
    )
}

/** Aba Hoje: plano mínimo (~2 h) ou cheio (5–6 h), com metas marcáveis. */
@Composable
fun PlanoScreen(repository: OmniRepository, modifier: Modifier = Modifier) {
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val today = remember { repository.today() }
    var full by remember { mutableStateOf(false) }
    val done = remember { mutableStateListOf<String>() }
    val items = if (full) DefaultPlan.cheio else DefaultPlan.minimo
    val total = items.sumOf { it.minutes }
    val doneMinutes = items.filter { it.id in done }.sumOf { it.minutes }
    val due = cards.count { it.isDue(today) }

    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            SectionTitle("Hoje · $today")
            Text(
                if (done.isEmpty()) "Dia de pouca energia? Comece só pelo primeiro item. 💪"
                else "Boa! Cada item conta para a sequência. 🔥",
                style = MaterialTheme.typography.bodyLarge,
            )
            if (due > 0) Text("$due card(s) esperando revisão.", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                FilterChip(selected = !full, onClick = { full = false }, label = { Text("Mínimo · ~2 h") })
                FilterChip(selected = full, onClick = { full = true }, label = { Text("Cheio · 5–6 h") })
            }
            LabeledProgress("Meta do dia", doneMinutes.toFloat() / total, "${doneMinutes / 60}h${(doneMinutes % 60).toString().padStart(2, '0')} de ${total / 60}h${(total % 60).toString().padStart(2, '0')}")
        }
        items(items, key = { it.id }) { item ->
            val checked = item.id in done
            Row(
                Modifier.fillMaxWidth().clickable { if (checked) done.remove(item.id) else done.add(item.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { if (it) done.add(item.id) else done.remove(item.id) })
                Text(item.title, Modifier.weight(1f))
                Text("${item.minutes} min", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
