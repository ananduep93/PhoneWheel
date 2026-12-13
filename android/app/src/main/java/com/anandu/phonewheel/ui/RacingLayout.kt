package com.anandu.phonewheel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.anandu.phonewheel.ControlLayout
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Haptics
import com.anandu.phonewheel.Protocol.Btn
import com.anandu.phonewheel.SettingsStore
import kotlinx.coroutines.delay

/**
 * The racing layouts. Steering goes to the left stick, gas to the right trigger and brake to the
 * left trigger, which is Forza's default. The middle has Forza Horizon's usual buttons.
 */
@Composable
fun RacingLayout(
  layout: ControlLayout,
  state: ControllerState,
  haptics: Haptics,
  settings: SettingsStore,
  tiltAngle: Float,
  modifier: Modifier = Modifier,
) {
  val analog = settings.analogPedals
  val swap = settings.swapPedals

  // The steering marker reads the shared state 30 times a second, fast enough to look live.
  var steerShown by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    while (true) {
      steerShown = state.lx
      delay(33)
    }
  }

  val brake = @Composable { m: Modifier -> PedalControl("BRAKE", Brake, analog, { state.lt = it }, haptics, m) }
  val gas = @Composable { m: Modifier -> PedalControl("GAS", Gas, analog, { state.rt = it }, haptics, m) }

  Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    when (layout) {
      ControlLayout.TILT, ControlLayout.SLIDER -> {
        // Both thumbs on the pedals at the edges; steer by tilting or with the bar on top.
        val slider = layout == ControlLayout.SLIDER
        (if (swap) gas else brake)(Modifier.weight(0.22f).fillMaxHeight())
        Column(Modifier.weight(0.56f).fillMaxHeight()) {
          SteerBar(
            steer = steerShown,
            caption = if (slider) "Slide to steer" else "Tilt ${tiltAngle.toInt()}°",
            slider = slider,
            state = state,
            modifier = Modifier.fillMaxWidth().height(if (slider) 64.dp else 24.dp),
          )
          Spacer(Modifier.height(4.dp))
          RacingButtons(state, haptics, Modifier.weight(1f).fillMaxWidth())
        }
        (if (swap) brake else gas)(Modifier.weight(0.22f).fillMaxHeight())
      }

      ControlLayout.WHEEL, ControlLayout.ARROWS -> {
        // Left thumb steers, right thumb works the pedals, like mobile racing games.
        if (layout == ControlLayout.WHEEL) {
          SteeringWheel(state, settings, haptics, Modifier.weight(0.34f).fillMaxHeight())
        } else {
          ArrowSteering(state, settings, haptics, Modifier.weight(0.32f).fillMaxHeight())
        }
        Column(Modifier.weight(0.36f).fillMaxHeight()) {
          SteerBar(steerShown, "", slider = false, state = state, modifier = Modifier.fillMaxWidth().height(14.dp))
          Spacer(Modifier.height(4.dp))
          RacingButtons(state, haptics, Modifier.weight(1f).fillMaxWidth())
        }
        Row(Modifier.weight(0.32f).fillMaxHeight()) {
          (if (swap) gas else brake)(Modifier.weight(1f).fillMaxHeight())
          (if (swap) brake else gas)(Modifier.weight(1f).fillMaxHeight())
        }
      }

      ControlLayout.GAMEPAD -> Unit
    }
  }
}

/** Forza Horizon's buttons on a normal controller. */
@Composable
fun RacingButtons(state: ControllerState, haptics: Haptics, modifier: Modifier = Modifier) {
  Column(modifier) {
    Row(Modifier.weight(1f)) {
      HoldButton("Gear −", "X", Btn.X, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Gear +", "B", Btn.B, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Rewind", "Y", Btn.Y, state, haptics, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.weight(1f)) {
      HoldButton("Camera", "RB", Btn.RB, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Clutch", "LB", Btn.LB, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Horn", "L3", Btn.LS, state, haptics, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.weight(0.85f)) {
      HoldButton("Look back", "R3", Btn.RS, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Map", "View", Btn.BACK, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("Pause", "Menu", Btn.START, state, haptics, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.weight(0.75f)) {
      HoldButton("▲", "", Btn.UP, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("▼", "", Btn.DOWN, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("◀", "", Btn.LEFT, state, haptics, Modifier.weight(1f).fillMaxHeight())
      HoldButton("▶", "", Btn.RIGHT, state, haptics, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.weight(1.2f)) {
      HoldButton(
        "HANDBRAKE", "A", Btn.A, state, haptics,
        Modifier.weight(1f).fillMaxHeight(), accent = Color(0xFFFFC93C), bigText = true,
      )
    }
  }
}
