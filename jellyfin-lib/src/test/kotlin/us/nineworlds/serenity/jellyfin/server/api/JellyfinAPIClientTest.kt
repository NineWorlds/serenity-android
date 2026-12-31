package us.nineworlds.serenity.jellyfin.server.api

import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotNull
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.jellyfin.server.model.AuthenticationResult

@RunWith(RobolectricTestRunner::class)
class JellyfinAPIClientTest {
    private lateinit var client: JellyfinAPIClient
    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        ShadowLog.stream = System.out

        mockWebServer = MockWebServer()
        mockWebServer.start()

        client = JellyfinAPIClient(context = ApplicationProvider.getApplicationContext())
        client.updateBaseUrl(mockWebServer.url("/emby/").toString())
    }

    @After
    fun tearDown() {
        if (::mockWebServer.isInitialized) {
            try {
                mockWebServer.shutdown()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    private fun enqueueResponse(fileName: String) {
        val inputStream = javaClass.classLoader?.getResourceAsStream("mock-data/$fileName")
            ?: throw IllegalArgumentException("Mock file $fileName not found")
        val json = inputStream.bufferedReader().use { it.readText() }
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(json))
    }

    @Test
    fun retrieveAllPublicUsers() {
        enqueueResponse("emby_Users_Public.json")
        val result = client.fetchAllPublicUsers()
        assertThat(result).hasSize(2)
    }

    @Test fun loginAdminUser() {
        val authenticateResult = authenticate()

        assertThat(authenticateResult).isNotNull()
        assertThat(authenticateResult.accesToken).isNotEmpty()
        assertThat(client.serverId).isNotEmpty()
        assertThat(client.accessToken).isNotNull()
        assertThat(client.userId).isNotNull().isNotEmpty()
    }

    @Test fun testCurrentUsersViews() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val result = client.currentUserViews()
        assertThat(result.items).isNotEmpty()
    }

    @Test fun availableFiltersForCurrentUser() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val currentViews = client.currentUserViews()
        val id = currentViews.items[1].id

        enqueueResponse("emby_Genres.json")
        val result = client.filters(itemId = id)
        assertThat(result).isNotNull()
    }

    @Test fun generateMainMenuForCurrentUser() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val result = client.retrieveRootData()
        assertThat(result).isNotNull()
        assertThat(result.directories).isNotEmpty()
    }

    @Test fun createCategoriesForParentId() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val result = client.retrieveItemByCategories()
        val parentId = result.directories[1].key

        enqueueResponse("emby_Genres.json")
        val categories = client.retrieveCategoriesById(parentId)

        assertThat(categories.directories).isNotEmpty()
    }

    @Test fun fetchAllMovies() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val result = client.retrieveItemByCategories()
        val parentId = result.directories[2].key

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Items.json")
        val movies = client.retrieveItemByIdCategory(parentId, "all", Types.EPISODE)

        assertThat(movies.videos).isNotEmpty()
    }

    @Test fun fetchAllLatestMovies() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Views.json")
        val result = client.retrieveRootData()

        val key = result.directories[0].key

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Items.json")
        val itemResult = client.retrieveItemByIdCategory(key, "recentlyAdded", Types.MOVIES)

        assertThat(itemResult.videos).isNotEmpty()
    }

    @Test
    fun searchMoviesQueriesItemsEndpointWithSearchTerm() {
        authenticate()

        enqueueResponse("emby_Users_a99be67f778f4ebd82d22ae04153520e_Items.json")
        val result = client.searchMovies("movie", "star trek")

        assertThat(result.videos).isNotEmpty()
        mockWebServer.takeRequest()
        mockWebServer.takeRequest()
        val searchRequest = mockWebServer.takeRequest()
        assertThat(searchRequest.requestUrl?.encodedPath?.endsWith("/Items")).isEqualTo(true)
        assertThat(searchRequest.requestUrl?.queryParameter("SearchTerm")).isEqualTo("star trek")
        assertThat(searchRequest.requestUrl?.queryParameter("IncludeItemTypes")).isEqualTo("Movie")
    }

    @Test
    fun createUserImageUrlNormalizesTrailingSlash() {
        val originalBaseUrl = client.baseURL()
        val user = object : us.nineworlds.serenity.common.rest.SerenityUser {
            override fun getUserName(): String = "Alice"
            override fun getUserId(): String = "user-123"
            override fun getAccessToken(): String? = null
            override fun hasPassword(): Boolean = false
            override fun getUserServer(): us.nineworlds.serenity.common.Server? = null
        }

        try {
            client.updateBaseUrl("http://192.168.1.10:8096/")
            assertThat(client.createUserImageUrl(user, 150, 150))
                .isEqualTo("http://192.168.1.10:8096/Users/user-123/Images/Primary?Width=150&Height=150")
            assertThat(client.userImageUrl("user-123"))
                .isEqualTo("http://192.168.1.10:8096/Users/user-123/Images/Primary")

            client.updateBaseUrl("http://192.168.1.10:8096")
            assertThat(client.createUserImageUrl(user, 150, 150))
                .isEqualTo("http://192.168.1.10:8096/Users/user-123/Images/Primary?Width=150&Height=150")
        } finally {
            client.updateBaseUrl(originalBaseUrl)
        }
    }

    private fun authenticate(): AuthenticationResult {
        enqueueResponse("emby_Users_Public.json")
        val users = client.fetchAllPublicUsers()
        val user = users[0]

        enqueueResponse("emby_Users_AuthenticateByName.json")
        return client.authenticate(user.name!!, "")
    }
}
