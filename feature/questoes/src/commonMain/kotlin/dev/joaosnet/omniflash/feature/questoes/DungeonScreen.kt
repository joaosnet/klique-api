package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.RoomRecord
import dev.joaosnet.omniflash.core.data.addManualCard
import dev.joaosnet.omniflash.core.data.editCard
import dev.joaosnet.omniflash.core.data.newRunId
import dev.joaosnet.omniflash.core.data.saveAttempt
import dev.joaosnet.omniflash.core.data.saveDungeonRoom
import dev.joaosnet.omniflash.core.data.saveRun
import dev.joaosnet.omniflash.core.domain.dungeon.BossLives
import dev.joaosnet.omniflash.core.domain.dungeon.BossSource
import dev.joaosnet.omniflash.core.domain.dungeon.CampaignResult
import dev.joaosnet.omniflash.core.domain.dungeon.CampaignRoom
import dev.joaosnet.omniflash.core.domain.dungeon.ErrorBoss
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaign
import dev.joaosnet.omniflash.core.domain.dungeon.ExamCampaigns
import dev.joaosnet.omniflash.core.domain.dungeon.ExamSize
import dev.joaosnet.omniflash.core.designsystem.KeyCommand
import dev.joaosnet.omniflash.core.designsystem.LocalHasKeyboard
import dev.joaosnet.omniflash.core.designsystem.LocalKeyCommands
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.Pill
import dev.joaosnet.omniflash.core.designsystem.rememberFeedback
import dev.joaosnet.omniflash.core.domain.dungeon.Bet
import dev.joaosnet.omniflash.core.domain.dungeon.Brake
import dev.joaosnet.omniflash.core.domain.dungeon.Cause
import dev.joaosnet.omniflash.core.domain.dungeon.Dungeon
import dev.joaosnet.omniflash.core.domain.dungeon.DungeonRun
import dev.joaosnet.omniflash.core.domain.dungeon.Room
import dev.joaosnet.omniflash.core.domain.dungeon.Traps
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.quiz.Question
import dev.joaosnet.omniflash.core.domain.quiz.QuestionAttempt
import dev.joaosnet.omniflash.core.domain.quiz.QuestionNoteParser
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizPlan
import dev.joaosnet.omniflash.core.domain.quiz.QuizSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Estado da Dungeon da Aprovação que não cabe no [QuizSession]. */
data class DungeonState(
    val run: DungeonRun,
    val rooms: Int,
    /** Matéria escolhida (null = todas). */
    val worldId: String?,
    /** Trava de leitura em Português sem armadilha (segundos). */
    val readLock: Int,
    val roomStartMillis: Long,
    val selected: Int? = null,
    val struck: Set<Int> = emptySet(),
    val kind: RunKind = RunKind.RAPIDA,
    val campaign: ExamCampaign? = null,
    val size: ExamSize = ExamSize.METADE,
    /** Salas da Campanha, na mesma ordem das questões da sessão. */
    val campaignRooms: List<CampaignRoom> = emptyList(),
    val results: List<CampaignResult> = emptyList(),
    val tiPlanned: Int = 0,
    /** Buff Despertar (+25% de pontos) ativo nesta Run. */
    val buff: Boolean = false,
    /** Bosses vivos quando a Run começou, atualizados a cada sala. */
    val bosses: Map<String, ErrorBoss> = emptyMap(),
    /** Ids das salas que são cards (autoavaliação). */
    val cardRooms: Set<String> = emptySet(),
    val ruleShown: Boolean = false,
    val encounter: BossEncounter? = null,
    val blows: Int = 0,
    val purifiedNow: Int = 0,
)

@OptIn(ExperimentalTime::class)
internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** Run Rápida nova: salas fracas e novas primeiro, 50 HP. */
fun OmniRepository.newDungeon(
    questions: List<Question>, attempts: List<QuestionAttempt>, rooms: Int, worldId: String?, readLock: Int,
    bosses: List<ErrorBoss> = emptyList(),
): Match? {
    val list = Dungeon.quickRooms(questions, attempts, rooms, worldId)
    if (list.isEmpty()) return null
    val plan = QuizPlan(QuizMode.DUNGEON, "rapida", "🏰 Dungeon · Run Rápida (${list.size} salas)", list)
    return Match(
        newRunId(), QuizSession(plan),
        dungeon = DungeonState(
            DungeonRun(Dungeon.QUICK_HP), rooms, worldId, readLock, nowMillis(), bosses = bosses.associateBy { it.key },
        ),
    )
}

