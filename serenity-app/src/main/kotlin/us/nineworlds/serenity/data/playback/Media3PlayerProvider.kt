package us.nineworlds.serenity.data.playback

import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow
import us.nineworlds.serenity.domain.repository.PlaybackSurfaceHandle

interface Media3PlayerProvider : PlaybackSurfaceHandle {
    val player: StateFlow<Player?>
}
