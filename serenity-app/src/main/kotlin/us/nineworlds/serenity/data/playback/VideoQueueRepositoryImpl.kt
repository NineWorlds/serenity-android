package us.nineworlds.serenity.data.playback

import java.util.LinkedList
import javax.inject.Inject
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.repository.VideoQueueRepository
import us.nineworlds.serenity.injection.ForVideoQueue

class VideoQueueRepositoryImpl @Inject constructor(@param:ForVideoQueue private val videoQueue: LinkedList<VideoContentInfo>) : VideoQueueRepository {

    private var currentVideo: VideoContentInfo? = null
    private val playedHistory = ArrayDeque<VideoContentInfo>()

    override fun pollNext(): VideoContentInfo? {
        val next = videoQueue.poll() ?: return null
        currentVideo?.let { playedHistory.addLast(it) }
        currentVideo = next
        return next
    }

    override fun previous(): VideoContentInfo? {
        val prior = playedHistory.removeLastOrNull() ?: return null
        currentVideo?.let { videoQueue.addFirst(it) }
        currentVideo = prior
        return prior
    }

    override fun hasNext(): Boolean = videoQueue.isNotEmpty()

    override fun hasPrevious(): Boolean = playedHistory.isNotEmpty()
}
