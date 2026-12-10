package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.questoes.ExamProfiles
import dev.joaosnet.omniflash.core.domain.questoes.PaceStatus
import dev.joaosnet.omniflash.core.domain.questoes.RoundPlan
import dev.joaosnet.omniflash.core.domain.questoes.formatClock
import kotlinx.coroutines.delay

/** Aba Questões: cronômetro de rodada no ritmo da prova (as questões em si são resolvidas no Gran, por enquanto). */
@Composable
fun QuestoesScreen(modifier: Modifier = Modifier) {
    var profile by remember { mutableStateOf(ExamProfiles.ALEPA) }
    var count by remember { mutableIntStateOf(10) }
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    var lastMark by remember { mutableIntStateOf(0) }
    val plan = RoundPlan(profile, count)
    val answered = right + wrong
    val finished = answered >= count

    LaunchedEffect(running) {
        while (running) {
            delay(1_000)
            elapsed++
        }
    }

    fun answer(correct: Boolean) {
        if (correct) right++ else wrong++
        lastMark = elapsed
        if (right + wrong >= count) running = false
    }

    fun reset() {
        running = false; elapsed = 0; right = 0; wrong = 0; lastMark = 0
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Rodada cronometrada")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExamProfiles.all.forEach { p ->
                FilterChip(selected = p == profile, onClick = { if (elapsed == 0) profile = p }, label = { Text("${p.name} · ${p.board}") })
            }
        }
        Text(
            "Prova: ${profile.questions} questões em ${profile.minutes / 60} h → ${formatClock(profile.secondsPerQuestion.toInt())} por questão",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 20, profile.questions).distinct().forEach { n ->
                FilterChip(selected = n == count, onClick = { if (elapsed == 0) count = n }, label = { Text("$n questões") })
            }
        }

        Text(formatClock(elapsed), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Text("Tempo da rodada: ${formatClock(plan.budgetSeconds)} · nesta questão: ${formatClock(elapsed - lastMark)}")
        val pace = plan.status(elapsed, answered)
        val (paceText, paceColor) = when (pace) {
            PaceStatus.ADIANTADO -> "Adiantado ⚡" to OmniColors.Right
            PaceStatus.NO_RITMO -> "No ritmo da prova ✅" to MaterialTheme.colorScheme.primary
            PaceStatus.ATRASADO -> "Atrasado: pule e volte depois ⏳" to OmniColors.Wrong
        }
        if (elapsed > 0) Text(paceText, color = paceColor, fontWeight = FontWeight.Bold)
        LabeledProgress("Respondidas", answered.toFloat() / count, "$answered/$count")

        if (finished) {
            SectionTitle("Fim da rodada 🎯")
            Text("Acertos: $right de $count (${right * 100 / count}%) em ${formatClock(elapsed)}.")
            Text("Anote a causa de cada erro no Gran: eles viram cards na aba Revisar.")
            Button(onClick = ::reset) { Text("Nova rodada") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { running = !running }, modifier = Modifier.weight(1f)) {
                    Text(if (running) "Pausar" else if (elapsed == 0) "Começar" else "Continuar")
                }
                OutlinedButton(onClick = ::reset, modifier = Modifier.weight(1f)) { Text("Zerar") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { answer(false) }, enabled = running,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Wrong), modifier = Modifier.weight(1f),
                ) { Text("✗ Errei") }
                Button(
                    onClick = { answer(true) }, enabled = running,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Right), modifier = Modifier.weight(1f),
                ) { Text("✓ Acertei") }
            }
        }
    }
}
