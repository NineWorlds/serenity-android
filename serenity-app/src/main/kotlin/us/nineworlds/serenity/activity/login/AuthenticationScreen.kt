package us.nineworlds.serenity.activity.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CompactCard
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.R
import us.nineworlds.serenity.common.rest.SerenityUser
import us.nineworlds.serenity.ui.theme.TvTheme

/**
 * SPEC-005 Phase 2 (Slice AuthenticationScreen) — AuthenticationScreen Compose implementation (tv.material3)
 * strangling legacy LoginUserActivity.kt + LoginUserPresenter.kt.
 */
@Composable
fun AuthenticationScreen(
    state: AuthenticationState,
    onSelectProfile: (SerenityUser) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    userImageUrlProvider: ((SerenityUser) -> String?)? = null,
) {
    TvTheme {
        Surface(
            modifier = modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    is AuthenticationState.Loading -> {
                        TvText(
                            text = "Loading profiles...",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }

                    is AuthenticationState.Content -> {
                        AuthenticationProfilesContent(
                            profiles = state.profiles,
                            onSelectProfile = onSelectProfile,
                            userImageUrlProvider = userImageUrlProvider,
                        )
                    }

                    is AuthenticationState.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            TvText(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = onRetry) {
                                TvText(text = "Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticationProfilesContent(
    profiles: List<SerenityUser>,
    onSelectProfile: (SerenityUser) -> Unit,
    userImageUrlProvider: ((SerenityUser) -> String?)?,
) {
    val firstCardFocusRequester = remember { FocusRequester() }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused

    LaunchedEffect(profiles, isWindowFocused) {
        if (isWindowFocused && profiles.isNotEmpty()) {
            withFrameNanos { }
            runCatching { firstCardFocusRequester.requestFocus() }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        TvText(
            text = "Select Profile",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 32.dp),
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.focusRestorer(firstCardFocusRequester),
        ) {
            itemsIndexed(
                items = profiles,
                key = { index, profile -> profile.userId ?: profile.userName ?: index },
            ) { index, profile ->
                val cardModifier = if (index == 0) {
                    Modifier.focusRequester(firstCardFocusRequester)
                } else {
                    Modifier
                }

                val imageUrl = userImageUrlProvider?.invoke(profile)

                CompactCard(
                    onClick = { onSelectProfile(profile) },
                    image = {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(imageUrl)
                                .placeholder(R.drawable.ic_generic_user)
                                .error(R.drawable.ic_generic_user)
                                .fallback(R.drawable.ic_generic_user)
                                .crossfade(true)
                                .build(),
                            contentDescription = profile.userName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                    title = {
                        TvText(
                            text = profile.userName ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(8.dp),
                        )
                    },
                    border = CardDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(3.dp, Color.White),
                            shape = RoundedCornerShape(8.dp),
                        ),
                    ),
                    scale = CardDefaults.scale(focusedScale = 1.1f),
                    modifier = cardModifier.size(width = 160.dp, height = 200.dp),
                )
            }
        }
    }
}

@Preview(name = "AuthenticationScreen — Content")
@Composable
private fun AuthenticationScreenContentPreview() {
    TvTheme {
        AuthenticationScreen(
            state = AuthenticationState.Content(
                profiles = emptyList(),
            ),
            onSelectProfile = {},
            onRetry = {},
        )
    }
}

@Preview(name = "AuthenticationScreen — Error")
@Composable
private fun AuthenticationScreenErrorPreview() {
    TvTheme {
        AuthenticationScreen(
            state = AuthenticationState.Error("Unable to connect to server"),
            onSelectProfile = {},
            onRetry = {},
        )
    }
}
