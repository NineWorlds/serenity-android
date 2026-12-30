package us.nineworlds.serenity.emby.adapters

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test
import us.nineworlds.serenity.emby.server.model.Item

class MediaContainerAdaptorTest {

    @Test
    fun `episode backgroundImageKey uses seriesId when available`() {
        val episodeItem = Item(
            name = "The Homecoming",
            serverId = "srv-1",
            id = "ep-1",
            etag = null,
            dateCreated = null,
            collectionType = null,
            container = "mkv",
            premiereDateTime = null,
            overview = "Summary",
            productionYear = "1993",
            officialRating = "TV-PG",
            genres = null,
            studios = null,
            parentId = "season-2",
            rating = null,
            communityRating = 8.2,
            runTimeTicks = 27000000000L,
            userData = null,
            mediaStreams = null,
            mediaSources = null,
            episodeCount = null,
            episodeNumber = "1",
            type = "Episode",
            parentLogoItemId = null,
            seriesId = "series-ds9",
            parentIndexNumber = "2",
            seasonName = "Season 2",
            seriesName = "Star Trek: Deep Space Nine"
        )

        val container = MediaContainerAdaptor().createVideoList(listOf(episodeItem))
        val video = container.videos.first()

        assertThat(video.backgroundImageKey).isEqualTo("/emby/Items/series-ds9/Images/Backdrop")
    }
}
