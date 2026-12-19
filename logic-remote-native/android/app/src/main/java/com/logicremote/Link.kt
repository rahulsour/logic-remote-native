package com.logicremote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

data class ControlSurfaceFeedback(
    val selectedStrip: Int? = null,
    val faderValues: List<Int?> = List(9) { null },
    val muteStates: List<Boolean> = List(8) { false },
    val soloStates: List<Boolean> = List(8) { false },
    val recordArmStates: List<Boolean> = List(8) { false },
    val assignmentMode: Int? = null,
    val automationMode: Int? = null
)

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

    private val _controlSurfaceFeedback = MutableStateFlow(ControlSurfaceFeedback())
    val controlSurfaceFeedback: StateFlow<ControlSurfaceFeedback> = _controlSurfaceFeedback
    private val feedbackParser = McuFeedbackParser(::handleFeedback)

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

    fun mcuButton(note: Int) {
        require(note in 0..127)
        send(0x90, note, 0x7F)
        send(0x90, note, 0)
    }

    fun mcuVpot(index: Int, delta: Int) {
        require(index in 0..7)
        if (delta == 0) return
        val amount = delta.coerceIn(-15, 15)
        val value = if (amount < 0) 0x40 or -amount else amount
        send(0xB0, 0x10 + index, value)
    }

    fun mcuFader(channel: Int, value: Int) {
        require(channel in 0..8)
        val value14 = (value.coerceIn(0, 127) * 16383 + 63) / 127
        val touchNote = 0x68 + channel
        send(0x90, touchNote, 0x7F)
        send(0xE0 or channel, value14 and 0x7F, value14 shr 7)
        send(0x90, touchNote, 0)
    }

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
                _controlSurfaceFeedback.value = ControlSurfaceFeedback()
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
            val reader = scope.launch(Dispatchers.IO) { readFeedback(socket) }
            _connected.value = true
            _status.value = "Connected to ${target.first}"
            val out = socket.getOutputStream()
            try {
                while (currentTarget() == target) {
                    // Send a keepalive every 2s so a dead connection is noticed quickly.
                    val msg = withTimeoutOrNull(2000) { queue.receive() } ?: byteArrayOf(0xFE.toByte())
                    out.write(byteArrayOf(msg.size.toByte()) + msg)
                    out.flush()
                }
            } finally {
                reader.cancel()
            }
        }
    }

    private fun readFeedback(socket: Socket) {
        try {
            val input = socket.getInputStream()
            while (true) {
                val length = input.read()
                if (length < 0) return
                val message = ByteArray(length)
                var offset = 0
                while (offset < length) {
                    val count = input.read(message, offset, length - offset)
                    if (count < 0) return
                    offset += count
                }
                feedbackParser.feed(message)
            }
        } catch (e: IOException) {
            if (job?.isActive == true) _status.value = "Reconnecting…"
        } finally {
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun handleFeedback(status: Int, first: Int, second: Int) {
        when (status and 0xF0) {
            0xE0 -> {
                val channel = status and 0x0F
                if (channel <= 8) {
                    val value14 = first or (second shl 7)
                    val value = (value14 * 127 + 8191) / 16383
                    _controlSurfaceFeedback.update { current ->
                        current.copy(faderValues = current.faderValues.toMutableList().also { it[channel] = value })
                    }
                }
            }
            0x80, 0x90 -> {
                val isOn = (status and 0xF0) == 0x90 && second > 0
                when (first) {
                    in 0x08..0x0F -> {
                        val strip = first - 0x08
                        _controlSurfaceFeedback.update { current ->
                            current.copy(soloStates = current.soloStates.toMutableList().also { it[strip] = isOn })
                        }
                    }
                    in 0x00..0x07 -> {
                        val strip = first
                        _controlSurfaceFeedback.update { current ->
                            current.copy(recordArmStates = current.recordArmStates.toMutableList().also { it[strip] = isOn })
                        }
                    }
                    in 0x10..0x17 -> {
                        val strip = first - 0x10
                        _controlSurfaceFeedback.update { current ->
                            current.copy(muteStates = current.muteStates.toMutableList().also { it[strip] = isOn })
                        }
                    }
                    in 0x18..0x1F -> {
                        val strip = first - 0x18
                        _controlSurfaceFeedback.update { current ->
                            current.copy(selectedStrip = if (isOn) strip else current.selectedStrip.takeUnless { it == strip })
                        }
                    }
                    in 0x28..0x2D -> {
                        _controlSurfaceFeedback.update { current ->
                            current.copy(assignmentMode = if (isOn) first else current.assignmentMode.takeUnless { it == first })
                        }
                    }
                    in 0x4A..0x4E -> {
                        _controlSurfaceFeedback.update { current ->
                            current.copy(automationMode = if (isOn) first else current.automationMode.takeUnless { it == first })
                        }
                    }
                }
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

    private class McuFeedbackParser(private val onMessage: (Int, Int, Int) -> Unit) {
        private var runningStatus = -1
        private val data = ArrayList<Int>(2)

        fun feed(bytes: ByteArray) {
            for (rawByte in bytes) {
                val byte = rawByte.toInt() and 0xFF
                when {
                    byte >= 0xF8 -> continue
                    byte >= 0xF0 -> {
                        runningStatus = -1
                        data.clear()
                    }
                    byte >= 0x80 -> {
                        runningStatus = byte
                        data.clear()
                    }
                    runningStatus >= 0 -> {
                        data.add(byte)
                        val status = runningStatus and 0xF0
                        val expected = if (status == 0xC0 || status == 0xD0) 1 else 2
                        if (data.size == expected) {
                            onMessage(runningStatus, data[0], data.getOrElse(1) { 0 })
                            data.clear()
                        }
                    }
                }
            }
        }
    }
}
