package com.spongycode.hum.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFFF3B5C)
val CardBg = Color(0xFF1A1A1E)
val SubtleText = Color(0xFFAAAAAA)

@Composable
fun HumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Color.Black,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White,
        ),
        content = content,
    )
}