/** Tela da Run: HUD com HP, escudo, combo e linha de corte; freio, apostas e autópsia sem trocar de tela. */
@Composable
fun DungeonScreen(
    repository: OmniRepository,
    match: Match,
    onChange: (Match) -> Unit,
    onExit: () -> Unit,
    onAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    val keys = LocalKeyCommands.current
    val current by rememberUpdatedState(match)
    val change by rememberUpdatedState(onChange)
    val cardsFlow = remember(repository) { repository.observeCards() }
    val cards by cardsFlow.collectAsState(emptyList())

    /** Boss desta sala depois do encontro; conta golpes e purificações. */
    fun bossStep(st: DungeonState, q: Question, won: Boolean, source: BossSource): DungeonState {
        val before = st.bosses[q.id]
        val after = BossLives.after(before, q.id, q.subject, q.topic, source, repository.today(), won)
        val blow = before != null && after != null && after.lives < before.lives
        val purified = blow && after.purified
        if (purified) feedback.big(Sfx.BOSS_WIN)
        return st.copy(
            bosses = if (after != null) st.bosses + (q.id to after) else st.bosses,
            encounter = BossEncounter(before, after),
            blows = st.blows + if (blow) 1 else 0,
            purifiedNow = st.purifiedNow + if (purified) 1 else 0,
        )
    }

    fun confirm(bet: Bet) {
        val m = current
        val st = m.dungeon ?: return
        val s = m.session
        val q = s.current ?: return
        if (s.revealed || s.finished || q.id in st.cardRooms) return
        val option = if (bet == Bet.PULAR) -1 else st.selected ?: return
        val elapsed = ((nowMillis() - st.roomStartMillis) / 1000).toInt()
        val trap = Traps.has(textOf(q))
        val lock = Brake.lockSeconds(q.subject, trap, st.readLock)
        if (bet != Bet.PULAR && elapsed < lock) return
        val after = s.answer(option)
        val correct = if (bet == Bet.PULAR) null else after.lastCorrect
        val info = st.roomInfo(s.index)
        val damage = if (st.campaign == ExamCampaign.TCE_GO && info?.ti == true) ExamCampaigns.TI_DAMAGE else 1.0
        val points = if (st.buff) ExamCampaigns.BUFF_FACTOR else 1.0
        val run = st.run.resolve(Room(q.subject, bet, correct, elapsed, st.struck.size, q.options.size, damage, points))
        val out = run.last!!
        when {
            correct == true -> feedback.right()
            correct == false && out.critical -> scope.launch { feedback.critical() }
            correct == false -> feedback.wrong()
            out.perfectDefense -> scope.launch { feedback.softDouble() }
            else -> feedback.tap()
        }
        if (out.enteredSobrevida) feedback.play(Sfx.BOSS_LOSE)
        // Pular manda a questão direto para a fila de Bosses (conta como erro para o Boss).
        val next = bossStep(st.copy(run = run, results = st.withResult(s.index, correct)), q, correct == true, BossSource.QUESTAO)
        change(m.copy(session = after, dungeon = next))
        val record = RoomRecord(
            m.runId, q.id, st.stage(), q.subject, bet, correct, elapsed, st.struck.size, trap,
            q.options.size == 2, out.hasty, out.perfectDefense,
        )
        scope.launch {
            runCatching { repository.saveAttempt(q, m.runId, QuizMode.DUNGEON, option) }
            runCatching { repository.saveDungeonRoom(record) }
        }
    }

    /** Sala de card: o jogador diz se venceu; vira revisão do card (mesma fila da aba Revisar). */
    fun judgeCard(won: Boolean) {
        val m = current
        val st = m.dungeon ?: return
        val s = m.session
        val q = s.current ?: return
        if (s.revealed || s.finished || q.id !in st.cardRooms) return
        val after = s.answer(if (won) q.answer else 1)
        val run = st.run.resolve(Room(q.subject, Bet.PROVAVEL, won, 999, 0, 0))
        if (won) feedback.right() else feedback.wrong()
        change(m.copy(session = after, dungeon = bossStep(st.copy(run = run), q, won, BossSource.CARD)))
        scope.launch { runCatching { repository.review(q.id, won) } }
    }

    fun showRule() {
        val m = current
        val st = m.dungeon ?: return
        feedback.tap()
        change(m.copy(dungeon = st.copy(ruleShown = true)))
    }

    fun select(option: Int) {
        val m = current
        val st = m.dungeon ?: return
        val q = m.session.current ?: return
        if (m.session.revealed || option !in q.options.indices || option in st.struck) return
        feedback.tap()
        change(m.copy(dungeon = st.copy(selected = option)))
    }

    fun strike(option: Int) {
        val m = current
        val st = m.dungeon ?: return
        if (m.session.revealed) return
        feedback.tap()
        val struck = if (option in st.struck) st.struck - option else st.struck + option
        change(m.copy(dungeon = st.copy(struck = struck, selected = st.selected?.takeIf { it !in struck })))
    }

    fun advance() {
        val m = current
        val st = m.dungeon ?: return
        if (!m.session.revealed) return
        val after = m.session.next()
        val finishing = after.finished && !m.saved
        if (finishing) {
            scope.launch { runCatching { repository.saveRun(m.runId, QuizMode.DUNGEON, st.stage(), after.answered, after.correct) } }
            val passed = st.score(after.total)?.passed ?: (after.correct >= Dungeon.cutoff(after.total))
            if (st.run.approved && passed) feedback.big(Sfx.BOSS_WIN) else feedback.play(Sfx.BOSS_LOSE)
        }
        change(
            m.copy(
                session = after,
                saved = m.saved || finishing,
                dungeon = st.copy(
                    selected = null, struck = emptySet(), roomStartMillis = nowMillis(), ruleShown = false, encounter = null,
                ),
            ),
        )
    }

    fun quit() {
        val m = current
        val s = m.session
        // Sair no meio ainda guarda a Run com o que respondeu (Campanha incompleta fica marcada como parcial).
        if (!m.saved && !s.finished && s.answered > 0) {
            val stage = m.dungeon?.stage(partial = true) ?: "rapida"
            scope.launch { runCatching { repository.saveRun(m.runId, QuizMode.DUNGEON, stage, s.answered, s.correct) } }
        }
        onExit()
    }

    LaunchedEffect(keys) {
        keys.collect { cmd ->
            val m = current
            val opt = cmd.option
            val card = m.session.current?.id?.let { it in m.dungeon?.cardRooms.orEmpty() } == true
            when {
                opt != null -> if (!card) select(opt)
                cmd == KeyCommand.NEXT || cmd == KeyCommand.FLIP -> {
                    val wrong = !card && m.session.revealed && m.dungeon?.run?.last?.correct == false
                    when {
                        card && !m.session.revealed -> if (m.dungeon?.ruleShown != true) showRule()
                        !m.session.revealed -> confirm(Bet.PROVAVEL)
                        !wrong -> advance()
                    }
                }
                else -> Unit
            }
        }
    }

    val s = match.session
    val st = match.dungeon ?: return
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.plan.title, Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = ::quit) { Text(if (s.finished) "Voltar ao mapa" else "Sair") }
        }
        if (s.finished) {
            DungeonEnd(s, st, onExit = onExit, onAgain = onAgain)
        } else {
            Hud(s, st)
            val q = s.current
            val existing = q?.let { cur -> cards.firstOrNull { it.questionId == cur.id && cur.id.isNotBlank() } }
            RoomPanel(
                s, st,
                existingRule = existing?.rule.orEmpty(),
                onSelect = ::select, onStrike = ::strike, onBet = ::confirm, onNext = ::advance,
                onReveal = ::showRule, onJudge = ::judgeCard,
                onAutopsy = { cause, rule ->
                    if (q != null) scope.launch {
                        runCatching {
                            // Já tem card desse erro: atualiza a regra em vez de criar outro.
                            if (existing != null) repository.editCard(existing.id, cause.label, rule)
                            else repository.addManualCard(q.subject, q.topic, "", cause.label, rule, "", questionId = q.id)
                        }
                    }
                    advance()
                },
            )
        }
    }
}

