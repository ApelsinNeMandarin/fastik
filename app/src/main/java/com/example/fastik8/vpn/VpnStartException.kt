package com.example.fastik8.vpn

import com.example.fastik8.core.model.VpnError

class VpnStartException(
    val error: VpnError,
    cause: Throwable? = null
) : Exception(cause?.message, cause)