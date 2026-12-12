package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.newRunId
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.Pill
import dev.joaosnet.omniflash.core.domain.dungeon.BossLives
import dev.joaosnet.omniflash.core.domain.dungeon.BossSource
import dev.joaosnet.omniflash.core.domain.dungeon.CampaignResult
import dev.joaosnet.omniflash.core.domain.dungeon.CampaignRoom
import dev.joaosnet.omniflash.core.domain.dungeon.Dungeon
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonRun
import dev.joaosnet.omniflash.core.domain.dungeon.ErrorBoss
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaign
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaigns
import dev.joaosnet.omniflash.core.domain.dungeon.ExamFormat
import dev.joaosnet.omniflash.core.domain.dungeon.ExamScore
import dev.joaosnet.omniflash.core.domain.dungeon.ExamSize
import dev.joaosnet.omniflash.core.domain.model.ErrorCard
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlan
import dev.joaosnet.omniflash.core.domain.quiz.QuizSession
import dev.joaosnet.omniflash.core.domain.time.Belem

/** Tipo de Run. */
enum class RunKind { RAPIDA, BOSS_RUSH, CAMPANHA }

/** Boss antes e depois da sala atual (a barra de vida anima de um para o outro). */
data class BossEncounter(val before: ErrorBoss?, val after: ErrorBoss?)

/** Stage gravado na Run: "rapida", "bossrush" ou "camp:<id>" (Campanha abandonada leva ":parcial"). */
fun DungeonState.stage(partial: Boolean = false): String = when (kind) {
    RunKind.RAPIDA -> "rapida"
    RunKind.BOSS_RUSH -> "bossrush"
    RunKind.CAMPANHA -> (campaign?.stage ?: "camp") + if (partial) ":parcial" else ""
}

/** Placar no formato da banca (só na Campanha). */
fun DungeonState.score(total: Int): ExamScore? = campaign?.let { ExamCampaigns.score(it, results, total, tiPlanned) }

/** Card de erro vira sala de Boss: frente, depois a regra, e o jogador diz se venceu. */
internal fun cardQuestion(c: ErrorCard) = Question(
    id = c.id,
    subject = c.discipline,
    topic = listOf(c.board, c.cause).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Card de erro" },
    stem = c.subject.ifBlank { "Questão ${c.questionId}" },
    options = listOf("Venci", "Perdi"),
    answer = 0,
    explanation = c.rule,
    source = "card",
    order = 0,
)

/** Boss Rush: só os Bosses que vencem hoje. REINCIDENTE primeiro, depois os atrasados. 50 HP. */
fun OmniRepository.newBossRush(
    questions: List<Question>, cards: List<ErrorCard>, bosses: List<ErrorBoss>, readLock: Int,
): Match? {
    val queue = BossLives.rushQueue(bosses, today())
    val byQuestion = questions.associateBy { it.id }
    val byCard = cards.associateBy { it.id }
    val cardRooms = HashSet<String>()
    val rooms = queue.mapNotNull { b ->
        when (b.source) {
            BossSource.QUESTAO -> byQuestion[b.key]
            BossSource.CARD -> byCard[b.key]?.let { cardRooms += it.id; cardQuestion(it) }
        }
    }
    if (rooms.isEmpty()) return null
    val plan = QuizPlan(QuizMode.DUNGEON, "bossrush", "👹 Boss Rush · ${rooms.size} Bosses", rooms)
    return Match(
        newRunId(), QuizSession(plan),
        dungeon = DungeonState(
            DungeonRun(Dungeon.QUICK_HP), rooms.size, null, readLock, nowMillis(),
            kind = RunKind.BOSS_RUSH, bosses = bosses.associateBy { it.key }, cardRooms = cardRooms,
        ),
    )
}

/** Campanha no formato da prova: 100 HP, salas e placar da banca, freio de 20 s em Português na ALEPA. */
fun OmniRepository.newCampaign(
    questions: List<Question>, attempts: List<QuestionAttempt>, campaign: ExamCampaign, size: ExamSize,
    bosses: List<ErrorBoss>, readLock: Int,
): Match? {
    val rooms = ExamCampaigns.plan(campaign, questions, attempts, size)
    if (rooms.isEmpty()) return null
    val buff = ExamCampaigns.buff(campaign, Belem.timeNow())
    val title = "${campaign.emoji} ${campaign.label} · ${rooms.size} salas" + if (buff) " · ☀️ Despertar" else ""
    val plan = QuizPlan(QuizMode.DUNGEON, campaign.stage, title, rooms.map { it.question })
    return Match(
        newRunId(), QuizSession(plan),
        dungeon = DungeonState(
            DungeonRun(Dungeon.CAMPAIGN_HP), rooms.size, null,
            if (campaign == ExamCampaign.ALEPA) 20 else readLock, nowMillis(),
            kind = RunKind.CAMPANHA, campaign = campaign, size = size, campaignRooms = rooms,
            tiPlanned = rooms.count { it.ti }, buff = buff, bosses = bosses.associateBy { it.key },
        ),
    )
}

/** Resultado da sala para o placar da Campanha. */
internal fun DungeonState.withResult(index: Int, correct: Boolean?): List<CampaignResult> =
    campaignRooms.getOrNull(index)?.let { results + CampaignResult(it.ti, it.part, correct) } ?: results

internal fun DungeonState.roomInfo(index: Int): CampaignRoom? = campaignRooms.getOrNull(index)

