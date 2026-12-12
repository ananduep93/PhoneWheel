package com.anandu.phonewheel

import android.content.Context
import androidx.core.content.edit

/** Your choices, kept on the phone between launches. */
class SettingsStore(context: Context) {
  private val prefs = context.getSharedPreferences("phonewheel", Context.MODE_PRIVATE)

  /** How far you tilt (degrees) for full lock. Smaller is more sensitive. */
  var maxTiltDeg: Float
    get() = prefs.getFloat("maxTilt", 35f)
    set(v) = prefs.edit { putFloat("maxTilt", v.coerceIn(10f, 80f)) }

  /** Tilt (degrees) around the centre that is ignored, so the car goes straight. */
  var deadZoneDeg: Float
    get() = prefs.getFloat("deadZone", 1.5f)
    set(v) = prefs.edit { putFloat("deadZone", v.coerceIn(0f, 8f)) }

  var invertSteering: Boolean
    get() = prefs.getBoolean("invert", false)
    set(v) = prefs.edit { putBoolean("invert", v) }

  /** Off = steer with the on-screen slider instead of tilting. */
  var tiltEnabled: Boolean
    get() = prefs.getBoolean("tilt", true)
    set(v) = prefs.edit { putBoolean("tilt", v) }

  var vibration: Boolean
    get() = prefs.getBoolean("vibration", true)
    set(v) = prefs.edit { putBoolean("vibration", v) }

  /** Puts the gas pedal on the left and the brake on the right. */
  var swapPedals: Boolean
    get() = prefs.getBoolean("swapPedals", false)
    set(v) = prefs.edit { putBoolean("swapPedals", v) }

  var lastLaptopIp: String
    get() = prefs.getString("lastIp", "") ?: ""
    set(v) = prefs.edit { putString("lastIp", v) }
}
