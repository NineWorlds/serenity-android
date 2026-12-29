package us.nineworlds.serenity.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * SPEC-002 Phase 7 (Task 7.6) — About dialog, strangling the legacy
 * `AlertDialog` built from `res/layout/about.xml` (static content, preview
 * only).
 */
@Composable
fun AboutDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val versionName = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "unknown"

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = "About Serenity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Serenity for Android TV", style = MaterialTheme.typography.bodyLarge)
                Text(text = "Version $versionName", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "A media server client for Android TV. Licensed under the Apache License, Version 2.0.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Preview(name = "AboutDialog")
@Composable
private fun AboutDialogPreview() {
    MaterialTheme {
        AboutDialog(onDismiss = {})
    }
}
