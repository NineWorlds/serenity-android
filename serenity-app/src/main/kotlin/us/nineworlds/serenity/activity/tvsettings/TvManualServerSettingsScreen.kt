package us.nineworlds.serenity.activity.tvsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview

/**
 * SPEC-002 Phase 6 (Task 6.4) — Compose manual-server entry screen,
 * strangling legacy `ManualServerActivity` + `ManualServerSettingsFragment`
 * + `res/xml/manual_server_preferences.xml`.
 */
@Composable
fun TvManualServerSettingsScreen(
    state: TvManualServerSettingsState,
    onEditAddress: (String) -> Unit,
    onEditPort: (String) -> Unit,
    onSelectClientType: (us.nineworlds.serenity.common.domain.model.ClientType) -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        TvManualServerSettingsState.Loading -> Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
        ) {
            Text("Loading…", style = MaterialTheme.typography.bodyLarge)
        }

        is TvManualServerSettingsState.Ready -> Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Manual Server Settings", style = MaterialTheme.typography.headlineMedium)

            Text("Client type", style = MaterialTheme.typography.titleMedium)
            us.nineworlds.serenity.common.domain.model.ClientType.entries.forEach { type ->
                val label = type.name
                Text(
                    text = if (type == state.clientType) "• $label" else label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }

            OutlinedTextField(
                value = state.ipAddress,
                onValueChange = onEditAddress,
                label = { Text("Server address (IP or hostname)") },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.port,
                onValueChange = onEditPort,
                label = { Text("Port (blank = default)") },
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = onConnect,
                enabled = state.ipAddress.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Connect")
            }
        }
    }
}

@Preview(name = "ManualServer — Ready")
@Composable
private fun TvManualServerSettingsPreview() {
    MaterialTheme {
        TvManualServerSettingsScreen(
            state = TvManualServerSettingsState.Ready(
                clientType = us.nineworlds.serenity.common.domain.model.ClientType.Emby,
                ipAddress = "192.168.1.50",
                port = "",
            ),
            onEditAddress = {},
            onEditPort = {},
            onSelectClientType = {},
            onConnect = {},
        )
    }
}
