package com.anandu.phonewheel

import java.util.concurrent.atomic.AtomicInteger

/**
 * What the player is doing right now. The UI and the tilt sensor write it,
 * and the network loop reads it 60 times a second. Plain @Volatile fields are enough
 * because each value has one writer.
 */
class ControllerState {
  /** Steering from -1 (full left) to 1 (full right). */
  @Volatile var steer: Float = 0f
  /** Pedals from 0 to 1. */
  @Volatile var throttle: Float = 0f
  @Volatile var brake: Float = 0f
  private val buttons = AtomicInteger(0)

  fun setButton(bit: Int, down: Boolean) {
    while (true) {
      val old = buttons.get()
      val new = if (down) old or (1 shl bit) else old and (1 shl bit).inv()
      if (buttons.compareAndSet(old, new)) return
    }
  }

  fun buttonBits(): Int = buttons.get()

  fun releaseAll() {
    throttle = 0f
    brake = 0f
    buttons.set(0)
  }
}
