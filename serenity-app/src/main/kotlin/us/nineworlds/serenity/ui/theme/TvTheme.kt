package us.nineworlds.serenity.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme

@Composable
fun TvTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = tvDarkColorScheme(),
        content = content,
    )
}
