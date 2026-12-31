package us.nineworlds.serenity.activity.overscan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * SPEC-002 Phase 7 (Task 7.4) — Compose overscan-alignment screen,
 * strangling legacy `OverscanSetupActivity` + `res/layout/overscan_setup.xml`.
 *
 * A white outline marks the safe-display area inset by the four offsets;
 * the user nudges each edge inward until the outline is fully visible, then
 * saves (legacy parity). Offsets are nudged by intents
 * ([OverscanIntent.NudgeLeft] etc.) from the D-pad host.
 */
@Composable
fun OverscanSetupScreen(
    state: OverscanState,
    onIntent: (OverscanIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                    start = state.left.dp,
                    top = state.top.dp,
                    end = state.right.dp,
                    bottom = state.bottom.dp,
                )
                .border(width = 2.dp, color = Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Adjust until the white outline is fully visible",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Button(onClick = { onIntent(OverscanIntent.Reset) }) {
                Text("Reset")
            }
            Button(onClick = { onIntent(OverscanIntent.Save) }) {
                Text("Save")
            }
        }
    }
}

@Preview(name = "OverscanSetup")
@Composable
private fun OverscanSetupPreview() {
    OverscanSetupScreen(
        state = OverscanState(left = 50, top = 50, right = 50, bottom = 50),
        onIntent = {},
    )
}
