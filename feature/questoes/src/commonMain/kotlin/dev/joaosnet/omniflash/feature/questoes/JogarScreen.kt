package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.QuizData
import dev.joaosnet.omniflash.core.data.Settings
import dev.joaosnet.omniflash.core.data.newRunId
import dev.joaosnet.omniflash.core.data.observeQuiz
import dev.joaosnet.omniflash.core.data.observeSettings
import dev.joaosnet.omniflash.core.data.setSetting
import dev.joaosnet.omniflash.core.domain.dungeon.Brake
import dev.joaosnet.omniflash.core.domain.dungeon.BossLives
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaign
import dev.joaosnet.omniflash.core.domain.dungeon.ExamSize
import dev.joaosnet.omniflash.core.data.DungeonSettings
import dev.joaosnet.omniflash.core.data.observeBosses
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.Phase
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlan
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlans
import dev.joaosnet.omniflash.core.domain.quiz.QuizSession
import dev.joaosnet.omniflash.core.domain.quiz.World

/** Começa uma partida nova (o recorde atual da sobrevivência vai junto para o "novo recorde!"). */
fun OmniRepository.newMatch(plan: QuizPlan, survivalBest: Int): Match = Match(newRunId(), QuizSession(plan), survivalBest)

/**
 * Aba Jogar: mapa da campanha (um mundo por matéria, fases por assunto, chefão no fim),
 * sobrevivência, revisão de erros e a rodada cronometrada do Gran. A partida fica em [match].
 */
