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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.drawBehind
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

private val Bg = Color(0xFF0B0B0B)
private val Panel = Color(0xFF171717)
private val Track = Color(0xFF242424)
private val TextC = Color(0xFFF4F4F4)
private val Dim = Color(0xFF929292)
private val Accent = Color(0xFFE63232)
private val Rec = Color(0xFFE63232)
private val Play = Color(0xFFE8E8E8)
private val Warn = Color(0xFFE63232)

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
    var assignmentMode by remember { mutableIntStateOf(0x28) }
    val selectedStrip = feedback.selectedStrip

    Column(
        Modifier.fillMaxSize().background(Bg).drawBehind {
            val spacing = 18.dp.toPx()
            val radius = 0.8.dp.toPx()
            var y = spacing / 2
            while (y < size.height) {
                var x = spacing / 2
                while (x < size.width) {
                    drawCircle(Color(0xFF1B1B1B), radius, Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }.systemBarsPadding().padding(if (landscape) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (landscape) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(connected, status, Modifier.width(150.dp)) { showDialog = true }
                Transport(link, Modifier.weight(1f))
            }
        } else {
            StatusChip(connected, status, Modifier.fillMaxWidth()) { showDialog = true }
            Transport(link, Modifier.fillMaxWidth())
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssignmentModes(link, feedback.assignmentMode ?: assignmentMode) { assignmentMode = it }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ControlButton("BANK −", 0x2E, link, Modifier.weight(1f))
            ControlButton("BANK +", 0x2F, link, Modifier.weight(1f))
            ControlButton("CH −", 0x30, link, Modifier.weight(1f))
            ControlButton("CH +", 0x31, link, Modifier.weight(1f))
        }

        Row(
            Modifier.weight(1f).fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaderStrip(
                label = "MASTER",
                modifier = Modifier.width(108.dp).fillMaxSize(),
                remoteValue = feedback.faderValues[8],
                onFader = { link.mcuFader(8, it) }
            )
            repeat(8) { strip ->
                FaderStrip(
                    label = "TRACK ${strip + 1}",
                    modifier = Modifier.width(112.dp).fillMaxSize(),
                    remoteValue = feedback.faderValues[strip],
                    selected = selectedStrip == strip,
                    muted = feedback.muteStates[strip],
                    solo = feedback.soloStates[strip],
                    recordArmed = feedback.recordArmStates[strip],
                    onSelect = { link.mcuButton(0x18 + strip) },
                    onMute = { link.mcuButton(0x10 + strip) },
                    onSolo = { link.mcuButton(0x08 + strip) },
                    onRecordArm = { link.mcuButton(strip) },
                    onFader = { link.mcuFader(strip, it) }
                )
            }
        }

        if (selectedStrip != null) {
            EncoderControls(
                link = link,
                strip = selectedStrip,
                assignmentMode = feedback.assignmentMode ?: assignmentMode
            )
        } else {
            Text(
                "Select a track in Logic or tap a track strip to control its encoder.",
                color = Dim,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AutomationControls(link, feedback.automationMode)
            ControlButton("MARKER", 0x54, link, Modifier.width(96.dp))
            ControlButton("DROP", 0x57, link, Modifier.width(80.dp))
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
        modifier.clip(RoundedCornerShape(9.dp)).background(Panel)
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
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "◀◀" to 0x5B,
            "STOP" to 0x5D,
            "PLAY" to 0x5E,
            "REC" to 0x5F,
            "▶▶" to 0x5C,
            "CYCLE" to 0x56
        ).forEach { (label, note) ->
            ControlButton(label, note, link, Modifier.width(82.dp).height(54.dp), when (note) {
                0x5D -> Warn
                0x5E -> Play
                0x5F -> Rec
                else -> Accent
            })
        }
    }
}

@Composable
private fun AssignmentModes(link: Link, activeMode: Int, onMode: (Int) -> Unit) {
    listOf(
        "TRACK" to 0x28,
        "SEND" to 0x29,
        "PAN" to 0x2A,
        "PLUGIN" to 0x2B,
        "EQ" to 0x2C,
        "INSTR" to 0x2D,
        "FLIP" to 0x32
    ).forEach { (label, note) ->
        ControlButton(
            label,
            note,
            link,
            Modifier.width(86.dp).height(42.dp),
            active = activeMode == note,
            onClick = { if (note != 0x32) onMode(note) }
        )
    }
}

@Composable
private fun AutomationControls(link: Link, activeMode: Int?) {
    listOf(
        "READ" to 0x4A,
        "WRITE" to 0x4B,
        "TRIM" to 0x4C,
        "TOUCH" to 0x4D,
        "LATCH" to 0x4E
    ).forEach { (label, note) ->
        ControlButton(
            label,
            note,
            link,
            Modifier.width(82.dp).height(42.dp),
            active = activeMode == note
        )
    }
}

@Composable
private fun EncoderControls(link: Link, strip: Int, assignmentMode: Int) {
    val label = when (assignmentMode) {
        0x29 -> "SEND"
        0x2A -> "PAN"
        0x2B -> "PLUGIN"
        0x2C -> "EQ"
        0x2D -> "INSTRUMENT"
        else -> "TRACK"
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("$label ENCODER", color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        ControlButton("−", null, link, Modifier.width(64.dp).height(48.dp)) {
            link.mcuVpot(strip, -1)
        }
        ControlButton("PRESS", 0x20 + strip, link, Modifier.width(84.dp).height(48.dp))
        ControlButton("+", null, link, Modifier.width(64.dp).height(48.dp)) {
            link.mcuVpot(strip, 1)
        }
    }
}

@Composable
private fun ControlButton(
    label: String,
    note: Int?,
    link: Link,
    modifier: Modifier,
    activeColor: Color = Accent,
    active: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    PressButton(label, modifier, active = active, activeColor = activeColor) {
        if (note != null) link.mcuButton(note) else onClick?.invoke()
        if (note != null) onClick?.invoke()
    }
}

@Composable
private fun FaderStrip(
    label: String,
    modifier: Modifier,
    remoteValue: Int? = null,
    selected: Boolean = false,
    muted: Boolean = false,
    solo: Boolean = false,
    recordArmed: Boolean = false,
    onSelect: (() -> Unit)? = null,
    onMute: (() -> Unit)? = null,
    onSolo: (() -> Unit)? = null,
    onRecordArm: (() -> Unit)? = null,
    onFader: (Int) -> Unit
) {
    var value by remember { mutableIntStateOf(0) }
    LaunchedEffect(remoteValue) {
        if (remoteValue != null) value = remoteValue
    }

    Column(
        modifier.clip(RoundedCornerShape(9.dp)).background(Panel).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onSelect == null) {
            Text(label, color = TextC, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        } else {
            PressButton(
                label,
                Modifier.fillMaxWidth().height(40.dp),
                active = selected,
                fontSize = 12.sp,
                onDown = { onSelect() }
            )
        }
        Fader(
            value = value,
            onChange = { next ->
                if (next != value) {
                    value = next
                    onFader(next)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Text("$value", color = Dim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (onSelect != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StripButton("M", muted, Warn, onMute, Modifier.weight(1f))
                StripButton("S", solo, Play, onSolo, Modifier.weight(1f))
                StripButton("R", recordArmed, Rec, onRecordArm, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StripButton(label: String, active: Boolean, color: Color, onClick: (() -> Unit)?, modifier: Modifier) {
    PressButton(
        label,
        modifier.height(44.dp),
        active = active,
        activeColor = color,
        fontSize = 14.sp,
        enabled = onClick != null,
        onDown = { onClick?.invoke() }
    )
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
        modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xFF101010)).then(touchModifier)
    ) {
        val position = size.height * (1f - value / 127f)
        drawRect(Accent.copy(alpha = 0.32f), size = Size(size.width, size.height))
        var tickY = 8.dp.toPx()
        val tickSpacing = 12.dp.toPx()
        while (tickY < size.height) {
            drawCircle(
                Color(0xFF5A5A5A),
                radius = 1.1.dp.toPx(),
                center = Offset(size.width / 2, tickY)
            )
            tickY += tickSpacing
        }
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
        modifier.clip(RoundedCornerShape(6.dp))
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
