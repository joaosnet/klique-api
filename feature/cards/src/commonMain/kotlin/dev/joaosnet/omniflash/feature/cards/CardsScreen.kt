package dev.joaosnet.omniflash.feature.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.CsvFile
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.addManualCard
import dev.joaosnet.omniflash.core.data.deleteCard
import dev.joaosnet.omniflash.core.data.editCard
import dev.joaosnet.omniflash.core.data.observeSettings
import dev.joaosnet.omniflash.core.data.setSetting
import dev.joaosnet.omniflash.core.data.Settings
import dev.joaosnet.omniflash.core.domain.cards.CardFilter
import dev.joaosnet.omniflash.core.domain.cards.FinalReview
import kotlinx.datetime.LocalDate
import dev.joaosnet.omniflash.core.designsystem.Bar
import dev.joaosnet.omniflash.core.designsystem.KeyCommand
import dev.joaosnet.omniflash.core.designsystem.LocalHasKeyboard
import dev.joaosnet.omniflash.core.designsystem.LocalKeyCommands
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.designsystem.SwipeCard
import dev.joaosnet.omniflash.core.designsystem.rememberFeedback
import dev.joaosnet.omniflash.core.domain.game.Combo
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.GameState
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import kotlinx.coroutines.launch

/** Aba Revisar: importa o CSV do Gran, mostra os cards vencidos para arrastar e a lista de todos os erros. */
@Composable
fun CardsScreen(repository: OmniRepository, source: GranCsvSource, game: GameState?, modifier: Modifier = Modifier) {
    val feedback = rememberFeedback()
    // null = banco ainda carregando (evita piscar "Importe o CSV" ao abrir).
    val loaded by remember { repository.observeCards() }.collectAsState(initial = null)
    val all = loaded.orEmpty()
    val scope = rememberCoroutineScope()
    val today = remember { repository.today() }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ErrorCard?>(null) }
    var adding by remember { mutableStateOf(false) }
    val settings by remember { repository.observeSettings() }.collectAsState(initial = emptyMap())
    val board = CardFilter.validBoard(all, settings[Settings.CARD_BOARD])
    val boards = remember(all) { CardFilter.boards(all) }
    val disciplines = remember(all, board) { CardFilter.disciplines(all, board) }
    val discipline = filter?.takeIf { f -> disciplines.any { it.value == f } }
    val cards = CardFilter.apply(all, board, discipline)
    val due = cards.filter { it.isDue(today) }
    fun dueIn(option: List<ErrorCard>) = option.count { it.isDue(today) }
    // Revisão final: todos os erros do filtro (não só os de hoje), do mais fraco ao mais firme.
    val reviewedToday by remember { repository.observeReviewedOn(today) }.collectAsState(initial = emptySet())
    val examDate = settings[Settings.EXAM_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val daysLeft = FinalReview.daysToExam(examDate, today)
    val finalWeek = FinalReview.isFinalWeek(examDate, today)
    var finalMode by remember { mutableStateOf(false) }
    val finalQueue = FinalReview.queue(cards, reviewedToday)
    val ahead = finalQueue.count { !it.isDue(today) }

    fun runImport(read: suspend () -> List<CsvFile>) {
        if (busy) return
        scope.launch {
            busy = true
            message = runCatching {
                val files = read()
                if (files.isEmpty()) "Nenhum arquivo escolhido." else repository.importCsv(files).message()
            }.getOrElse { "Erro ao importar: ${it.message}" }
            busy = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Button(onClick = { runImport { source.pick() } }, enabled = !busy) { Text("Importar CSV do Gran") }
                source.autoLoadLabel?.let {
                    OutlinedButton(onClick = { runImport { source.autoLoad() } }, enabled = !busy) { Text("Reler") }
                }
                OutlinedButton(onClick = { adding = true }) { Text("+ Anotar erro") }
            }
            source.autoLoadLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            if (boards.size > 1 || (boards.size == 1 && boards.single().count < all.size)) {
                // Foco na prova: só os erros de uma banca/concurso. Fica salvo até trocar.
                fun setBoard(value: String?) = scope.launch { repository.setSetting(Settings.CARD_BOARD, value.orEmpty()) }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                ) {
                    Text("🎯 Banca", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FilterChip(selected = board == null, onClick = { setBoard(null) }, label = { Text("Todas (${dueIn(all)})") })
                    boards.forEach { b ->
                        val n = dueIn(all.filter { it.board == b.value })
                        FilterChip(
                            selected = board == b.value,
                            onClick = { setBoard(if (board == b.value) null else b.value) },
                            label = { Text("${b.value} ($n)") },
                        )
                    }
                }
            }
            if (disciplines.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                ) {
                    Text("📚 Matéria", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FilterChip(selected = discipline == null, onClick = { filter = null }, label = { Text("Todas") })
                    disciplines.forEach { d ->
                        FilterChip(
                            selected = discipline == d.value,
                            onClick = { filter = if (discipline == d.value) null else d.value },
                            label = { Text(d.value) },
                        )
                    }
                }
            }
            if (board != null || discipline != null) {
                Text(
                    "Mostrando ${cards.size} de ${all.size} erros · ${due.size} para hoje",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        item {
            SectionTitle(
                when {
                    finalMode -> "⚡ Revisão final · ${finalQueue.size} card(s)"
                    due.isEmpty() -> "Revisão de hoje"
                    else -> "Revisão de hoje · ${due.size} card(s)"
                },
            )
            if (finalMode) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        listOfNotNull(
                            daysLeft?.let { if (it == 0) "Prova hoje" else "Faltam $it dia(s) para a prova" },
                            "do erro mais fraco ao mais firme",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { finalMode = false }) { Text("Voltar à de hoje") }
                }
            } else if (loaded != null && ahead > 0 && (finalWeek || due.isEmpty())) {
                val label = if (finalWeek) "⚡ Revisão final: ${finalQueue.size} erro(s) antes da prova"
                else "🔁 Adiantar: rever os ${finalQueue.size} erro(s)"
                if (finalWeek) {
                    Button(
                        onClick = { finalMode = true },
                        colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Fire),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) { Text(label, fontWeight = FontWeight.Bold) }
                } else {
                    OutlinedButton(onClick = { finalMode = true }, modifier = Modifier.padding(bottom = 8.dp)) { Text(label) }
                }
            }
            val current = if (finalMode) finalQueue.firstOrNull() else due.firstOrNull()
            when {
                loaded == null -> Text("Carregando…", style = MaterialTheme.typography.bodyLarge)
                finalMode && current == null -> Text(
                    if (finalWeek) "Revisão final completa 🎉 Todos os erros deste filtro passaram hoje. Boa prova! 🎯"
                    else "Tudo adiantado 🎉 Todos os erros deste filtro passaram hoje.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                current == null -> Text(
                    if (all.isEmpty()) "Importe o CSV do Gran ou anote um erro para transformar seus erros em cards."
                    else if (dueIn(all) > 0) "Nada deste filtro para hoje 🎉 Ainda há ${dueIn(all)} card(s) em outras bancas ou matérias."
                    else "Tudo revisado por hoje 🎉 Volte amanhã para manter a sequência 🔥",
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> Column {
                    game?.combo?.let { ComboBar(it) }
                    key(current.id) {
                        ReviewDeck(
                            card = current,
                            keysEnabled = editing == null && !adding,
                            onAnswer = { correct ->
                                if (correct) feedback.right() else feedback.wrong()
                                scope.launch { repository.review(current.id, correct) }
                            },
                            onEdit = { editing = current },
                        )
                    }
                }
            }
        }

        item { SectionTitle("Todos os erros (${cards.size})") }
        items(cards, key = { it.id }) { card -> ErrorRow(card, isDue = card.isDue(today), onClick = { editing = card }) }
    }

    editing?.let { card ->
        EditCardDialog(
            card = card,
            onDismiss = { editing = null },
            onSave = { cause, rule -> scope.launch { repository.editCard(card.id, cause, rule) }; editing = null },
            onDelete = { scope.launch { repository.deleteCard(card.id) }; editing = null },
        )
    }
    if (adding) {
        AddErrorDialog(
            onDismiss = { adding = false },
            onSave = { d, s, b, c, r, l ->
                scope.launch { repository.addManualCard(d, s, b, c, r, l) }
                message = "Erro anotado: já está na revisão de hoje."
                adding = false
            },
        )
    }
}

