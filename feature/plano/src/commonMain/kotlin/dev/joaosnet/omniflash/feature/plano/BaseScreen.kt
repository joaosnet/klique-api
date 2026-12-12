package dev.joaosnet.omniflash.feature.plano

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.DungeonSettings
import dev.joaosnet.omniflash.core.data.goalId
import dev.joaosnet.omniflash.core.data.observeDungeonHome
import dev.joaosnet.omniflash.core.data.setSetting
import dev.joaosnet.omniflash.core.data.observeChecks
import dev.joaosnet.omniflash.core.data.observePlanDay
import dev.joaosnet.omniflash.core.data.observeQuiz
import dev.joaosnet.omniflash.core.data.setExamDate
import dev.joaosnet.omniflash.core.data.setGoal
import dev.joaosnet.omniflash.core.designsystem.Bar
import dev.joaosnet.omniflash.core.designsystem.ExamDateEditor
import dev.joaosnet.omniflash.core.designsystem.JourneyCard
import dev.joaosnet.omniflash.core.designsystem.MissionCard
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.rememberFeedback
import dev.joaosnet.omniflash.core.domain.game.GameState
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.Heroes
import dev.joaosnet.omniflash.core.domain.plan.DefaultPlan
import dev.joaosnet.omniflash.core.domain.plan.PlanMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlan
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlans
import kotlinx.coroutines.launch

/**
 * Aba Base: o herói, o botão JOGAR (próxima fase da campanha), as missões do dia
 * (metas do mínimo do plano, abrem o baú) e a jornada até a prova. O plano completo fica no Obsidian.
 */
@Composable
fun BaseScreen(
    repository: OmniRepository,
    game: GameState?,
    onPlay: (QuizPlan) -> Unit,
    onOpenCards: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { repository.today() }
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())
    val plan by remember(today) { repository.observePlanDay(today) }.collectAsState(initial = null)
    val checks by remember { repository.observeChecks() }.collectAsState(initial = emptyMap())
    val quiz by remember { repository.observeQuiz() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    var editingDate by remember { mutableStateOf(false) }
    val home by remember { repository.observeDungeonHome() }.collectAsState(initial = null)

    val campaign = quiz?.campaign
    val nextPhase = campaign?.nextPhase
    val world = nextPhase?.let { campaign.world(it.worldId) }
    val hero = world?.let { w -> game?.heroes?.firstOrNull { Heroes.key(it.discipline) == w.id } }
    val goals = (plan?.minimum ?: DefaultPlan.minimo).distinct()
    val dueCards = cards.count { it.isDue(today) }
    val dueQuestions = campaign?.reviewDue?.size ?: 0

    LazyColumn(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "heroi") {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.background(Brush.verticalGradient(listOf(OmniColors.Brand.copy(alpha = 0.35f), Color.Transparent)))) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(world?.hero?.emoji ?: "🧙", fontSize = 56.sp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Base do herói", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                game?.player?.let { p ->
                                    Text("Nv ${p.level} · ${p.title}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                                    Text(
                                        if (p.streakDays > 0) "🔥 ${p.streakDays} dia(s) seguidos" else "Estude hoje para acender a sequência 🔥",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                hero?.let { h ->
                                    Text(
                                        "${h.heroClass.name} de ${world.subject}: Nv ${h.level}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (campaign != null && nextPhase != null && world != null) {
                            Button(
                                onClick = { feedback.tap(); onPlay(QuizPlans.phase(campaign, nextPhase)) },
                                colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Gold, contentColor = Color(0xFF2A1A00)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().height(72.dp),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("▶  JOGAR", fontWeight = FontWeight.Black, fontSize = 22.sp)
                                    Text(
                                        "${world.subject} · Fase ${nextPhase.number}: ${nextPhase.topic}",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Bar(campaign.stars.toFloat() / campaign.maxStars.coerceAtLeast(1), OmniColors.Gold)
                            Text(
                                "★ ${campaign.stars}/${campaign.maxStars} estrelas na campanha · ${campaign.seen}/${campaign.questionCount} questões vistas",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        } else if (campaign != null && campaign.isEmpty) {
                            Text(
                                "Ainda sem questões no mapa. No PC elas vêm das notas; no celular, sincronize com o PC.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        item(key = "dungeon") {
            home?.let { h ->
                DungeonPanel(h) { g -> scope.launch { runCatching { repository.setSetting(DungeonSettings.WEEKLY_GOAL, "$g") } } }
            }
        }
        if (dueQuestions > 0 || dueCards > 0) {
            item(key = "atalhos") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (dueQuestions > 0 && campaign != null) {
                        OutlinedButton(onClick = { onPlay(QuizPlans.review(campaign)) }, modifier = Modifier.weight(1f)) {
                            Text("🔁 Erros para revisar ($dueQuestions)")
                        }
                    }
                    if (dueCards > 0) {
                        OutlinedButton(onClick = onOpenCards, modifier = Modifier.weight(1f)) { Text("🃏 Cards do Gran ($dueCards)") }
                    }
                }
            }
        }
        game?.let { g -> item(key = "missoes") { MissionCard(g.missions) } }
        itemsIndexed(goals, key = { i, goal -> "meta-$i|$goal" }) { _, goal ->
            val checked = checks[goalId(today, PlanMode.MINIMO, goal)] == true
            fun toggle(v: Boolean) {
                feedback.tap()
                scope.launch { repository.setGoal(today, PlanMode.MINIMO, goal, v) }
            }
            Row(
                Modifier.fillMaxWidth().clickable { toggle(!checked) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { toggle(it) })
                Text(
                    "⚔️ $goal",
                    Modifier.weight(1f),
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                    color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Text("+${Gamification.XP_GOAL} XP", style = MaterialTheme.typography.labelSmall, color = OmniColors.Xp)
            }
        }
        item(key = "fonte-plano") {
            Text(
                if (plan != null) "Missões tiradas do plano do Mentor. O plano completo fica no Obsidian."
                else "Sem plano do Mentor para hoje: missões padrão.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        game?.let { g ->
            item(key = "jornada") {
                JourneyCard(g.journey) {
                    if (editingDate || g.journey == null) {
                        ExamDateEditor(g.journey?.examDate, onSave = { d ->
                            scope.launch { repository.setExamDate(d) }
                            editingDate = false
                        })
                    } else {
                        TextButton(onClick = { editingDate = true }) { Text("Mudar a data") }
                    }
                }
            }
        }
    }
}
