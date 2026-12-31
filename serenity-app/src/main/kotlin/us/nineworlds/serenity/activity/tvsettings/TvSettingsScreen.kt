package us.nineworlds.serenity.activity.tvsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview

/**
 * SPEC-002 Phase 6 (Task 6.2) — Compose TV dual-pane settings screen,
 * strangling legacy `LeanbackSettingsActivity` + `SettingsFragment` +
 * `res/xml/preferences.xml`.
 *
 * Left pane: settings rows (D-pad navigable, toggle/list/manual-server).
 * Right pane: summary of the current selection (legacy detail-pane parity).
 */
@Composable
fun TvSettingsScreen(
    state: TvSettingsState,
    onToggle: (key: String, value: Boolean) -> Unit,
    onSelectListOption: (key: String, value: String) -> Unit,
    onOpenManualServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        TvSettingsState.Loading -> Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Loading…", style = MaterialTheme.typography.bodyLarge)
        }

        is TvSettingsState.Ready -> TvSettingsReady(
            state = state,
            onToggle = onToggle,
            onSelectListOption = onSelectListOption,
            onOpenManualServer = onOpenManualServer,
            modifier = modifier,
        )
    }
}

@Composable
private fun TvSettingsReady(
    state: TvSettingsState.Ready,
    onToggle: (key: String, value: Boolean) -> Unit,
    onSelectListOption: (key: String, value: String) -> Unit,
    onOpenManualServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxSize().padding(24.dp)) {
        // Detail pane (legacy right side) — summary of current settings.
        Column(
            modifier = Modifier.weight(0.35f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Serenity Settings", style = MaterialTheme.typography.headlineMedium)
            state.items.firstOrNull { it.key == "server_client" }?.let { manual ->
                Text(
                    text = manual.summary ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Settings rows (legacy left list) — dual-pane detail.
        LazyColumn(
            modifier = Modifier.weight(0.65f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.items, key = { it.key }) { item ->
                SettingsRow(
                    item = item,
                    onToggle = onToggle,
                    onSelectListOption = onSelectListOption,
                    onOpenManualServer = onOpenManualServer,
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    item: TvSettingsItem,
    onToggle: (key: String, value: Boolean) -> Unit,
    onSelectListOption: (key: String, value: String) -> Unit,
    onOpenManualServer: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        onClick = {
            when {
                item.key == "server_client" -> onOpenManualServer()
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                item.summary?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }

            when {
                item.options.isNotEmpty() -> ListOptionsRow(item = item, onSelect = onSelectListOption)
                item.key == "server_client" -> Text(">", style = MaterialTheme.typography.titleLarge)
                else -> Switch(
                    checked = item.isChecked,
                    onCheckedChange = { checked -> onToggle(item.key, checked) },
                )
            }
        }
    }
}

@Composable
private fun ListOptionsRow(
    item: TvSettingsItem,
    onSelect: (key: String, value: String) -> Unit,
) {
    Column {
        item.options.forEach { option ->
            val isSelected = option == item.value
            Text(
                text = if (isSelected) "• $option" else option,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .let { mod -> mod },
            )
        }
    }
}

@Preview(name = "TvSettings — Ready")
@Composable
private fun TvSettingsReadyPreview() {
    MaterialTheme {
        TvSettingsScreen(
            state = TvSettingsState.Ready(
                items = listOf(
                    TvSettingsItem(
                        key = "serenity_category_filter",
                        title = "Starting category filter",
                        summary = "Select the starting category filter.",
                        value = "movies",
                        options = listOf("all", "movies", "tvshows"),
                    ),
                    TvSettingsItem(
                        key = "external_player",
                        title = "External player",
                        summary = "Use an external media player.",
                        isChecked = true,
                    ),
                ),
            ),
            onToggle = { _, _ -> },
            onSelectListOption = { _, _ -> },
            onOpenManualServer = {},
        )
    }
}
