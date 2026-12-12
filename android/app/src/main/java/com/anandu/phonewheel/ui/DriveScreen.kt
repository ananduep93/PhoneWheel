package com.anandu.phonewheel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Haptics
import com.anandu.phonewheel.LinkStatus
import com.anandu.phonewheel.NetLink
import com.anandu.phonewheel.Protocol.Btn
import com.anandu.phonewheel.SettingsStore
import com.anandu.phonewheel.TiltSteering
import kotlinx.coroutines.delay

private val Gas = Color(0xFF2ECC71)
private val Brake = Color(0xFFE74C3C)

/** The controller itself: pedals on the sides, buttons in the middle, tilt to steer. */
@Composable
fun DriveScreen(
  state: ControllerState,
  net: NetLink,
  tilt: TiltSteering,
  haptics: Haptics,
  settings: SettingsStore,
  onDisconnect: () -> Unit,
) {
  val status by net.status.collectAsStateWithLifecycle()
  val rtt by net.roundTripMs.collectAsStateWithLifecycle()
  val angle by tilt.angle.collectAsStateWithLifecycle()
  var showSettings by remember { mutableStateOf(false) }
  var swap by remember { mutableStateOf(settings.swapPedals) }
  var tiltOn by remember { mutableStateOf(settings.tiltEnabled && tilt.available) }

  // The steering marker reads the shared state 30 times a second, fast enough to look live.
  var steerShown by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    while (true) {
      steerShown = state.steer
      delay(33)
    }
  }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      val brakePedal = @Composable { m: Modifier ->
        Pedal("BRAKE", Brake, { state.brake = it }, haptics, m)
      }
      val gasPedal = @Composable { m: Modifier ->
        Pedal("GAS", Gas, { state.throttle = it }, haptics, m)
      }

      if (swap) gasPedal(Modifier.weight(0.2f)) else brakePedal(Modifier.weight(0.2f))

      Column(Modifier.weight(0.6f).fillMaxHeight()) {
        // Status row
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          val ok = (status as? LinkStatus.Driving)?.signalOk == true
          Box(Modifier.size(10.dp).background(if (ok) Gas else Brake, CircleShape))
          Spacer(Modifier.width(6.dp))
          val name = (status as? LinkStatus.Driving)?.laptopName ?: "Laptop"
          Text(
            if (ok) "$name · ${if (rtt >= 0) "$rtt ms" else "…"}" else "No reply from $name",
            color = Color(0xFFB8C0CC), fontSize = 12.sp, modifier = Modifier.weight(1f),
          )
          TextButton(onClick = { tilt.recenter(); haptics.tick() }) { Text("Recenter") }
          TextButton(onClick = { showSettings = true }) { Text("Settings") }
          TextButton(onClick = onDisconnect) { Text("Leave", color = Brake) }
        }
        SteerBar(
          steer = steerShown,
          angleDeg = angle,
          sliderMode = !tiltOn,
          state = state,
          modifier = Modifier.fillMaxWidth().height(if (tiltOn) 26.dp else 54.dp),
        )
        Spacer(Modifier.height(6.dp))

        Row(Modifier.fillMaxWidth().weight(1f)) {
          // D-pad and menu buttons
          Column(Modifier.weight(0.42f).fillMaxHeight()) {
            Row(Modifier.weight(1f)) {
              Spacer(Modifier.weight(1f))
              HoldButton("▲", "D-pad", Btn.UP, state, haptics, Modifier.weight(1f).fillMaxHeight())
              Spacer(Modifier.weight(1f))
            }
            Row(Modifier.weight(1f)) {
              HoldButton("◀", "D-pad", Btn.LEFT, state, haptics, Modifier.weight(1f).fillMaxHeight())
              Spacer(Modifier.weight(1f))
              HoldButton("▶", "D-pad", Btn.RIGHT, state, haptics, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f)) {
              Spacer(Modifier.weight(1f))
              HoldButton("▼", "D-pad", Btn.DOWN, state, haptics, Modifier.weight(1f).fillMaxHeight())
              Spacer(Modifier.weight(1f))
            }
            Row(Modifier.weight(0.8f)) {
              HoldButton("Map", "View", Btn.BACK, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton("Pause", "Menu", Btn.START, state, haptics, Modifier.weight(1f).fillMaxHeight())
            }
          }
          Spacer(Modifier.width(8.dp))
          // Driving buttons
          Column(Modifier.weight(0.58f).fillMaxHeight()) {
            Row(Modifier.weight(1f)) {
              HoldButton("Gear −", "X", Btn.X, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton("Gear +", "B", Btn.B, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton("Rewind", "Y", Btn.Y, state, haptics, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f)) {
              HoldButton("Camera", "RB", Btn.RB, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton("Clutch", "LB", Btn.LB, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton("Horn", "L-stick", Btn.LS, state, haptics, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1.3f)) {
              HoldButton("Look back", "R-stick", Btn.RS, state, haptics, Modifier.weight(1f).fillMaxHeight())
              HoldButton(
                "HANDBRAKE", "A", Btn.A, state, haptics,
                Modifier.weight(2f).fillMaxHeight(), accent = Color(0xFFFFC93C), bigText = true,
              )
            }
          }
        }
      }

      if (swap) brakePedal(Modifier.weight(0.2f)) else gasPedal(Modifier.weight(0.2f))
    }
  }

  if (showSettings) {
    SettingsDialog(
      settings = settings,
      tiltAvailable = tilt.available,
      onDismiss = {
        showSettings = false
        swap = settings.swapPedals
        tiltOn = settings.tiltEnabled && tilt.available
        if (!tiltOn) state.steer = 0f
      },
    )
  }
}

@Composable
private fun SettingsDialog(settings: SettingsStore, tiltAvailable: Boolean, onDismiss: () -> Unit) {
  var maxTilt by remember { mutableFloatStateOf(settings.maxTiltDeg) }
  var dead by remember { mutableFloatStateOf(settings.deadZoneDeg) }
  var invert by remember { mutableStateOf(settings.invertSteering) }
  var tiltOn by remember { mutableStateOf(settings.tiltEnabled) }
  var vib by remember { mutableStateOf(settings.vibration) }
  var swap by remember { mutableStateOf(settings.swapPedals) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { OutlinedButton(onClick = onDismiss) { Text("Done") } },
    title = { Text("Settings") },
    text = {
      Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Full lock at ${maxTilt.toInt()}° of tilt (smaller = more sensitive)", fontSize = 13.sp)
        Slider(value = maxTilt, onValueChange = { maxTilt = it; settings.maxTiltDeg = it }, valueRange = 10f..80f)
        Text("Dead zone ${"%.1f".format(dead)}° (stops small wobbles)", fontSize = 13.sp)
        Slider(value = dead, onValueChange = { dead = it; settings.deadZoneDeg = it }, valueRange = 0f..8f)
        SettingRow("Steer by tilting the phone", tiltOn && tiltAvailable) {
          tiltOn = it; settings.tiltEnabled = it
        }
        if (!tiltAvailable) Text("This phone has no tilt sensor, so you steer with the slider.", fontSize = 12.sp, color = Brake)
        SettingRow("Reverse steering direction", invert) { invert = it; settings.invertSteering = it }
        SettingRow("Vibrate on press", vib) { vib = it; settings.vibration = it }
        SettingRow("Gas on the left, brake on the right", swap) { swap = it; settings.swapPedals = it }
      }
    },
  )
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f), fontWeight = FontWeight.Normal)
    Switch(checked = checked, onCheckedChange = onChange)
  }
}
