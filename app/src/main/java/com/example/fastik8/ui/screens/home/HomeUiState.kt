package com.example.fastik8.ui.screens.home

import com.example.fastik8.core.model.ConnectionState
import com.example.fastik8.core.model.SessionStats
import com.example.fastik8.core.model.VpnError

data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,

    val ipAddress: String? = null,

    val isIpLoading: Boolean = true,

    val pingMs: Int? = null,

    val isPingLoading: Boolean = false,

    val isPingVisible: Boolean = false,

    val isAuthorized: Boolean = true,

    val error: VpnError? = null,

    val session: SessionStats = SessionStats.EMPTY
)