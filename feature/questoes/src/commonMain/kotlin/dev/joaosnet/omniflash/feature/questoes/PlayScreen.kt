package dev.joaosnet.omniflash.feature.questoes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.saveAttempt
import dev.joaosnet.omniflash.core.data.saveRun
import dev.joaosnet.omniflash.core.designsystem.Bar
import dev.joaosnet.omniflash.core.designsystem.BossBar
import dev.joaosnet.omniflash.core.designsystem.KeyCommand
import dev.joaosnet.omniflash.core.designsystem.LocalHasKeyboard
import dev.joaosnet.omniflash.core.designsystem.LocalKeyCommands
import dev.joaosnet.omniflash.core.designsystem.OmniColors
import dev.joaosnet.omniflash.core.designsystem.Pill
import dev.joaosnet.omniflash.core.designsystem.rememberFeedback
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.quiz.Campaigns
import dev.joaosnet.omniflash.core.domain.quiz.QuestionNoteParser
import dev.joaosnet.omniflash.core.domain.quiz.QuizMode
import dev.joaosnet.omniflash.core.domain.quiz.QuizSession
import kotlinx.coroutines.launch

/** Partida em andamento. Fica no topo do app para não se perder ao trocar de aba. */
data class Match(
    val runId: String,
    val session: QuizSession,
    /** Recorde da sobrevivência antes desta partida. */
    val bestBefore: Int = 0,
    val saved: Boolean = false,
    /** Preenchido só na Dungeon da Aprovação. */
    val dungeon: DungeonState? = null,
)

private enum class OptionState { NORMAL, RIGHT, WRONG, DIM }

/** Tela de jogo: uma questão por vez, A–E, resposta na hora com a explicação. */
@Composable
fun PlayScreen(
    repository: OmniRepository,
    match: Match,
    onChange: (Match) -> Unit,
    onExit: () -> Unit,
    onAgain: () -> Unit,
    /** Próxima fase da campanha (só no fim de uma fase). */
    next: Pair<String, () -> Unit>? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    val keys = LocalKeyCommands.current
    val current by rememberUpdatedState(match)
    val change by rememberUpdatedState(onChange)

    fun finish(s: QuizSession, m: Match) {
        val mode = s.plan.mode
        // Fase e chefão contam sobre a partida inteira; sobrevivência e revisão, sobre o que respondeu.
        val total = if (mode == QuizMode.FASE || mode == QuizMode.CHEFE) s.total else s.answered
        scope.launch { runCatching { repository.saveRun(m.runId, mode, s.plan.stage, total, s.correct) } }
        when (mode) {
            QuizMode.CHEFE -> if (s.won) feedback.big(Sfx.BOSS_WIN) else feedback.play(Sfx.BOSS_LOSE)
            QuizMode.FASE -> if (s.won) feedback.big(Sfx.CHEST) else feedback.play(Sfx.BOSS_LOSE)
            QuizMode.SOBREVIVENCIA -> if (s.correct > m.bestBefore) feedback.big(Sfx.LEVEL_UP) else feedback.play(Sfx.BOSS_LOSE)
            QuizMode.REVISAO -> if (s.correct > 0) feedback.big(Sfx.CHEST)
            QuizMode.DUNGEON -> Unit
        }
    }

    fun choose(option: Int) {
        val m = current
        val s = m.session
        val q = s.current ?: return
        if (s.revealed || s.finished || option !in q.options.indices) return
        val after = s.answer(option)
        if (after.lastCorrect) feedback.right() else feedback.wrong()
        change(m.copy(session = after))
        scope.launch { runCatching { repository.saveAttempt(q, m.runId, s.plan.mode, option) } }
    }

    fun advance() {
        val m = current
        if (!m.session.revealed) return
        val after = m.session.next()
        val finishing = after.finished && !m.saved
        if (finishing) finish(after, m)
        change(m.copy(session = after, saved = m.saved || finishing))
    }

    fun quit() {
        val m = current
        val s = m.session
        // Sair no meio da sobrevivência ainda vale como placar.
        if (!m.saved && !s.finished && s.plan.mode == QuizMode.SOBREVIVENCIA && s.answered > 0) {
            scope.launch { runCatching { repository.saveRun(m.runId, s.plan.mode, "", s.answered, s.correct) } }
        }
        onExit()
    }

    LaunchedEffect(keys) {
        keys.collect { cmd ->
            val opt = cmd.option
            when {
                opt != null -> choose(opt)
                cmd == KeyCommand.NEXT || cmd == KeyCommand.FLIP -> advance()
                else -> Unit
            }
        }
    }

    val s = match.session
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
            EndPanel(match, onExit = onExit, onAgain = onAgain, next = next)
        } else {
            QuestionPanel(s, onChoose = ::choose, onNext = ::advance)
        }
    }
}

