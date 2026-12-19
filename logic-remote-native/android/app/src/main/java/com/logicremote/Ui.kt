package com.logicremote

import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

const val CC_FADER = 20
const val CC_MUTE = 40
const val CC_SOLO = 50

const val MMC_STOP = 0x01
const val MMC_PLAY = 0x02
const val MMC_RECORD = 0x06

private val Bg = Color(0xFF101216)
private val Panel = Color(0xFF1B1F25)
private val Track = Color(0xFF252A32)
private val TextC = Color(0xFFF1F3F5)
private val Dim = Color(0xFF9AA3AE)
private val Accent = Color(0xFF56A8FF)
private val Rec = Color(0xFFFF5364)
private val Play = Color(0xFF45D483)
private val Warn = Color(0xFFFFC45C)

@Composable
fun RemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel),
        content = content
    )
}

@Composable
fun RemoteScreen(link: Link, prefs: SharedPreferences) {
    val connected by link.connected.collectAsState()
    val status by link.status.collectAsState()
    val feedback by link.controlSurfaceFeedback.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        Modifier.fillMaxSize().background(Bg).systemBarsPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (landscape) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(connected, status, Modifier.weight(1f)) { showDialog = true }
                Transport(link, Modifier.weight(1.7f))
            }
        } else {
            StatusChip(connected, status, Modifier.fillMaxWidth()) { showDialog = true }
            Transport(link, Modifier.fillMaxWidth())
        }

        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FaderStrip(
                label = "MASTER",
                modifier = Modifier.weight(1f),
                remoteValue = feedback.faderValues[8],
                onFader = { link.mcuFader(8, it) },
                onMute = { link.cc(CC_MUTE, if (it) 127 else 0) },
                onSolo = { link.cc(CC_SOLO, if (it) 127 else 0) }
            )
            FaderStrip(
                label = "STEREO OUT",
                modifier = Modifier.weight(1f),
                onFader = { link.cc(CC_FADER + 1, it) },
                onMute = { link.cc(CC_MUTE + 1, if (it) 127 else 0) },
                onSolo = { link.cc(CC_SOLO + 1, if (it) 127 else 0) }
            )
            val selectedStrip = feedback.selectedStrip
            FaderStrip(
                label = "SELECTED TRACK",
                detail = selectedStrip?.let { "TRACK ${it + 1}" } ?: "SELECT IN LOGIC",
                modifier = Modifier.weight(1f),
                remoteValue = selectedStrip?.let { feedback.faderValues[it] },
                remoteMute = selectedStrip?.let { feedback.muteStates[it] },
                remoteSolo = selectedStrip?.let { feedback.soloStates[it] },
                selectedStrip = selectedStrip,
                requiresSelection = true,
                onFader = { value -> selectedStrip?.let { link.mcuFader(it, value) } },
                onMute = { enabled -> selectedStrip?.let { link.mcuButton(0x10 + it, enabled) } },
                onSolo = { enabled -> selectedStrip?.let { link.mcuButton(0x08 + it, enabled) } }
            )
        }
    }

    if (showDialog) {
        HostDialog(
            initial = prefs.getString("host", "") ?: "",
            onSave = { host ->
                prefs.edit().putString("host", host.ifBlank { null }).apply()
                link.setManualHost(host)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun StatusChip(connected: Boolean, text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (connected) Play else Rec))
        Text(text, color = Dim, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun Transport(link: Link, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val buttonModifier = Modifier.weight(1f).height(64.dp)
        PressButton("■  STOP", buttonModifier, activeColor = Warn) { link.mmc(MMC_STOP) }
        PressButton("▶  PLAY", buttonModifier, activeColor = Play) { link.mmc(MMC_PLAY) }
        PressButton("●  RECORD", buttonModifier, activeColor = Rec) { link.mmc(MMC_RECORD) }
    }
}

@Composable
private fun FaderStrip(
    label: String,
    modifier: Modifier,
    detail: String? = null,
    remoteValue: Int? = null,
    remoteMute: Boolean? = null,
    remoteSolo: Boolean? = null,
    selectedStrip: Int? = null,
    requiresSelection: Boolean = false,
    onFader: (Int) -> Unit,
    onMute: (Boolean) -> Unit,
    onSolo: (Boolean) -> Unit
) {
    var value by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var solo by remember { mutableStateOf(false) }
    LaunchedEffect(remoteValue, selectedStrip) {
        value = remoteValue ?: 0
    }
    LaunchedEffect(remoteMute, selectedStrip) {
        if (remoteMute != null) muted = remoteMute
    }
    LaunchedEffect(remoteSolo, selectedStrip) {
        if (remoteSolo != null) solo = remoteSolo
    }

    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Panel).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            label,
            color = TextC,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        if (detail != null) Text(detail, color = Dim, fontSize = 10.sp, maxLines = 1)
        Fader(
            value = value,
            onChange = { next ->
                if (next != value) {
                    value = next
                    onFader(next)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            enabled = !requiresSelection || selectedStrip != null
        )
        Text("$value", color = Dim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PressButton(
                "MUTE",
                Modifier.weight(1f).height(52.dp),
                active = muted,
                activeColor = Warn,
                fontSize = 11.sp,
                enabled = !requiresSelection || selectedStrip != null,
                onDown = {
                    muted = !muted
                    onMute(muted)
                }
            )
            PressButton(
                "SOLO",
                Modifier.weight(1f).height(52.dp),
                active = solo,
                activeColor = Play,
                fontSize = 11.sp,
                enabled = !requiresSelection || selectedStrip != null,
                onDown = {
                    solo = !solo
                    onSolo(solo)
                }
            )
        }
    }
}

@Composable
private fun Fader(value: Int, onChange: (Int) -> Unit, modifier: Modifier, enabled: Boolean = true) {
    val currentOnChange by rememberUpdatedState(onChange)
    var lastDown by remember { mutableLongStateOf(0L) }
    val touchModifier = if (enabled) Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val height = size.height.toFloat()
            fun toValue(y: Float) = ((1f - y / height) * 127f).roundToInt().coerceIn(0, 127)

            if (down.uptimeMillis - lastDown < 280) {
                currentOnChange(0)
            } else {
                currentOnChange(toValue(down.position.y))
            }
            lastDown = down.uptimeMillis

            do {
                val event = awaitPointerEvent()
                event.changes.forEach { change ->
                    if (change.pressed) {
                        currentOnChange(toValue(change.position.y))
                        change.consume()
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    } else Modifier

    Canvas(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF0D1014)).then(touchModifier)
    ) {
        val position = size.height * (1f - value / 127f)
        drawRect(Accent.copy(alpha = 0.32f), size = Size(size.width, size.height))
        drawRect(Accent, topLeft = Offset(0f, position), size = Size(size.width, size.height - position))
        val capHeight = 24.dp.toPx()
        val capTop = (position - capHeight / 2).coerceIn(0f, size.height - capHeight)
        drawRoundRect(
            Color(0xFFF3F5F7),
            topLeft = Offset(5.dp.toPx(), capTop),
            size = Size(size.width - 10.dp.toPx(), capHeight),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
    }
}

@Composable
private fun PressButton(
    label: String,
    modifier: Modifier,
    active: Boolean = false,
    activeColor: Color = Accent,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    enabled: Boolean = true,
    onDown: () -> Unit
) {
    var down by remember { mutableStateOf(false) }
    val view = LocalView.current
    val currentDown by rememberUpdatedState(onDown)
    val lit = enabled && (down || active)
    val touchModifier = if (enabled) Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val pointer = awaitFirstDown()
            pointer.consume()
            down = true
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            currentDown()
            waitForUpOrCancellation()
            down = false
        }
    } else Modifier

    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (!enabled) Color(0xFF20242A) else if (lit) activeColor else Track)
            .then(touchModifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (!enabled) Dim else if (lit) Color(0xFF08131D) else TextC,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun HostDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mac address") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Leave blank to find your Mac automatically. If that fails, enter its IP address, e.g. 192.168.1.20",
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("IP address") }
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