@Composable
fun JogarScreen(repository: OmniRepository, match: Match?, onMatch: (Match?) -> Unit, modifier: Modifier = Modifier) {
    val data by remember { repository.observeQuiz() }.collectAsState(initial = null)
    var timed by rememberSaveable { mutableStateOf(false) }

    fun start(plan: QuizPlan?) {
        if (plan == null || plan.questions.isEmpty()) {
            onMatch(null)
            return
        }
        onMatch(repository.newMatch(plan, data?.campaign?.survivalBest ?: 0))
    }

    val settings by remember { repository.observeSettings() }.collectAsState(initial = emptyMap())
    val readLock = settings[Settings.DUNGEON_READ_LOCK]?.toIntOrNull()?.coerceIn(Brake.READ_LOCK_MIN, 20) ?: Brake.READ_LOCK_DEFAULT
    val scope = rememberCoroutineScope()

    val bosses by remember { repository.observeBosses() }.collectAsState(initial = emptyList())
    val cards by remember { repository.observeCards() }.collectAsState(initial = emptyList())

    fun startDungeon(rooms: Int, worldId: String?) {
        val d = data ?: return
        onMatch(repository.newDungeon(d.questions, d.attempts, rooms, worldId, readLock, bosses))
    }

    fun startRush() {
        val d = data ?: return
        onMatch(repository.newBossRush(d.questions, cards, bosses, readLock))
    }

    fun startCampaign(campaign: ExamCampaign, size: ExamSize) {
        val d = data ?: return
        scope.launch { runCatching { repository.setSetting(DungeonSettings.CAMPAIGN, campaign.id) } }
        onMatch(repository.newCampaign(d.questions, d.attempts, campaign, size, bosses, readLock))
    }

    when {
        match != null && match.dungeon != null -> {
            val st: DungeonState = match.dungeon
            DungeonScreen(
                repository, match,
                onChange = { onMatch(it) },
                onExit = { onMatch(null) },
                onAgain = {
                    when (st.kind) {
                        RunKind.RAPIDA -> startDungeon(st.rooms, st.worldId)
                        RunKind.BOSS_RUSH -> startRush()
                        RunKind.CAMPANHA -> st.campaign?.let { startCampaign(it, st.size) }
                    }
                },
                modifier = modifier,
            )
        }
        match != null -> {
            val plan = match.session.plan
            val d = data
            val nextPhase = d?.campaign?.nextPhase?.takeIf { plan.mode == QuizMode.FASE && match.session.finished && it.id != plan.stage }
            PlayScreen(
                repository, match,
                onChange = { onMatch(it) },
                onExit = { onMatch(null) },
                onAgain = {
                    start(
                        when (plan.mode) {
                            QuizMode.FASE -> QuizPlans.again(plan)
                            QuizMode.CHEFE -> d?.campaign?.world(plan.stage)?.let { QuizPlans.boss(it, d.attempts) }
                            QuizMode.SOBREVIVENCIA -> d?.let { QuizPlans.survival(it.questions, it.attempts) }
                            QuizMode.REVISAO -> d?.let { QuizPlans.review(it.campaign) }
                            QuizMode.DUNGEON -> null
                        },
                    )
                },
                next = if (d != null && nextPhase != null) {
                    "Próxima: Fase ${nextPhase.number} · ${nextPhase.topic}" to { start(QuizPlans.phase(d.campaign, nextPhase)) }
                } else null,
                modifier = modifier,
            )
        }
        timed -> Column(modifier.fillMaxSize()) {
            TextButton(onClick = { timed = false }, modifier = Modifier.padding(start = 8.dp, top = 4.dp)) { Text("← Voltar ao mapa") }
            QuestoesScreen(repository, Modifier.weight(1f))
        }
        else -> CampaignMap(
            data, onStart = ::start, onTimed = { timed = true },
            readLock = readLock,
            onReadLock = { n -> scope.launch { runCatching { repository.setSetting(Settings.DUNGEON_READ_LOCK, "$n") } } },
            onDungeon = ::startDungeon,
            bossesDue = BossLives.rushQueue(bosses, repository.today(), Int.MAX_VALUE).size,
            reincidentes = bosses.count { it.reincidente && !it.purified },
            onRush = ::startRush,
            onCampaign = ::startCampaign,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignMap(
    data: QuizData?,
    onStart: (QuizPlan?) -> Unit,
    onTimed: () -> Unit,
    readLock: Int,
    onReadLock: (Int) -> Unit,
    onDungeon: (rooms: Int, worldId: String?) -> Unit,
    bossesDue: Int,
    reincidentes: Int,
    onRush: () -> Unit,
    onCampaign: (ExamCampaign, ExamSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    var worldId by rememberSaveable { mutableStateOf<String?>(null) }
    var dungeonSetup by rememberSaveable { mutableStateOf(false) }
    var campaignSetup by rememberSaveable { mutableStateOf(false) }
    if (data == null) {
        Text("Abrindo o mapa…", modifier.padding(16.dp))
        return
    }
    val c = data.campaign
    val world = c.worlds.firstOrNull { it.id == worldId } ?: c.nextPhase?.let { c.world(it.worldId) } ?: c.worlds.firstOrNull()
    val nextId = c.nextPhase?.id

    val list = rememberLazyListState()
    // O painel da Dungeon abre logo abaixo dos cartões: rola até ele para não ficar escondido.
    LaunchedEffect(dungeonSetup, campaignSetup) { if ((dungeonSetup || campaignSetup) && !c.isEmpty) list.animateScrollToItem(2) }
    LazyColumn(modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionTitle("Campanha")
            if (!c.isEmpty) {
                Text(
                    "⭐ ${c.stars}/${c.maxStars} estrelas · ${c.seen}/${c.questionCount} questões já vistas",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (c.isEmpty) item { EmptyCard() }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModeCard(
                    "🏰", "Dungeon da Aprovação", "HP, escudo, apostas e freio anti-pressa",
                    enabled = !c.isEmpty, highlight = !c.isEmpty,
                ) { dungeonSetup = !dungeonSetup; campaignSetup = false }
                ModeCard(
                    "👹", "Boss Rush",
                    if (bossesDue > 0) "$bossesDue Bosses vencem hoje" + (if (reincidentes > 0) " · $reincidentes REINCIDENTE" else "") else "nenhum Boss vence hoje ✓",
                    enabled = bossesDue > 0, highlight = bossesDue > 0, onClick = onRush,
                )
                ModeCard(
                    "🎓", "Campanha de prova", "ALEPA, SEFAZ-AL ou TCE-GO no formato da banca",
                    enabled = !c.isEmpty,
                ) { campaignSetup = !campaignSetup; dungeonSetup = false }
                ModeCard("❤️", "Sobrevivência", "${Campaigns.SURVIVAL_LIVES} vidas · recorde ${c.survivalBest}", enabled = !c.isEmpty) {
                    onStart(QuizPlans.survival(data.questions, data.attempts))
                }
                val due = c.reviewDue.size
                ModeCard("🔁", "Revisão de erros", if (due > 0) "$due para hoje" else "nada para hoje ✓", enabled = due > 0, highlight = due > 0) {
                    onStart(QuizPlans.review(c))
                }
                ModeCard("⏱️", "Rodada cronometrada", "questões do Gran, no tempo da prova", enabled = true, onClick = onTimed)
            }
        }
        if (dungeonSetup && !c.isEmpty) {
            item(key = "dungeon-setup") {
                DungeonSetup(
                    worlds = c.worlds.map { it.id to "${it.hero.emoji} ${it.subject}" },
                    readLock = readLock,
                    onReadLock = onReadLock,
                    onStart = onDungeon,
                    onClose = { dungeonSetup = false },
                )
            }
        }
        if (campaignSetup && !c.isEmpty) {
            item(key = "campaign-setup") { CampaignSetup(onStart = onCampaign, onClose = { campaignSetup = false }) }
        }
        if (world != null) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    c.worlds.forEach { w ->
                        FilterChip(
                            selected = w.id == world.id,
                            onClick = { worldId = w.id },
                            label = { Text("${w.hero.emoji} ${w.subject} · ★${w.stars}") },
                        )
                    }
                }
            }
            item(key = "mundo-${world.id}") { WorldHeader(world) }
            var lastTopic: String? = null
            world.phases.forEachIndexed { i, p ->
                if (p.topic != lastTopic) {
                    lastTopic = p.topic
                    val parts = world.phases.filter { it.topic == p.topic }
                    item(key = "assunto-${p.id}") {
                        Text(
                            "📘 ${p.topic}  ·  ${parts.count { it.cleared }}/${parts.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                item(key = p.id) { PhaseNode(p, i, isNext = p.id == nextId) { onStart(QuizPlans.phase(c, p)) } }
            }
            item(key = "chefe-${world.id}") { BossNode(world) { onStart(QuizPlans.boss(world, data.attempts)) } }
        }
    }
}

@Composable
private fun EmptyCard() {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("🗺️ O mapa ainda está vazio", fontWeight = FontWeight.Bold)
            Text(
                "No PC, o app lê as notas de questões da pasta de concursos ao abrir. " +
                    "No celular, as questões chegam pela sincronização com o PC (Progresso → Sincronizar agora).",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ModeCard(emoji: String, title: String, subtitle: String, enabled: Boolean, highlight: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = if (highlight) BorderStroke(2.dp, OmniColors.Gold) else null,
        modifier = Modifier.widthIn(min = 200.dp, max = 300.dp).alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 28.sp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WorldHeader(world: World) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), Color.Transparent)))) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(world.hero.emoji, fontSize = 40.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Mundo: ${world.subject}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                    Text("Herói: ${world.hero.name}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "★ ${world.stars}/${world.maxStars} · fases ${world.cleared}/${world.phases.size} · ${world.questionCount} questões",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** Nó da trilha em zigue-zague: número da fase, estrelas e cadeado. */
@Composable
private fun PhaseNode(phase: Phase, index: Int, isNext: Boolean, onClick: () -> Unit) {
    val bias = listOf(-0.6f, -0.2f, 0.2f, 0.6f, 0.2f, -0.2f)[index % 6]
    val pulse by rememberInfiniteTransition(label = "proxima").animateFloat(
        1f, if (isNext) 1.1f else 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulso",
    )
    val color = when {
        !phase.unlocked -> MaterialTheme.colorScheme.surfaceVariant
        phase.stars == 3 -> OmniColors.Gold
        phase.cleared -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val onColor = when {
        !phase.unlocked -> MaterialTheme.colorScheme.onSurfaceVariant
        phase.stars == 3 -> Color(0xFF3A2600)
        phase.cleared -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = BiasAlignment(bias, 0f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(if (phase.unlocked) 1f else 0.55f)) {
            Surface(
                onClick = onClick,
                enabled = phase.unlocked,
                shape = CircleShape,
                color = color,
                border = if (isNext) BorderStroke(3.dp, OmniColors.Gold) else null,
                shadowElevation = if (phase.unlocked) 4.dp else 0.dp,
                modifier = Modifier.size(64.dp).scale(pulse),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(if (phase.unlocked) "${phase.number}" else "🔒", color = onColor, fontWeight = FontWeight.Black, fontSize = 22.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "★".repeat(phase.stars) + "☆".repeat(3 - phase.stars),
                color = if (phase.stars > 0) OmniColors.Gold else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp,
            )
            Text(
                if (isNext) "JOGAR · ${phase.questions.size} questões" else "${phase.questions.size} questões",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                color = if (isNext) OmniColors.Gold else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BossNode(world: World, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(2.dp, if (world.bossWon) OmniColors.Gold else OmniColors.Wrong.copy(alpha = if (world.bossUnlocked) 1f else 0.3f)),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (world.bossUnlocked) world.boss.emoji else "🔒", fontSize = 52.sp)
            Text("Chefão do mundo: ${world.boss.name}", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                when {
                    world.bossWon -> "✓ Derrotado! Melhor marca: ${((world.bossBest ?: 0f) * 100).toInt()}%. Pode lutar de novo para treinar."
                    world.bossUnlocked -> "${Campaigns.BOSS_QUESTIONS} questões do mundo todo, as que você mais erra primeiro. Vence com 60%." +
                        (world.bossBest?.let { " Melhor marca: ${(it * 100).toInt()}%." } ?: "")
                    else -> "Ganhe ao menos 1 estrela em cada assunto deste mundo para abrir."
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onClick, enabled = world.bossUnlocked) { Text(if (world.bossWon) "Lutar de novo" else "Enfrentar o chefão") }
        }
    }
}
