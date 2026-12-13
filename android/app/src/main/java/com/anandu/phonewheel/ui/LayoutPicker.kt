package com.anandu.phonewheel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControlLayout
import com.anandu.phonewheel.GameInfo
import com.anandu.phonewheel.Protocol.GameKind
import com.anandu.phonewheel.SettingsStore

/**
 * The full-screen layout chooser: big cards with a picture of each layout, the auto-switch
 * switch, and the tilt sensitivity right there so you can tune it without digging in Settings.
 */
@Composable
fun LayoutPicker(
  current: ControlLayout,
  autoSwitch: Boolean,
  game: GameInfo,
  settings: SettingsStore,
  tiltAvailable: Boolean,
  onPick: (ControlLayout) -> Unit,
  onAutoSwitch: (Boolean) -> Unit,
  onClose: () -> Unit,
) {
  var sens by remember { mutableFloatStateOf(settings.tiltSensitivity) }
  var racingPref by remember { mutableStateOf(settings.racingLayout) }
  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xF00B0E13))
      // Swallows touches so nothing underneath gets pressed.
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
  ) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState())) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Choose your layout", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
        Button(onClick = onClose) { Text("Done") }
      }
      Spacer(Modifier.height(10.dp))

      // Auto-switch
      Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B23), border = BorderStroke(1.dp, Edge)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text("Switch by itself for each game", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
              "Racing game on the laptop: your racing layout (${racingPref.title}). Any other game: Controller. " +
                "You can still pick a layout yourself; it switches again when the game changes.",
              color = SoftText, fontSize = 12.sp,
            )
            Text(
              when (game.kind) {
                GameKind.RACING -> "On the laptop now: ${game.name.ifBlank { "a game" }} (racing)"
                GameKind.OTHER -> "On the laptop now: ${game.name.ifBlank { "a game" }} (not racing)"
                else -> "On the laptop now: no game in front"
              },
              color = if (game.kind == GameKind.NONE) DimText else ButtonDown, fontSize = 12.sp,
            )
          }
          Spacer(Modifier.width(10.dp))
          Switch(checked = autoSwitch, onCheckedChange = onAutoSwitch)
        }
      }
      Spacer(Modifier.height(12.dp))

      Text("Normal games", color = SoftText, fontSize = 13.sp)
      Spacer(Modifier.height(6.dp))
      LayoutCard(ControlLayout.GAMEPAD, current == ControlLayout.GAMEPAD, true, Modifier.fillMaxWidth().height(96.dp)) {
        onPick(ControlLayout.GAMEPAD)
      }
      Spacer(Modifier.height(12.dp))
      Text("Racing games  ·  gas and brake are buttons: press = full", color = SoftText, fontSize = 13.sp)
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(150.dp)) {
        for (l in ControlLayout.racingLayouts) {
          val enabled = l != ControlLayout.TILT || tiltAvailable
          LayoutCard(l, current == l, enabled, Modifier.weight(1f).fillMaxHeight()) {
            racingPref = l
            onPick(l)
          }
        }
      }
      if (!tiltAvailable) {
        Text("This phone has no tilt sensor, so Tilt is off.", color = Brake, fontSize = 12.sp)
      }

      Spacer(Modifier.height(12.dp))
      Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B23), border = BorderStroke(1.dp, Edge)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
          Text(
            "Tilt sensitivity: ${sens.toInt()} of 10  ·  full steering at ${(100f - sens.toInt() * 8f).toInt()}° of tilt",
            color = Color.White, fontSize = 14.sp,
          )
          Text("Lower is calmer. Earlier versions felt like 8.", color = DimText, fontSize = 12.sp)
          Slider(
            value = sens,
            onValueChange = { sens = it; settings.tiltSensitivity = it.toInt().toFloat() },
            valueRange = 1f..10f,
            steps = 8,
          )
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun LayoutCard(layout: ControlLayout, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val border = if (selected) ButtonDown else Edge
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (selected) Color(0xFF2A1A10) else Color(0xFF161B23),
    border = BorderStroke(if (selected) 2.dp else 1.dp, border),
    modifier = modifier.clickable(enabled = enabled, onClick = onClick),
  ) {
    if (layout == ControlLayout.GAMEPAD) {
      Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LayoutIcon(layout, if (selected) ButtonDown else SoftText, Modifier.size(width = 96.dp, height = 64.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
          Text(layout.title + if (selected) "  ✓" else "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
          Text(layout.blurb, color = SoftText, fontSize = 12.sp)
        }
      }
    } else {
      Column(
        Modifier.fillMaxSize().padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        LayoutIcon(layout, if (!enabled) DimText else if (selected) ButtonDown else SoftText, Modifier.fillMaxWidth().weight(1f))
        Text(layout.title + if (selected) "  ✓" else "", color = if (enabled) Color.White else DimText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(layout.blurb, color = DimText, fontSize = 10.sp, maxLines = 2, lineHeight = 12.sp)
      }
    }
  }
}

/** Small drawings of each layout, so the cards are quick to tell apart. */
@Composable
fun LayoutIcon(layout: ControlLayout, color: Color, modifier: Modifier) {
  Canvas(modifier) {
    val s = minOf(size.width, size.height)
    val c = Offset(size.width / 2f, size.height / 2f)
    val stroke = Stroke(s * 0.06f)
    when (layout) {
      ControlLayout.GAMEPAD -> {
        val w = minOf(size.width, s * 1.6f)
        val h = s * 0.8f
        drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(h / 2), style = stroke)
        drawCircle(color, s * 0.11f, Offset(c.x - w * 0.28f, c.y - h * 0.05f))
        drawCircle(color, s * 0.11f, Offset(c.x + w * 0.12f, c.y + h * 0.18f), style = Stroke(s * 0.04f))
        for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
          drawCircle(color, s * 0.045f, Offset(c.x + w * 0.3f + dx * s * 0.1f, c.y - h * 0.08f + dy * s * 0.1f))
        }
      }
      ControlLayout.TILT -> {
        rotate(-18f, c) {
          val w = s * 1.1f
          val h = s * 0.55f
          drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(s * 0.08f), style = stroke)
        }
        val p = Path().apply {
          moveTo(c.x - s * 0.55f, c.y + s * 0.42f)
          quadraticTo(c.x, c.y + s * 0.62f, c.x + s * 0.55f, c.y + s * 0.42f)
        }
        drawPath(p, color, style = Stroke(s * 0.04f))
      }
      ControlLayout.WHEEL -> {
        val r = s * 0.4f
        drawCircle(color, r, c, style = Stroke(s * 0.09f))
        drawLine(color, Offset(c.x - r, c.y), Offset(c.x + r, c.y), s * 0.06f)
        drawLine(color, c, Offset(c.x, c.y + r), s * 0.06f)
        drawCircle(color, s * 0.09f, c)
      }
      ControlLayout.ARROWS -> {
        fun tri(scope: DrawScope, dir: Float) {
          val cx = c.x + dir * s * 0.32f
          val p = Path().apply {
            moveTo(cx + dir * s * 0.2f, c.y)
            lineTo(cx - dir * s * 0.14f, c.y - s * 0.26f)
            lineTo(cx - dir * s * 0.14f, c.y + s * 0.26f)
            close()
          }
          scope.drawPath(p, color)
        }
        tri(this, -1f)
        tri(this, 1f)
      }
      ControlLayout.SLIDER -> {
        val w = minOf(size.width * 0.9f, s * 1.4f)
        drawRoundRect(color, Offset(c.x - w / 2, c.y - s * 0.1f), Size(w, s * 0.2f), CornerRadius(s * 0.1f), style = Stroke(s * 0.04f))
        drawRoundRect(color, Offset(c.x + w * 0.12f, c.y - s * 0.2f), Size(s * 0.14f, s * 0.4f), CornerRadius(s * 0.05f))
      }
    }
  }
}
