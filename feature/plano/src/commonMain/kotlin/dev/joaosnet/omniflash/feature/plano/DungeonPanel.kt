package dev.joaosnet.omniflash.feature.plano

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.joaosnet.omniflash.core.designsystem.Bar
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonHome
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonProgress

/** Painel da Dungeon na Base: Escudo Diário (2 anéis), barra semanal, atributos DOM/CAL/FRE e Bosses. */
@Composable
internal fun DungeonPanel(home: DungeonHome, onWeeklyGoal: (Int) -> Unit) {
    val sh = home.shield
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🛡️ Escudo Diário", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val bossPart = if (sh.bossesDue == 0) 1f else (sh.bossFights.toFloat() / DungeonProgress.SHIELD_BOSSES).coerceAtMost(1f)
                val timedPart = (sh.timed.toFloat() / DungeonProgress.SHIELD_TIMED).coerceAtMost(1f)
                Ring(
                    fraction = (bossPart + timedPart) / 2f, done = sh.ring1, color = OmniColors.Shield,
                    label = "Anel 1", title = "Dia Blindado",
                    detail = (if (sh.bossesOk) "✓ Bosses de hoje" else "Bosses: ${sh.bossesDue} vencem · ${sh.bossFights}/${DungeonProgress.SHIELD_BOSSES} lutas") +
                        "\n" + (if (sh.timedOk) "✓ 20 cronometradas" else "Cronometradas: ${sh.timed}/${DungeonProgress.SHIELD_TIMED}"),
                    modifier = Modifier.weight(1f),
                )
                Ring(
                    fraction = if (sh.campaignDone) 1f else (sh.questions.toFloat() / DungeonProgress.OVERDRIVE_QUESTIONS).coerceAtMost(1f),
                    done = sh.ring2, color = OmniColors.Fire,
                    label = "Anel 2", title = "Overdrive",
                    detail = if (sh.ring2) "✓ " + (if (sh.campaignDone) "Campanha completa" else "${sh.questions} questões")
                    else "${sh.questions}/${DungeonProgress.OVERDRIVE_QUESTIONS} questões\nou 1 Campanha inteira",
                    modifier = Modifier.weight(1f),
                )
            }

            val w = home.weekly
            val week by animateFloatAsState(w.fraction, tween(500), label = "semana")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📅 ${w.count} / ${w.goal} questões na semana", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                if (w.count >= w.goal) Text("✓", color = OmniColors.Right, fontWeight = FontWeight.Black)
            }
            Bar(week, if (w.count >= w.goal) OmniColors.Right else MaterialTheme.colorScheme.primary, height = 10)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Meta:", style = MaterialTheme.typography.labelMedium)
                DungeonProgress.WEEKLY_CHOICES.forEach { g ->
                    FilterChip(selected = w.goal == g, onClick = { onWeeklyGoal(g) }, label = { Text("$g") })
                }
            }

            Text("Atributos · últimos 14 dias", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            val a = home.attributes
            Attribute("DOM", "Domínio: acerto ponderado + Bosses purificados", a.dom, OmniColors.Brand)
            Attribute("CAL", "Calibragem: acerto na Certeza + Defesas Perfeitas", a.cal, OmniColors.Gold)
            Attribute("FRE", "Freio: sem Erro por Pressa + riscar nas armadilhas", a.fre, OmniColors.Shield)

            Text(
                "👹 ${home.alive} Bosses vivos · ✨ ${home.purified} purificados" +
                    (if (home.reincidentes > 0) " · ${home.reincidentes} REINCIDENTE" else "") +
                    (if (sh.bossesDue > 0) "\nBoss Rush na aba Jogar: ${sh.bossesDue} vencem hoje." else ""),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Ring(fraction: Float, done: Boolean, color: Color, label: String, title: String, detail: String, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction, tween(600), label = label)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
            CircularProgressIndicator(
                progress = { f }, color = if (done) OmniColors.Right else color, strokeWidth = 6.dp,
                trackColor = color.copy(alpha = 0.15f), modifier = Modifier.size(56.dp),
            )
            Text(if (done) "✓" else "${(fraction * 100).toInt()}%", fontWeight = FontWeight.Black, fontSize = if (done) 20.sp else 12.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text("$label · $title", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Attribute(code: String, hint: String, value: Int?, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(code, fontWeight = FontWeight.Black, modifier = Modifier.width(44.dp))
            Bar((value ?: 0) / 100f, color, Modifier.weight(1f), height = 8)
            Text(value?.toString() ?: "—", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).width(32.dp))
        }
        Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
