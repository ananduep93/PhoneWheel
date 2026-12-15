package com.anandu.phonewheel

import android.content.Context
import androidx.core.content.edit

/** Your choices, kept on the phone between launches. */
class SettingsStore(context: Context) {
  private val prefs = context.getSharedPreferences("phonewheel", Context.MODE_PRIVATE)

  // ---- Layout ----

  /** The layout on screen now. Starts on Tilt, which is what earlier versions had. */
  var layout: ControlLayout
    get() = ControlLayout.fromId(prefs.getInt("layout", ControlLayout.TILT.id)) ?: ControlLayout.TILT
    set(v) = prefs.edit { putInt("layout", v.id) }

  /** Which racing layout auto-switch picks when a racing game comes to the front. */
  var racingLayout: ControlLayout
    get() = ControlLayout.fromId(prefs.getInt("racingLayout", ControlLayout.TILT.id))
      ?.takeIf { it.racing } ?: ControlLayout.TILT
    set(v) { if (v.racing) prefs.edit { putInt("racingLayout", v.id) } }

  /** Switch layout by itself when the laptop says a racing game or another game is in front. */
  var autoSwitch: Boolean
    get() = prefs.getBoolean("autoSwitch", true)
    set(v) = prefs.edit { putBoolean("autoSwitch", v) }

  // ---- Tilt ----

  /**
   * Tilt sensitivity from 1 (calm) to 10 (twitchy). 5 means you tilt the phone about 60° for
   * full steering. Earlier versions felt like about 8 (35°), which was too sensitive.
   */
  var tiltSensitivity: Float
    get() = prefs.getFloat("tiltSens", 5f)
    set(v) = prefs.edit { putFloat("tiltSens", v.coerceIn(1f, 10f)) }

  /** Degrees of tilt for full steering, worked out from [tiltSensitivity]. */
  val maxTiltDeg: Float get() = 100f - tiltSensitivity * 8f

  /**
   * How gentle steering is near the middle: 1 = straight line, 2 = very gentle in the middle
   * and quicker at the ends. Makes small corrections easier on straights.
   */
  var tiltCurve: Float
    get() = prefs.getFloat("tiltCurve", 1.4f)
    set(v) = prefs.edit { putFloat("tiltCurve", v.coerceIn(1f, 2.5f)) }

  /** Tilt (degrees) around the centre that is ignored, so the car goes straight. */
  var deadZoneDeg: Float
    get() = prefs.getFloat("deadZone", 2f)
    set(v) = prefs.edit { putFloat("deadZone", v.coerceIn(0f, 8f)) }

  /** 0 = raw sensor (fastest), 1 = very smooth (slower to react). */
  var tiltSmoothing: Float
    get() = prefs.getFloat("tiltSmooth", 0.4f)
    set(v) = prefs.edit { putFloat("tiltSmooth", v.coerceIn(0f, 0.9f)) }

  var invertSteering: Boolean
    get() = prefs.getBoolean("invert", false)
    set(v) = prefs.edit { putBoolean("invert", v) }

  // ---- Wheel and arrows ----

  /** How far (degrees) you turn the on-screen wheel for full steering. */
  var wheelLockDeg: Float
    get() = prefs.getFloat("wheelLock", 150f)
    set(v) = prefs.edit { putFloat("wheelLock", v.coerceIn(60f, 270f)) }

  /** Seconds the arrow buttons take to reach full steering. Shorter is snappier. */
  var arrowRampSec: Float
    get() = prefs.getFloat("arrowRamp", 0.25f)
    set(v) = prefs.edit { putFloat("arrowRamp", v.coerceIn(0f, 1f)) }

  // ---- Pedals ----

  /** Off (default): gas and brake are buttons, pressed = full. On: slide your thumb up to press harder. */
  var analogPedals: Boolean
    get() = prefs.getBoolean("analogPedals", false)
    set(v) = prefs.edit { putBoolean("analogPedals", v) }

  /** Puts the gas pedal on the left and the brake on the right. */
  var swapPedals: Boolean
    get() = prefs.getBoolean("swapPedals", false)
    set(v) = prefs.edit { putBoolean("swapPedals", v) }

  // ---- Controller ----

  /** Part of each stick's circle near the middle that is ignored (0 to 0.3). */
  var stickDeadZone: Float
    get() = prefs.getFloat("stickDead", 0.08f)
    set(v) = prefs.edit { putFloat("stickDead", v.coerceIn(0f, 0.3f)) }

  /**
   * Left stick sensitivity from 1 (calm) to 10 (twitchy). It sets how far your thumb moves for a
   * full push: 1 is about 2.2 cm, 10 is about 0.5 cm. 7 (about 1 cm) suits running in FIFA / FC.
   */
  var leftStickSensitivity: Float
    get() = prefs.getFloat("lStickSens", 7f)
    set(v) = prefs.edit { putFloat("lStickSens", v.coerceIn(1f, 10f)) }

  /**
   * Right stick sensitivity, same scale as the left. The right stick turns the camera or does skill
   * moves, which need fine control, so it starts calmer at 4 (about 1.6 cm for a full push).
   * Versions up to 1.3.0 had no setting and needed well under 1 cm, which was far too twitchy.
   */
  var rightStickSensitivity: Float
    get() = prefs.getFloat("rStickSens", 4f)
    set(v) = prefs.edit { putFloat("rStickSens", v.coerceIn(1f, 10f)) }

  /**
   * How gentle each stick is near the middle: 1 = straight line, higher = small thumb moves give
   * small stick moves, while a full push still reaches the edge.
   */
  var leftStickCurve: Float
    get() = prefs.getFloat("lStickCurve", 1.2f)
    set(v) = prefs.edit { putFloat("lStickCurve", v.coerceIn(1f, 3f)) }

  var rightStickCurve: Float
    get() = prefs.getFloat("rStickCurve", 1.8f)
    set(v) = prefs.edit { putFloat("rStickCurve", v.coerceIn(1f, 3f)) }

  /** On: a stick starts where your thumb lands. Off: it stays in a fixed place. */
  var floatingSticks: Boolean
    get() = prefs.getBoolean("floatSticks", true)
    set(v) = prefs.edit { putBoolean("floatSticks", v) }

  var lastLaptopIp: String
    get() = prefs.getString("lastIp", "") ?: ""
    set(v) = prefs.edit { putString("lastIp", v) }

  companion object {
    /** Thumb travel (dp) from the stick's centre to a full push, for a sensitivity from 1 to 10. */
    fun stickTravelDp(sensitivity: Float): Float = 150f - sensitivity.coerceIn(1f, 10f) * 12f

    /** Travel in cm, for the settings text (160 dp is one inch). */
    fun stickTravelCm(sensitivity: Float): Float = stickTravelDp(sensitivity) / 160f * 2.54f
  }
}
