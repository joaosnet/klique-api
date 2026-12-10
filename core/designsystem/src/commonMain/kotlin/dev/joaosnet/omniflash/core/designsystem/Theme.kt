package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Cores de jogo: acerto, erro, fogo da sequência e XP. */
object OmniColors {
    val Right = Color(0xFF22C55E)
    val Wrong = Color(0xFFEF4444)
    val Fire = Color(0xFFF97316)
    val Xp = Color(0xFFEAB308)
    val Shield = Color(0xFF38BDF8)
    val Gold = Color(0xFFFFB020)
    /** Fundo do "cliente de jogo" (barra de título e menu lateral no Windows). */
    val ClientDark = Color(0xFF0B0A14)
    val Brand = Color(0xFF6C4DFF)
}

private val Light = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFFF97316),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEDD5),
    onSecondaryContainer = Color(0xFF431407),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFFAFAFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF1F0F9),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF1E1036),
    primaryContainer = Color(0xFF3B2470),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF2A1205),
    secondaryContainer = Color(0xFF5A2A0C),
    onSecondaryContainer = Color(0xFFFFEDD5),
    tertiary = Color(0xFF4ADE80),
    background = Color(0xFF0F0E17),
    surface = Color(0xFF17152A),
    surfaceVariant = Color(0xFF242138),
)

@Composable
fun OmniTheme(darkTheme: Boolean? = null, content: @Composable () -> Unit) {
    val dark = darkTheme ?: isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
