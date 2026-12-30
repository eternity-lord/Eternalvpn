package com.eternalvpn.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import dagger.hilt.android.AndroidEntryPoint
import com.eternalvpn.data.ConfigRepository
import com.eternalvpn.engine.EngineConfig
import com.eternalvpn.engine.EngineSession
import com.eternalvpn.engine.EngineState
import com.eternalvpn.engine.LocalProxyConfig
import com.eternalvpn.engine.Socks5Http204Verifier
import java.net.InetAddress
import java.net.ServerSocket
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.NonCancellable

/** Foreground VPN owner. Only fingerprints cross the service intent boundary. */
@AndroidEntryPoint
class EternalVpnService : VpnService() {
    @Inject lateinit var repository: ConfigRepository
    @Inject lateinit var connectionStates: VpnConnectionStateStore

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleLock = Mutex()
    private var session: EngineSession? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var activeFingerprint: String? = null
    private var foreground = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    stopSession(clearPreference = true)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val fingerprint = intent.getStringExtra(EXTRA_FINGERPRINT).orEmpty()
                if (fingerprint.isBlank()) {
                    connectionStates.failed("", VpnConnectionError.CONFIG_NOT_FOUND)
                    stopSelf()
                    return START_NOT_STICKY
                }
                serviceScope.launch { connect(fingerprint) }
                return START_STICKY
            }
            else -> {
                // A sticky restart has no intent. Restore only a previously verified session.
                val fingerprint = sessionPreferences.getString(KEY_ACTIVE_FINGERPRINT, null)
                if (fingerprint.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                serviceScope.launch { connect(fingerprint) }
                return START_STICKY
            }
        }
    }

    private suspend fun connect(fingerprint: String) = lifecycleLock.withLock {
        if (activeFingerprint == fingerprint &&
            session?.state?.value == EngineState.CONNECTED
        ) {
            return@withLock
        }

        cleanupLocked()
        sessionPreferences.edit().remove(KEY_ACTIVE_FINGERPRINT).apply()
        connectionStates.connecting(fingerprint)
        var verified = false
        try {
            val vpn = repository.getConfig(fingerprint)
                ?: throw MissingConfigException()
            if (prepare(this) != null) {
                connectionStates.permissionDenied(fingerprint)
                return@withLock
            }

            val config = EngineConfig(
                vpn = vpn,
                local = LocalProxyConfig.create(port = availableLoopbackPort()),
            )
            val fd = Builder()
                .setSession("EternalVPN")
                .setMtu(config.mtu)
                .addAddress(config.tunIpv4, 32)
                .addAddress(config.tunIpv6, 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .apply { config.dnsServers.forEach { addDnsServer(it) } }
                // Native Xray/hev sockets belong to this UID and must not loop into TUN.
                .addDisallowedApplication(packageName)
                .establish()
                ?: throw VpnUnavailableException()
            tunInterface = fd

            val newSession = EngineSession(
                xray = AndroidXrayCore(this),
                tunnel = AndroidHevTunnel(this),
                verifier = Socks5Http204Verifier(),
            )
            session = newSession
            newSession.start(config, fd.fd)
            val result = newSession.connect()
            if (!result.isVerified) {
                connectionStates.failed(
                    fingerprint = fingerprint,
                    error = VpnConnectionError.VERIFICATION_FAILED,
                    probe = result,
                )
                return@withLock
            }

            activeFingerprint = fingerprint
            sessionPreferences.edit().putString(KEY_ACTIVE_FINGERPRINT, fingerprint).apply()
            connectionStates.connected(fingerprint, result)
            verified = true
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: MissingConfigException) {
            connectionStates.failed(fingerprint, VpnConnectionError.CONFIG_NOT_FOUND)
        } catch (_: VpnUnavailableException) {
            connectionStates.failed(fingerprint, VpnConnectionError.VPN_UNAVAILABLE)
        } catch (_: Exception) {
            // Do not propagate native/config text: it can contain credentials.
            connectionStates.failed(fingerprint, VpnConnectionError.ENGINE_START_FAILED)
        } finally {
            if (!verified) {
                withContext(NonCancellable) { cleanupLocked() }
            }
        }
    }

    private suspend fun stopSession(clearPreference: Boolean) = lifecycleLock.withLock {
        cleanupLocked()
        if (clearPreference) {
            sessionPreferences.edit().remove(KEY_ACTIVE_FINGERPRINT).apply()
        }
        connectionStates.idle()
    }

    /** Must run with lifecycleLock held; hev stops before its caller-owned fd closes. */
    private suspend fun cleanupLocked() {
        val current = session
        session = null
        activeFingerprint = null
        if (current != null) {
            runCatching { current.stop() }
        }
        tunInterface?.close()
        tunInterface = null
    }

    override fun onRevoke() {
        serviceScope.launch {
            stopSession(clearPreference = true)
            stopSelf()
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        runBlocking {
            withContext(NonCancellable) {
                lifecycleLock.withLock { cleanupLocked() }
            }
        }
        connectionStates.idle()
        super.onDestroy()
    }

    private val sessionPreferences by lazy {
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "VPN connection", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }

    private fun ensureForeground() {
        if (foreground) return
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("EternalVPN")
            .setContentText("VPN service is running")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foreground = true
    }

    private fun availableLoopbackPort(): Int = ServerSocket(
        0,
        1,
        InetAddress.getByName("127.0.0.1"),
    ).use { it.localPort }

    private class MissingConfigException : Exception()
    private class VpnUnavailableException : Exception()

    companion object {
        const val ACTION_CONNECT = "com.eternalvpn.app.action.CONNECT"
        const val ACTION_STOP = "com.eternalvpn.app.action.STOP"
        const val EXTRA_FINGERPRINT = "com.eternalvpn.app.extra.FINGERPRINT"
        private const val PREFERENCES_NAME = "eternalvpn-vpn-session"
        private const val KEY_ACTIVE_FINGERPRINT = "active_fingerprint"
        private const val CHANNEL_ID = "vpn_connection"
        private const val NOTIFICATION_ID = 4102
    }
}
