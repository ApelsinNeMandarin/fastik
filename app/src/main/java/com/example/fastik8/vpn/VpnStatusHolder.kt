package com.example.fastik8.vpn

import com.example.fastik8.core.model.ConnectionState
import com.example.fastik8.core.model.SessionStats
import com.example.fastik8.core.model.VpnError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VpnStatusHolder @Inject constructor() {

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    private val _serverAddress = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<VpnError?>(null)
    private val _sessionStats = MutableStateFlow(SessionStats.EMPTY)


    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    val serverAddress: StateFlow<String?> = _serverAddress.asStateFlow()

    val error: StateFlow<VpnError?> = _error.asStateFlow()

    val sessionStats: StateFlow<SessionStats> = _sessionStats.asStateFlow()

    fun update(newState: ConnectionState) {
        _state.value = newState
    }

    fun setServerAddress(address: String?) {
        _serverAddress.value = address
    }

    fun reportError(newError: VpnError) {
        _error.value = newError
    }

    fun clearError() {
        _error.value = null
    }

    fun updateSession(stats: SessionStats) {
        _sessionStats.value = stats
    }

    fun resetSession() {
        _sessionStats.value = SessionStats.EMPTY
    }
}