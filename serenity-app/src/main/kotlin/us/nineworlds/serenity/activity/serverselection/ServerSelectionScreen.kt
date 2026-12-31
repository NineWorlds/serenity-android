package us.nineworlds.serenity.activity.serverselection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import us.nineworlds.serenity.R
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.ui.androidtv.TvLoadingIndicator
import us.nineworlds.serenity.ui.theme.TvTheme

/**
 * Compose TV server-selection screen replacing legacy `ServerSelectionActivity.kt`
 * and `layout-large/activity_server_selection.xml`.
 */
@Composable
fun ServerSelectionScreen(
    state: ServerSelectionState,
    onSelect: (Int) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onManualEntry: () -> Unit = {},
) {
    TvTheme {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colorResource(android.R.color.background_dark))
                .padding(horizontal = 48.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.select_a_media_server_to_connect),
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
            )

            when {
                state is ServerSelectionState.Loading ||
                    (state is ServerSelectionState.Ready && state.isDiscovering) -> {
                    DiscoveringContent(
                        onManualEntry = onManualEntry,
                        modifier = Modifier.weight(1f),
                    )
                }

                state is ServerSelectionState.Ready -> {
                    ServerSelectionReady(
                        state = state,
                        onSelect = onSelect,
                        onConnect = onConnect,
                        onRetry = onRetry,
                        onManualEntry = onManualEntry,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveringContent(
    onManualEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val manualFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { manualFocusRequester.requestFocus() }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            TvLoadingIndicator(color = Color.White)
            Text(
                text = "Discovering media servers…",
                color = Color.LightGray,
                fontSize = 16.sp,
            )
            ServerActionButton(
                label = stringResource(R.string.manual_server_entry),
                containerColor = colorResource(R.color.grey),
                onClick = onManualEntry,
                modifier = Modifier.focusRequester(manualFocusRequester),
            )
        }
    }
}

@Composable
private fun ServerSelectionReady(
    state: ServerSelectionState.Ready,
    onSelect: (Int) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    onManualEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialFocusRequester = remember { FocusRequester() }
    LaunchedEffect(state.servers.size) {
        runCatching { initialFocusRequester.requestFocus() }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item(key = "manual_entry") {
            ServerActionButton(
                label = stringResource(R.string.manual_server_entry),
                containerColor = colorResource(R.color.grey),
                onClick = onManualEntry,
                modifier = Modifier.focusRequester(initialFocusRequester),
            )
        }

        if (state.servers.isEmpty()) {
            item(key = "empty_hint") {
                Text(
                    text = "No servers found on the local network",
                    color = Color.LightGray,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            items(
                count = state.servers.size,
                key = { index -> "${state.servers[index].ipAddress}:${state.servers[index].port}:$index" },
            ) { index ->
                val server = state.servers[index]
                ServerActionButton(
                    label = server.name.ifBlank { server.ipAddress },
                    subtitle = "${server.ipAddress}:${server.port}",
                    containerColor = colorResource(R.color.emby_green),
                    onClick = {
                        onSelect(index)
                        onConnect()
                    },
                )
            }
        }

        item(key = "refresh_servers") {
            Spacer(modifier = Modifier.height(4.dp))
            ServerActionButton(
                label = stringResource(R.string.refresh_servers),
                containerColor = colorResource(R.color.grey),
                onClick = onRetry,
            )
        }
    }
}

@Composable
private fun ServerActionButton(
    label: String,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(8.dp),
            ),
            focusedBorder = Border(
                border = BorderStroke(3.dp, Color.White),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            contentColor = Color.White,
            focusedContainerColor = containerColor,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = modifier.width(400.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                fontSize = 20.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Preview(name = "Server Selection — Ready", device = Devices.TV_1080p)
@Composable
private fun ServerSelectionReadyPreview() {
    ServerSelectionScreen(
        state = ServerSelectionState.Ready(
            servers = listOf(
                EmbyServer(name = "Emby - Living Room", ipAddress = "192.168.1.10", port = "8096"),
                EmbyServer(name = "Emby - Den", ipAddress = "192.168.1.11", port = "8096"),
            ),
            selected = EmbyServer(name = "Emby - Living Room", ipAddress = "192.168.1.10", port = "8096"),
            savedConnection = null,
            isDiscovering = false,
        ),
        onSelect = {},
        onConnect = {},
        onRetry = {},
        onManualEntry = {},
    )
}

@Preview(name = "Server Selection — Empty", device = Devices.TV_1080p)
@Composable
private fun ServerSelectionEmptyPreview() {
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
        onManualEntry = {},
    )
}

@Preview(name = "Server Selection — Discovering", device = Devices.TV_1080p)
@Composable
private fun ServerSelectionDiscoveringPreview() {
    ServerSelectionScreen(
        state = ServerSelectionState.Loading,
        onSelect = {},
        onConnect = {},
        onRetry = {},
        onManualEntry = {},
    )
}
