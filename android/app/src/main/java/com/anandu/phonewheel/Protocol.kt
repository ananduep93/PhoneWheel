package com.anandu.phonewheel

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The small language the phone and the laptop helper speak over UDP.
 * The Windows helper (windows/PhoneWheelHelper/Protocol.cs) must match this file exactly.
 *
 * Text messages (discovery and pairing):
 *   phone  -> broadcast:47810  "PW1?DISCOVER"
 *   helper -> phone            "PW1!HERE|<laptop name>|47811"
 *   phone  -> helper:47811     "PW1?PAIR|<6-digit code>|<phone name>"
 *   helper -> phone            "PW1!OK|<16 hex chars token>"  or  "PW1!BAD|<tries left>"  or  "PW1!LOCKED"
 *
 * Binary messages (driving), little-endian:
 *   input  (28 bytes): 'P' 'W' 1 0x10 | token[8] | seq u32 | phoneTimeMs u32 | steer i16 |
 *                      throttle u8 | brake u8 | buttons u16 | lastRoundTripMs u16
 *   ack    (8 bytes):  'P' 'W' 1 0x11 | phoneTimeMs u32 (echoed back so the phone can time the round trip)
 *   bye    (12 bytes): 'P' 'W' 1 0x12 | token[8]
 */
object Protocol {
  const val DISCOVERY_PORT = 47810
  const val CONTROL_PORT = 47811

  const val DISCOVER = "PW1?DISCOVER"
  const val HERE = "PW1!HERE|"
  const val PAIR = "PW1?PAIR|"
  const val PAIR_OK = "PW1!OK|"
  const val PAIR_BAD = "PW1!BAD|"
  const val PAIR_LOCKED = "PW1!LOCKED"

  private const val VERSION: Byte = 1
  private const val TYPE_INPUT: Byte = 0x10
  private const val TYPE_ACK: Byte = 0x11
  private const val TYPE_BYE: Byte = 0x12
  const val INPUT_SIZE = 28

  /** Bit positions in the buttons field. Each maps to one Xbox 360 button on the laptop. */
  object Btn {
    const val A = 0          // Handbrake
    const val B = 1          // Gear up
    const val X = 2          // Gear down
    const val Y = 3          // Rewind
    const val LB = 4         // Clutch
    const val RB = 5         // Camera
    const val BACK = 6       // Map (View button)
    const val START = 7      // Pause (Menu button)
    const val LS = 8         // Horn (left stick click)
    const val RS = 9         // Look back (right stick click)
    const val UP = 10
    const val DOWN = 11
    const val LEFT = 12
    const val RIGHT = 13
  }

  fun encodeInput(
    out: ByteArray,
    token: ByteArray,
    seq: Int,
    phoneTimeMs: Int,
    steer: Short,
    throttle: Int,
    brake: Int,
    buttons: Int,
    lastRoundTripMs: Int,
  ) {
    val b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    b.put('P'.code.toByte()).put('W'.code.toByte()).put(VERSION).put(TYPE_INPUT)
    b.put(token, 0, 8)
    b.putInt(seq)
    b.putInt(phoneTimeMs)
    b.putShort(steer)
    b.put(throttle.coerceIn(0, 255).toByte())
    b.put(brake.coerceIn(0, 255).toByte())
    b.putShort(buttons.toShort())
    b.putShort(lastRoundTripMs.coerceIn(0, 65535).toShort())
  }

  fun encodeBye(token: ByteArray): ByteArray {
    val out = ByteArray(12)
    out[0] = 'P'.code.toByte(); out[1] = 'W'.code.toByte(); out[2] = VERSION; out[3] = TYPE_BYE
    System.arraycopy(token, 0, out, 4, 8)
    return out
  }

  /** Returns the echoed phone time if [data] is an ack, otherwise null. */
  fun decodeAck(data: ByteArray, length: Int): Int? {
    if (length < 8) return null
    if (data[0] != 'P'.code.toByte() || data[1] != 'W'.code.toByte() || data[2] != VERSION || data[3] != TYPE_ACK) return null
    return ByteBuffer.wrap(data, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
  }

  fun hexToBytes(hex: String): ByteArray? {
    if (hex.length != 16 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return ByteArray(8) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
  }
}
