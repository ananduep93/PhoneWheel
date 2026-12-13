package com.anandu.phonewheel

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The small language the phone and the laptop helper speak over UDP.
 * The Windows helper (windows/PhoneWheelHelper/Protocol.cs) must match this file exactly.
 *
 * Text messages (discovery and pairing):
 *   phone  -> broadcast:47810  "PW1?DISCOVER"
 *   helper -> phone            "PW1!HERE|<laptop name>|47811|<helper protocol>"   (protocol missing = 1)
 *   phone  -> helper:47811     "PW1?PAIR|<6-digit code>|<phone name>|2"
 *   helper -> phone            "PW1!OK|<16 hex chars token>|2"  or  "PW1!BAD|<tries left>"  or  "PW1!LOCKED"
 *
 * The "|2" at the end of PAIR says this phone speaks protocol 2. A helper from v1.2 or newer then
 * answers "OK|token|2". An older helper answers "OK|token" with no number: this app then says
 * goodbye at once and asks you to update the helper. A new helper still serves old phones (protocol 1).
 *
 * Binary messages, little-endian:
 *   input v1 (28 bytes, old phones): 'P' 'W' 1 0x10 | token[8] | seq u32 | phoneTimeMs u32 | steer i16 |
 *                      throttle u8 | brake u8 | buttons u16 | lastRoundTripMs u16
 *   input v2 (36 bytes): 'P' 'W' 1 0x13 | token[8] | seq u32 | phoneTimeMs u32 |
 *                      leftX i16 | leftY i16 | rightX i16 | rightY i16 | leftTrigger u8 | rightTrigger u8 |
 *                      buttons u16 | lastRoundTripMs u16 | layout u8 | flags u8 (0)
 *   ack (12 + n bytes): 'P' 'W' 1 0x11 | phoneTimeMs u32 | game kind u8 | rumble big u8 | rumble small u8 |
 *                      name length n u8 | game name (UTF-8, n bytes)
 *                      (old helpers send only the first 8 bytes; old phones read only those)
 *   bye (12 bytes):   'P' 'W' 1 0x12 | token[8]
 *
 * Stick values: -32767..32767, up and right are positive (like a real Xbox pad).
 */
object Protocol {
  const val DISCOVERY_PORT = 47810
  const val CONTROL_PORT = 47811

  /** The protocol this app speaks. */
  const val PROTOCOL_VERSION = 2

  const val DISCOVER = "PW1?DISCOVER"
  const val HERE = "PW1!HERE|"
  const val PAIR = "PW1?PAIR|"
  const val PAIR_OK = "PW1!OK|"
  const val PAIR_BAD = "PW1!BAD|"
  const val PAIR_LOCKED = "PW1!LOCKED"

  private const val VERSION: Byte = 1
  private const val TYPE_ACK: Byte = 0x11
  private const val TYPE_BYE: Byte = 0x12
  private const val TYPE_INPUT2: Byte = 0x13
  const val INPUT2_SIZE = 36

  /** What the laptop says is in front on its screen. */
  object GameKind {
    const val NONE = 0     // desktop, a browser, the helper itself: keep the current layout
    const val RACING = 1
    const val OTHER = 2    // a game that isn't a racing game (FIFA / FC and so on)
  }

  /** Bit positions in the buttons field. Each maps to one Xbox 360 button on the laptop. */
  object Btn {
    const val A = 0
    const val B = 1
    const val X = 2
    const val Y = 3
    const val LB = 4
    const val RB = 5
    const val BACK = 6       // View button
    const val START = 7      // Menu button
    const val LS = 8         // left stick click
    const val RS = 9         // right stick click
    const val UP = 10
    const val DOWN = 11
    const val LEFT = 12
    const val RIGHT = 13
    const val GUIDE = 14     // Xbox button
  }

  fun encodeInput2(
    out: ByteArray,
    token: ByteArray,
    seq: Int,
    phoneTimeMs: Int,
    lx: Short,
    ly: Short,
    rx: Short,
    ry: Short,
    lt: Int,
    rt: Int,
    buttons: Int,
    lastRoundTripMs: Int,
    layout: Int,
  ) {
    val b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    b.put('P'.code.toByte()).put('W'.code.toByte()).put(VERSION).put(TYPE_INPUT2)
    b.put(token, 0, 8)
    b.putInt(seq)
    b.putInt(phoneTimeMs)
    b.putShort(lx)
    b.putShort(ly)
    b.putShort(rx)
    b.putShort(ry)
    b.put(lt.coerceIn(0, 255).toByte())
    b.put(rt.coerceIn(0, 255).toByte())
    b.putShort(buttons.toShort())
    b.putShort(lastRoundTripMs.coerceIn(0, 65535).toShort())
    b.put(layout.coerceIn(0, 255).toByte())
    b.put(0)
  }

  fun encodeBye(token: ByteArray): ByteArray {
    val out = ByteArray(12)
    out[0] = 'P'.code.toByte(); out[1] = 'W'.code.toByte(); out[2] = VERSION; out[3] = TYPE_BYE
    System.arraycopy(token, 0, out, 4, 8)
    return out
  }

  /** What one ack from the laptop says. */
  data class Ack(
    val phoneTimeMs: Int,
    val gameKind: Int,
    val rumbleBig: Int,
    val rumbleSmall: Int,
    val gameName: String,
  )

  /** Reads an ack, or returns null if [data] isn't one. */
  fun decodeAck(data: ByteArray, length: Int): Ack? {
    if (length < 8) return null
    if (data[0] != 'P'.code.toByte() || data[1] != 'W'.code.toByte() || data[2] != VERSION || data[3] != TYPE_ACK) return null
    val time = ByteBuffer.wrap(data, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
    if (length < 12) return Ack(time, GameKind.NONE, 0, 0, "")
    val kind = data[8].toInt() and 0xFF
    val big = data[9].toInt() and 0xFF
    val small = data[10].toInt() and 0xFF
    val n = (data[11].toInt() and 0xFF).coerceAtMost(length - 12)
    val name = if (n > 0) String(data, 12, n, Charsets.UTF_8) else ""
    return Ack(time, kind, big, small, name)
  }

  fun hexToBytes(hex: String): ByteArray? {
    if (hex.length != 16 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return ByteArray(8) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
  }
}
