package us.nineworlds.serenity.data.playback

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.mockk.clearAllMocks
import io.mockk.mockk
import java.util.LinkedList
import org.junit.After
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.repository.VideoQueueRepository

class VideoQueueRepositoryImplTest {

    private val videoA: VideoContentInfo = mockk()
    private val videoB: VideoContentInfo = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `pollNext removes head video updates hasNext and records previous item in history`() {
        val queue = LinkedList<VideoContentInfo>().apply {
            add(videoA)
            add(videoB)
        }
        val repository: VideoQueueRepository = VideoQueueRepositoryImpl(queue)

        assertThat(repository.hasNext()).isTrue()
        assertThat(repository.hasPrevious()).isFalse()

        val first = repository.pollNext()
        assertThat(first).isEqualTo(videoA)
        assertThat(repository.hasNext()).isTrue()
        assertThat(repository.hasPrevious()).isFalse()

        val second = repository.pollNext()
        assertThat(second).isEqualTo(videoB)
        assertThat(repository.hasNext()).isFalse()
        assertThat(repository.hasPrevious()).isTrue()

        assertThat(repository.pollNext()).isNull()
    }

    @Test
    fun `previous returns prior video from playedHistory and restores current video to front of queue`() {
        val queue = LinkedList<VideoContentInfo>().apply {
            add(videoA)
            add(videoB)
        }
        val repository: VideoQueueRepository = VideoQueueRepositoryImpl(queue)

        assertThat(repository.pollNext()).isEqualTo(videoA)
        assertThat(repository.pollNext()).isEqualTo(videoB)
        assertThat(repository.hasNext()).isFalse()

        val previous = repository.previous()
        assertThat(previous).isEqualTo(videoA)
        assertThat(repository.hasPrevious()).isFalse()
        assertThat(repository.hasNext()).isTrue()

        assertThat(repository.pollNext()).isEqualTo(videoB)
        assertThat(repository.hasPrevious()).isTrue()
        assertThat(repository.hasNext()).isFalse()
    }

    @Test
    fun `previous returns null without mutating queue when playedHistory is empty`() {
        val queue = LinkedList<VideoContentInfo>().apply {
            add(videoA)
            add(videoB)
        }
        val repository: VideoQueueRepository = VideoQueueRepositoryImpl(queue)

        assertThat(repository.previous()).isNull()
        assertThat(queue.size).isEqualTo(2)

        assertThat(repository.pollNext()).isEqualTo(videoA)
        assertThat(repository.previous()).isNull()
        assertThat(queue.size).isEqualTo(1)
        assertThat(queue.peek()).isEqualTo(videoB)
    }
}
