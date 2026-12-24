package com.devxrohan.smusic.aria

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-local credentials. Deliberately not serializable and no generated toString containing the token. */
internal class AriaAiSession internal constructor(val endpoint: String, val accessToken: String) {
    override fun toString(): String = "AriaAiSession(redacted)"
}

/** Holds only a successfully verified endpoint/token pair. Process death clears the entire object. */
internal class AriaAiSessionStore {
    private val state = MutableStateFlow<AriaAiSession?>(null)
    val sessions = state.asStateFlow()

    @Synchronized fun current(): AriaAiSession? = state.value

    @Synchronized fun connect(endpoint: String, accessToken: String): AriaAiSession {
        val base = requireNotNull(AriaEndpointPolicy.normalize(endpoint))
        require(AriaEndpointPolicy.validAccessToken(accessToken))
        return AriaAiSession(base, accessToken).also { state.value = it }
    }

    @Synchronized fun clear() { state.value = null }

    /** A failure from an old request must not clear a newer verified connection. */
    @Synchronized fun clearIfCurrent(expected: AriaAiSession) {
        if (state.value === expected) state.value = null
    }
}

internal val ariaAiSessionStore = AriaAiSessionStore()
