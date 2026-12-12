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
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.addManualCard
import dev.joaosnet.omniflash.core.data.newRunId
import dev.joaosnet.omniflash.core.data.saveAttempt
import dev.joaosnet.omniflash.core.data.saveRun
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
)

@OptIn(ExperimentalTime::class)
internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** Run Rápida nova: salas fracas e novas primeiro, 50 HP. */
fun OmniRepository.newDungeon(
    questions: List<Question>, attempts: List<QuestionAttempt>, rooms: Int, worldId: String?, readLock: Int,
): Match? {
    val list = Dungeon.quickRooms(questions, attempts, rooms, worldId)
    if (list.isEmpty()) return null
    val plan = QuizPlan(QuizMode.DUNGEON, "rapida", "🏰 Dungeon · Run Rápida (${list.size} salas)", list)
    return Match(
        newRunId(), QuizSession(plan),
        dungeon = DungeonState(DungeonRun(Dungeon.QUICK_HP), rooms, worldId, readLock, nowMillis()),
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

    fun confirm(bet: Bet) {
        val m = current
        val st = m.dungeon ?: return
        val s = m.session
        val q = s.current ?: return
        if (s.revealed || s.finished) return
        val option = if (bet == Bet.PULAR) -1 else st.selected ?: return
        val elapsed = ((nowMillis() - st.roomStartMillis) / 1000).toInt()
        val lock = Brake.lockSeconds(q.subject, Traps.has(textOf(q)), st.readLock)
        if (bet != Bet.PULAR && elapsed < lock) return
        val after = s.answer(option)
        val correct = if (bet == Bet.PULAR) null else after.lastCorrect
        val run = st.run.resolve(Room(q.subject, bet, correct, elapsed, st.struck.size, q.options.size))
        val out = run.last!!
        when {
            correct == true -> feedback.right()
            correct == false && out.critical -> scope.launch { feedback.critical() }
            correct == false -> feedback.wrong()
            out.perfectDefense -> scope.launch { feedback.softDouble() }
            else -> feedback.tap()
        }
        if (out.enteredSobrevida) feedback.play(Sfx.BOSS_LOSE)
        change(m.copy(session = after, dungeon = st.copy(run = run)))
        scope.launch { runCatching { repository.saveAttempt(q, m.runId, QuizMode.DUNGEON, option) } }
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
            scope.launch { runCatching { repository.saveRun(m.runId, QuizMode.DUNGEON, "rapida", after.answered, after.correct) } }
            if (st.run.approved && after.correct >= Dungeon.cutoff(after.total)) feedback.big(Sfx.BOSS_WIN) else feedback.play(Sfx.BOSS_LOSE)
        }
        change(
            m.copy(
                session = after,
                saved = m.saved || finishing,
                dungeon = st.copy(selected = null, struck = emptySet(), roomStartMillis = nowMillis()),
            ),
        )
    }

    fun quit() {
        val m = current
        val s = m.session
        // Sair no meio ainda guarda a Run com o que respondeu.
        if (!m.saved && !s.finished && s.answered > 0) {
            scope.launch { runCatching { repository.saveRun(m.runId, QuizMode.DUNGEON, "rapida", s.answered, s.correct) } }
        }
        onExit()
    }

    LaunchedEffect(keys) {
        keys.collect { cmd ->
            val m = current
            val opt = cmd.option
            when {
                opt != null -> select(opt)
                cmd == KeyCommand.NEXT || cmd == KeyCommand.FLIP -> {
                    val wrong = m.session.revealed && m.dungeon?.run?.last?.correct == false
                    if (!m.session.revealed) confirm(Bet.PROVAVEL) else if (!wrong) advance()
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
            DungeonEnd(s, st.run, onExit = onExit, onAgain = onAgain)
        } else {
            Hud(s, st.run)
            RoomPanel(
                s, st,
                onSelect = ::select, onStrike = ::strike, onBet = ::confirm, onNext = ::advance,
                onAutopsy = { cause, rule ->
                    val q = s.current
                    if (q != null) scope.launch { runCatching { repository.addManualCard(q.subject, q.topic, "", cause.label, rule, "") } }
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
private fun Hud(s: QuizSession, run: DungeonRun) {
    val hp by animateFloatAsState(run.hp.toFloat() / run.maxHp, tween(250), label = "hp")
    val needed = Dungeon.cutoff(s.total)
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
            Pill("Corte ${s.correct}/$needed", if (s.correct >= needed) OmniColors.Right else MaterialTheme.colorScheme.primary)
            if (run.multiplier > 1.0) Pill("❄️ ${fmt(run.multiplier)}x", OmniColors.Fire)
            if (run.sobrevida) Pill("SOBREVIDA · sem selo", OmniColors.Wrong)
            Spacer(Modifier.weight(1f))
            Text("${run.points} pts", style = MaterialTheme.typography.labelMedium, color = OmniColors.Xp, fontWeight = FontWeight.Bold)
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
    onSelect: (Int) -> Unit,
    onStrike: (Int) -> Unit,
    onBet: (Bet) -> Unit,
    onNext: () -> Unit,
    onAutopsy: (Cause, String) -> Unit,
) {
    val q = s.current ?: return
    val scroll = rememberScrollState()
    LaunchedEffect(s.index) { scroll.scrollTo(0) }
    val hasKeyboard = LocalHasKeyboard.current
    val trap = remember(q.id) { Traps.has(textOf(q)) }
    val out = st.run.last.takeIf { s.revealed }

    Column(Modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                    else "🛡️ Pulou. Resposta: ${q.answerLetter}. Ela vai para a Revisão de erros."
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
                Autopsy(q.id, preselect = if (out.hasty) Cause.PRESSA else null, last = s.isLast, onSave = onAutopsy)
            } else {
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text((if (s.isLast) "Ver resultado" else "Próxima sala") + if (hasKeyboard) "  (Enter)" else "", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (out == null) BetBar(s.index, q.subject, trap, st, hasKeyboard, onBet)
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
private fun Autopsy(questionId: String, preselect: Cause?, last: Boolean, onSave: (Cause, String) -> Unit) {
    var cause by remember(questionId) { mutableStateOf(preselect) }
    var rule by remember(questionId) { mutableStateOf("") }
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
                "Vira card na revisão de hoje.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DungeonEnd(s: QuizSession, run: DungeonRun, onExit: () -> Unit, onAgain: () -> Unit) {
    val needed = Dungeon.cutoff(s.total)
    val passed = s.correct >= needed
    val approved = run.approved && passed
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (approved) "🏆" else if (run.sobrevida) "💀" else "🏰", fontSize = 64.sp)
        Text(
            when {
                approved -> "Run Aprovada!"
                run.sobrevida -> "Run concluída em Sobrevida"
                else -> "Abaixo da linha de corte"
            },
            color = if (approved) OmniColors.Right else OmniColors.Wrong,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        )
        Text(
            "Acertos ${s.correct}/${s.total} · corte $needed · ${run.points} pts",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
