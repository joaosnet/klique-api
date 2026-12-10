package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.joaosnet.omniflash.core.domain.game.Achievement
import dev.joaosnet.omniflash.core.domain.game.Boss
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.Hero
import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.game.Journey
import dev.joaosnet.omniflash.core.domain.game.Missions
import dev.joaosnet.omniflash.core.domain.game.SubjectRank

@Composable
private fun GameCard(modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(Modifier.background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.18f), Color.Transparent)))) {
            Column(Modifier.padding(14.dp)) { content() }
        }
    }
}

/** Missões do dia com o baú: fecha 🎁, abre 🧰 quando todas estão feitas. */
@Composable
fun MissionCard(missions: Missions, modifier: Modifier = Modifier) {
    val open = missions.chestOpen
    val pulse by rememberInfiniteTransition(label = "bau").animateFloat(
        1f, if (open) 1f else 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulso",
    )
    GameCard(modifier, accent = OmniColors.Gold) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (open) "🧰" else "🎁", fontSize = 34.sp, modifier = Modifier.scale(pulse))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Missões do dia", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (open) "Baú aberto! +${GameEngine.XP_CHEST} XP 🎉"
                    else if (missions.total == 1) "Cumpra a meta do mínimo para abrir o baú (+${GameEngine.XP_CHEST} XP)."
                    else "Cumpra as ${missions.total} metas do mínimo para abrir o baú (+${GameEngine.XP_CHEST} XP).",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(6.dp))
                Bar(missions.done.toFloat() / missions.total.coerceAtLeast(1), OmniColors.Gold)
            }
            Spacer(Modifier.width(10.dp))
            Text("${missions.done}/${missions.total}", fontWeight = FontWeight.Bold)
        }
    }
}

