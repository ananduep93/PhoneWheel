package com.anandu.phonewheel

import android.content.Context
import androidx.core.content.edit
import com.anandu.phonewheel.Protocol.Btn
import org.json.JSONArray
import org.json.JSONObject

/** Every Xbox input an on-screen button or pedal can send. */
enum class XInput(val key: String, val title: String, val bit: Int, val trigger: Int) {
  A("A", "A", Btn.A, 0),
  B("B", "B", Btn.B, 0),
  X("X", "X", Btn.X, 0),
  Y("Y", "Y", Btn.Y, 0),
  LB("LB", "LB (left bumper)", Btn.LB, 0),
  RB("RB", "RB (right bumper)", Btn.RB, 0),
  LT("LT", "LT (left trigger)", -1, 1),
  RT("RT", "RT (right trigger)", -1, 2),
  VIEW("VIEW", "View", Btn.BACK, 0),
  MENU("MENU", "Menu", Btn.START, 0),
  XBOX("XBOX", "Xbox (Guide)", Btn.GUIDE, 0),
  LS("LS", "L3 (left stick click)", Btn.LS, 0),
  RS("RS", "R3 (right stick click)", Btn.RS, 0),
  UP("UP", "D-pad up", Btn.UP, 0),
  DOWN("DOWN", "D-pad down", Btn.DOWN, 0),
  LEFT("LEFT", "D-pad left", Btn.LEFT, 0),
  RIGHT("RIGHT", "D-pad right", Btn.RIGHT, 0);

  /** Short name shown under a button's label, like "RB" or "▲". */
  val short: String
    get() = when (this) {
      UP -> "▲"; DOWN -> "▼"; LEFT -> "◀"; RIGHT -> "▶"
      VIEW -> "View"; MENU -> "Menu"; XBOX -> "Xbox"; LS -> "L3"; RS -> "R3"
      else -> key
    }

  companion object {
    fun of(key: String?): XInput? = entries.firstOrNull { it.key == key }
  }
}

/** The kinds of things you can place on the screen. */
enum class ElementKind(val title: String) {
  BUTTON("Button"),
  PEDAL("Pedal"),
  STICK("Stick"),
  DPAD("D-pad"),
  WHEEL("Steering wheel"),
  ARROWS("Steering arrows"),
  STEERBAR("Steering bar"),
  SLIDER("Steering slider");

  /** Buttons and pedals can send any Xbox input; sticks can be the left or right stick. */
  val remappable: Boolean get() = this == BUTTON || this == PEDAL || this == STICK
}

/**
 * One control on the screen. Position and size are parts of the control area (0 to 1), so a layout
 * looks the same on any phone. [input] is an [XInput] key for buttons and pedals, or "LSTICK" /
 * "RSTICK" for sticks.
 */
data class Element(
  val id: String,
  val kind: ElementKind,
  val input: String,
  val label: String,
  val x: Float,
  val y: Float,
  val w: Float,
  val h: Float,
  val visible: Boolean = true,
  /** 0 = normal, 1 = round (face buttons), 2 = big text. */
  val style: Int = 0,
  /** Accent colour (ARGB), or 0 for the usual orange. */
  val color: Long = 0,
  /** True for buttons you added yourself; those can be deleted, built-in ones only hidden. */
  val added: Boolean = false,
) {
  val xInput: XInput? get() = XInput.of(input)
  val rightStick: Boolean get() = input == "RSTICK"

  /** A stable number for this control, used to keep its presses apart from other controls'. */
  val source: Int get() = id.hashCode()

  fun toJson(): JSONObject = JSONObject()
    .put("id", id).put("kind", kind.name).put("input", input).put("label", label)
    .put("x", x.toDouble()).put("y", y.toDouble()).put("w", w.toDouble()).put("h", h.toDouble())
    .put("visible", visible).put("style", style).put("color", color).put("added", added)

  companion object {
    const val MIN_W = 0.04f
    const val MIN_H = 0.07f

    fun fromJson(o: JSONObject): Element? = runCatching {
      Element(
        id = o.getString("id"),
        kind = ElementKind.valueOf(o.getString("kind")),
        input = o.optString("input", ""),
        label = o.optString("label", ""),
        x = o.getDouble("x").toFloat(),
        y = o.getDouble("y").toFloat(),
        w = o.getDouble("w").toFloat(),
        h = o.getDouble("h").toFloat(),
        visible = o.optBoolean("visible", true),
        style = o.optInt("style", 0),
        color = o.optLong("color", 0),
        added = o.optBoolean("added", false),
      ).clamped()
    }.getOrNull()
  }

  /** Keeps the control inside the screen and not too small to press. */
  fun clamped(): Element {
    val nw = w.coerceIn(MIN_W, 1f)
    val nh = h.coerceIn(MIN_H, 1f)
    return copy(w = nw, h = nh, x = x.coerceIn(0f, 1f - nw), y = y.coerceIn(0f, 1f - nh))
  }
}