/** Combo do dia: a cada 5 acertos seguidos, bônus de XP. */
@Composable
private fun ComboBar(combo: Combo) {
    val step = GameEngine.COMBO_STEP
    val inStep = combo.current % step
    val scale by animateFloatAsState(if (combo.current > 0) 1f else 0.9f, label = "combo")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).scale(scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (combo.current > 0) "🔥 Combo x${combo.current}" else "🔥 Combo",
            fontWeight = FontWeight.Black,
            color = if (combo.current >= step) OmniColors.Fire else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(10.dp))
        Bar(inStep.toFloat() / step, OmniColors.Fire, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(
            "${step - inStep} p/ +${GameEngine.XP_COMBO} XP",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (combo.bestToday >= step) {
        Text("Melhor combo hoje: ${combo.bestToday}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReviewDeck(card: ErrorCard, keysEnabled: Boolean, onAnswer: (Boolean) -> Unit, onEdit: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    var answered by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val answer by rememberUpdatedState { correct: Boolean ->
        if (!answered) {
            answered = true
            onAnswer(correct)
        }
    }
    val enabled by rememberUpdatedState(keysEnabled)
    val keys = LocalKeyCommands.current
    LaunchedEffect(keys) {
        keys.collect { cmd ->
            if (!enabled) return@collect
            when (cmd) {
                KeyCommand.FLIP -> revealed = !revealed
                KeyCommand.RIGHT -> answer(true)
                KeyCommand.WRONG -> answer(false)
                else -> Unit
            }
        }
    }
    Column {
        SwipeCard(
            onSwipeLeft = { answer(false) },
            onSwipeRight = { answer(true) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 220.dp).clickable { revealed = !revealed }.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(card.discipline, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(card.subject.ifEmpty { "Questão ${card.questionId}" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(listOfNotNull(card.board.ifEmpty { null }, card.year?.toString()).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                Text("Você errou ${card.wrongCount}x. Lembra a regra?", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                if (revealed) {
                    Text("Causa do erro: ${card.cause.ifEmpty { "não anotada" }}", style = MaterialTheme.typography.bodyLarge)
                    Text("Regra: ${card.rule.ifEmpty { "ainda sem regra de 1 linha" }}", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        if (card.link.isNotEmpty()) TextButton(onClick = { uri.openUri(card.link) }) { Text("Abrir a questão") }
                        TextButton(onClick = onEdit) { Text(if (card.rule.isEmpty()) "Escrever a regra" else "Editar") }
                    }
                } else {
                    Text(
                        if (LocalHasKeyboard.current) "Clique ou Espaço para ver a causa e a regra · ← errei / acertei →"
                        else "Toque para ver a causa e a regra · arraste ← errei / acertei →",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { answer(false) },
                colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Wrong),
                modifier = Modifier.weight(1f),
            ) { Text("✗ Errei  +${Gamification.XP_WRONG} XP") }
            Button(
                onClick = { answer(true) },
                colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Right),
                modifier = Modifier.weight(1f),
            ) { Text("✓ Acertei  +${Gamification.XP_RIGHT} XP") }
        }
    }
}

@Composable
private fun ErrorRow(card: ErrorCard, isDue: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row {
                Text(card.discipline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text(if (isDue) "para hoje" else "próxima: ${card.srs.dueDate}", style = MaterialTheme.typography.labelSmall)
            }
            Text(card.subject.ifEmpty { "Questão ${card.questionId}" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (card.rule.isNotEmpty()) Text("📌 ${card.rule}", style = MaterialTheme.typography.bodyMedium)
            val details = listOfNotNull(
                card.board.ifEmpty { null },
                card.cause.ifEmpty { null },
                "errou ${card.wrongCount}x de ${card.attempts}",
            )
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EditCardDialog(card: ErrorCard, onDismiss: () -> Unit, onSave: (String, String) -> Unit, onDelete: () -> Unit) {
    var cause by remember { mutableStateOf(card.cause) }
    var rule by remember { mutableStateOf(card.rule) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(card.subject.ifEmpty { card.discipline }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(cause, { cause = it }, label = { Text("Causa do erro") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rule, { rule = it }, label = { Text("Regra de 1 linha") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Text(if (confirmDelete) "Toque de novo para apagar o card" else "Apagar card", color = OmniColors.Wrong)
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(cause, rule) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun AddErrorDialog(onDismiss: () -> Unit, onSave: (String, String, String, String, String, String) -> Unit) {
    var discipline by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var board by remember { mutableStateOf("") }
    var cause by remember { mutableStateOf("") }
    var rule by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anotar erro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(discipline, { discipline = it }, label = { Text("Matéria *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it }, label = { Text("Assunto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(board, { board = it }, label = { Text("Banca") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("Lacuna teórica", "Falta de atenção", "Pegadinha da banca", "Tempo").forEach { c ->
                        FilterChip(selected = cause == c, onClick = { cause = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(cause, { cause = it }, label = { Text("Causa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rule, { rule = it }, label = { Text("Regra de 1 linha") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(link, { link = it }, label = { Text("Link (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(discipline, subject, board, cause, rule, link) }, enabled = discipline.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
