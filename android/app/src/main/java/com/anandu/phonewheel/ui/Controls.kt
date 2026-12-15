package com.anandu.phonewheel.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Protocol.Btn
import com.anandu.phonewheel.SettingsStore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow

val ButtonBg = Color(0xFF1E232C)
val ButtonDown = Color(0xFFFF6A13)
val Edge = Color(0xFF2E3542)
val SoftText = Color(0xFFB8C0CC)
val DimText = Color(0xFF7D8694)
val Gas = Color(0xFF2ECC71)
val Brake = Color(0xFFE74C3C)
val XboxA = Color(0xFF5DBB4C)
val XboxB = Color(0xFFE5483E)
val XboxX = Color(0xFF3A8EE6)
val XboxY = Color(0xFFF2C230)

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
  modifier: Modifier = Modifier,
  accent: Color = ButtonDown,
  bigText: Boolean = false,
  shape: Shape = RoundedCornerShape(14.dp),
  idle: Color = ButtonBg,
  labelColor: Color = Color.White,
) {
  var down by remember { mutableStateOf(false) }
  // Never leave a button held if this button leaves the screen (layout change).
  DisposableEffect(bit) { onDispose { state.setButton(bit, false) } }
  Box(
    modifier = modifier
      .padding(3.dp)
      .clip(shape)
      .background(if (down) accent else idle)
      .border(1.dp, if (down) accent else Edge, shape)
      .pointerInput(bit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          down = true
          state.setButton(bit, true)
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
        color = if (down) Color.Black else labelColor,
        fontWeight = FontWeight.Bold,
        fontSize = if (bigText) 20.sp else 14.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
      if (xboxName.isNotEmpty()) {
        Text(xboxName, color = if (down) Color(0xAA000000) else DimText, fontSize = 10.sp, maxLines = 1)
      }
    }
  }
}

/**
 * A gas or brake button: pressed = full, let go = off. It stays pressed while your thumb
 * stays down, even if it slides off the edge a little.
 */
@Composable
fun PedalButton(
  label: String,
  color: Color,
  onValue: (Float) -> Unit,
  modifier: Modifier = Modifier,
  textSize: TextUnit = 22.sp,
  corner: Dp = 22.dp,
) {
  var down by remember { mutableStateOf(false) }
  val onValueNow by rememberUpdatedState(onValue)
  DisposableEffect(Unit) { onDispose { onValueNow(0f) } }
  val fill by animateFloatAsState(if (down) 1f else 0f, spring(stiffness = Spring.StiffnessHigh), label = "pedal")
  Box(
    modifier = modifier
      .padding(4.dp)
      .clip(RoundedCornerShape(corner))
      .background(Color(0xFF151920))
      .border(2.dp, if (down) color else Edge, RoundedCornerShape(corner))
      .pointerInput(Unit) {
        awaitEachGesture {
          val first = awaitFirstDown(requireUnconsumed = false)
          down = true
          onValueNow(1f)
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == first.id } ?: break
            if (!change.pressed) break
            change.consume()
          }
          down = false
          onValueNow(0f)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.55f * fill)))
    Text(label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = textSize, maxLines = 1)
  }
}

/**
 * An analog pedal (optional, in Settings). Put your thumb on it: the higher you slide,
 * the harder you press (bottom = light, top = full). Lifting your thumb releases it.
 */
