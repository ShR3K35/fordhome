package com.shr3k35.fordhome.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Couleurs des maquettes. */
object C {
    val Ground = Color(0xFF0E1116)
    val Surface = Color(0xFF171B22)
    val Surface2 = Color(0xFF262C36)
    val Border = Color(0xFF2E3541)
    val NavBar = Color(0xFF12161C)
    val Text = Color(0xFFE8ECF2)
    val Muted = Color(0xFF9AA4B2)
    val Faint = Color(0xFF7D8796)
    val Accent = Color(0xFF5B9BFF)
    val AccentSoft = Color(0xFF8FC1FF)
    val AccentDim = Color(0xFF34507A)
    val Fuel = Color(0xFFFFB257)
    val Heat = Color(0xFFFF9A57)
    val Cool = Color(0xFF5FD0EA)
    val Ok = Color(0xFF39C47A)
    val OkBg = Color(0xFF11241A)
    val OkBorder = Color(0xFF1E4A31)
    val WarnBg = Color(0xFF2A1A10)
    val WarnBorder = Color(0xFF5A3417)
    val StopBg = Color(0xFF2A1414)
    val StopBorder = Color(0xFF6B2A2A)
    val StopText = Color(0xFFFF8A8A)
    val OnAccent = Color(0xFF08111F)
}

@Composable
fun FordHomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent,
            onPrimary = C.OnAccent,
            background = C.Ground,
            onBackground = C.Text,
            surface = C.Surface,
            onSurface = C.Text,
            surfaceVariant = C.Surface2,
            onSurfaceVariant = C.Muted,
            outline = C.Border,
        ),
        content = content,
    )
}
