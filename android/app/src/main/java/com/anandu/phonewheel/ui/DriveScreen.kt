package com.anandu.phonewheel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anandu.phonewheel.ButtonLayoutStore
import com.anandu.phonewheel.ControlLayout
import com.anandu.phonewheel.DefaultLayouts
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.LinkStatus
import com.anandu.phonewheel.NetLink
import com.anandu.phonewheel.Protocol.GameKind
import com.anandu.phonewheel.SettingsStore
import com.anandu.phonewheel.TiltSteering
import kotlinx.coroutines.delay

/**
 * The controller screen: a slim top bar, then the layout you picked (or the one auto-switch
 * picked for the game on the laptop).
 */
@Composable
fun DriveScreen(
  state: ControllerState,
  net: NetLink,
  tilt: TiltSteering,
  settings: SettingsStore,
  layout: ControlLayout,
  onLayoutChange: (ControlLayout) -> Unit,
  onDisconnect: () -> Unit,
) {
  val status by net.status.collectAsStateWithLifecycle()
  val rtt by net.roundTripMs.collectAsStateWithLifecycle()
  val angle by tilt.angle.collectAsStateWithLifecycle()
  val game by net.game.collectAsStateWithLifecycle()
  var showSettings by remember { mutableStateOf(false) }
  var showPicker by remember { mutableStateOf(false) }
  var autoSwitch by remember { mutableStateOf(settings.autoSwitch) }
  // Bumped when settings change, so the layout redraws with the new choices.
  var settingsVersion by remember { mutableIntStateOf(0) }
  var note by remember { mutableStateOf<String?>(null) }
  // The kind of game auto-switch last acted on. It only acts again when the game changes,
  // so a layout you pick yourself stays until then.
  var autoKind by remember { mutableIntStateOf(GameKind.NONE) }
  // The button editor, and this layout's controls as you arranged them.
  val context = LocalContext.current
  val buttonStore = remember { ButtonLayoutStore(context) }
  var editing by remember { mutableStateOf(false) }
  var elements by remember(layout) { mutableStateOf(buttonStore.load(layout)) }

  LaunchedEffect(game.kind, game.name, autoSwitch, editing) {
    if (editing) return@LaunchedEffect // never switch layouts under the editor
    if (!autoSwitch || game.kind == GameKind.NONE || game.kind == autoKind) return@LaunchedEffect
    delay(700) // wait until the game has really stayed in front (alt-tab flicker)
    autoKind = game.kind
    val target = if (game.kind == GameKind.RACING) settings.racingLayout else ControlLayout.GAMEPAD
    val effective = if (target == ControlLayout.TILT && !tilt.available) ControlLayout.WHEEL else target
    val name = game.name.ifBlank { "Game" }
    if (effective != layout) {
      onLayoutChange(effective)
      note = "$name: switched to ${effective.title}"
    } else {
      note = "$name: ${effective.title} layout"
    }
  }
  LaunchedEffect(note) {
    if (note != null) {
      delay(2500)
      note = null
    }
  }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Box(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        // Top bar
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(40.dp)) {
          val ok = (status as? LinkStatus.Driving)?.signalOk == true
          Box(Modifier.size(10.dp).background(if (ok) Gas else Brake, CircleShape))
          Spacer(Modifier.width(6.dp))
          val laptop = (status as? LinkStatus.Driving)?.laptopName ?: "Laptop"
          Text(
            if (ok) "$laptop · ${if (rtt >= 0) "$rtt ms" else "…"}" else "No reply from $laptop",
            color = SoftText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (game.kind != GameKind.NONE) {
            Text(
              (if (autoSwitch) "AUTO · " else "") + game.name.ifBlank { "Game" },
              color = ButtonDown, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .padding(horizontal = 6.dp)
                .background(Color(0xFF2A1A10), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          TextButton(onClick = { showPicker = true }) {
            Text("▦ ${layout.title}", fontWeight = FontWeight.Bold)
          }
          if (layout == ControlLayout.TILT) {
            TextButton(onClick = { tilt.recenter() }) { Text("Recenter") }
          }
          TextButton(onClick = {
            // Let go of everything and stop tilt steering while you edit.
            tilt.active = false
            state.releaseAll()
            editing = true
          }) { Text("✎ Edit buttons") }
          TextButton(onClick = { showSettings = true }) { Text("Settings") }
          TextButton(onClick = onDisconnect) { Text("Leave", color = Brake) }
        }

        key(layout, settingsVersion) {
          CustomLayoutView(layout, elements, state, settings, angle, Modifier.weight(1f).fillMaxWidth())
        }
      }

      AnimatedVisibility(
        visible = note != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 46.dp),
      ) {
        Text(
          note ?: "",
          color = Color.Black,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          modifier = Modifier.background(ButtonDown, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }

      if (editing) {
        fun closeEditor() {
          editing = false
          tilt.active = layout == ControlLayout.TILT
        }
        ButtonEditor(
          layout = layout,
          initial = elements,
          settings = settings,
          onSave = { list ->
            if (list == DefaultLayouts.of(layout)) buttonStore.reset(layout) else buttonStore.save(layout, list)
            elements = list
            note = "${layout.title} layout saved"
            closeEditor()
          },
          onCancel = { closeEditor() },
        )
      }

      if (showPicker) {
        LayoutPicker(
          current = layout,
          autoSwitch = autoSwitch,
          game = game,
          settings = settings,
          tiltAvailable = tilt.available,
          onPick = { picked ->
            if (picked.racing) settings.racingLayout = picked
            // A layout you pick yourself stays until the game on the laptop changes.
            autoKind = game.kind
            if (picked != layout) onLayoutChange(picked)
          },
          onAutoSwitch = {
            autoSwitch = it
            settings.autoSwitch = it
            autoKind = GameKind.NONE // applies to the game in front straight away
          },
          onClose = {
            showPicker = false
            settingsVersion++
          },
        )
      }
    }
  }

  if (showSettings) {
    SettingsDialog(
      settings = settings,
      tiltAvailable = tilt.available,
      controllerFirst = !layout.racing,
      onDismiss = {
        showSettings = false
        settingsVersion++
      },
    )
  }
}

@Composable
private fun SettingsDialog(
  settings: SettingsStore,
  tiltAvailable: Boolean,
  controllerFirst: Boolean,
  onDismiss: () -> Unit,
) {
  var sens by remember { mutableFloatStateOf(settings.tiltSensitivity) }
  var curve by remember { mutableFloatStateOf(settings.tiltCurve) }
  var dead by remember { mutableFloatStateOf(settings.deadZoneDeg) }
  var smooth by remember { mutableFloatStateOf(settings.tiltSmoothing) }
  var invert by remember { mutableStateOf(settings.invertSteering) }
  var wheelLock by remember { mutableFloatStateOf(settings.wheelLockDeg) }
  var ramp by remember { mutableFloatStateOf(settings.arrowRampSec) }
  var analog by remember { mutableStateOf(settings.analogPedals) }
  var swap by remember { mutableStateOf(settings.swapPedals) }
  var stickDead by remember { mutableFloatStateOf(settings.stickDeadZone) }
  var floating by remember { mutableStateOf(settings.floatingSticks) }
  var lSens by remember { mutableFloatStateOf(settings.leftStickSensitivity) }
  var rSens by remember { mutableFloatStateOf(settings.rightStickSensitivity) }
  var lCurve by remember { mutableFloatStateOf(settings.leftStickCurve) }
  var rCurve by remember { mutableFloatStateOf(settings.rightStickCurve) }

  val controllerSection: @Composable () -> Unit = {
    Section("Controller")
    SettingRow("Sticks start where your thumb lands", floating) { floating = it; settings.floatingSticks = it }
    Label("Right stick sensitivity ${rSens.toInt()} of 10 (full push at ${"%.1f".format(SettingsStore.stickTravelCm(rSens.toInt().toFloat()))} cm of thumb move)")
    Slider(value = rSens, onValueChange = { rSens = it; settings.rightStickSensitivity = it.toInt().toFloat() }, valueRange = 1f..10f, steps = 8)
    Label("Right stick gentle middle: ${"%.1f".format(rCurve)} (1 = even, higher = finer small moves)")
    Slider(value = rCurve, onValueChange = { rCurve = it; settings.rightStickCurve = it }, valueRange = 1f..3f)
    Label("Left stick sensitivity ${lSens.toInt()} of 10 (full push at ${"%.1f".format(SettingsStore.stickTravelCm(lSens.toInt().toFloat()))} cm of thumb move)")
    Slider(value = lSens, onValueChange = { lSens = it; settings.leftStickSensitivity = it.toInt().toFloat() }, valueRange = 1f..10f, steps = 8)
    Label("Left stick gentle middle: ${"%.1f".format(lCurve)} (1 = even, higher = finer small moves)")
    Slider(value = lCurve, onValueChange = { lCurve = it; settings.leftStickCurve = it }, valueRange = 1f..3f)
    Label("Stick dead zone ${(stickDead * 100).toInt()}%")
    Slider(value = stickDead, onValueChange = { stickDead = it; settings.stickDeadZone = it }, valueRange = 0f..0.3f)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { OutlinedButton(onClick = onDismiss) { Text("Done") } },
    title = { Text("Settings") },
    text = {
      Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        // On the Controller layout the stick settings come first, since they are what you came for.
        if (controllerFirst) controllerSection()
        Section("Tilt steering")
        if (!tiltAvailable) Text("This phone has no tilt sensor.", fontSize = 12.sp, color = Brake)
        Label("Tilt sensitivity ${sens.toInt()} of 10 (full steering at ${(100f - sens.toInt() * 8f).toInt()}° of tilt)")
        Slider(value = sens, onValueChange = { sens = it; settings.tiltSensitivity = it.toInt().toFloat() }, valueRange = 1f..10f, steps = 8)
        Label("Gentle middle: ${"%.1f".format(curve)} (1 = even, higher = calmer near straight)")
        Slider(value = curve, onValueChange = { curve = it; settings.tiltCurve = it }, valueRange = 1f..2.5f)
        Label("Dead zone ${"%.1f".format(dead)}° (stops small wobbles)")
        Slider(value = dead, onValueChange = { dead = it; settings.deadZoneDeg = it }, valueRange = 0f..8f)
        Label("Smoothing ${(smooth * 100).toInt()}% (higher = steadier, a little slower)")
        Slider(value = smooth, onValueChange = { smooth = it; settings.tiltSmoothing = it }, valueRange = 0f..0.9f)
        SettingRow("Reverse steering direction", invert) { invert = it; settings.invertSteering = it }

        Section("Wheel and arrows")
        Label("Wheel: turn ${wheelLock.toInt()}° for full steering")
        Slider(value = wheelLock, onValueChange = { wheelLock = it; settings.wheelLockDeg = it }, valueRange = 60f..270f)
        Label("Arrows: ${"%.2f".format(ramp)} s to full steering (0 = instant)")
        Slider(value = ramp, onValueChange = { ramp = it; settings.arrowRampSec = it }, valueRange = 0f..1f)

        Section("Gas and brake")
        SettingRow("Slide pedals (press harder by sliding up) instead of buttons", analog) {
          analog = it; settings.analogPedals = it
        }
        SettingRow("Gas on the left, brake on the right", swap) { swap = it; settings.swapPedals = it }

        if (!controllerFirst) controllerSection()
      }
    },
  )
}

@Composable
private fun Section(title: String) {
  Spacer(Modifier.height(10.dp))
  Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ButtonDown)
}

@Composable
private fun Label(text: String) {
  Text(text, fontSize = 13.sp)
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onChange)
  }
}