@Composable
fun Pedal(
  label: String,
  color: Color,
  onValue: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var value by remember { mutableFloatStateOf(0f) }
  val onValueNow by rememberUpdatedState(onValue)
  DisposableEffect(Unit) { onDispose { onValueNow(0f) } }
  Box(
    modifier = modifier
      .padding(4.dp)
      .clip(RoundedCornerShape(22.dp))
      .background(Color(0xFF151920))
      .border(2.dp, if (value > 0f) color else Edge, RoundedCornerShape(22.dp))
      .pointerInput(Unit) {
        fun set(y: Float) {
          // The bottom 10% still gives a little pressure, so a light touch does something.
          val v = (1f - y / size.height.toFloat()).coerceIn(0f, 1f)
          value = (0.1f + v * 0.9f).coerceIn(0f, 1f)
          onValueNow(value)
        }
        awaitEachGesture {
          val first = awaitFirstDown(requireUnconsumed = false)
          set(first.position.y)
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == first.id } ?: break
            if (!change.pressed) break
            set(change.position.y)
            change.consume()
          }
          value = 0f
          onValueNow(0f)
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
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
      Text("${(value * 100).toInt()}%", color = SoftText, fontSize = 13.sp)
    }
  }
}

/** Gas or brake, as a button or as a slide pedal depending on Settings. */
@Composable
fun PedalControl(
  label: String,
  color: Color,
  analog: Boolean,
  onValue: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (analog) Pedal(label, color, onValue, modifier)
  else PedalButton(label, color, onValue, modifier)
}

/**
 * Turns a stick push into the value sent to the game. [x] and [y] are the thumb's offset from the
 * centre divided by the full travel (so 1 is a full push), with y down positive as on screen.
 * Anything inside [deadZone] is 0. Past it the push is raised to [curve], so small thumb moves
 * give small stick moves while a full push still reaches 1. Returns x and y with up positive.
 */
fun stickResponse(x: Float, y: Float, deadZone: Float, curve: Float): Pair<Float, Float> {
  val len = hypot(x, y)
  val dz = deadZone.coerceIn(0f, 0.9f)
  if (len <= dz || len == 0f) return 0f to 0f
  val l = min(1f, len)
  val shaped = ((l - dz) / (1f - dz)).toDouble().pow(curve.coerceIn(1f, 3f).toDouble()).toFloat()
  val scale = shaped / len
  return (x * scale).coerceIn(-1f, 1f) to (-y * scale).coerceIn(-1f, 1f)
}

/**
 * A thumbstick. With [floating] on, the stick's centre is exactly where your thumb lands, like
 * most mobile games, so touching it never jumps the stick. [travel] is how far the thumb moves
 * for a full push; it no longer depends on how big the stick's box is. [onMove] gets x and y from
 * -1 to 1 (up and right positive).
 */
@Composable
fun Joystick(
  label: String,
  floating: Boolean,
  deadZone: Float,
  travel: Dp,
  curve: Float,
  onMove: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
  accent: Color = ButtonDown,
) {
  var center by remember { mutableStateOf<Offset?>(null) }
  var knob by remember { mutableStateOf(Offset.Zero) }
  val onMoveNow by rememberUpdatedState(onMove)
  DisposableEffect(Unit) { onDispose { onMoveNow(0f, 0f) } }
  Box(
    modifier = modifier
      .padding(4.dp)
      .clip(RoundedCornerShape(26.dp))
      .background(Color(0xFF12161C))
      .border(1.dp, Edge, RoundedCornerShape(26.dp))
      .pointerInput(floating, deadZone, travel, curve) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val radius = travel.toPx().coerceAtLeast(1f)
          val home = Offset(size.width / 2f, size.height / 2f)
          val c = if (floating) down.position else home
          center = c
          fun update(pos: Offset) {
            val raw = (pos - c) / radius
            val len = raw.getDistance()
            knob = if (len > 1f) raw / len else raw
            val (x, y) = stickResponse(raw.x, raw.y, deadZone, curve)
            onMoveNow(x, y)
          }
          update(down.position)
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            update(change.position)
            change.consume()
          }
          center = null
          knob = Offset.Zero
          onMoveNow(0f, 0f)
        }
      },
  ) {
    Canvas(Modifier.fillMaxSize()) {
      // While your thumb is down the ring shows the real travel for a full push.
      val full = travel.toPx()
      val active = center != null
      val radius = if (active) full else min(full, min(size.width, size.height) * 0.4f)
      val c = center ?: Offset(size.width / 2f, size.height / 2f)
      drawCircle(Color(0xFF1E242E), radius, c)
      drawCircle(if (active) accent.copy(alpha = 0.7f) else Edge, radius, c, style = Stroke(3.dp.toPx()))
      drawCircle(if (active) accent else Color(0xFF3A4250), radius * 0.45f, c + knob * radius)
    }
    Text(
      label, color = DimText, fontSize = 11.sp,
      modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp),
    )
  }
}

