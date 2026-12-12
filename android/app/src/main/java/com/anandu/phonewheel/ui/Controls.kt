package com.anandu.phonewheel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Haptics

private val ButtonBg = Color(0xFF1E232C)
private val ButtonDown = Color(0xFFFF6A13)
private val Edge = Color(0xFF2E3542)

/**
 * A button that counts as pressed for as long as your finger is on it,
 * like a real controller button. Several can be held at once.
 */
@Composable
fun HoldButton(
  label: String,
  xboxName: String,
  bit: Int,
  state: ControllerState,
  haptics: Haptics,
  modifier: Modifier = Modifier,
  accent: Color = ButtonDown,
  bigText: Boolean = false,
) {
  var down by remember { mutableStateOf(false) }
  Box(
    modifier = modifier
      .padding(4.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(if (down) accent else ButtonBg)
      .border(1.dp, Edge, RoundedCornerShape(14.dp))
      .pointerInput(bit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          down = true
          state.setButton(bit, true)
          haptics.tick()
          waitForUpOrCancellation()
          down = false
          state.setButton(bit, false)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        label,
        color = if (down) Color.Black else Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = if (bigText) 18.sp else 14.sp,
        textAlign = TextAlign.Center,
      )
      Text(xboxName, color = if (down) Color(0xAA000000) else Color(0xFF7D8694), fontSize = 10.sp)
    }
  }
}

/**
 * An analog pedal. Put your thumb on it: the higher you slide, the harder you press
 * (bottom = light, top = full). Lifting your thumb releases it.
 */
@Composable
fun Pedal(
  label: String,
  color: Color,
  onValue: (Float) -> Unit,
  haptics: Haptics,
  modifier: Modifier = Modifier,
) {
  var value by remember { mutableFloatStateOf(0f) }
  Box(
    modifier = modifier
      .fillMaxHeight()
      .clip(RoundedCornerShape(20.dp))
      .background(Color(0xFF151920))
      .border(2.dp, if (value > 0f) color else Edge, RoundedCornerShape(20.dp))
      .pointerInput(Unit) {
        fun set(y: Float) {
          // The bottom 10% still gives a little pressure, so a light touch does something.
          val v = (1f - y / size.height.toFloat()).coerceIn(0f, 1f)
          value = (0.1f + v * 0.9f).coerceIn(0f, 1f)
          onValue(value)
        }
        awaitEachGesture {
          val first = awaitFirstDown(requireUnconsumed = false)
          haptics.tick()
          set(first.position.y)
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == first.id } ?: break
            if (!change.pressed) break
            set(change.position.y)
            change.consume()
          }
          value = 0f
          onValue(0f)
        }
      },
  ) {
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .fillMaxHeight(value.coerceIn(0f, 1f))
        .background(color.copy(alpha = 0.55f)),
    )
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
      Text("${(value * 100).toInt()}%", color = Color(0xFFB8C0CC), fontSize = 13.sp)
    }
  }
}

/** Shows how far you are steering. In slider mode you drag it instead of tilting. */
@Composable
fun SteerBar(
  steer: Float,
  angleDeg: Float,
  sliderMode: Boolean,
  state: ControllerState,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF151920))
      .border(1.dp, Edge, RoundedCornerShape(10.dp))
      .then(
        if (sliderMode) {
          Modifier.pointerInput(Unit) {
            awaitEachGesture {
              val first = awaitFirstDown(requireUnconsumed = false)
              fun set(x: Float) {
                state.steer = ((x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
              }
              set(first.position.x)
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                if (!change.pressed) break
                set(change.position.x)
                change.consume()
              }
              state.steer = 0f // springs back to the middle
            }
          }
        } else Modifier,
      ),
  ) {
    val half = maxWidth / 2
    // centre line
    Box(Modifier.align(Alignment.Center).width(2.dp).fillMaxHeight().background(Color(0xFF4A5260)))
    // marker
    Box(
      Modifier
        .align(Alignment.CenterStart)
        .offset(x = half + half * steer.coerceIn(-1f, 1f) - 8.dp)
        .width(16.dp)
        .fillMaxHeight()
        .padding(vertical = 3.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(ButtonDown),
    )
    Text(
      if (sliderMode) "Drag to steer" else "Tilt ${angleDeg.toInt()}°",
      color = Color(0xFF8A93A0),
      fontSize = 11.sp,
      modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
    )
  }
}
