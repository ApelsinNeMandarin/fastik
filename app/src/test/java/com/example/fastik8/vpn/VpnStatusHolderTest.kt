package com.example.fastik8.vpn

import com.example.fastik8.core.model.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Test

class VpnStatusHolderTest {

    @Test
    fun `в начале VPN выключен`() {
        assertEquals(ConnectionState.DISCONNECTED, VpnStatusHolder().state.value)
    }

    @Test
    fun `обновление меняет состояние`() {
        val holder = VpnStatusHolder()
        holder.update(ConnectionState.CONNECTED)
        assertEquals(ConnectionState.CONNECTED, holder.state.value)
    }
}