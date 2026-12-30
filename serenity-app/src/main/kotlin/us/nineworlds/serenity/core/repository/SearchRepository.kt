package us.nineworlds.serenity.core.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.repository.Result.Error
import us.nineworlds.serenity.common.repository.Result.Success
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.model.impl.MovieMediaContainer

/**
 * SPEC-003 Phase 2 (Slice 1) — repository seam for the search screen,
 * replacing the legacy `MovieSearchIntentService` Handler/Messenger transport
 * with a direct suspend call.
 */
@InjectConstructor
class SearchRepository constructor(private val client: SerenityClient) {

    suspend fun search(query: String): Result<List<VideoContentInfo>> = withContext(Dispatchers.IO) {
        try {
            val mediaContainer = client.searchMovies(key = "movie", query = query)
            val movies = MovieMediaContainer(mediaContainer ?: return@withContext Success(emptyList()))
            Success(movies.createVideos())
        } catch (ex: Exception) {
            Error(ex)
        }
    }
}