/** The built-in arrangement of each layout, the same as before the editor existed. */
object DefaultLayouts {
  private const val FACE_Y = 0xFFF2C230
  private const val FACE_X = 0xFF3A8EE6
  private const val FACE_B = 0xFFE5483E
  private const val FACE_A = 0xFF5DBB4C
  private const val GAS = 0xFF2ECC71
  private const val BRAKE = 0xFFE74C3C
  private const val TRIGGER = 0xFF8E9AAF
  private const val HANDBRAKE = 0xFFFFC93C

  fun of(layout: ControlLayout): List<Element> = when (layout) {
    ControlLayout.GAMEPAD -> gamepad()
    ControlLayout.TILT -> racingSides(slider = false)
    ControlLayout.SLIDER -> racingSides(slider = true)
    ControlLayout.WHEEL -> racingOneThumb(wheel = true)
    ControlLayout.ARROWS -> racingOneThumb(wheel = false)
  }

  private fun btn(id: String, input: XInput, label: String, x: Float, y: Float, w: Float, h: Float, style: Int = 0, color: Long = 0) =
    Element(id, ElementKind.BUTTON, input.key, label, x, y, w, h, style = style, color = color)

  private fun gamepad(): List<Element> {
    val g = 0.008f
    val top = 0.18f
    val faceX = 0.785f
    val faceW = 0.215f
    val cw = faceW / 3f
    val ch = (1f - top) / 3f
    return listOf(
      Element("lt", ElementKind.PEDAL, XInput.LT.key, "LT", 0f, 0f, 0.195f - g, top - g, color = TRIGGER),
      btn("lb", XInput.LB, "LB", 0.195f, 0f, 0.195f - g, top - g),
      Element("lstick", ElementKind.STICK, "LSTICK", "Left stick", 0f, top, 0.235f, 1f - top),
      Element("dpad", ElementKind.DPAD, "", "D-pad", 0.24f, 0.38f, 0.15f, 0.56f),
      btn("view", XInput.VIEW, "View", 0.395f, 0f, 0.105f, 0.17f),
      btn("menu", XInput.MENU, "Menu", 0.5f, 0f, 0.105f, 0.17f),
      btn("xbox", XInput.XBOX, "Xbox", 0.395f, 0.19f, 0.21f, 0.17f, color = FACE_A),
      btn("l3", XInput.LS, "L3", 0.395f, 0.8f, 0.105f, 0.19f),
      btn("r3", XInput.RS, "R3", 0.5f, 0.8f, 0.105f, 0.19f),
      btn("rb", XInput.RB, "RB", 0.61f, 0f, 0.195f - g, top - g),
      Element("rt", ElementKind.PEDAL, XInput.RT.key, "RT", 0.805f, 0f, 0.195f, top - g, color = TRIGGER),
      Element("rstick", ElementKind.STICK, "RSTICK", "Right stick", 0.61f, 0.34f, 0.17f, 0.66f),
      btn("y", XInput.Y, "Y", faceX + cw, top, cw, ch, style = 1, color = FACE_Y),
      btn("x", XInput.X, "X", faceX, top + ch, cw, ch, style = 1, color = FACE_X),
      btn("b", XInput.B, "B", faceX + 2 * cw, top + ch, cw, ch, style = 1, color = FACE_B),
      btn("a", XInput.A, "A", faceX + cw, top + 2 * ch, cw, ch, style = 1, color = FACE_A),
    )
  }