/** Texto do enunciado fora dos blocos de código (onde as armadilhas importam). */
private fun textOf(q: Question): String =
    QuestionNoteParser.segments(q.stem).filterNot { it.first }.joinToString("\n") { it.second }

@Composable
private fun Hud(s: QuizSession, st: DungeonState) {
    val run = st.run
    val hp by animateFloatAsState(run.hp.toFloat() / run.maxHp, tween(250), label = "hp")
    val needed = Dungeon.cutoff(s.total)
    val exam = st.score(s.total)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("❤️ ${run.hp}/${run.maxHp}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            LinearProgressIndicator(
                progress = { hp },
                color = if (run.sobrevida) MaterialTheme.colorScheme.outline else OmniColors.Wrong,
                modifier = Modifier.weight(1f).height(10.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("🛡️ ${run.shield}", color = OmniColors.Shield, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Sala ${s.index + 1}/${s.total}", style = MaterialTheme.typography.labelMedium)
            when {
                exam != null -> Pill(exam.headline, if (exam.passed) OmniColors.Right else MaterialTheme.colorScheme.primary)
                st.kind == RunKind.BOSS_RUSH -> Pill("⚔️ ${st.blows} golpes · ✨ ${st.purifiedNow}", OmniColors.Gold)
                else -> Pill("Corte ${s.correct}/$needed", if (s.correct >= needed) OmniColors.Right else MaterialTheme.colorScheme.primary)
            }
            if (run.multiplier > 1.0) Pill("❄️ ${fmt(run.multiplier)}x", OmniColors.Fire)
            if (st.buff) Pill("☀️ +25%", OmniColors.Gold)
            if (run.sobrevida) Pill("SOBREVIDA · sem selo", OmniColors.Wrong)
            Spacer(Modifier.weight(1f))
            Text("${run.points} pts", style = MaterialTheme.typography.labelMedium, color = OmniColors.Xp, fontWeight = FontWeight.Bold)
        }
        if (exam != null) {
            val ti = if (st.campaign == ExamCampaign.TCE_GO && st.roomInfo(s.index)?.ti == true) " · sala de TI: dano 2x" else ""
            Text(
                exam.cutoffLine + ti,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun fmt(x: Double): String = when (x) {
    1.25 -> "1,25"
    1.5 -> "1,5"
    2.0 -> "2"
    else -> "1"
}

@Composable
private fun RoomPanel(
    s: QuizSession,
    st: DungeonState,
    existingRule: String,
    onSelect: (Int) -> Unit,
    onStrike: (Int) -> Unit,
    onBet: (Bet) -> Unit,
    onNext: () -> Unit,
    onReveal: () -> Unit,
    onJudge: (Boolean) -> Unit,
    onAutopsy: (Cause, String) -> Unit,
) {
    val q = s.current ?: return
    val scroll = rememberScrollState()
    LaunchedEffect(s.index) { scroll.scrollTo(0) }
    val hasKeyboard = LocalHasKeyboard.current
    val isCard = q.id in st.cardRooms
    val trap = remember(q.id) { !isCard && Traps.has(textOf(q)) }
    val out = st.run.last.takeIf { s.revealed }

    Column(Modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BossLifeBar(st.encounter, st.bosses[q.id], s.revealed)
        if (isCard) {
            CardRoom(q, st.ruleShown, s.revealed, onReveal, onJudge)
            if (s.revealed) {
                val won = s.lastCorrect == true
                OutcomeLine(
                    if (won) "✓ Venceu o Boss do card. +${out?.points ?: 0} pts" else "✗ Perdeu. -${out?.hpDamage ?: 0} HP. O card volta amanhã.",
                    if (won) OmniColors.Right else OmniColors.Wrong,
                )
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text((if (s.isLast) "Ver resultado" else "Próximo Boss") + if (hasKeyboard) "  (Enter)" else "", fontWeight = FontWeight.Bold)
                }
            }
            return@Column
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = if (trap) BorderStroke(2.dp, OmniColors.Wrong) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${q.subject} · ${q.topic}", Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    if (trap) Pill("⚠️ ARMADILHA", OmniColors.Wrong)
                }
                QuestionNoteParser.segments(q.stem).forEach { (code, text) ->
                    if (code) {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text, fontFamily = FontFamily.Monospace, fontSize = 14.sp, softWrap = false,
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(10.dp),
                            )
                        }
                    } else {
                        Text(highlightTraps(text), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        q.options.forEachIndexed { i, text ->
            DungeonOption(
                letter = 'A' + i,
                text = text,
                selected = st.selected == i,
                struck = i in st.struck,
                revealed = s.revealed,
                right = i == q.answer,
                chosenWrong = s.revealed && s.chosen == i && i != q.answer,
                canStrike = q.options.size > 2,
                onClick = { onSelect(i) },
                onStrike = { onStrike(i) },
            )
        }

        if (out != null) {
            OutcomeLine(out.let { o ->
                when (o.correct) {
                    true -> buildString {
                        append("✓ Acertou! +${o.points} pts")
                        if (o.critical) append(" · golpe crítico")
                        if (o.coldRead) append(" · ❄️ Leitura Fria +${o.shieldGain} 🛡️")
                    }
                    false -> buildString {
                        append("✗ Errou. Resposta: ${q.answerLetter}.")
                        if (o.hpDamage > 0) append(" -${o.hpDamage} HP")
                        if (o.shieldAbsorbed > 0) append(" (escudo segurou ${o.shieldAbsorbed})")
                        if (o.hasty) append(" · ERRO POR PRESSA")
                        if (o.bet == Bet.CERTEZA) append(" · Excesso de confiança")
                    }
                    null -> if (o.perfectDefense) "🛡️ Defesa Perfeita: +${o.shieldGain} escudo, nota intacta. Resposta: ${q.answerLetter}."
                    else "🛡️ Pulou. Resposta: ${q.answerLetter}. Ela vai direto para a fila de Bosses."
                }
            }, color = when (out.correct) {
                true -> OmniColors.Right
                false -> OmniColors.Wrong
                null -> OmniColors.Shield
            })
            if (out.enteredSobrevida) {
                Text(
                    "💀 HP zerado: você entrou em Sobrevida. Termine a Run para corrigir tudo; ela só perde o selo de Aprovada.",
                    style = MaterialTheme.typography.bodyMedium, color = OmniColors.Wrong,
                )
            }
            if (q.explanation.isNotBlank()) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text("💡 ${q.explanation}", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (out.correct == false) {
                Autopsy(q.id, preselect = if (out.hasty) Cause.PRESSA else null, rule0 = existingRule, last = s.isLast, onSave = onAutopsy)
            } else {
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text((if (s.isLast) "Ver resultado" else "Próxima sala") + if (hasKeyboard) "  (Enter)" else "", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (out == null && !isCard) BetBar(s.index, q.subject, trap, st, hasKeyboard, onBet)
    }
}

/** Barra fixa de apostas. O relógio da trava mora só aqui, para não redesenhar a questão a cada tique. */
@Composable
private fun BetBar(index: Int, subject: String, trap: Boolean, st: DungeonState, hasKeyboard: Boolean, onBet: (Bet) -> Unit) {
    val lock = Brake.lockSeconds(subject, trap, st.readLock)
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(index, st.roomStartMillis) {
        while (true) {
            now = nowMillis()
            if (now - st.roomStartMillis >= lock * 1000L) break
            delay(250)
        }
    }
    val remaining = (lock - ((now - st.roomStartMillis) / 1000).toInt()).coerceAtLeast(0)
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val ready = remaining == 0 && st.selected != null
                OutlinedButton(onClick = { onBet(Bet.PULAR) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("🛡️ Pular", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(onClick = { onBet(Bet.PROVAVEL) }, enabled = ready, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text(if (remaining > 0) "🔒 ${remaining}s" else "🤔 Provável", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = { onBet(Bet.CERTEZA) }, enabled = ready,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniColors.Gold, contentColor = Color(0xFF3A2600)),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(if (remaining > 0) "🔒 ${remaining}s" else "🎯 Certeza", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Text(
                when {
                    trap && remaining > 0 -> "Comando-armadilha: releia o que a questão pede. Risque as que sabe que não são."
                    remaining > 0 -> "Leitura sem pressa: a trava solta em ${remaining}s."
                    st.selected == null -> "Escolha uma alternativa. Certeza dobra o ganho e o dano."
                    else -> "Certeza = 2x pontos se acertar, 2x dano se errar."
                } + if (hasKeyboard) "  ·  A–E escolhe, Enter = Provável" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OutcomeLine(text: String, color: Color) {
    Text(text, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** Destaca as palavras-armadilha no enunciado. */
@Composable
private fun highlightTraps(text: String) = buildAnnotatedString {
    val ranges = Traps.find(text)
    var at = 0
    ranges.forEach { r ->
        append(text.substring(at, r.first))
        withStyle(SpanStyle(color = OmniColors.Wrong, fontWeight = FontWeight.Black, background = OmniColors.Wrong.copy(alpha = 0.15f))) {
            append(text.substring(r))
        }
        at = r.last + 1
    }
    append(text.substring(at))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DungeonOption(
    letter: Char,
    text: String,
    selected: Boolean,
    struck: Boolean,
    revealed: Boolean,
    right: Boolean,
    chosenWrong: Boolean,
    canStrike: Boolean,
    onClick: () -> Unit,
    onStrike: () -> Unit,
) {
    val accent = when {
        revealed && right -> OmniColors.Right
        chosenWrong -> OmniColors.Wrong
        !revealed && selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val strong = (revealed && right) || chosenWrong || (!revealed && selected)
    val dim = struck || (revealed && !right && !chosenWrong)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (strong) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (strong) 2.dp else 1.dp, if (strong) accent else accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().alpha(if (dim) 0.45f else 1f),
    ) {
        Row(
            Modifier
                .combinedClickable(enabled = !revealed, onClick = onClick, onLongClick = if (canStrike) onStrike else null)
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = if (strong) accent else MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "$letter", fontWeight = FontWeight.Black,
                        color = if (strong) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text, Modifier.weight(1f).padding(vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
            )
            when {
                revealed && right -> Text("✓", color = accent, fontWeight = FontWeight.Black, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
                chosenWrong -> Text("✗", color = accent, fontWeight = FontWeight.Black, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
                !revealed && canStrike -> TextButton(onClick = onStrike) {
                    Text(if (struck) "↺" else "✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> Unit
            }
        }
    }
}

/** Autópsia em 1 toque: causa + regra de 1 linha, sem sair da sala. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Autopsy(questionId: String, preselect: Cause?, rule0: String, last: Boolean, onSave: (Cause, String) -> Unit) {
    var cause by remember(questionId) { mutableStateOf(preselect) }
    var rule by remember(questionId, rule0) { mutableStateOf(rule0) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, OmniColors.Wrong.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🔬 Autópsia do erro", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Cause.entries.forEach { c ->
                    FilterChip(selected = cause == c, onClick = { cause = c }, label = { Text(c.label) })
                }
            }
            OutlinedTextField(
                rule, { rule = it.replace("\n", " ") },
                label = { Text("Regra de 1 linha (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { cause?.let { onSave(it, rule) } }, enabled = cause != null, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (last) "Salvar e ver resultado" else "Salvar e próxima sala", fontWeight = FontWeight.Bold)
            }
            Text(
                if (rule0.isNotBlank()) "Você já tem card desse erro: a regra veio dele e será atualizada."
                else "Vira card na revisão e Boss com 3 vidas.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DungeonEnd(s: QuizSession, st: DungeonState, onExit: () -> Unit, onAgain: () -> Unit) {
    val run = st.run
    val needed = Dungeon.cutoff(s.total)
    val exam = st.score(s.total)
    val rush = st.kind == RunKind.BOSS_RUSH
    val passed = exam?.passed ?: (s.correct >= needed)
    val approved = run.approved && passed
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (approved) "🏆" else if (run.sobrevida) "💀" else if (rush) "👹" else "🏰", fontSize = 64.sp)
        Text(
            when {
                rush && !run.sobrevida -> "Boss Rush concluído"
                approved && exam != null -> "Aprovado na ${st.campaign?.label}!"
                approved -> "Run Aprovada!"
                run.sobrevida -> "Run concluída em Sobrevida"
                else -> "Abaixo da linha de corte"
            },
            color = if (approved || (rush && !run.sobrevida)) OmniColors.Right else OmniColors.Wrong,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        )
        Text(
            when {
                exam != null -> exam.headline
                rush -> "⚔️ ${st.blows} golpes · ✨ ${st.purifiedNow} purificados · ${run.points} pts"
                else -> "Acertos ${s.correct}/${s.total} · corte $needed · ${run.points} pts"
            },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        if (exam != null) {
            Text(exam.cutoffLine, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (exam.extra.isNotBlank()) Text(exam.extra, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            if (st.size != ExamSize.COMPLETA) {
                Text(
                    "Run de ${s.total} salas: linhas de corte proporcionais à prova inteira.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!rush && (st.blows > 0 || st.purifiedNow > 0)) Stat("👹 Golpes em Bosses", "${st.blows} (✨ ${st.purifiedNow} purificados)")
                if (st.buff) Stat("☀️ Buff Despertar", "+25% de pontos")
                Stat("❄️ Leituras Frias", "${run.coldReads}")
                Stat("⚡ Erros por pressa", "${run.hasty}")
                Stat("🎯 Acerto na Certeza", run.sureAccuracy?.let { "${(it * 100).toInt()}% de ${run.sureTotal} (meta 85%)" } ?: "não apostou")
                Stat("🛡️ Defesas Perfeitas", "${run.perfectDefenses}")
                Stat("↪️ Puladas", if (run.skipped > 0) "${run.skipped} (vão para a Revisão de erros)" else "0")
                Stat("🧭 Calibragem", "${run.calibration}")
                Stat("❤️ HP final", "${run.hp}/${run.maxHp}")
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onAgain, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ Nova Run", fontWeight = FontWeight.Bold) }
        TextButton(onClick = onExit) { Text("Voltar ao mapa") }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

/** Escolhas antes de entrar: salas, matéria e trava de leitura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DungeonSetup(
    worlds: List<Pair<String, String>>,
    readLock: Int,
    onReadLock: (Int) -> Unit,
    onStart: (rooms: Int, worldId: String?) -> Unit,
    onClose: () -> Unit,
) {
    var rooms by remember { mutableStateOf(Dungeon.ROOM_CHOICES[1]) }
    var world by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(2.dp, OmniColors.Gold),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🏰 Dungeon da Aprovação · Run Rápida", Modifier.weight(1f), fontWeight = FontWeight.Black)
                TextButton(onClick = onClose) { Text("Fechar") }
            }
            Text(
                "${Dungeon.QUICK_HP} HP. Erro tira 10 (Certeza errada 2x, pressa 1,5x). Acerto lendo com calma e riscando 2 " +
                    "alternativas é Leitura Fria: +escudo e combo até 2x. HP zerado não expulsa: vira Sobrevida.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Salas", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dungeon.ROOM_CHOICES.forEach { n -> FilterChip(selected = rooms == n, onClick = { rooms = n }, label = { Text("$n") }) }
            }
            Text("Matéria", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = world == null, onClick = { world = null }, label = { Text("Todas") })
                worlds.forEach { (id, name) -> FilterChip(selected = world == id, onClick = { world = id }, label = { Text(name) }) }
            }
            Text("Trava de leitura em Português", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10, 15, 20).forEach { n ->
                    FilterChip(selected = readLock == n, onClick = { onReadLock(n) }, label = { Text("${n}s") })
                }
            }
            Button(onClick = { onStart(rooms, world) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Entrar na dungeon", fontWeight = FontWeight.Bold)
            }
        }
    }
}
