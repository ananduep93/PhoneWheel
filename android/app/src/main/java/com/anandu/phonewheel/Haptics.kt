package com.anandu.phonewheel

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** A short buzz when you press a button, so you can feel it without looking. */
class Haptics(context: Context, private val settings: SettingsStore) {
  private val vibrator: Vibrator? =
    if (Build.VERSION.SDK_INT >= 31) {
      (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

  fun tick() {
    if (!settings.vibration) return
    val v = vibrator ?: return
    if (!v.hasVibrator()) return
    runCatching { v.vibrate(VibrationEffect.createOneShot(14, VibrationEffect.DEFAULT_AMPLITUDE)) }
  }
}
