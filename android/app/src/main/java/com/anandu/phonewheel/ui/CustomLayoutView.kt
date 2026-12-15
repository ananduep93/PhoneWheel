package com.anandu.phonewheel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControlLayout
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Element
import com.anandu.phonewheel.ElementKind
import com.anandu.phonewheel.SettingsStore
import kotlinx.coroutines.delay

/**
 * Draws a layout from its list of controls, each at its saved place and size. Used both for
 * playing and, with a throwaway [ControllerState], as the picture inside the button editor.
 */
@Composable
fun CustomLayoutView(
  layout: ControlLayout,
  elements: List<Element>,
  state: ControllerState,
  settings: SettingsStore,
  tiltAngle: Float,
  modifier: Modifier = Modifier,
  showHidden: Boolean = false,
  overlay: @Composable (Element) -> Unit = {},
) {
  // The steering marker reads the shared state 30 times a second, fast enough to look live.
  var steerShown by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    while (true) {
      steerShown = state.lx
      delay(33)
    }
  }
  val placed = remember(elements, settings.swapPedals) { withPedalSwap(elements, settings.swapPedals) }

  BoxWithConstraints(modifier.fillMaxSize()) {
    for (el in placed) {
      if (!el.visible && !showHidden) continue
      key(el.id) {
        Box(
          Modifier
            .offset(x = maxWidth * el.x, y = maxHeight * el.y)
            .size(width = maxWidth * el.w, height = maxHeight * el.h),
        ) {
          ElementControl(
            el, layout, state, settings, steerShown, tiltAngle,
            Modifier.fillMaxSize().alpha(if (el.visible) 1f else 0.3f),
          )
          overlay(el)
        }
      }
    }
  }
}

/** "Gas on the left" in Settings swaps where the gas and brake pedals sit. */
private fun withPedalSwap(elements: List<Element>, swap: Boolean): List<Element> {
  if (!swap) return elements
  val gas = elements.firstOrNull { it.id == "gas" } ?: return elements
  val brake = elements.firstOrNull { it.id == "brake" } ?: return elements
  return elements.map {
    when (it.id) {
      "gas" -> it.copy(x = brake.x, y = brake.y, w = brake.w, h = brake.h)
      "brake" -> it.copy(x = gas.x, y = gas.y, w = gas.w, h = gas.h)
      else -> it
    }
  }
}

/** One control, sending whatever Xbox input it is mapped to. */
@Composable
fun ElementControl(
  el: Element,
  layout: ControlLayout,
  state: ControllerState,
  settings: SettingsStore,
  steerShown: Float,
  tiltAngle: Float,
  modifier: Modifier = Modifier,
) {
  // Never leave anything held when a control leaves the screen (layout change, editing).
  DisposableEffect(el.source, el.input) { onDispose { state.releaseSource(el.source) } }
  val accent = if (el.color != 0L) Color(el.color) else ButtonDown
  val input = el.xInput
  val press: (Float) -> Unit = { v ->
    if (input != null) {
      if (input.trigger != 0) state.setTriggerFrom(el.source, input.trigger == 1, v)
      else state.setButtonFrom(el.source, input.bit, v > 0f)
    }
  }
  when (el.kind) {
    ElementKind.BUTTON -> {
      val sub = input?.short?.takeIf { !it.equals(el.label, ignoreCase = true) } ?: ""
      if (el.style == 1) {
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
          val s = min(maxWidth, maxHeight)
          InputButton(
            el.label, sub, press, Modifier.size(s),
            accent = accent, bigText = true, shape = CircleShape,
            idle = Color(0xFF1A1F27), labelColor = accent,
          )
        }
      } else {
        InputButton(
          el.label, sub, press, modifier,
          accent = accent, bigText = el.style == 2,
          shape = if (el.id == "xbox") RoundedCornerShape(50) else RoundedCornerShape(14.dp),
        )
      }
    }
    ElementKind.PEDAL -> {
      // Short pedals (the controller's LT and RT) are always plain buttons with smaller text.
      if (el.h < 0.4f) {
        PedalButton(el.label, accent, press, modifier, textSize = 16.sp, corner = 14.dp)
      } else {
        PedalControl(el.label, accent, settings.analogPedals, press, modifier)
      }
    }
    ElementKind.STICK -> Joystick(
      el.label, settings.floatingSticks, settings.stickDeadZone,
      travel = SettingsStore.stickTravelDp(
        if (el.rightStick) settings.rightStickSensitivity else settings.leftStickSensitivity,
      ).dp,
      curve = if (el.rightStick) settings.rightStickCurve else settings.leftStickCurve,
      onMove = { x, y -> if (el.rightStick) { state.rx = x; state.ry = y } else { state.lx = x; state.ly = y } },
      modifier = modifier,
    )
    ElementKind.DPAD -> DPad(state, modifier)
    ElementKind.WHEEL -> SteeringWheel(state, settings, modifier)
    ElementKind.ARROWS -> ArrowSteering(state, settings, modifier)
    ElementKind.STEERBAR -> SteerBar(
      steerShown,
      if (layout == ControlLayout.TILT) "Tilt ${tiltAngle.toInt()}°" else "",
      slider = false, state = state, modifier = modifier,
    )
    ElementKind.SLIDER -> SteerBar(steerShown, el.label, slider = true, state = state, modifier = modifier)
  }
}

/**
 * A button that counts as pressed for as long as your finger is on it, like a real controller
 * button, and tells [onPress] 1 when pressed and 0 when let go.
 */
@Composable
fun InputButton(
  label: String,
  sub: String,
  onPress: (Float) -> Unit,
  modifier: Modifier = Modifier,
  accent: Color = ButtonDown,
  bigText: Boolean = false,
  shape: Shape = RoundedCornerShape(14.dp),
  idle: Color = ButtonBg,
  labelColor: Color = Color.White,
) {
  var down by remember { mutableStateOf(false) }
  val onPressNow by rememberUpdatedState(onPress)
  DisposableEffect(Unit) { onDispose { onPressNow(0f) } }
  Box(
    modifier = modifier
      .padding(3.dp)
      .clip(shape)
      .background(if (down) accent else idle)
      .border(1.dp, if (down) accent else Edge, shape)
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          down = true
          onPressNow(1f)
          waitForUpOrCancellation()
          down = false
          onPressNow(0f)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        label,
        color = if (down) Color.Black else labelColor,
        fontWeight = FontWeight.Bold,
        fontSize = if (bigText) 20.sp else 14.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Clip,
      )
      if (sub.isNotEmpty()) {
        Text(sub, color = if (down) Color(0xAA000000) else DimText, fontSize = 10.sp, maxLines = 1)
      }
    }
  }
}
