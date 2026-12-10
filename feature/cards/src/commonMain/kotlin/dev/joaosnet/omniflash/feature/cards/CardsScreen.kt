package dev.joaosnet.omniflash.feature.cards

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.designsystem.SwipeCard
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import kotlinx.coroutines.launch

/** Aba Revisar: importa o CSV do Gran, mostra os cards vencidos para arrastar e a lista de todos os erros. */
@Composable
fun CardsScreen(repository: OmniRepository, source: GranCsvSource, modifier: Modifier = Modifier) {
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val today = remember { repository.today() }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val due = cards.filter { it.isDue(today) }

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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { runImport { source.pick() } }, enabled = !busy) { Text("Importar CSV do Gran") }
                source.autoLoadLabel?.let {
                    OutlinedButton(onClick = { runImport { source.autoLoad() } }, enabled = !busy) { Text("Reler pasta") }
                }
            }
            source.autoLoadLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
        }

        item {
            SectionTitle(if (due.isEmpty()) "Revisão de hoje" else "Revisão de hoje · ${due.size} card(s)")
            val current = due.firstOrNull()
            if (current == null) {
                Text(
                    if (cards.isEmpty()) "Importe o CSV do Gran para transformar seus erros em cards."
                    else "Tudo revisado por hoje 🎉 Volte amanhã para manter a sequência 🔥",
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                key(current.id) {
                    ReviewDeck(
                        card = current,
                        onAnswer = { correct -> scope.launch { repository.review(current.id, correct) } },
                    )
                }
            }
        }

        item { SectionTitle("Todos os erros (${cards.size})") }
        items(cards, key = { it.id }) { card -> ErrorRow(card, isDue = card.isDue(today)) }
    }
}

@Composable
private fun ReviewDeck(card: ErrorCard, onAnswer: (Boolean) -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column {
        SwipeCard(
            onSwipeLeft = { onAnswer(false) },
            onSwipeRight = { onAnswer(true) },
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
                    if (card.link.isNotEmpty()) {
                        TextButton(onClick = { uri.openUri(card.link) }) { Text("Abrir a questão no Gran") }
                    }
                } else {
                    Text("Toque para ver a causa e a regra · arraste ← errei / acertei →", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onAnswer(false) },
                colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Wrong),
                modifier = Modifier.weight(1f),
            ) { Text("✗ Errei  +4 XP") }
            Button(
                onClick = { onAnswer(true) },
                colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Right),
                modifier = Modifier.weight(1f),
            ) { Text("✓ Acertei  +10 XP") }
        }
    }
}

@Composable
private fun ErrorRow(card: ErrorCard, isDue: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row {
                Text(card.discipline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text(if (isDue) "para hoje" else "próxima: ${card.srs.dueDate}", style = MaterialTheme.typography.labelSmall)
            }
            Text(card.subject.ifEmpty { "Questão ${card.questionId}" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            val details = listOfNotNull(
                card.board.ifEmpty { null },
                card.cause.ifEmpty { null },
                "errou ${card.wrongCount}x de ${card.attempts}",
            )
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
