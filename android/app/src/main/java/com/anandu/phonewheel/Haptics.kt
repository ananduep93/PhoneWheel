package com.anandu.phonewheel

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short buzzes for presses, and the game's own rumble passed on from the laptop. */
class Haptics(context: Context, private val settings: SettingsStore) {
  private val vibrator: Vibrator? =
    if (Build.VERSION.SDK_INT >= 31) {
      (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
  private val ok: Boolean get() = vibrator?.hasVibrator() == true
  private var rumbleUntil = 0L
  private var lastRumbleLevel = 0

  /** A light tick for a button press. */
  fun tick() = buzz(12, 140)

  /** A firmer bump, for gas, brake and layout changes. */
  fun bump() = buzz(22, 255)

  private fun buzz(ms: Long, amplitude: Int) {
    if (!settings.vibration || !ok) return
    // While the game is rumbling, the rumble wins: a tick would cut it short.
    if (SystemClock.elapsedRealtime() < rumbleUntil) return
    val v = vibrator ?: return
    val amp = if (v.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
    runCatching { v.vibrate(VibrationEffect.createOneShot(ms, amp)) }
  }

  /**
   * The game's controller rumble (0..255 for the big and small motors). Called about 60 times a second;
   * it only talks to the vibrator when the strength changes or the last buzz is about to end.
   */
  fun rumble(big: Int, small: Int) {
    if (!settings.gameRumble || !ok) return
    val level = maxOf(big, small * 3 / 4)
    val now = SystemClock.elapsedRealtime()
    if (level < 8) {
      if (lastRumbleLevel >= 8) {
        runCatching { vibrator?.cancel() }
        rumbleUntil = 0L
      }
      lastRumbleLevel = level
      return
    }
    val changed = kotlin.math.abs(level - lastRumbleLevel) > 24
    if (!changed && now < rumbleUntil - 40) return
    lastRumbleLevel = level
    rumbleUntil = now + 150
    val v = vibrator ?: return
    val amp = if (v.hasAmplitudeControl()) level.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
    runCatching { v.vibrate(VibrationEffect.createOneShot(150, amp)) }
  }

  fun stopRumble() {
    if (lastRumbleLevel >= 8) runCatching { vibrator?.cancel() }
    lastRumbleLevel = 0
    rumbleUntil = 0L
  }
}
