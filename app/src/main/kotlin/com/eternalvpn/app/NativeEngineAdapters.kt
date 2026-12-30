package com.eternalvpn.app

import android.content.Context
import com.eternalvpn.engine.XrayCore
import com.eternalvpn.engine.Tun2Socks
import hev.htproxy.TProxyService
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import go.Seq
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Android gomobile binding. Configuration and credentials are never logged. */
class AndroidXrayCore(context: Context) : XrayCore {
    private val appContext = context.applicationContext
    private val controller: CoreController = Libv2ray.newCoreController(CoreEvents)
    private var started = false

    @Synchronized
    override fun start(configJson: String) {
        check(!started) { "Xray is already running" }
        initialize(context = appContext)
        // hev owns the VpnService fd in this mode; Xray only serves loopback SOCKS.
        controller.startLoop(configJson, 0)
        started = true
    }

    @Synchronized
    override fun stop() {
        if (!started) return
        try {
            controller.stopLoop()
        } finally {
            started = false
        }
    }

    private companion object {
        val initialized = AtomicBoolean(false)
        val CoreEvents = object : CoreCallbackHandler {
            override fun startup(): Long = 0L
            override fun shutdown(): Long = 0L
            override fun onEmitStatus(l: Long, s: String?): Long = 0L
        }

        fun initialize(context: Context) {
            if (!initialized.compareAndSet(false, true)) return
            try {
                Seq.setContext(context)
                Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            } catch (error: Throwable) {
                initialized.set(false)
                throw error
            }
        }
    }
}

/** hev's canonical path-based JNI contract, with caller-owned VpnService fd. */
class AndroidHevTunnel(context: Context) : Tun2Socks {
    private val appContext = context.applicationContext
    private var configFile: File? = null
    private var startAttempted = false

    @Synchronized
    override fun start(configYaml: String, tunFd: Int) {
        check(!startAttempted || configFile == null) { "hev is already running" }
        val file = File(appContext.cacheDir, "hev-${UUID.randomUUID()}.yaml")
        configFile = file
        startAttempted = true
        try {
            // The cache is app-private. The file is deleted after native shutdown;
            // no configuration or credential is written to Android logcat.
            file.outputStream().bufferedWriter().use { it.write(configYaml) }
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setExecutable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
            if (!TProxyService.TProxyStartService(file.absolutePath, tunFd)) {
                throw IllegalStateException("hev could not start")
            }
        } catch (error: Throwable) {
            runCatching { TProxyService.TProxyStopService() }
            file.delete()
            configFile = null
            startAttempted = false
            throw error
        }
    }

    @Synchronized
    override fun stop() {
        if (!startAttempted) return
        try {
            TProxyService.TProxyStopService()
        } finally {
            configFile?.delete()
            configFile = null
            startAttempted = false
        }
    }
}
