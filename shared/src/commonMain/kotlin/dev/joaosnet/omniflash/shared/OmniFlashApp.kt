@file:OptIn(FlowPreview::class)

package dev.joaosnet.omniflash.shared

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.AppPlatform
import dev.joaosnet.omniflash.core.data.AppUpdate
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.PlanNoteSource
import dev.joaosnet.omniflash.core.data.QuestionNoteSource
import dev.joaosnet.omniflash.core.data.importObsidianCards
import dev.joaosnet.omniflash.core.data.importQuestionNotes
import dev.joaosnet.omniflash.core.data.Settings
import dev.joaosnet.omniflash.core.data.SyncTarget
import dev.joaosnet.omniflash.core.data.checkForUpdate
import dev.joaosnet.omniflash.core.data.importPlan
import dev.joaosnet.omniflash.core.data.observeGame
import dev.joaosnet.omniflash.core.data.observeSettings
import dev.joaosnet.omniflash.core.data.setExamDate
import dev.joaosnet.omniflash.core.data.setSetting
import dev.joaosnet.omniflash.core.data.sync
import dev.joaosnet.omniflash.core.designsystem.ConfettiOverlay
import dev.joaosnet.omniflash.core.designsystem.ExamDateEditor
import dev.joaosnet.omniflash.core.designsystem.GameFx
import dev.joaosnet.omniflash.core.designsystem.JourneyCard
import dev.joaosnet.omniflash.core.designsystem.KeyCommand
import dev.joaosnet.omniflash.core.designsystem.LocalGameFx
import dev.joaosnet.omniflash.core.designsystem.LocalHasKeyboard
import dev.joaosnet.omniflash.core.designsystem.LocalKeyCommands
import dev.joaosnet.omniflash.core.designsystem.MissionCard
import dev.joaosnet.omniflash.core.designsystem.OmniIcons
import dev.joaosnet.omniflash.core.designsystem.OmniTheme
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.designsystem.SplashScreen
import dev.joaosnet.omniflash.core.designsystem.XpHeader
import dev.joaosnet.omniflash.core.domain.game.GameEngine
import dev.joaosnet.omniflash.core.domain.game.GameState
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.game.Sfx
import dev.joaosnet.omniflash.core.domain.plan.PlanNoteParser
import dev.joaosnet.omniflash.feature.cards.CardsScreen
import dev.joaosnet.omniflash.feature.plano.BaseScreen
import dev.joaosnet.omniflash.feature.progresso.ProgressoScreen
import dev.joaosnet.omniflash.feature.questoes.JogarScreen
import dev.joaosnet.omniflash.feature.questoes.Match
import dev.joaosnet.omniflash.feature.questoes.newMatch
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

enum class Tab(val label: String, val icon: ImageVector, val key: String) {
    BASE("Base", OmniIcons.Base, "Ctrl+1"),
    JOGAR("Jogar", OmniIcons.Play, "Ctrl+2"),
    REVISAR("Revisar", OmniIcons.Review, "Ctrl+3"),
    PROGRESSO("Progresso", OmniIcons.Trophy, "Ctrl+4"),
}

/** Sincronização compartilhada entre a tela de ajustes, o início do app e o fechamento no desktop. */
class SyncController(
    private val repository: OmniRepository,
    val target: SyncTarget,
    private val device: String,
) {
    private val mutex = Mutex()
    var status by mutableStateOf<String?>(null)
        private set

    val configured: Boolean get() = target.label != null

    suspend fun syncNow(): String = mutex.withLock {
        val msg = repository.sync(target, device).message()
        status = msg
        msg
    }
}

/**
 * Raiz do app, igual no Android e no Windows.
 * [darkTheme] null segue o sistema; o Windows usa sempre o escuro (cliente de jogo).
 * [keyCommands] traz os atalhos de teclado do Windows.
 */
