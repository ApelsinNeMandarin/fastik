package com.example.fastik8.vpn

import libv2ray.Libv2ray
import javax.inject.Inject

class XrayVersionProvider @Inject constructor() {

    fun getVersion(): String = try {
        Libv2ray.checkVersionX()
    } catch (e: Throwable) {
        "недоступно: ${e.message}"
    }
}