@file:OptIn(FlowPreview::class)

package dev.joaosnet.omniflash.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.joaosnet.omniflash.core.data.AppPlatform
import dev.joaosnet.omniflash.core.data.AppUpdate
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.PlanNoteSource
import dev.joaosnet.omniflash.core.data.SyncTarget
import dev.joaosnet.omniflash.core.data.checkForUpdate
import dev.joaosnet.omniflash.core.data.importPlan
import dev.joaosnet.omniflash.core.data.observeStats
import dev.joaosnet.omniflash.core.data.sync
import dev.joaosnet.omniflash.core.designsystem.OmniTheme
import dev.joaosnet.omniflash.core.designsystem.SectionTitle
import dev.joaosnet.omniflash.core.designsystem.XpHeader
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.core.domain.plan.PlanNoteParser
import dev.joaosnet.omniflash.feature.cards.CardsScreen
import dev.joaosnet.omniflash.feature.plano.PlanoScreen
import dev.joaosnet.omniflash.feature.progresso.ProgressoScreen
import dev.joaosnet.omniflash.feature.questoes.QuestoesScreen
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Tab(val label: String, val emoji: String) {
    HOJE("Hoje", "☀️"),
    REVISAR("Revisar", "🃏"),
    QUESTOES("Questões", "⏱️"),
    PROGRESSO("Progresso", "📈"),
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

/** Raiz do app, igual no Android e no Windows. */
@Composable
fun OmniFlashApp(
    repository: OmniRepository,
    source: GranCsvSource,
    sync: SyncController,
    platform: AppPlatform,
    planNote: PlanNoteSource? = null,
) {
    OmniTheme {
        var tab by remember { mutableStateOf(Tab.HOJE) }
        val stats by remember { repository.observeStats() }
            .collectAsState(initial = Gamification.stats(emptyList(), repository.today()))
        var update by remember { mutableStateOf<AppUpdate?>(null) }

        // Atualização de conteúdo ao abrir: CSV do Gran, plano das notas e sincronização.
        LaunchedEffect(Unit) {
            if (source.autoLoadLabel != null) runCatching { repository.importCsv(source.autoLoad()) }
            planNote?.let { note ->
                runCatching { note.read()?.let { repository.importPlan(PlanNoteParser.parse(it, repository.today())) } }
            }
            if (sync.configured) runCatching { sync.syncNow() }
        }
        // Depois de cada mudança (revisão, meta, rodada, card), sincroniza após 20 s sem mexer.
        LaunchedEffect(Unit) {
            combine(repository.observeCards(), repository.observeStats()) { c, s -> c to s }
                .drop(1)
                .debounce(20_000)
                .collect { if (sync.configured) runCatching { sync.syncNow() } }
        }
        // Versão nova no GitHub Releases: aviso discreto no topo.
        LaunchedEffect(Unit) {
            update = runCatching { checkForUpdate(platform) }.getOrNull()
        }

        Scaffold(
            topBar = {
                Column {
                    XpHeader(stats)
                    update?.let { u ->
                        UpdateBanner(u, onOpen = { platform.openUrl(u.downloadUrl) }, onDismiss = { update = null })
                    }
                }
            },
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { tab = t },
                            icon = { Text(t.emoji) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Tab.HOJE -> PlanoScreen(repository)
                    Tab.REVISAR -> CardsScreen(repository, source)
                    Tab.QUESTOES -> QuestoesScreen(repository)
                    Tab.PROGRESSO -> ProgressoScreen(repository) {
                        SettingsSection(sync, platform, onUpdate = { update = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(update: AppUpdate, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nova versão ${update.version} 🎁", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpen) { Text("Baixar") }
            TextButton(onClick = onDismiss) { Text("Depois") }
        }
    }
}

@Composable
private fun SettingsSection(sync: SyncController, platform: AppPlatform, onUpdate: (AppUpdate?) -> Unit) {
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
                    onSuccess = { up -> up?.let { "Nova versão ${it.version}: toque em Baixar no topo." } ?: "Você já está na última versão. ✅" },
                    onFailure = { "Não consegui falar com o GitHub agora." },
                )
                onUpdate(result.getOrNull())
            }
        }, enabled = !busy) { Text("Procurar atualização") }
    }
}
