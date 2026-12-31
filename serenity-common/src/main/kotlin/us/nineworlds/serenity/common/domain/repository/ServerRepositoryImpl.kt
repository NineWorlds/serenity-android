package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.service.ServerDiscovery
import us.nineworlds.serenity.common.repository.Result

class ServerRepositoryImpl(private val discovery: ServerDiscovery) : ServerRepository {

    private val _servers = MutableStateFlow<List<EmbyServer>>(emptyList())
    override val servers: StateFlow<List<EmbyServer>> = _servers.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    override val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    override suspend fun refresh(): Result<Unit> {
        _isDiscovering.value = true
        return try {
            // Defensive boundary: `ServerDiscovery`'s contract is `Result`, never a
            // thrown failure — this catch exists only until the :emby-lib adapter
            // (EmbyServerDiscoveryAdapter) is proven to honour it. When proven,
            // delete this catch and its contract test as witness.
            // Cancellation is rethrown, never folded into Result.Error.
            val result = try {
                discovery.findServers()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.Error(e)
            }
            when (result) {
                is Result.Success -> {
                    _servers.value = result.data
                    Result.Success(Unit)
                }

                is Result.Error -> {
                    _servers.value = emptyList()
                    result
                }
            }
        } finally {
            _isDiscovering.value = false
        }
    }
}