  /** Forza Horizon's buttons in a grid, as in earlier versions. */
  private fun racingButtons(x: Float, y: Float, w: Float, h: Float): List<Element> {
    val rows = floatArrayOf(1f, 1f, 0.85f, 0.75f, 1.2f)
    val total = rows.sum()
    val out = ArrayList<Element>()
    var cy = y
    fun rowH(i: Int) = h * rows[i] / total
    fun row(i: Int, items: List<Triple<String, XInput, String>>, style: Int = 0, color: Long = 0) {
      val cw = w / items.size
      items.forEachIndexed { n, (id, input, label) ->
        out += btn(id, input, label, x + n * cw, cy, cw, rowH(i), style, color)
      }
      cy += rowH(i)
    }
    row(0, listOf(Triple("gear_down", XInput.X, "Gear −"), Triple("gear_up", XInput.B, "Gear +"), Triple("rewind", XInput.Y, "Rewind")))
    row(1, listOf(Triple("camera", XInput.RB, "Camera"), Triple("clutch", XInput.LB, "Clutch"), Triple("horn", XInput.LS, "Horn")))
    row(2, listOf(Triple("look_back", XInput.RS, "Look back"), Triple("map", XInput.VIEW, "Map"), Triple("pause", XInput.MENU, "Pause")))
    row(3, listOf(Triple("up", XInput.UP, "▲"), Triple("down", XInput.DOWN, "▼"), Triple("left", XInput.LEFT, "◀"), Triple("right", XInput.RIGHT, "▶")))
    row(4, listOf(Triple("handbrake", XInput.A, "HANDBRAKE")), style = 2, color = HANDBRAKE)
    return out
  }

  private fun gas(x: Float, w: Float) = Element("gas", ElementKind.PEDAL, XInput.RT.key, "GAS", x, 0f, w, 1f, color = GAS)
  private fun brake(x: Float, w: Float) = Element("brake", ElementKind.PEDAL, XInput.LT.key, "BRAKE", x, 0f, w, 1f, color = BRAKE)

  /** Tilt and Slide: pedals at both edges, steering bar and buttons in the middle. */
  private fun racingSides(slider: Boolean): List<Element> {
    val barH = if (slider) 0.2f else 0.08f
    val bar = Element(
      if (slider) "slider" else "steerbar",
      if (slider) ElementKind.SLIDER else ElementKind.STEERBAR,
      "", if (slider) "Slide to steer" else "Tilt", 0.225f, 0f, 0.55f, barH,
    )
    return listOf(brake(0f, 0.22f), bar) +
      racingButtons(0.225f, barH + 0.015f, 0.55f, 1f - barH - 0.015f) +
      gas(0.78f, 0.22f)
  }

  /** Wheel and Arrows: steer with the left thumb, pedals under the right thumb. */
  private fun racingOneThumb(wheel: Boolean): List<Element> {
    val steer = if (wheel) {
      Element("wheel", ElementKind.WHEEL, "", "Wheel", 0f, 0f, 0.335f, 1f)
    } else {
      Element("arrows", ElementKind.ARROWS, "", "Arrows", 0f, 0f, 0.315f, 1f)
    }
    val bar = Element("steerbar", ElementKind.STEERBAR, "", "", 0.34f, 0f, 0.34f, 0.05f)
    return listOf(steer, bar) +
      racingButtons(0.34f, 0.065f, 0.34f, 0.935f) +
      brake(0.685f, 0.155f) + gas(0.845f, 0.155f)
  }
}

/** Saves your edited layouts on the phone, one per layout mode. */
class ButtonLayoutStore(context: Context) {
  private val prefs = context.getSharedPreferences("phonewheel_buttons", Context.MODE_PRIVATE)

  private fun key(layout: ControlLayout) = "layout_${layout.id}"

  /** Your saved arrangement for [layout], or the built-in one if you never changed it. */
  fun load(layout: ControlLayout): List<Element> {
    val json = prefs.getString(key(layout), null) ?: return DefaultLayouts.of(layout)
    return runCatching {
      val arr = JSONArray(json)
      val list = (0 until arr.length()).mapNotNull { Element.fromJson(arr.getJSONObject(it)) }
      list.ifEmpty { DefaultLayouts.of(layout) }
    }.getOrElse { DefaultLayouts.of(layout) }
  }

  fun isCustom(layout: ControlLayout): Boolean = prefs.contains(key(layout))

  fun save(layout: ControlLayout, elements: List<Element>) {
    val arr = JSONArray()
    elements.forEach { arr.put(it.toJson()) }
    prefs.edit { putString(key(layout), arr.toString()) }
  }

  /** Goes back to the built-in arrangement for [layout]. */
  fun reset(layout: ControlLayout) = prefs.edit { remove(key(layout)) }
}
