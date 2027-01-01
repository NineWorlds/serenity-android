package us.nineworlds.serenity.ui.util

import android.app.Activity
import android.content.SharedPreferences
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import io.mockk.mockk
import java.util.LinkedList
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import us.nineworlds.serenity.MockkTestingModule
import us.nineworlds.serenity.activity.playback.PlaybackComposeActivity
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.util.TimeUtil
import us.nineworlds.serenity.test.InjectingTest

@RunWith(RobolectricTestRunner::class)
class VideoPlayerIntentUtilsTest : InjectingTest() {
    override fun installTestModules() {
        scope.installTestModules(MockkTestingModule())
    }

    private lateinit var videoPlayerIntentUtils: VideoPlayerIntentUtils

    private companion object {
        private val mockSharedPreferences = mockk<SharedPreferences>(relaxed = true)
        private val mockTimeUtil = mockk<TimeUtil>(relaxed = true)
        private val mockVideoContentInfo = mockk<VideoContentInfo>(relaxed = true)
    }

    private val videoQueue = LinkedList<VideoContentInfo>()

    private lateinit var activity: Activity

    @Before fun setup() {
        videoQueue.clear()
        videoPlayerIntentUtils = VideoPlayerIntentUtils(videoQueue, mockSharedPreferences, mockTimeUtil)
    }

    @After fun tearDown() {
        activity.finish()
    }

    @Test fun playVideoUsingInternalPlayerWhenExternalPlayerIsFalse() {
        videoQueue.add(mockVideoContentInfo)

        activity = Robolectric.setupActivity(Activity::class.java)

        videoPlayerIntentUtils.playVideo(activity, mockVideoContentInfo, false)

        assertThat(videoQueue).contains(mockVideoContentInfo)

        val startedIntent = shadowOf(activity).nextStartedActivity
        assertThat(startedIntent).isNotNull()
        assertThat(startedIntent.component?.className).isEqualTo(PlaybackComposeActivity::class.java.name)
        assertThat(startedIntent.getBooleanExtra("autoResume", true)).isEqualTo(false)
    }
}
