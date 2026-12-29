package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.service.ServerDiscovery
import us.nineworlds.serenity.common.repository.Result

class ServerRepositoryImpl(
    private val discovery: ServerDiscovery,
) : ServerRepository {

    private val _servers = MutableStateFlow<List<EmbyServer>>(emptyList())
    override val servers: StateFlow<List<EmbyServer>> = _servers.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    override val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    override suspend fun refresh(): Result<Unit> {
        _isDiscovering.value = true
        return try {
            when (val result = discovery.findServers()) {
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
