package com.example.fastik8.vpn

import com.example.fastik8.core.model.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VpnStatusHolder @Inject constructor() {

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)

    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    fun update(newState: ConnectionState) {
        _state.value = newState
    }
}