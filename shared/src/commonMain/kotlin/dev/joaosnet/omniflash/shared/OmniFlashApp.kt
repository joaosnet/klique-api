package dev.joaosnet.omniflash.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.joaosnet.omniflash.core.data.GranCsvSource
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.designsystem.OmniTheme
import dev.joaosnet.omniflash.core.designsystem.XpHeader
import dev.joaosnet.omniflash.core.domain.game.Gamification
import dev.joaosnet.omniflash.feature.cards.CardsScreen
import dev.joaosnet.omniflash.feature.plano.PlanoScreen
import dev.joaosnet.omniflash.feature.progresso.ProgressoScreen
import dev.joaosnet.omniflash.feature.questoes.QuestoesScreen

enum class Tab(val label: String, val emoji: String) {
    HOJE("Hoje", "☀️"),
    REVISAR("Revisar", "🃏"),
    QUESTOES("Questões", "⏱️"),
    PROGRESSO("Progresso", "📈"),
}

/** Raiz do app, igual no Android e no Windows. */
@Composable
fun OmniFlashApp(repository: OmniRepository, source: GranCsvSource) {
    OmniTheme {
        var tab by remember { mutableStateOf(Tab.HOJE) }
        val events by remember { repository.observeReviewEvents() }.collectAsState(initial = emptyList())
        val stats = Gamification.stats(events, repository.today())

        // Atualização automática de conteúdo: onde houver pasta do Gran (desktop), importa ao abrir.
        LaunchedEffect(Unit) {
            if (source.autoLoadLabel != null) runCatching { repository.importCsv(source.autoLoad()) }
        }

        Scaffold(
            topBar = { XpHeader(stats) },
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
                    Tab.QUESTOES -> QuestoesScreen()
                    Tab.PROGRESSO -> ProgressoScreen(repository)
                }
            }
        }
    }
}
