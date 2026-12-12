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
import dev.joaosnet.omniflash.core.data.addManualCard
import dev.joaosnet.omniflash.core.data.observeRounds
import dev.joaosnet.omniflash.core.data.saveRound
import dev.joaosnet.omniflash.core.designsystem.AddErrorDialog
import dev.joaosnet.omniflash.core.designsystem.BossBar
import dev.joaosnet.omniflash.core.designsystem.LabeledProgress
import dev.joaosnet.omniflash.core.designsystem.rememberFeedback
import dev.joaosnet.omniflash.core.domain.cards.CardFilter
import dev.joaosnet.omniflash.core.domain.game.Bosses
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.game.Medals
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.questoes.RoundResult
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
    // Erros da rodada que já viraram card (o resto pode ser anotado no fim).
    var noted by rememberSaveable { mutableIntStateOf(0) }
    var noting by remember { mutableStateOf(false) }
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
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

    val feedback = rememberFeedback()
    val boss = remember(profileName, discipline, count) { Bosses.forSeed(Bosses.seed(profile.name, discipline, count)) }
    val bossFight = count >= Bosses.MIN_QUESTIONS
    // Golpes para vencer: 60% de acerto sobre a rodada toda.
    val bossMaxHp = (count * Bosses.WIN_ACCURACY + 0.999f).toInt()
    // Resultado da rodada atual (para medalha e chefão), sem depender do banco.
    val today = remember { repository.today() }
    val result = RoundResult("", today, profile.name, discipline, count, right, wrong, blank, elapsed, 0)

    fun save() {
        if (saved || answered == 0) return
        saved = true
        running = false
        if (Bosses.isBoss(result)) {
            if (Bosses.won(result)) feedback.big(Sfx.BOSS_WIN) else feedback.play(Sfx.BOSS_LOSE)
        }
        scope.launch { repository.saveRound(profile.name, discipline, count, right, wrong, blank, elapsed) }
    }

    fun answer(kind: Int) {
        when (kind) { 1 -> feedback.right(); -1 -> feedback.wrong(); else -> feedback.tap() }
        when (kind) { 1 -> right++; -1 -> wrong++; else -> blank++ }
        lastMark = elapsed
        if (right + wrong + blank >= count) save()
    }

    fun reset() {
        running = false; elapsed = 0; right = 0; wrong = 0; blank = 0; lastMark = 0; saved = false; noted = 0; noting = false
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

        if (bossFight) {
            BossBar(boss, hp = (bossMaxHp - right).coerceAtLeast(0), maxHp = bossMaxHp)
            Text(
                "Simulado de $count+ questões é luta de chefão: vencer dá +${GameEngine.XP_BOSS} XP" +
                    if (discipline.isNotBlank()) " e perder tira ${Heroes.XP_LOST_BOSS} XP só do herói de ${discipline.trim()}."
                    else ". Informe a matéria para o herói dela ganhar (ou perder) XP.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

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
            Medals.forRound(result)?.let { m ->
                Text("${m.emoji} Medalha de ${m.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (Bosses.isBoss(result)) {
                val hero = discipline.isNotBlank()
                if (Bosses.won(result)) {
                    Text(
                        "${boss.emoji} Você venceu o ${boss.name}! +${GameEngine.XP_BOSS} XP" + if (hero) " para você e para o herói." else ".",
                        color = OmniColors.Right, fontWeight = FontWeight.Bold,
                    )
                } else {
                    Text(
                        "${boss.emoji} O ${boss.name} venceu desta vez." +
                            if (hero) " O herói de ${discipline.trim()} perdeu ${Heroes.XP_LOST_BOSS} XP; seu nível geral não cai." else " Seu nível não cai.",
                        color = OmniColors.Wrong, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (wrong > noted) {
                Text("Rodada salva. Anote cada erro com a causa e a regra: ele vira card na revisão de hoje.")
                Button(
                    onClick = { noting = true },
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Fire),
                ) { Text("📝 Anotar erro ${noted + 1} de $wrong", fontWeight = FontWeight.Bold) }
            } else if (noted > 0) {
                Text("✅ $noted erro(s) viraram cards: já estão em Revisar para hoje.", color = OmniColors.Right, fontWeight = FontWeight.Bold)
            } else {
                Text("Rodada salva.")
            }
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
                val tag = listOfNotNull(
                    Medals.forRound(r)?.emoji,
                    if (Bosses.isBoss(r)) Bosses.forRound(r).emoji + if (Bosses.won(r)) "✓" else "✗" else null,
                ).joinToString(" ")
                Text(
                    (if (tag.isNotEmpty()) "$tag · " else "") +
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

    if (noting) {
        AddErrorDialog(
            title = "Anotar erro ${noted + 1} de $wrong",
            discipline = discipline.trim(),
            board = CardFilter.boardFor(cards, profile.board),
            onDismiss = { noting = false },
            onSave = { e ->
                scope.launch { repository.addManualCard(e.discipline, e.subject, e.board, e.cause, e.rule, e.link) }
                noted++
                noting = false
            },
        )
    }
}
