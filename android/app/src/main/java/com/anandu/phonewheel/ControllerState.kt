package com.anandu.phonewheel

import java.util.concurrent.atomic.AtomicInteger

/**
 * What the player is doing right now, as a full Xbox controller. The UI and the tilt sensor
 * write it, and the network loop reads it 60 times a second.
 *
 * Racing layouts use the same fields: steering is the left stick's X, gas is the right
 * trigger and brake is the left trigger (Forza's default controls).
 */
class ControllerState {
  /** Sticks from -1 to 1. Up and right are positive. */
  @Volatile var lx: Float = 0f
  @Volatile var ly: Float = 0f
  @Volatile var rx: Float = 0f
  @Volatile var ry: Float = 0f
  /** Triggers from 0 to 1. Right trigger = gas, left trigger = brake in racing games. */
  @Volatile var lt: Float = 0f
  @Volatile var rt: Float = 0f
  private val buttons = AtomicInteger(0)

  fun setButton(bit: Int, down: Boolean) {
    while (true) {
      val old = buttons.get()
      val new = if (down) old or (1 shl bit) else old and (1 shl bit).inv()
      if (buttons.compareAndSet(old, new)) return
    }
  }

  fun buttonBits(): Int = buttons.get()

  /** Lets go of every stick, trigger and button. */
  fun releaseAll() {
    lx = 0f; ly = 0f; rx = 0f; ry = 0f
    lt = 0f; rt = 0f
    buttons.set(0)
  }
}
