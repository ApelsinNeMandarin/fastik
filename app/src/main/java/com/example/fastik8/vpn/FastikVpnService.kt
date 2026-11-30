package com.example.fastik8.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import com.example.fastik8.R
import com.example.fastik8.core.model.ConnectionState
import com.example.fastik8.core.model.SessionStats
import com.example.fastik8.core.model.VpnError
import com.example.fastik8.data.source.TestVlessSource
import com.example.fastik8.data.vless.XrayConfigBuilder
import com.example.fastik8.domain.model.VlessConfig
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

@AndroidEntryPoint
class FastikVpnService : VpnService() {

    @Inject lateinit var statusHolder: VpnStatusHolder

    @Inject lateinit var notificationFactory: VpnNotificationFactory

    @Inject lateinit var xrayCore: XrayCore

    @Inject lateinit var vlessSource: TestVlessSource

    @Inject lateinit var configBuilder: XrayConfigBuilder

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var startJob: Job? = null
    private var stopJob: Job? = null

    private var statsJob: Job? = null

    private var tunInterface: ParcelFileDescriptor? = null

    private var activeConfig: VlessConfig? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTunnel()
            ACTION_STOP -> stopTunnel()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startTunnel() {
        if (startJob?.isActive == true || tunInterface != null) return

        statusHolder.clearError()
        statusHolder.update(ConnectionState.CONNECTING)

        showForegroundNotification()

        startJob = serviceScope.launch {
            try {
                val vless = vlessSource.getConfig().getOrElse {
                    throw VpnStartException(VpnError.INVALID_SERVER_LINK, it)
                }
                activeConfig = vless

                val configJson = runCatching { configBuilder.build(vless) }.getOrElse {
                    throw VpnStartException(VpnError.INVALID_SERVER_LINK, it)
                }

                val tun = runCatching { createTunnelBuilder().establish() }.getOrNull()
                    ?: throw VpnStartException(VpnError.TUNNEL_NOT_CREATED)
                tunInterface = tun

                try {
                    withContext(Dispatchers.IO) {
                        xrayCore.start(configJson, tun.fd)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw VpnStartException(VpnError.CORE_START_FAILED, e)
                }

                statusHolder.setServerAddress(vless.address)
                statusHolder.update(ConnectionState.CONNECTED)
                Log.i(TAG, "VPN включён")
                startStatsLoop()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = (e as? VpnStartException)?.error ?: VpnError.UNKNOWN

                Log.e(TAG, "Не удалось включить VPN (${error.name}): ${redact(e.cause?.message ?: e.message)}")

                statusHolder.reportError(error)
                stopTunnel()
            }
        }
    }

    private fun showForegroundNotification() {
        val notification = notificationFactory.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createTunnelBuilder(): Builder {
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .setMtu(TUN_MTU)
            .addAddress(TUN_ADDRESS_V4, TUN_PREFIX_V4)
            .addAddress(TUN_ADDRESS_V6, TUN_PREFIX_V6)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .addDnsServer(DNS_PRIMARY)
            .addDnsServer(DNS_SECONDARY)

        if (EXCLUDE_SELF) {
            try {
                builder.addDisallowedApplication(packageName)
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось исключить приложение из туннеля: ${e.javaClass.simpleName}")
            }
        }
        return builder
    }

    private fun stopTunnel() {
        // Остановка уже идёт: второй раз не запускаем
        if (stopJob?.isActive == true) return

        startJob?.cancel()
        startJob = null

        stopJob = serviceScope.launch {
            statsJob?.cancelAndJoin()
            statsJob = null

            withContext(Dispatchers.IO) { xrayCore.stop() }
            Log.i(TAG, "Остановка: ядро остановлено")

            closeTunnel()
            Log.i(TAG, "Остановка: карта закрыта")
            activeConfig = null
            statusHolder.setServerAddress(null)
            statusHolder.resetSession()
            statusHolder.update(ConnectionState.DISCONNECTED)

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()

        statsJob = serviceScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            var lastTick = startedAt
            var totalUpload = 0L
            var totalDownload = 0L

            while (isActive) {
                delay(STATS_INTERVAL_MS)

                val now = SystemClock.elapsedRealtime()

                val raw = withContext(Dispatchers.IO) { xrayCore.queryTraffic() }
                val delta = TrafficStatsParser.parse(raw)

                val intervalMs = (now - lastTick).coerceAtLeast(1)
                lastTick = now

                totalUpload += delta.uploadBytes
                totalDownload += delta.downloadBytes

                statusHolder.updateSession(
                    SessionStats(
                        uploadBytes = totalUpload,
                        downloadBytes = totalDownload,
                        // Скорость = приращение, пересчитанное на секунду
                        uploadSpeed = delta.uploadBytes * 1000 / intervalMs,
                        downloadSpeed = delta.downloadBytes * 1000 / intervalMs,
                        elapsedSeconds = (now - startedAt) / 1000
                    )
                )
            }
        }
    }

    private fun closeTunnel() {
        try {
            tunInterface?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Ошибка при закрытии туннеля: ${e.javaClass.simpleName}")
        }
        tunInterface = null
    }

    private fun redact(text: String?): String {
        var result = text ?: return "нет сообщения"
        val config = activeConfig ?: return result

        listOf(config.uuid, config.publicKey, config.shortId)
            .filter { it.isNotBlank() }
            .forEach { secret -> result = result.replace(secret, "***") }
        return result
    }

    override fun onRevoke() {
        Log.i(TAG, "Разрешение на VPN отозвано")
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        xrayCore.stop()
        closeTunnel()
        statusHolder.setServerAddress(null)
        statusHolder.resetSession()
        statusHolder.update(ConnectionState.DISCONNECTED)
        Log.i(TAG, "Сервис уничтожен")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FastikVPN"

        const val ACTION_START = "com.example.fastik8.action.START"
        const val ACTION_STOP = "com.example.fastik8.action.STOP"

        private const val NOTIFICATION_ID = 1001

        private const val TUN_MTU = 1500
        private const val TUN_ADDRESS_V4 = "172.19.0.1"
        private const val TUN_PREFIX_V4 = 30
        private const val TUN_ADDRESS_V6 = "fdfe:dcba:9876::1"
        private const val TUN_PREFIX_V6 = 126
        private const val DNS_PRIMARY = "1.1.1.1"
        private const val DNS_SECONDARY = "8.8.8.8"

        private const val EXCLUDE_SELF = true

        private const val STATS_INTERVAL_MS = 1_000L

        fun startIntent(context: Context): Intent =
            Intent(context, FastikVpnService::class.java).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            Intent(context, FastikVpnService::class.java).setAction(ACTION_STOP)
    }
}