@Composable
fun OmniFlashApp(
    repository: OmniRepository,
    source: GranCsvSource,
    sync: SyncController,
    platform: AppPlatform,
    planNote: PlanNoteSource? = null,
    /** Notas com questões de treino (só no PC; o celular recebe pela sincronização). */
    questionNotes: QuestionNoteSource? = null,
    /** Notas "Cartões de erros" do Obsidian (só no PC, só leitura). */
    cardNotes: QuestionNoteSource? = null,
    darkTheme: Boolean? = null,
    keyCommands: Flow<KeyCommand> = emptyFlow(),
    hasKeyboard: Boolean = false,
    /** Barra de título própria (janela de cliente de jogo no Windows). */
    chrome: @Composable () -> Unit = {},
) {
    OmniTheme(darkTheme = darkTheme) {
        var tab by remember { mutableStateOf(Tab.BASE) }
        var match by remember { mutableStateOf<Match?>(null) }
        var booting by remember { mutableStateOf(true) }
        var bootMessage by remember { mutableStateOf("Abrindo o baú de erros…") }
        val game by remember { repository.observeGame() }.collectAsState(initial = null)
        val settings by remember { repository.observeSettings() }.collectAsState(initial = emptyMap())
        val soundOn = settings[Settings.SOUND] != "0"
        var update by remember { mutableStateOf<AppUpdate?>(null) }
        var updating by remember { mutableStateOf(false) }
        val appScope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val confetti = remember { mutableIntStateOf(0) }
        val sound by rememberUpdatedState(soundOn)
        val fx = remember {
            object : GameFx {
                override fun play(sfx: Sfx) { if (sound) runCatching { platform.play(sfx) } }
                override fun celebrate() { confetti.intValue++ }
            }
        }

        // Ao abrir: CSV do Gran, plano e questões das notas (no máx. 3 s de tela de carregamento), depois sincroniza.
        LaunchedEffect(Unit) {
            val start = TimeSource.Monotonic.markNow()
            // A leitura segue em segundo plano se passar de 3 s (Drive lento): a tela abre mesmo assim.
            val imports = launch {
                if (source.autoLoadLabel != null) {
                    bootMessage = "Lendo os erros do Gran…"
                    runCatching { repository.importCsv(source.autoLoad()) }
                }
                planNote?.let { note ->
                    bootMessage = "Carregando o plano do dia…"
                    runCatching { note.read()?.let { repository.importPlan(PlanNoteParser.parse(it, repository.today())) } }
                }
                questionNotes?.let { notes ->
                    bootMessage = "Lendo as questões das notas…"
                    runCatching { repository.importQuestionNotes(notes.read()) }
                }
                cardNotes?.let { notes ->
                    bootMessage = "Chamando os Bosses dos cartões…"
                    runCatching { repository.importObsidianCards(notes.read()) }
                }
            }
            withTimeoutOrNull(3_000) { imports.join() }
            val left = 900 - start.elapsedNow().inWholeMilliseconds
            if (left > 0) delay(left)
            booting = false
            imports.join()
            if (sync.configured) runCatching { sync.syncNow() }
        }
        // Depois de cada mudança (revisão, meta, rodada, card, ajuste), sincroniza após 20 s sem mexer.
        LaunchedEffect(Unit) {
            repository.observeGame()
                .drop(1)
                .debounce(20_000)
                .collect { if (sync.configured) runCatching { sync.syncNow() } }
        }
        // Versão nova no GitHub Releases: aviso discreto no topo.
        LaunchedEffect(Unit) {
            update = runCatching { checkForUpdate(platform) }.getOrNull()
        }
        // Atalhos Ctrl+1..4 trocam de aba.
        LaunchedEffect(keyCommands) {
            keyCommands.collect { cmd ->
                when (cmd) {
                    KeyCommand.TAB_1 -> tab = Tab.BASE
                    KeyCommand.TAB_2 -> tab = Tab.JOGAR
                    KeyCommand.TAB_3 -> tab = Tab.REVISAR
                    KeyCommand.TAB_4 -> tab = Tab.PROGRESSO
                    else -> Unit
                }
            }
        }
        // Comemorações: subir de nível, abrir o baú, desbloquear conquista.
        GameEvents(game, fx, snackbar)

        CompositionLocalProvider(
            LocalGameFx provides fx,
            LocalKeyCommands provides keyCommands,
            LocalHasKeyboard provides hasKeyboard,
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    chrome()
                    Crossfade(targetState = booting, label = "splash", modifier = Modifier.weight(1f)) { isBooting ->
                        if (isBooting) {
                            SplashScreen(bootMessage)
                        } else {
                            MainLayout(
                                tab = tab,
                                onTab = { tab = it },
                                game = game,
                                repository = repository,
                                update = update?.takeIf { it.version != settings[Settings.UPDATE_SKIPPED] },
                                updateLabel = when {
                                    updating -> "Baixando…"
                                    platform.canSelfUpdate -> "Atualizar"
                                    else -> "Baixar"
                                },
                                onUpdateOpen = {
                                    val up = update
                                    if (up != null && !updating) appScope.launch {
                                        updating = true
                                        val ready = platform.canSelfUpdate && runCatching { platform.installUpdate(up) }.getOrDefault(false)
                                        updating = false
                                        if (ready) {
                                            platform.quit()
                                        } else {
                                            if (platform.canSelfUpdate) snackbar.showSnackbar("Não consegui atualizar sozinho: abrindo o download.")
                                            platform.openUrl(up.downloadUrl)
                                        }
                                    }
                                },
                                onUpdateDismiss = { update?.let { up -> appScope.launch { repository.setSetting(Settings.UPDATE_SKIPPED, up.version) } } },
                                snackbar = snackbar,
                            ) {
                                when (tab) {
                                    Tab.BASE -> BaseScreen(
                                        repository, game,
                                        onPlay = { plan ->
                                            if (plan.questions.isNotEmpty()) {
                                                match = repository.newMatch(plan, 0)
                                                tab = Tab.JOGAR
                                            }
                                        },
                                        onOpenCards = { tab = Tab.REVISAR },
                                    )
                                    Tab.JOGAR -> JogarScreen(repository, match, onMatch = { match = it })
                                    Tab.REVISAR -> CardsScreen(repository, source, game)
                                    Tab.PROGRESSO -> ProgressoScreen(repository, game) {
                                        SettingsSection(
                                            repository, sync, platform,
                                            soundOn = soundOn,
                                            examDate = game?.journey?.examDate,
                                            onUpdate = { update = it },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                ConfettiOverlay(confetti.intValue)
            }
        }
    }
}

@Composable
private fun GameEvents(game: GameState?, fx: GameFx, snackbar: SnackbarHostState) {
    var lastLevel by remember { mutableStateOf<Int?>(null) }
    var lastChest by remember { mutableStateOf<Boolean?>(null) }
    var lastUnlocked by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(game) {
        val g = game ?: return@LaunchedEffect
        val level = g.player.level
        val chest = g.missions.chestOpen
        val unlocked = g.achievements.filter { it.unlocked }.map { it.name }.toSet()
        val messages = mutableListOf<String>()
        when {
            lastLevel != null && level > lastLevel!! -> {
                fx.play(Sfx.LEVEL_UP); fx.celebrate()
                messages += "⬆️ Nível $level! Você agora é ${g.player.title}."
            }
            lastChest == false && chest -> {
                fx.play(Sfx.CHEST); fx.celebrate()
                messages += "🧰 Baú do dia aberto: +${GameEngine.XP_CHEST} XP!"
            }
        }
        lastUnlocked?.let { before ->
            g.achievements.filter { it.unlocked && it.name !in before }.forEach {
                if (messages.isEmpty()) fx.celebrate()
                messages += "${it.emoji} Conquista: ${it.name}"
            }
        }
        lastLevel = level
        lastChest = chest
        lastUnlocked = unlocked
        messages.forEach { snackbar.showSnackbar(it) }
    }
}

@Composable
private fun MainLayout(
    tab: Tab,
    onTab: (Tab) -> Unit,
    game: GameState?,
    repository: OmniRepository,
    update: AppUpdate?,
    updateLabel: String,
    onUpdateOpen: () -> Unit,
    onUpdateDismiss: () -> Unit,
    snackbar: SnackbarHostState,
    content: @Composable () -> Unit,
) {
    val stats = game?.player ?: remember { Gamification.stats(emptyList(), repository.today()) }
    val hasKeyboard = LocalHasKeyboard.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val showPanel = maxWidth >= 1080.dp && game != null
        if (!wide) {
            Scaffold(
                topBar = {
                    Column {
                        XpHeader(stats)
                        update?.let { UpdateBanner(it, updateLabel, onUpdateOpen, onUpdateDismiss) }
                    }
                },
                bottomBar = {
                    NavigationBar {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = t == tab,
                                onClick = { onTab(t) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) { content() }
            }
        } else {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        header = {
                            Image(rememberVectorPainter(OmniIcons.Logo), null, Modifier.padding(top = 12.dp, bottom = 8.dp).size(40.dp))
                        },
                    ) {
                        Spacer(Modifier.height(8.dp))
                        Tab.entries.forEach { t ->
                            NavigationRailItem(
                                selected = t == tab,
                                onClick = { onTab(t) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(if (hasKeyboard) "${t.label}\n${t.key}" else t.label, style = MaterialTheme.typography.labelSmall) },
                                alwaysShowLabel = true,
                            )
                        }
                    }
                    VerticalDivider()
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        XpHeader(stats)
                        update?.let { UpdateBanner(it, updateLabel, onUpdateOpen, onUpdateDismiss) }
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 980.dp).fillMaxSize()) { content() }
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
                        }
                    }
                    if (showPanel) {
                        VerticalDivider()
                        PlayerPanel(game!!, Modifier.width(320.dp).fillMaxHeight())
                    }
                }
            }
        }
    }
}

