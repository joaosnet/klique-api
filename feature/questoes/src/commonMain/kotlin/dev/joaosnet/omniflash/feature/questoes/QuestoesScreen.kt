package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.observeRounds
import dev.joaosnet.omniflash.core.data.saveRound
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.questoes.ExamProfiles
import dev.joaosnet.omniflash.core.domain.questoes.PaceStatus
import dev.joaosnet.omniflash.core.domain.questoes.RoundPlan
import dev.joaosnet.omniflash.core.domain.questoes.formatClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Aba Questões: rodada no ritmo da prova (as questões são resolvidas no Gran ou no papel; aqui conta o tempo e o placar). */
@Composable
fun QuestoesScreen(repository: OmniRepository, modifier: Modifier = Modifier) {
    var profileName by rememberSaveable { mutableStateOf(ExamProfiles.ALEPA.name) }
    val profile = ExamProfiles.byName(profileName)
    var count by rememberSaveable { mutableIntStateOf(10) }
    var discipline by rememberSaveable { mutableStateOf("") }
    var running by rememberSaveable { mutableStateOf(false) }
    var elapsed by rememberSaveable { mutableIntStateOf(0) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    var wrong by rememberSaveable { mutableIntStateOf(0) }
    var blank by rememberSaveable { mutableIntStateOf(0) }
    var lastMark by rememberSaveable { mutableIntStateOf(0) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val rounds by remember { repository.observeRounds() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val plan = RoundPlan(profile, count)
    val answered = right + wrong + blank
    val finished = answered >= count || (saved && answered > 0)

    LaunchedEffect(running) {
        while (running) {
            delay(1_000)
            elapsed++
        }
    }

    fun save() {
        if (saved || answered == 0) return
        saved = true
        running = false
        scope.launch { repository.saveRound(profile.name, discipline, count, right, wrong, blank, elapsed) }
    }

    fun answer(kind: Int) {
        when (kind) { 1 -> right++; -1 -> wrong++; else -> blank++ }
        lastMark = elapsed
        if (right + wrong + blank >= count) save()
    }

    fun reset() {
        running = false; elapsed = 0; right = 0; wrong = 0; blank = 0; lastMark = 0; saved = false
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Rodada cronometrada")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ExamProfiles.all.forEach { p ->
                FilterChip(selected = p == profile, onClick = { if (elapsed == 0) profileName = p.name }, label = { Text("${p.name} · ${p.board}") })
            }
        }
        Text(
            "Prova: ${profile.questions} ${if (profile.wrongCancelsRight) "itens C/E" else "questões"} em ${formatClock(profile.minutes * 60)} → " +
                "${formatClock(profile.secondsPerQuestion.toInt())} por questão" +
                if (profile.wrongCancelsRight) ". Um erro anula um acerto: na dúvida real, deixe em branco." else "",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf(5, 10, 20, 30, profile.questions).distinct().forEach { n ->
                FilterChip(selected = n == count, onClick = { if (elapsed == 0) count = n }, label = { Text("$n") })
            }
        }
        OutlinedTextField(
            value = discipline, onValueChange = { discipline = it }, singleLine = true, enabled = elapsed == 0,
            label = { Text("Matéria (opcional)") }, modifier = Modifier.fillMaxWidth(),
        )

        Text(formatClock(elapsed), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Text("Tempo da rodada: ${formatClock(plan.budgetSeconds)} · nesta questão: ${formatClock(elapsed - lastMark)}")
        val (paceText, paceColor) = when (plan.status(elapsed, answered)) {
            PaceStatus.ADIANTADO -> "Adiantado ⚡" to OmniColors.Right
            PaceStatus.NO_RITMO -> "No ritmo da prova ✅" to MaterialTheme.colorScheme.primary
            PaceStatus.ATRASADO -> "Atrasado: pule e volte depois ⏳" to OmniColors.Wrong
        }
        if (elapsed > 0 && !finished) Text(paceText, color = paceColor, fontWeight = FontWeight.Bold)
        LabeledProgress("Respondidas", answered.toFloat() / count, "$answered/$count")

        if (finished) {
            SectionTitle("Fim da rodada 🎯")
            val net = if (profile.wrongCancelsRight) " · nota líquida ${right - wrong}" else ""
            Text("Acertos: $right · erros: $wrong${if (blank > 0) " · brancos: $blank" else ""}$net em ${formatClock(elapsed)}.")
            Text("Rodada salva. Erros com causa e regra viram cards: anote no Gran ou em Revisar → Anotar erro.")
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
                    onClick = { answer(-1) }, enabled = running,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Wrong), modifier = Modifier.weight(1f),
                ) { Text("✗ Errei") }
                if (profile.wrongCancelsRight) {
                    OutlinedButton(onClick = { answer(0) }, enabled = running, modifier = Modifier.weight(1f)) { Text("Branco") }
                }
                Button(
                    onClick = { answer(1) }, enabled = running,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Right), modifier = Modifier.weight(1f),
                ) { Text("✓ Acertei") }
            }
            if (answered > 0) TextButton(onClick = ::save) { Text("Encerrar e salvar com $answered respondida(s)") }
        }

        if (rounds.isNotEmpty()) {
            SectionTitle("Últimas rodadas")
            rounds.take(10).forEach { r ->
                val p = ExamProfiles.byName(r.profileName)
                Text(
                    "${r.date.day.toString().padStart(2, '0')}/${(r.date.month.ordinal + 1).toString().padStart(2, '0')} · ${r.profileName}" +
                        (if (r.discipline.isNotBlank()) " · ${r.discipline}" else "") +
                        " · ${r.right}/${r.answered} (${(r.accuracy * 100).toInt()}%)" +
                        (if (p.wrongCancelsRight) " · líquida ${r.score(p)}" else "") +
                        " · ${formatClock(r.elapsedSeconds)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