/** Jornada até a prova: estrada com marcos. Sem data, convida a definir. */
@Composable
fun JourneyCard(journey: Journey?, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    GameCard(modifier, accent = OmniColors.Fire) {
        Text("🗺️ Jornada até a prova", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        if (journey == null) {
            Text("Defina a data da prova para ver a contagem regressiva.", style = MaterialTheme.typography.bodySmall)
        } else {
            val d = journey.examDate
            Text(
                when {
                    journey.daysLeft > 1 -> "Faltam ${journey.daysLeft} dias · ${journey.stage}"
                    journey.daysLeft == 1 -> "Falta 1 dia · ${journey.stage}"
                    else -> journey.stage
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Prova: ${d.day.toString().padStart(2, '0')}/${(d.month.ordinal + 1).toString().padStart(2, '0')}/${d.year}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth()) {
                Bar(journey.fraction, OmniColors.Fire)
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf("🏕️", "🛤️", "⛰️", "🏁", "🏆").forEachIndexed { i, e ->
                    val reached = journey.fraction >= i / 4f
                    Text(e, Modifier.weight(1f).alpha(if (reached) 1f else 0.35f), textAlign = when (i) {
                        0 -> TextAlign.Start
                        4 -> TextAlign.End
                        else -> TextAlign.Center
                    })
                }
            }
        }
        action()
    }
}

/** Herói de uma matéria: classe, nível, barra de XP e habilidades (cosméticas). */
@Composable
fun HeroCard(hero: Hero, rank: SubjectRank?, modifier: Modifier = Modifier) {
    GameCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Text(hero.heroClass.emoji, fontSize = 30.sp, modifier = Modifier.padding(8.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(hero.heroClass.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(hero.discipline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Nv ${hero.level}", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                rank?.let { Text("${it.rank.emoji} ${it.rank.label}", style = MaterialTheme.typography.labelSmall) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Bar(hero.xpInLevel.toFloat() / Heroes.XP_PER_LEVEL, MaterialTheme.colorScheme.primary)
        Text("${hero.xpInLevel}/${Heroes.XP_PER_LEVEL} XP", style = MaterialTheme.typography.labelSmall)
        if (hero.abilities.isNotEmpty() || hero.nextAbility != null) {
            Spacer(Modifier.height(4.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                hero.abilities.forEach { Pill("✦ $it", MaterialTheme.colorScheme.tertiary) }
                hero.nextAbility?.let { (lv, name) -> Pill("🔒 $name (Nv $lv)", MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (hero.bossesWon + hero.bossesLost > 0) {
            Text(
                "Chefões: ${hero.bossesWon} vencido(s) · ${hero.bossesLost} perdido(s)" +
                    if (hero.lostXp > 0) " · −${hero.lostXp} XP em simulados ruins" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Barra de vida do chefão durante a rodada. */
@Composable
fun BossBar(boss: Boss, hp: Int, maxHp: Int, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(hp.toFloat() / maxHp.coerceAtLeast(1), label = "hp")
    GameCard(modifier, accent = OmniColors.Wrong) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(boss.emoji, fontSize = 34.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Chefão: ${boss.name}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text("Cada acerto é um golpe. Vence com 60% de acerto.", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                Bar(fraction, OmniColors.Wrong, height = 12)
                Text("HP $hp/$maxHp", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AchievementTile(a: Achievement, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (a.unlocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.width(150.dp).alpha(if (a.unlocked) 1f else 0.5f),
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (a.unlocked) a.emoji else "🔒", fontSize = 26.sp)
            Text(a.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text(a.description, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.15f), modifier = modifier) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Int = 8) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(height.dp),
        color = color,
        trackColor = MaterialTheme.colorScheme.surface,
        drawStopIndicator = {},
    )
}

/** Tela de carregamento (abre o app enquanto lê o CSV e o plano). */
@Composable
fun SplashScreen(message: String, modifier: Modifier = Modifier) {
    val glow by rememberInfiniteTransition(label = "logo").animateFloat(
        0.94f, 1.06f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "brilho",
    )
    Box(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B1240), OmniColors.ClientDark))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(rememberVectorPainter(OmniIcons.Logo), contentDescription = null, modifier = Modifier.size(112.dp).scale(glow))
            Spacer(Modifier.height(18.dp))
            Text("OmniFlash", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text("seus erros viram nível", color = Color(0xFFB9A8FF), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(28.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(220.dp).height(6.dp),
                color = OmniColors.Gold,
                trackColor = Color.White.copy(alpha = 0.12f),
            )
            Spacer(Modifier.height(10.dp))
            Text(message, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Lê "dd/mm/aaaa" (ou "dd/mm/aa"). Devolve null se a data não existe. */
fun parseBrDate(text: String): kotlinx.datetime.LocalDate? {
    val parts = text.trim().split('/', '-', '.').map { it.trim() }
    if (parts.size != 3) return null
    val d = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    var y = parts[2].toIntOrNull() ?: return null
    if (y < 100) y += 2000
    return runCatching { kotlinx.datetime.LocalDate(y, m, d) }.getOrNull()
}

fun kotlinx.datetime.LocalDate.toBr(): String =
    "${day.toString().padStart(2, '0')}/${(month.ordinal + 1).toString().padStart(2, '0')}/$year"

/** Campo para definir a data da prova (vale para a contagem regressiva da jornada). */
@Composable
fun ExamDateEditor(current: kotlinx.datetime.LocalDate?, onSave: (kotlinx.datetime.LocalDate?) -> Unit, modifier: Modifier = Modifier) {
    var text by androidx.compose.runtime.remember(current) { androidx.compose.runtime.mutableStateOf(current?.toBr() ?: "") }
    val parsed = parseBrDate(text)
    val invalid = text.isNotBlank() && parsed == null
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(10) },
            label = { Text("Data da prova (dd/mm/aaaa)") },
            singleLine = true,
            isError = invalid,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.TextButton(
            enabled = !invalid && parsed != current,
            onClick = { onSave(parsed) },
        ) { Text(if (text.isBlank() && current != null) "Limpar" else "Salvar") }
    }
}
