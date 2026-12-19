package com.ps4mobile.manager.integration

/** No firmware inference. A configured endpoint is not proof of installability. */
sealed interface Capability {
    data object NotChecked : Capability
    data class Unavailable(val reason: String) : Capability
    data class ServiceReported(val version: String?) : Capability
}

interface Ps4DeviceAdapter {
    suspend fun capabilities(endpoint: ConsoleEndpoint): Capability
}

data class ConsoleEndpoint(val host: String, val port: Int)

class NextGenPreparation : Ps4DeviceAdapter {
    override suspend fun capabilities(endpoint: ConsoleEndpoint): Capability = Capability.NotChecked
}
