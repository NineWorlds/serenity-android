package us.nineworlds.serenity.ui.theme

import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme

@Composable
fun TvTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = tvDarkColorScheme(),
    ) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = m3DarkColorScheme(),
            content = content,
        )
    }
}
