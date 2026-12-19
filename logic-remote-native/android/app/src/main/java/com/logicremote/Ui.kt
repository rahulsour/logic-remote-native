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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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

// ---- MIDI map (channel 1). Bind these in Logic with Learn Assignment (Cmd+L). ----
const val CC_FADER = 20   // faders 1-8 -> CC 20..27
const val CC_MUTE = 40    // mute 1-8   -> CC 40..47
const val CC_SOLO = 50    // solo 1-8   -> CC 50..57

const val MMC_STOP = 0x01
const val MMC_PLAY = 0x02
const val MMC_FFWD = 0x04
const val MMC_REWIND = 0x05
const val MMC_RECORD = 0x06

private val Bg = Color(0xFF111418)
private val Panel = Color(0xFF1A1F26)
private val TextC = Color(0xFFE8ECF1)
private val Dim = Color(0xFF8A94A3)
private val Accent = Color(0xFF4DA3FF)
private val Rec = Color(0xFFFF4D5E)
private val Play = Color(0xFF3DDC84)
private val Warn = Color(0xFFFFB84D)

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
    var showDialog by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .systemBarsPadding()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (landscape) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusChip(connected, status, Modifier.width(190.dp)) { showDialog = true }
                Transport(link, Modifier.weight(1f))
            }
        } else {
            StatusChip(connected, status, Modifier.fillMaxWidth()) { showDialog = true }
            Transport(link, Modifier.fillMaxWidth())
        }

        Extras(link)

        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(8) { i -> Strip(i, link, Modifier.weight(1f)) }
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
fun StatusChip(connected: Boolean, text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (connected) Play else Rec)
        )
        Text(text, color = Dim, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun Transport(link: Link, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val h = Modifier
            .weight(1f)
            .height(56.dp)
        PressButton("◀◀", h) { link.mmc(MMC_REWIND) }
        PressButton("■ Stop", h, activeColor = Warn) { link.mmc(MMC_STOP) }
        PressButton("▶ Play", h, activeColor = Play) { link.mmc(MMC_PLAY) }
        PressButton("● Rec", h, activeColor = Rec) { link.mmc(MMC_RECORD) }
        PressButton("▶▶", h) { link.mmc(MMC_FFWD) }
    }
}

@Composable
fun Extras(link: Link) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val h = Modifier
            .weight(1f)
            .height(44.dp)
        ExtraButton("Cycle", 80, toggle = true, link = link, modifier = h)
        ExtraButton("Metro", 81, toggle = true, link = link, modifier = h)
        ExtraButton("Undo", 82, toggle = false, link = link, modifier = h)
        ExtraButton("Redo", 83, toggle = false, link = link, modifier = h)
        ExtraButton("◀ Mkr", 84, toggle = false, link = link, modifier = h)
        ExtraButton("Mkr ▶", 85, toggle = false, link = link, modifier = h)
    }
}

@Composable
fun ExtraButton(label: String, cc: Int, toggle: Boolean, link: Link, modifier: Modifier) {
    var on by remember { mutableStateOf(false) }
    if (toggle) {
        PressButton(label, modifier, active = on, fontSize = 12.sp, onDown = {
            on = !on
            link.cc(cc, if (on) 127 else 0)
        })
    } else {
        PressButton(label, modifier, fontSize = 12.sp, onDown = { link.cc(cc, 127) }, onUp = { link.cc(cc, 0) })
    }
}

@Composable
fun Strip(index: Int, link: Link, modifier: Modifier) {
    var value by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var solo by remember { mutableStateOf(false) }

    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Panel)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("CH ${index + 1}", color = Dim, fontSize = 10.sp)
        Fader(
            value = value,
            onChange = { nv ->
                if (nv != value) {
                    value = nv
                    link.cc(CC_FADER + index, nv)
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
        Text("$value", color = TextC, fontSize = 11.sp)
        PressButton(
            "M", Modifier.fillMaxWidth().height(34.dp),
            active = muted, activeColor = Warn, fontSize = 12.sp,
            onDown = {
                muted = !muted
                link.cc(CC_MUTE + index, if (muted) 127 else 0)
            }
        )
        PressButton(
            "S", Modifier.fillMaxWidth().height(34.dp),
            active = solo, activeColor = Play, fontSize = 12.sp,
            onDown = {
                solo = !solo
                link.cc(CC_SOLO + index, if (solo) 127 else 0)
            }
        )
    }
}

/** Vertical fader, 0..127. Touch anywhere to jump, drag to move, double-tap to reset to 0. */
@Composable
fun Fader(value: Int, onChange: (Int) -> Unit, modifier: Modifier) {
    val currentOnChange by rememberUpdatedState(onChange)
    var lastDown by remember { mutableLongStateOf(0L) }

    Canvas(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E1217))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val h = size.height.toFloat()
                    fun toValue(y: Float): Int = ((1f - y / h) * 127f).roundToInt().coerceIn(0, 127)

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
            }
    ) {
        val y = size.height * (1f - value / 127f)
        drawRect(Accent, topLeft = Offset(0f, y), size = Size(size.width, size.height - y))
        val capH = 14.dp.toPx()
        val capTop = (y - capH / 2).coerceIn(0f, size.height - capH)
        drawRoundRect(
            Color(0xFFE8ECF1),
            topLeft = Offset(4.dp.toPx(), capTop),
            size = Size(size.width - 8.dp.toPx(), capH),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
    }
}

@Composable
fun PressButton(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeColor: Color = Accent,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    onUp: () -> Unit = {},
    onDown: () -> Unit
) {
    var down by remember { mutableStateOf(false) }
    val view = LocalView.current
    val currentDown by rememberUpdatedState(onDown)
    val currentUp by rememberUpdatedState(onUp)
    val lit = down || active

    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (lit) activeColor else Panel)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    d.consume()
                    down = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    currentDown()
                    waitForUpOrCancellation()
                    down = false
                    currentUp()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (lit) Color(0xFF06121F) else TextC,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
fun HostDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mac address") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Leave blank to find your Mac automatically. If that fails, enter its IP address, e.g. 192.168.1.20", fontSize = 13.sp)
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