/** Painel lateral nas janelas largas: missões, jornada e chefões recentes sempre à vista. */
@Composable
private fun PlayerPanel(game: GameState, modifier: Modifier = Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Painel do jogador", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        MissionCard(game.missions)
        JourneyCard(game.journey)
        val top = game.heroes.maxByOrNull { it.xp }
        top?.let {
            Text("Herói mais forte", style = MaterialTheme.typography.labelLarge)
            Text("${it.heroClass.emoji} ${it.heroClass.name} · Nv ${it.level}", fontWeight = FontWeight.SemiBold)
            Text(it.discipline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (game.battles.isNotEmpty()) {
            Text("Últimos chefões", style = MaterialTheme.typography.labelLarge)
            game.battles.take(4).forEach { b ->
                Text(
                    "${b.boss.emoji} ${b.boss.name} · ${if (b.won) "vencido ✓" else "perdeu ✗"}" + (b.medal?.let { " ${it.emoji}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        val unlocked = game.achievements.count { it.unlocked }
        Text("🏅 Conquistas: $unlocked/${game.achievements.size}", style = MaterialTheme.typography.bodyMedium)
        if (LocalHasKeyboard.current) {
            Text(
                "Atalhos: Ctrl+1..4 trocam de aba · no jogo, A–E (ou 1–5) respondem e Enter segue · nos cards, Espaço vira, ← errei, → acertei",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UpdateBanner(update: AppUpdate, label: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nova versão ${update.version} 🎁", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpen) { Text(label) }
            TextButton(onClick = onDismiss) { Text("Depois") }
        }
    }
}

@Composable
private fun SettingsSection(
    repository: OmniRepository,
    sync: SyncController,
    platform: AppPlatform,
    soundOn: Boolean,
    examDate: kotlinx.datetime.LocalDate?,
    onUpdate: (AppUpdate?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(sync.target.label) }
    var updateMsg by remember { mutableStateOf<String?>(null) }

    fun launchBusy(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            runCatching { block() }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 16.dp)) {
        SectionTitle("Jogo")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔊 Sons curtos (acerto, erro, baú, chefão)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = soundOn, onCheckedChange = { on ->
                scope.launch { repository.setSetting(Settings.SOUND, if (on) "1" else "0") }
            })
        }
        Text("Vale só para este aparelho.", style = MaterialTheme.typography.labelSmall)
        ExamDateEditor(examDate, onSave = { d -> scope.launch { repository.setExamDate(d) } })

        SectionTitle("Sincronização (Google Drive)")
        Text(
            label?.let { "Arquivo: $it" } ?: "Ainda sem arquivo de sincronização.",
            style = MaterialTheme.typography.bodyMedium,
        )
        sync.status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = { launchBusy { sync.syncNow() } }, enabled = !busy && label != null) {
            Text(if (busy) "Sincronizando…" else "Sincronizar agora")
        }
        if (sync.target.canConfigure) {
            Text(
                "No celular: escolha o arquivo omniflash-sync.json na pasta OmniFlash-sync do Drive (o PC cria). " +
                    "Se ele ainda não existir, crie um novo lá.",
                style = MaterialTheme.typography.labelMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    launchBusy {
                        if (sync.target.configure(createNew = false)) {
                            label = sync.target.label
                            sync.syncNow()
                        }
                    }
                }, enabled = !busy) { Text("Escolher arquivo") }
                OutlinedButton(onClick = {
                    launchBusy {
                        if (sync.target.configure(createNew = true)) {
                            label = sync.target.label
                            sync.syncNow()
                        }
                    }
                }, enabled = !busy) { Text("Criar novo") }
            }
        }

        SectionTitle("Versão do app")
        Text("Instalada: ${platform.versionName}", style = MaterialTheme.typography.bodyMedium)
        updateMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(onClick = {
            launchBusy {
                val result = runCatching { checkForUpdate(platform) }
                updateMsg = result.fold(
                    onSuccess = { up -> up?.let { "Nova versão ${it.version}: use o aviso no topo." } ?: "Você já está na última versão. ✅" },
                    onFailure = { "Não consegui falar com o GitHub agora." },
                )
                result.getOrNull()?.let { repository.setSetting(Settings.UPDATE_SKIPPED, "") }
                onUpdate(result.getOrNull())
            }
        }, enabled = !busy) { Text("Procurar atualização") }
    }
}
