package com.logicremote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Connection to the Mac app. Finds it over Bonjour (NSD) unless a manual IP is set,
 * keeps reconnecting, and sends MIDI messages framed as [length][bytes...].
 */
class Link(context: Context, private val scope: CoroutineScope) {

    companion object {
        const val SERVICE_TYPE = "_logicremote._tcp."
        const val PORT = 48800
    }

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val queue = Channel<ByteArray>(Channel.UNLIMITED)

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _status = MutableStateFlow("Looking for your Mac…")
    val status: StateFlow<String> = _status

    @Volatile private var manualHost: String? = null
    @Volatile private var discovered: Pair<String, Int>? = null
    @Volatile private var resolving = false

    private var job: Job? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun setManualHost(host: String?) {
        manualHost = host?.trim()?.ifEmpty { null }
    }

    private fun currentTarget(): Pair<String, Int>? =
        manualHost?.let { it to PORT } ?: discovered

    // ---- sending ----

    private fun send(vararg bytes: Int) {
        queue.trySend(ByteArray(bytes.size) { bytes[it].toByte() })
    }

    fun cc(number: Int, value: Int, channel: Int = 0) = send(0xB0 or channel, number, value)

    /** MIDI Machine Control: 0x01 stop, 0x02 play, 0x04 ffwd, 0x05 rewind, 0x06 record. */
    fun mmc(command: Int) = send(0xF0, 0x7F, 0x7F, 0x06, command, 0xF7)

    // ---- lifecycle ----

    fun start() {
        startDiscovery()
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val target = currentTarget()
                if (target == null) {
                    _connected.value = false
                    _status.value = "Looking for your Mac…"
                    delay(500)
                    continue
                }
                try {
                    _status.value = "Connecting to ${target.first}…"
                    session(target)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // fall through and retry
                }
                _connected.value = false
                if (isActive) {
                    _status.value = "Reconnecting…"
                    delay(1000)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        try {
            discoveryListener?.let { nsd.stopServiceDiscovery(it) }
        } catch (_: Exception) {
        }
        discoveryListener = null
    }

    private suspend fun session(target: Pair<String, Int>) {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(target.first, target.second), 3000)
            while (queue.tryReceive().isSuccess) { /* drop messages queued while offline */ }
            _connected.value = true
            _status.value = "Connected to ${target.first}"
            val out = socket.getOutputStream()
            while (currentTarget() == target) {
                // Send a keepalive every 2s so a dead connection is noticed quickly.
                val msg = withTimeoutOrNull(2000) { queue.receive() } ?: byteArrayOf(0xFE.toByte())
                out.write(byteArrayOf(msg.size.toByte()) + msg)
                out.flush()
            }
        }
    }

    // ---- Bonjour discovery ----

    private fun startDiscovery() {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                discovered = null
            }
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolve(serviceInfo)
            }
        }
        discoveryListener = listener
        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun resolve(info: NsdServiceInfo) {
        if (resolving) {
            // Android resolves one service at a time; try again shortly.
            scope.launch { delay(500); resolve(info) }
            return
        }
        resolving = true
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                resolving = false
            }
            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                resolving = false
                val host = serviceInfo.host?.hostAddress ?: return
                discovered = host to serviceInfo.port
            }
        })
    }
}