/** An 8-way D-pad: slide your thumb around it, diagonals press two arrows. */
@Composable
fun DPad(state: ControllerState, modifier: Modifier = Modifier) {
  var bits by remember { mutableIntStateOf(0) }
  val dirs = intArrayOf(Btn.UP, Btn.DOWN, Btn.LEFT, Btn.RIGHT)
  DisposableEffect(Unit) { onDispose { dirs.forEach { state.setButton(it, false) } } }
  Box(
    modifier = modifier
      .padding(4.dp)
      .pointerInput(Unit) {
        fun bitsAt(p: Offset): Int {
          val dx = p.x - size.width / 2f
          val dy = p.y - size.height / 2f
          if (hypot(dx, dy) < min(size.width, size.height) * 0.1f) return 0
          val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) // 0 = right, 90 = down
          var b = 0
          if (deg > -67.5 && deg < 67.5) b = b or (1 shl Btn.RIGHT)
          if (deg > 22.5 && deg < 157.5) b = b or (1 shl Btn.DOWN)
          if (deg > 112.5 || deg < -112.5) b = b or (1 shl Btn.LEFT)
          if (deg > -157.5 && deg < -22.5) b = b or (1 shl Btn.UP)
          return b
        }
        fun apply(new: Int) {
          if (new == bits) return
          for (d in dirs) state.setButton(d, new and (1 shl d) != 0)
          bits = new
        }
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          apply(bitsAt(down.position))
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            apply(bitsAt(change.position))
            change.consume()
          }
          apply(0)
        }
      },
  ) {
    Canvas(Modifier.fillMaxSize()) {
      val s = min(size.width, size.height)
      val c = Offset(size.width / 2f, size.height / 2f)
      val arm = s * 0.34f
      val half = s / 2f
      val r = CornerRadius(arm * 0.25f)
      fun on(bit: Int) = bits and (1 shl bit) != 0
      // Cross
      drawRoundRect(ButtonBg, Offset(c.x - arm / 2, c.y - half), Size(arm, s), r)
      drawRoundRect(ButtonBg, Offset(c.x - half, c.y - arm / 2), Size(s, arm), r)
      val lit = ButtonDown
      if (on(Btn.UP)) drawRoundRect(lit, Offset(c.x - arm / 2, c.y - half), Size(arm, half - arm / 2), r)
      if (on(Btn.DOWN)) drawRoundRect(lit, Offset(c.x - arm / 2, c.y + arm / 2), Size(arm, half - arm / 2), r)
      if (on(Btn.LEFT)) drawRoundRect(lit, Offset(c.x - half, c.y - arm / 2), Size(half - arm / 2, arm), r)
      if (on(Btn.RIGHT)) drawRoundRect(lit, Offset(c.x + arm / 2, c.y - arm / 2), Size(half - arm / 2, arm), r)
      // Arrow marks
      val t = arm * 0.22f
      fun tri(tip: Offset, dir: Offset) {
        val side = Offset(-dir.y, dir.x)
        val base = tip - dir * t * 1.4f
        val p = Path().apply {
          moveTo(tip.x, tip.y)
          lineTo(base.x + side.x * t, base.y + side.y * t)
          lineTo(base.x - side.x * t, base.y - side.y * t)
          close()
        }
        drawPath(p, Color(0xFFDDE2EA))
      }
      val o = half * 0.62f
      tri(c + Offset(0f, -o), Offset(0f, -1f))
      tri(c + Offset(0f, o), Offset(0f, 1f))
      tri(c + Offset(-o, 0f), Offset(-1f, 0f))
      tri(c + Offset(o, 0f), Offset(1f, 0f))
    }
  }
}

