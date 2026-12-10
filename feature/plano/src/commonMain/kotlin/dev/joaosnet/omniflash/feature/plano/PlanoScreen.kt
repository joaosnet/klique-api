package dev.joaosnet.omniflash.feature.plano

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.goalId
import dev.joaosnet.omniflash.core.data.observeChecks
import dev.joaosnet.omniflash.core.data.observePlanDay
import dev.joaosnet.omniflash.core.data.setGoal
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.plan.PlanMode
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/** Plano usado quando a nota do Mentor não tem o dia de hoje. */
object DefaultPlan {
    val minimo = listOf(
        "Revisar os cards vencidos (aba Revisar)",
        "10 questões cronometradas da matéria mais fraca",
        "Ler 1 resumo ou mapa mental",
        "Anotar a causa e a regra de 1 linha de cada erro",
    )
    val cheio = minimo + listOf(
        "Teoria da matéria de maior peso",
        "30 questões da banca no ritmo da prova",
        "Revisão ativa / lei seca",
    )
}

private val weekdays = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")

/** Aba Hoje: plano mínimo (~2 h) ou cheio (5–6 h) do dia, com metas marcáveis que valem XP e sequência. */
@Composable
fun PlanoScreen(repository: OmniRepository, modifier: Modifier = Modifier) {
    val today = remember { repository.today() }
    val tomorrow = remember(today) { today.plus(1, DateTimeUnit.DAY) }
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val plan by remember(today) { repository.observePlanDay(today) }.collectAsState(initial = null)
    val next by remember(tomorrow) { repository.observePlanDay(tomorrow) }.collectAsState(initial = null)
    val checks by remember { repository.observeChecks() }.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(PlanMode.MINIMO) }

    // No cheio, as metas do mínimo vêm primeiro (o cheio da nota é "mínimo + extras").
    val minimum = plan?.minimum ?: DefaultPlan.minimo
    val goals = when (mode) {
        PlanMode.MINIMO -> minimum
        PlanMode.CHEIO -> if (plan != null) minimum + plan!!.full else DefaultPlan.cheio
    }.distinct()
    val doneCount = goals.count { g -> checks[goalId(today, if (g in minimum) PlanMode.MINIMO else mode, g)] == true }
    val due = cards.count { it.isDue(today) }

    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            SectionTitle("Hoje · ${weekdays[today.dayOfWeek.ordinal]} ${today.day.toString().padStart(2, '0')}/${today.month.ordinal + 1}")
            Text(
                when {
                    goals.isNotEmpty() && doneCount == goals.size -> "Dia completo! 🏆"
                    doneCount == 0 -> "Dia de pouca energia? Comece só pela primeira meta. 💪"
                    else -> "Boa! Cada meta vale ${Gamification.XP_GOAL} XP e conta para a sequência. 🔥"
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                if (plan != null) "Plano do Mentor para hoje." else "Sem plano do Mentor para hoje: usando o plano padrão.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (due > 0) Text("$due card(s) esperando revisão.", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                FilterChip(selected = mode == PlanMode.MINIMO, onClick = { mode = PlanMode.MINIMO }, label = { Text("Mínimo · ~2 h") })
                FilterChip(selected = mode == PlanMode.CHEIO, onClick = { mode = PlanMode.CHEIO }, label = { Text("Cheio · 5–6 h") })
            }
            LabeledProgress("Metas", if (goals.isEmpty()) 0f else doneCount.toFloat() / goals.size, "$doneCount/${goals.size}")
        }
        itemsIndexed(goals, key = { i, g -> "$i|$g" }) { _, goal ->
            val goalMode = if (goal in minimum) PlanMode.MINIMO else mode
            val checked = checks[goalId(today, goalMode, goal)] == true
            fun toggle(v: Boolean) = scope.launch { repository.setGoal(today, goalMode, goal, v) }
            Row(
                Modifier.fillMaxWidth().clickable { toggle(!checked) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { toggle(it) })
                Text(
                    goal,
                    Modifier.weight(1f),
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                    color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        next?.let { n ->
            item {
                SectionTitle("Amanhã")
                Text(n.minimum.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
