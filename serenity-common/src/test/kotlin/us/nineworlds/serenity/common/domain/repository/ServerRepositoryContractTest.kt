package us.nineworlds.serenity.common.domain.repository

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.service.ServerDiscovery
import us.nineworlds.serenity.common.repository.Result

class ServerRepositoryContractTest {

    private val fakedDiscovery: ServerDiscovery = mockk()
    private val repository = ServerRepositoryImpl(fakedDiscovery)

    @Test
    fun `refresh() success updates servers StateFlow and stops isDiscovering`() = runTest {
        val server = EmbyServer(name = "Kitchen", ipAddress = "192.168.1.10", port = "8096")
        coEvery { fakedDiscovery.findServers() } returns Result.Success(listOf(server))

        repository.servers.test {
            assertThat(awaitItem()).isEqualTo(emptyList())

            repository.refresh()

            assertThat(awaitItem()).isEqualTo(listOf(server))
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(repository.isDiscovering.value).isEqualTo(false)
    }

    @Test
    fun `refresh() maps a thrown discovery failure to a Result error and clears servers`() = runTest {
        val thrown = java.io.IOException("network down")
        coEvery { fakedDiscovery.findServers() } throws thrown

        val result = repository.refresh()

        assertThat(result).isEqualTo(Result.Error(thrown))
        assertThat(repository.servers.value).isEqualTo(emptyList())
        assertThat(repository.isDiscovering.value).isEqualTo(false)
    }

    @Test
    fun `refresh() failure updates servers to empty and stops isDiscovering`() = runTest {
        val error = Result.Error(java.io.IOException("network down"))
        coEvery { fakedDiscovery.findServers() } returns error

        repository.refresh()

        assertThat(repository.servers.value).isEqualTo(emptyList())
        assertThat(repository.isDiscovering.value).isEqualTo(false)
    }

    @Test
    fun `isDiscovering toggles true during refresh() and false after`() = runTest {
        coEvery { fakedDiscovery.findServers() } coAnswers {
            assertThat(repository.isDiscovering.value).isEqualTo(true)
            Result.Success(emptyList())
        }

        repository.isDiscovering.test {
            assertThat(awaitItem()).isEqualTo(false)

            repository.refresh()

            assertThat(awaitItem()).isEqualTo(true)
            assertThat(awaitItem()).isEqualTo(false)
        }
    }
}