/** A, B, X and Y in the Xbox diamond, in their usual colours. */
@Composable
fun FaceButtons(state: ControllerState, modifier: Modifier = Modifier) {
  @Composable
  fun Face(letter: String, bit: Int, color: Color, m: Modifier) {
    HoldButton(
      letter, "", bit, state, m,
      accent = color, bigText = true, shape = CircleShape,
      idle = Color(0xFF1A1F27), labelColor = color,
    )
  }
  Column(modifier) {
    Row(Modifier.weight(1f).fillMaxWidth()) {
      Spacer(Modifier.weight(1f))
      Face("Y", Btn.Y, XboxY, Modifier.weight(1f).fillMaxHeight())
      Spacer(Modifier.weight(1f))
    }
    Row(Modifier.weight(1f).fillMaxWidth()) {
      Face("X", Btn.X, XboxX, Modifier.weight(1f).fillMaxHeight())
      Spacer(Modifier.weight(1f))
      Face("B", Btn.B, XboxB, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.weight(1f).fillMaxWidth()) {
      Spacer(Modifier.weight(1f))
      Face("A", Btn.A, XboxA, Modifier.weight(1f).fillMaxHeight())
      Spacer(Modifier.weight(1f))
    }
  }
}

/**
 * A steering wheel you turn with your thumb: put it anywhere on the wheel and drag around.
 * It springs back to straight when you let go.
 */
@Composable
fun SteeringWheel(state: ControllerState, settings: SettingsStore, modifier: Modifier = Modifier) {
  var wheelDeg by remember { mutableFloatStateOf(0f) }
  var touching by remember { mutableStateOf(false) }
  val shown by animateFloatAsState(
    targetValue = wheelDeg,
    animationSpec = if (touching) snap() else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
    label = "wheel",
  )
  DisposableEffect(Unit) { onDispose { state.lx = 0f } }
  Box(
    modifier = modifier
      .padding(4.dp)
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val lock = settings.wheelLockDeg
          val c = Offset(size.width / 2f, size.height / 2f)
          val minDist = min(size.width, size.height) * 0.08f
          fun ang(p: Offset) = Math.toDegrees(atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble())).toFloat()
          var last = ang(down.position)
          var total = 0f
          touching = true
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            change.consume()
            // Near the hub the angle jumps around, so ignore movement there.
            if ((change.position - c).getDistance() < minDist) continue
            val a = ang(change.position)
            var d = a - last
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            last = a
            total = (total + d).coerceIn(-lock, lock)
            wheelDeg = total
            state.lx = total / lock
          }
          touching = false
          wheelDeg = 0f
          state.lx = 0f
        }
      },
  ) {
    Canvas(Modifier.fillMaxSize()) {
      val s = min(size.width, size.height)
      val c = Offset(size.width / 2f, size.height / 2f)
      val r = s * 0.44f
      val rim = s * 0.09f
      rotate(shown, c) {
        drawCircle(Color(0xFF232A35), r, c, style = Stroke(rim))
        drawCircle(if (touching) ButtonDown.copy(alpha = 0.5f) else Edge, r + rim / 2, c, style = Stroke(2.dp.toPx()))
        // spokes: left, right and down
        val spoke = s * 0.07f
        drawRoundRect(Color(0xFF2E3644), Offset(c.x - r, c.y - spoke / 2), Size(2 * r, spoke), CornerRadius(spoke / 2))
        drawRoundRect(Color(0xFF2E3644), Offset(c.x - spoke / 2, c.y), Size(spoke, r), CornerRadius(spoke / 2))
        drawCircle(Color(0xFF3A4352), s * 0.13f, c)
        // top marker
        drawRoundRect(ButtonDown, Offset(c.x - rim * 0.35f, c.y - r - rim / 2), Size(rim * 0.7f, rim), CornerRadius(rim * 0.2f))
      }
    }
  }
}

