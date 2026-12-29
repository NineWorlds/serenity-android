package us.nineworlds.serenity.ui.serverselection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import us.nineworlds.serenity.common.domain.model.EmbyServer

/**
 * SPEC-002 Phase 5 (Task 5.2) — Compose re-implementation of the
 * server-selection screen, strangling legacy `ServerSelectionActivity.kt`
 * (199 lines): a D-pad-navigable list of discovered servers, an empty state
 * with retry, and a Connect action emitting [ServerSelectionEffect.NavigateToServer].
 */
@Composable
fun ServerSelectionScreen(
    state: ServerSelectionState,
    onSelect: (Int) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        ServerSelectionState.Loading -> Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator()
        }

        is ServerSelectionState.Ready -> ServerSelectionReady(
            state = state,
            onSelect = onSelect,
            onConnect = onConnect,
            onRetry = onRetry,
            modifier = modifier,
        )
    }
}

@Composable
private fun ServerSelectionReady(
    state: ServerSelectionState.Ready,
    onSelect: (Int) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(
            text = "Select a server",
            style = MaterialTheme.typography.headlineMedium,
        )

        if (state.servers.isEmpty()) {
            EmptyState(onRetry = onRetry)
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.servers.size) { index ->
                ServerCard(
                    server = state.servers[index],
                    isSelected = state.servers[index] == state.selected,
                    onClick = { onSelect(index) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Button(
            onClick = onConnect,
            enabled = state.selected != null,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
            Text("Connect")
        }
    }
}

@Composable
private fun ServerCard(
    server: EmbyServer,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = server.name,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "${server.ipAddress}:${server.port}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "No servers found",
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text("Retry")
        }
    }
}

@Preview(name = "ServerSelection — Ready")
@Composable
private fun ServerSelectionReadyPreview() {
    MaterialTheme {
        ServerSelectionScreen(
            state = ServerSelectionState.Ready(
                servers = listOf(
                    EmbyServer(name = "living-room", ipAddress = "192.168.1.10", port = "8096"),
                    EmbyServer(name = "den", ipAddress = "192.168.1.11", port = "11"),
                ),
                selected = EmbyServer(name = "living-room", ipAddress = "192.168.1.10", port = "8096"),
                savedConnection = null,
                isDiscovering = false,
            ),
            onSelect = {},
            onConnect = {},
            onRetry = {},
        )
    }
}

@Preview(name = "ServerSelection — Empty")
@Composable
private fun ServerSelectionEmptyPreview() {
    MaterialTheme {
        ServerSelectionScreen(
            state = ServerSelectionState.Ready(
                servers = emptyList(),
                selected = null,
                savedConnection = null,
                isDiscovering = false,
            ),
            onSelect = {},
            onConnect = {},
            onRetry = {},
        )
    }
}
