package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Erro anotado à mão: vira card na revisão de hoje. */
data class ManualError(
    val discipline: String,
    val subject: String,
    val board: String,
    val cause: String,
    val rule: String,
    val link: String,
)

/** Causas mais comuns, em chips de um toque. */
val ErrorCauses = listOf("Lacuna teórica", "Falta de atenção", "Pegadinha da banca", "Tempo")

/**
 * Diálogo "Anotar erro" (aba Revisar e fim da rodada cronometrada).
 * [discipline] e [board] já vêm preenchidos quando a rodada sabe a matéria e a banca.
 */
@Composable
fun AddErrorDialog(
    onDismiss: () -> Unit,
    onSave: (ManualError) -> Unit,
    title: String = "Anotar erro",
    discipline: String = "",
    board: String = "",
) {
    var d by remember { mutableStateOf(discipline) }
    var subject by remember { mutableStateOf("") }
    var b by remember { mutableStateOf(board) }
    var cause by remember { mutableStateOf("") }
    var rule by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(d, { d = it }, label = { Text("Matéria *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it }, label = { Text("Assunto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(b, { b = it }, label = { Text("Banca") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ErrorCauses.forEach { c ->
                        FilterChip(selected = cause == c, onClick = { cause = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(cause, { cause = it }, label = { Text("Causa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rule, { rule = it }, label = { Text("Regra de 1 linha") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(link, { link = it }, label = { Text("Link (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(ManualError(d, subject, b, cause, rule, link)) }, enabled = d.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