/**
 * Left and right steering buttons for one thumb: slide between them without lifting.
 * Steering builds up over [SettingsStore.arrowRampSec] and returns to straight when you let go.
 */
@Composable
fun ArrowSteering(state: ControllerState, settings: SettingsStore, modifier: Modifier = Modifier) {
  var left by remember { mutableStateOf(false) }
  var right by remember { mutableStateOf(false) }
  DisposableEffect(Unit) { onDispose { state.lx = 0f } }
  LaunchedEffect(Unit) {
    var last = withFrameNanos { it }
    while (true) {
      withFrameNanos { now ->
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        val target = (if (right) 1f else 0f) - (if (left) 1f else 0f)
        val ramp = settings.arrowRampSec
        val cur = state.lx
        val next = if (ramp < 0.02f) {
          target
        } else {
          // Coming back to the middle (or crossing over) is quicker than turning in.
          val returning = target == 0f || (cur != 0f && kotlin.math.sign(target) != kotlin.math.sign(cur))
          val step = dt / ramp * (if (returning) 2.5f else 1f)
          if (cur < target) min(cur + step, target) else maxOf(cur - step, target)
        }
        state.lx = next
      }
    }
  }
  Row(
    modifier = modifier
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent()
            var l = false
            var r = false
            for (c in event.changes) {
              if (c.pressed) {
                if (c.position.x < size.width / 2f) l = true else r = true
              }
              c.consume()
            }
            left = l
            right = r
          }
        }
      },
  ) {
    ArrowFace("◀", left, Modifier.weight(1f).fillMaxHeight())
    ArrowFace("▶", right, Modifier.weight(1f).fillMaxHeight())
  }
}

@Composable
private fun ArrowFace(text: String, down: Boolean, modifier: Modifier) {
  Box(
    modifier
      .padding(4.dp)
      .clip(RoundedCornerShape(22.dp))
      .background(if (down) ButtonDown else ButtonBg)
      .border(2.dp, if (down) ButtonDown else Edge, RoundedCornerShape(22.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, color = if (down) Color.Black else Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
  }
}

/** Shows how far you are steering. With [slider] on you drag it to steer instead. */
@Composable
fun SteerBar(
  steer: Float,
  caption: String,
  slider: Boolean,
  state: ControllerState,
  modifier: Modifier = Modifier,
) {
  if (slider) DisposableEffect(Unit) { onDispose { state.lx = 0f } }
  BoxWithConstraints(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Color(0xFF151920))
      .border(1.dp, Edge, RoundedCornerShape(12.dp))
      .then(
        if (slider) {
          Modifier.pointerInput(Unit) {
            awaitEachGesture {
              val first = awaitFirstDown(requireUnconsumed = false)
              fun set(x: Float) {
                state.lx = ((x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
              }
              set(first.position.x)
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                if (!change.pressed) break
                set(change.position.x)
                change.consume()
              }
              state.lx = 0f // springs back to the middle
            }
          }
        } else Modifier,
      ),
  ) {
    val half = maxWidth / 2
    Box(Modifier.align(Alignment.Center).width(2.dp).fillMaxHeight().background(Color(0xFF4A5260)))
    Box(
      Modifier
        .align(Alignment.CenterStart)
        .offset(x = half + half * steer.coerceIn(-1f, 1f) - 9.dp)
        .width(18.dp)
        .fillMaxHeight()
        .padding(vertical = 3.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(ButtonDown),
    )
    Text(
      caption,
      color = Color(0xFF8A93A0),
      fontSize = 11.sp,
      modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
    )
  }
}
