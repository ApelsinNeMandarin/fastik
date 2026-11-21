package com.example.fastik8

import android.app.Application
import android.util.Log
import com.example.fastik8.data.source.TestVlessSource
import com.example.fastik8.vpn.XrayVersionProvider
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FastikVpnApplication : Application() {

    @Inject lateinit var xrayVersionProvider: XrayVersionProvider
    @Inject lateinit var testVlessSource: TestVlessSource

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            logCoreSmokeTest()
        }
    }

    private fun logCoreSmokeTest() {
        Log.i(TAG, "Версия Xray: ${xrayVersionProvider.getVersion()}")

        testVlessSource.getConfig()
            .onSuccess { Log.i(TAG, "Сервер разобран: $it") }
            .onFailure { Log.w(TAG, "Не удалось разобрать ссылку: ${it.message}") }
    }

    private companion object {
        const val TAG = "FastikVPN"
    }
}