@Composable
private fun QuestionPanel(s: QuizSession, onChoose: (Int) -> Unit, onNext: () -> Unit) {
    val q = s.current ?: return
    val scroll = rememberScrollState()
    LaunchedEffect(s.index) { scroll.scrollTo(0) }
    val hasKeyboard = LocalHasKeyboard.current
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (s.plan.lives != null) "Questão ${s.index + 1} · ${s.correct} acerto(s)" else "Questão ${s.index + 1} de ${s.total}",
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.weight(1f))
            if (s.combo >= 2) {
                Pill("🔥 Combo x${s.combo}", OmniColors.Fire)
                Spacer(Modifier.width(8.dp))
            }
            s.lives?.let { lives ->
                Text("❤️".repeat(lives) + "🖤".repeat((Campaigns.SURVIVAL_LIVES - lives).coerceAtLeast(0)), fontSize = 18.sp)
            }
        }
        if (s.plan.lives == null) {
            Bar((s.index + if (s.revealed) 1 else 0).toFloat() / s.total.coerceAtLeast(1), MaterialTheme.colorScheme.primary)
        }
        s.plan.boss?.let { BossBar(it, hp = s.bossHp, maxHp = Campaigns.bossNeeded(s.total)) }

        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${q.subject} · ${q.topic}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                QuestionNoteParser.segments(q.stem).forEach { (code, text) ->
                    if (code) {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                softWrap = false,
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(10.dp),
                            )
                        }
                    } else {
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        q.options.forEachIndexed { i, text ->
            val state = when {
                !s.revealed -> OptionState.NORMAL
                i == q.answer -> OptionState.RIGHT
                i == s.chosen -> OptionState.WRONG
                else -> OptionState.DIM
            }
            OptionButton('A' + i, text, state) { onChoose(i) }
        }

        if (s.revealed) {
            val ok = s.lastCorrect
            Text(
                if (ok) "✓ Acertou! +${Gamification.XP_RIGHT} XP" else "✗ Errou. A resposta é a ${q.answerLetter}. (+${Gamification.XP_WRONG} XP por tentar)",
                color = if (ok) OmniColors.Right else OmniColors.Wrong,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (!ok && s.plan.mode != QuizMode.REVISAO) {
                Text("Ela volta na Revisão de erros para você fixar.", style = MaterialTheme.typography.labelMedium)
            }
            if (q.explanation.isNotBlank()) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text("💡 ${q.explanation}", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(
                    (if (s.isLast) "Ver resultado" else "Próxima") + if (hasKeyboard) "  (Enter)" else "",
                    fontWeight = FontWeight.Bold,
                )
            }
        } else if (hasKeyboard) {
            Text(
                "Teclas A–E ou 1–5 respondem · Enter segue",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OptionButton(letter: Char, text: String, state: OptionState, onClick: () -> Unit) {
    val accent = when (state) {
        OptionState.RIGHT -> OmniColors.Right
        OptionState.WRONG -> OmniColors.Wrong
        else -> MaterialTheme.colorScheme.outline
    }
    val strong = state == OptionState.RIGHT || state == OptionState.WRONG
    Surface(
        onClick = onClick,
        enabled = state == OptionState.NORMAL,
        shape = RoundedCornerShape(14.dp),
        color = if (strong) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (strong) 2.dp else 1.dp, if (strong) accent else accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().alpha(if (state == OptionState.DIM) 0.5f else 1f),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = if (strong) accent else MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "$letter", fontWeight = FontWeight.Black,
                        color = if (strong) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            when (state) {
                OptionState.RIGHT -> Text("✓", color = accent, fontWeight = FontWeight.Black, fontSize = 20.sp)
                OptionState.WRONG -> Text("✗", color = accent, fontWeight = FontWeight.Black, fontSize = 20.sp)
                else -> Unit
            }
        }
    }
}

@Composable
private fun EndPanel(match: Match, onExit: () -> Unit, onAgain: () -> Unit, next: Pair<String, () -> Unit>?) {
    val s = match.session
    val wrong = s.answered - s.correct
    val xp = s.correct * Gamification.XP_RIGHT + wrong * Gamification.XP_WRONG
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (s.plan.mode) {
            QuizMode.FASE -> {
                Text("★".repeat(s.stars) + "☆".repeat(3 - s.stars), fontSize = 56.sp, color = OmniColors.Gold)
                Text(
                    when (s.stars) {
                        3 -> "Fase perfeita!"
                        0 -> "Quase! Precisa de ${Campaigns.bossNeeded(s.total)} acertos para passar."
                        else -> "Fase concluída!"
                    },
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                )
                Text(
                    "Cada estrela nova vale +${GameEngine.XP_STAR} XP. 3 estrelas = acertar todas.",
                    style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                )
            }
            QuizMode.CHEFE -> {
                val boss = s.plan.boss
                Text(boss?.emoji ?: "🐉", fontSize = 64.sp)
                Text(
                    if (s.won) "Você derrotou ${boss?.name ?: "o chefão"}! +${GameEngine.XP_BOSS} XP"
                    else "${boss?.name ?: "O chefão"} venceu desta vez. Precisava de ${Campaigns.bossNeeded(s.total)} acertos.",
                    color = if (s.won) OmniColors.Right else OmniColors.Wrong,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                )
            }
            QuizMode.SOBREVIVENCIA -> {
                Text(if (s.lives == 0) "💀" else "🏅", fontSize = 64.sp)
                Text(
                    if (s.lives == 0) "Acabaram as vidas!" else "Você respondeu todas as questões!",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                )
                Text("Placar: ${s.correct} acerto(s)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (s.correct > match.bestBefore) "🏆 Novo recorde!" else "Recorde: ${match.bestBefore}",
                    color = if (s.correct > match.bestBefore) OmniColors.Gold else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
            QuizMode.REVISAO -> {
                Text("🔁", fontSize = 64.sp)
                Text("Revisão feita!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text(
                    "O que errou volta amanhã. Três acertos seguidos tiram a questão da fila.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
            }
            QuizMode.DUNGEON -> Unit
        }
        Text(
            "Acertos: ${s.correct}/${s.answered} · melhor combo x${s.bestCombo} · +$xp XP pelas respostas",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        next?.let { (label, go) ->
            Button(onClick = go, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ $label", fontWeight = FontWeight.Bold) }
        }
        OutlinedButton(onClick = onAgain, modifier = Modifier.fillMaxWidth()) { Text("Jogar de novo") }
        TextButton(onClick = onExit) { Text("Voltar ao mapa") }
    }
}
