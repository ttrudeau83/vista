package dev.drewett.vista.data.immich

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the photo server answered the most recent request. Any HTTP response (even an error
 * status) counts as reachable; only connect, DNS, TLS and timeout failures count as unreachable.
 * Holds the host name only, never paths, headers or keys.
 */
object ImmichReachability {
    private val _unreachableHost = MutableStateFlow<String?>(null)
    /** Host that could not be reached, or null while the server is answering (or untested). */
    val unreachableHost: StateFlow<String?> = _unreachableHost.asStateFlow()

    internal fun answered() { _unreachableHost.value = null }
    internal fun failed(host: String?) { _unreachableHost.value = host ?: "photo server" }
}