/** Barra de vida do Boss desta sala: ♥ caindo com animação e o selo REINCIDENTE. */
@Composable
internal fun BossLifeBar(encounter: BossEncounter?, current: ErrorBoss?, revealed: Boolean) {
    val shown = if (revealed) encounter?.after else current
    val from = if (revealed) encounter?.before else current
    if (shown == null && from == null) return
    val lives = shown?.lives ?: 0
    val target = lives.toFloat() / BossLives.MAX
    // Começa na vida de antes e cai até a de depois.
    var start by remember(from, revealed) { mutableFloatStateOf((from?.lives ?: lives).toFloat() / BossLives.MAX) }
    LaunchedEffect(target, revealed) { start = target }
    val bar by animateFloatAsState(start, tween(700), label = "boss-hp")
    val purified = shown?.purified == true
    val created = revealed && encounter?.before == null && encounter?.after != null
    val relapse = revealed && encounter?.before != null && encounter.after != null &&
        encounter.after.relapses > encounter.before.relapses
    val blow = revealed && encounter?.before != null && encounter.after != null && encounter.after.lives < encounter.before.lives
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (purified) OmniColors.Gold else OmniColors.Wrong.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (purified) "✨" else "👹", fontWeight = FontWeight.Bold)
                Text(
                    if (purified) "Boss purificado!" else "Boss do erro " + "♥".repeat(lives) + "♡".repeat((BossLives.MAX - lives).coerceAtLeast(0)),
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f),
                )
                if ((shown ?: from)?.reincidente == true) Pill("REINCIDENTE", OmniColors.Wrong)
            }
            LinearProgressIndicator(
                progress = { bar },
                color = if (purified) OmniColors.Gold else OmniColors.Wrong,
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            val note = when {
                created -> "Novo Boss com 3 vidas. Ele volta amanhã."
                relapse -> "Recaída: +1 vida para o Boss e o prazo volta para 1 dia."
                blow && purified -> "Golpe final! Esse erro não volta mais."
                blow -> "Golpe! Próximo golpe vale a partir de ${shown?.nextDue?.let(::br) ?: "—"}."
                revealed && shown != null && !shown.purified && encounter?.before?.lives == shown.lives ->
                    "Acerto de treino: o golpe só vale a partir de ${shown.nextDue?.let(::br) ?: "—"}."
                !revealed && current != null && current.isDue(currentDay()) -> "Vence hoje: acerte para tirar 1 vida."
                else -> null
            }
            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun currentDay() = Belem.today()
private fun br(d: kotlinx.datetime.LocalDate) = "${d.day.toString().padStart(2, '0')}/${(d.month.ordinal + 1).toString().padStart(2, '0')}"

/** Sala de card: a frente, depois a regra; o jogador diz se lembrou (venceu) ou não. */
@Composable
internal fun CardRoom(q: Question, revealedRule: Boolean, answered: Boolean, onReveal: () -> Unit, onJudge: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🃏 ${q.subject} · ${q.topic}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(q.stem, style = MaterialTheme.typography.bodyLarge)
            if (revealedRule || answered) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (q.explanation.isNotBlank()) "📌 ${q.explanation}" else "Sem regra anotada neste card. Abra-o na aba Revisar para ver o link.",
                        Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    if (!answered) {
        if (!revealedRule) {
            Button(onClick = onReveal, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Lembrei? Mostrar a regra", fontWeight = FontWeight.Bold)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onJudge(false) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text("✗ Perdi", fontWeight = FontWeight.Bold, color = OmniColors.Wrong)
                }
                Button(
                    onClick = { onJudge(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Right, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("✓ Venci", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Escolha da Campanha: prova e tamanho, com as regras da banca. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CampaignSetup(onStart: (ExamCampaign, ExamSize) -> Unit, onClose: () -> Unit) {
    var campaign by remember { mutableStateOf(ExamCampaign.ALEPA) }
    var size by remember { mutableStateOf(ExamSize.METADE) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(2.dp, OmniColors.Gold),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎓 Campanha · prova no formato da banca", Modifier.weight(1f), fontWeight = FontWeight.Black)
                TextButton(onClick = onClose) { Text("Fechar") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExamCampaign.entries.forEach { c ->
                    FilterChip(selected = campaign == c, onClick = { campaign = c }, label = { Text("${c.emoji} ${c.label}") })
                }
            }
            Text(rulesOf(campaign), style = MaterialTheme.typography.bodySmall)
            Text("Tamanho", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExamSize.entries.forEach { s ->
                    FilterChip(
                        selected = size == s, onClick = { size = s },
                        label = { Text("${s.label} · ${ExamCampaigns.rooms(campaign, s)}") },
                    )
                }
            }
            Text(
                "${Dungeon.CAMPAIGN_HP} HP. As questões saem do seu banco (TI na proporção da prova). " +
                    "Fora da prova inteira, as linhas de corte são proporcionais.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(1.dp))
            Button(onClick = { onStart(campaign, size) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Começar a prova", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun rulesOf(c: ExamCampaign): String = when (c) {
    ExamCampaign.ALEPA -> "CETAP · 50 questões A–E, 0,2 ponto cada (nota até 10). Corte: 30 acertos (6,0). " +
        "TI (20 questões) é o 1º desempate. Freio de 20 s em Português."
    ExamCampaign.SEFAZ_AL -> "Cebraspe · 160 itens Certo/Errado: certo +1, errado −1, branco 0. " +
        "Corte: P1 ≥ 12, P2 ≥ 30 e total ≥ 48. 50 itens de TI na P2. Aqui as questões A–E viram itens de julgar. " +
        "Na dúvida, deixe em branco: é Defesa Perfeita."
    ExamCampaign.TCE_GO -> "FCC · 70 questões A–E: 25 gerais valem 1 e 45 de TI valem 2 (115 pontos). Meta: 75%. " +
        "Errar TI tira o dobro de HP. Começando entre 07h30 e 11h30: Buff Despertar, +25% de pontos."
}

internal val ExamCampaign.trueFalse: Boolean get() = format == ExamFormat.CERTO_ERRADO
