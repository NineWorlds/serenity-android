package us.nineworlds.serenity.core.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.common.rest.SerenityUser


@InjectConstructor
class LoginRepository(private val client: SerenityClient) {

    suspend fun loadAllUsers(): Result<List<SerenityUser>> = withContext(Dispatchers.IO) {
        try {
            val users = client.allAvailableUsers()
            Result.Success<List<SerenityUser>>(users)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    suspend fun authenticateUser(user: SerenityUser, password: String? = null): Result<SerenityUser> = withContext(Dispatchers.IO) {
        try {
            val authenticatedUser = client.authenticateUser(user, password)
            Result.Success<SerenityUser>(authenticatedUser)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    fun updateBaseUrl(server: Server) {
        val port = server.port ?: "8096"
        client.updateBaseUrl("http://${server.ipAddress}:$port/")
    }

    fun createUserImageUrl(user: SerenityUser, width: Int, height: Int): String =
        client.createUserImageUrl(user, width, height)
}
