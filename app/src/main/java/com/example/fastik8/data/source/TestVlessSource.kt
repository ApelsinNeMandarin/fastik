package com.example.fastik8.data.source

import com.example.fastik8.BuildConfig
import com.example.fastik8.data.vless.VlessLinkParser
import com.example.fastik8.domain.model.VlessConfig
import javax.inject.Inject

class TestVlessSource @Inject constructor(
    private val parser: VlessLinkParser
) {

    fun getConfig(): Result<VlessConfig> {
        val link = BuildConfig.VLESS_TEST_LINK

        if (link.isBlank()) {
            return Result.failure(
                IllegalStateException("В local.properties не задана VLESS_TEST_LINK")
            )
        }
        return parser.parse(link)
    }
}