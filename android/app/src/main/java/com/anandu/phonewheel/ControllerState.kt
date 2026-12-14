package com.anandu.phonewheel

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * What the player is doing right now, as a full Xbox controller. The UI and the tilt sensor
 * write it, and the network loop reads it 60 times a second.
 *
 * Racing layouts use the same fields: steering is the left stick's X, gas is the right
 * trigger and brake is the left trigger (Forza's default controls).
 *
 * Buttons and triggers can be held by several on-screen controls at once (for example two
 * buttons you mapped to A in the editor). Each control presses through its own [source] number,
 * so letting go of one never releases the other.
 */
class ControllerState {
  /** Sticks from -1 to 1. Up and right are positive. */
  @Volatile var lx: Float = 0f
  @Volatile var ly: Float = 0f
  @Volatile var rx: Float = 0f
  @Volatile var ry: Float = 0f
  /** Triggers from 0 to 1 set directly. Use [leftTrigger] and [rightTrigger] to read the total. */
  @Volatile var lt: Float = 0f
  @Volatile var rt: Float = 0f
  private val buttons = AtomicInteger(0)
  private val sourceButtons = ConcurrentHashMap<Int, Int>()
  private val sourceLt = ConcurrentHashMap<Int, Float>()
  private val sourceRt = ConcurrentHashMap<Int, Float>()

  fun setButton(bit: Int, down: Boolean) {
    while (true) {
      val old = buttons.get()
      val new = if (down) old or (1 shl bit) else old and (1 shl bit).inv()
      if (buttons.compareAndSet(old, new)) return
    }
  }

  /** Presses or releases [bit] for one on-screen control. */
  fun setButtonFrom(source: Int, bit: Int, down: Boolean) {
    sourceButtons.compute(source) { _, old ->
      val o = old ?: 0
      val n = if (down) o or (1 shl bit) else o and (1 shl bit).inv()
      if (n == 0) null else n
    }
  }

  /** Sets the left or right trigger (0 to 1) for one on-screen control. */
  fun setTriggerFrom(source: Int, left: Boolean, value: Float) {
    val map = if (left) sourceLt else sourceRt
    if (value <= 0f) map.remove(source) else map[source] = value.coerceIn(0f, 1f)
  }

  /** Lets go of everything one on-screen control was holding. */
  fun releaseSource(source: Int) {
    sourceButtons.remove(source)
    sourceLt.remove(source)
    sourceRt.remove(source)
  }

  fun buttonBits(): Int {
    var b = buttons.get()
    for (v in sourceButtons.values) b = b or v
    return b
  }

  fun leftTrigger(): Float {
    var v = lt
    for (x in sourceLt.values) if (x > v) v = x
    return v.coerceIn(0f, 1f)
  }

  fun rightTrigger(): Float {
    var v = rt
    for (x in sourceRt.values) if (x > v) v = x
    return v.coerceIn(0f, 1f)
  }

  /** Lets go of every stick, trigger and button. */
  fun releaseAll() {
    lx = 0f; ly = 0f; rx = 0f; ry = 0f
    lt = 0f; rt = 0f
    buttons.set(0)
    sourceButtons.clear()
    sourceLt.clear()
    sourceRt.clear()
  }
}
