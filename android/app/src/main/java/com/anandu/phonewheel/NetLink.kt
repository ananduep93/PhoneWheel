package com.anandu.phonewheel

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class FoundLaptop(val name: String, val address: InetAddress, val port: Int) {
  val ip: String get() = address.hostAddress ?: "?"
}

sealed interface LinkStatus {
  data object Idle : LinkStatus
  data class Driving(val laptopName: String, val signalOk: Boolean) : LinkStatus
}

/** What a search found, and the reason it found nothing when the phone itself blocked it. */
/** What the laptop says is in front on its screen right now. */
data class GameInfo(val kind: Int, val name: String)

data class DiscoverResult(val laptops: List<FoundLaptop>, val error: Throwable? = null)

sealed interface PairResult {
  data object Ok : PairResult
  data class WrongCode(val triesLeft: Int) : PairResult
  data object Locked : PairResult
  data object NoAnswer : PairResult
  /** The laptop runs a PhoneWheel Helper older than v1.2, which can't do the new layouts. */
  data object OldHelper : PairResult
  data class Failed(val message: String, val cause: Throwable? = null) : PairResult
}

/**
 * Everything to do with the network: finding the laptop, pairing with the code,
 * and sending the controller state about 60 times a second over UDP.
 */
class NetLink(context: Context, private val state: ControllerState) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Idle)
  val status: StateFlow<LinkStatus> = _status

  /** Smoothed round trip phone -> laptop -> phone in milliseconds, or -1 when unknown. */
  private val _roundTripMs = MutableStateFlow(-1)
  val roundTripMs: StateFlow<Int> = _roundTripMs

  /** The game in front on the laptop, as the helper last reported it. */
  private val _game = MutableStateFlow(GameInfo(Protocol.GameKind.NONE, ""))
  val game: StateFlow<GameInfo> = _game

  /** Called (on a network thread) with the game's rumble motors, 0..255 each, about 60 times a second. */
  @Volatile var onRumble: ((big: Int, small: Int) -> Unit)? = null

  /** The layout on screen, sent to the laptop so its window can show it. */
  @Volatile var layoutId: Int = 0

  private var socket: DatagramSocket? = null
  private var token: ByteArray? = null
  private var laptop: FoundLaptop? = null
  private var driveJobs: List<Job> = emptyList()
  private var wifiLock: WifiManager.WifiLock? = null
  private val seq = java.util.concurrent.atomic.AtomicInteger(0)

  /** Shouts on the Wi-Fi for about two seconds and returns every laptop helper that answered. */
  suspend fun discover(): DiscoverResult = withContext(Dispatchers.IO) {
    val found = LinkedHashMap<String, FoundLaptop>()
    var sendError: Throwable? = null
    var anySent = false
    DatagramSocket().use { s ->
      LocalNetwork.bindToWifi(appContext, s, null)
      s.broadcast = true
      s.soTimeout = 200
      val msg = Protocol.DISCOVER.toByteArray()
      val targets = broadcastAddresses()
      val buf = ByteArray(512)
      val end = SystemClock.elapsedRealtime() + 2000
      var nextShout = 0L
      while (SystemClock.elapsedRealtime() < end) {
        val now = SystemClock.elapsedRealtime()
        if (now >= nextShout) {
          for (t in targets) {
            runCatching { s.send(DatagramPacket(msg, msg.size, t, Protocol.DISCOVERY_PORT)) }
              .onSuccess { anySent = true }
              .onFailure { if (sendError == null) sendError = it }
          }
          nextShout = now + 500
        }
        val p = DatagramPacket(buf, buf.size)
        try {
          s.receive(p)
        } catch (_: SocketTimeoutException) {
          continue
        }
        val text = String(p.data, 0, p.length, Charsets.UTF_8)
        if (!text.startsWith(Protocol.HERE)) continue
        val parts = text.removePrefix(Protocol.HERE).split('|')
        val name = parts.getOrNull(0)?.take(40)?.ifBlank { null } ?: "Laptop"
        val port = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: Protocol.CONTROL_PORT
        val addr = p.address ?: continue
        found[addr.hostAddress ?: continue] = FoundLaptop(name, addr, port)
      }
    }
    DiscoverResult(found.values.toList(), if (anySent) null else sendError)
  }

  /** Sends the pairing code to the laptop. On success the link is ready for [startDriving]. */
  suspend fun pair(target: FoundLaptop, code: String): PairResult = withContext(Dispatchers.IO) {
    stopDriving()
    val s = try {
      DatagramSocket()
    } catch (e: Exception) {
      return@withContext PairResult.Failed(LocalNetwork.explain(appContext, e), e)
    }
    LocalNetwork.bindToWifi(appContext, s, target.address)
    s.soTimeout = 700
    val phoneName = Build.MODEL.replace("|", " ").take(40)
    // The "|2" at the end tells the helper this phone speaks protocol 2.
    val msg = (Protocol.PAIR + code.trim() + "|" + phoneName + "|" + Protocol.PROTOCOL_VERSION).toByteArray()
    val buf = ByteArray(256)
    repeat(4) {
      try {
        s.send(DatagramPacket(msg, msg.size, target.address, target.port))
        val p = DatagramPacket(buf, buf.size)
        s.receive(p)
        if (p.address != target.address) return@repeat
        val text = String(p.data, 0, p.length, Charsets.UTF_8)
        when {
          text.startsWith(Protocol.PAIR_OK) -> {
            val parts = text.removePrefix(Protocol.PAIR_OK).trim().split('|')
            val t = Protocol.hexToBytes(parts[0].trim())
              ?: return@withContext PairResult.Failed("The laptop sent a bad reply").also { s.close() }
            val helperVersion = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 1
            if (helperVersion < Protocol.PROTOCOL_VERSION) {
              // An older helper paired us, but it only knows the old 28-byte input. Say goodbye
              // so it doesn't wait for us, and ask for the new helper.
              val bye = Protocol.encodeBye(t)
              repeat(2) { runCatching { s.send(DatagramPacket(bye, bye.size, target.address, target.port)) } }
              s.close()
              return@withContext PairResult.OldHelper
            }
            socket = s
            token = t
            seq.set(0)
            laptop = target
            return@withContext PairResult.Ok
          }
          text.startsWith(Protocol.PAIR_BAD) -> {
            s.close()
            val left = text.removePrefix(Protocol.PAIR_BAD).trim().toIntOrNull() ?: 0
            return@withContext PairResult.WrongCode(left)
          }
          text.startsWith(Protocol.PAIR_LOCKED) -> {
            s.close()
            return@withContext PairResult.Locked
          }
        }
      } catch (_: SocketTimeoutException) {
        // try again
      } catch (e: Exception) {
        s.close()
        return@withContext PairResult.Failed(LocalNetwork.explain(appContext, e), e)
      }
    }
    s.close()
    PairResult.NoAnswer
  }

  /** Starts the 60-per-second send loop and the loop that times the laptop's replies. */
  fun startDriving() {
    val s = socket ?: return
    val t = token ?: return
    val target = laptop ?: return
    if (driveJobs.any { it.isActive }) return
    acquireWifiLock()
    s.soTimeout = 300
    _status.value = LinkStatus.Driving(target.name, signalOk = true)
    val lastAckAt = AtomicLong(SystemClock.elapsedRealtime())

    val sender = scope.launch {
      val out = ByteArray(Protocol.INPUT2_SIZE)
      val periodNs = 16_666_667L // 60 per second
      var next = System.nanoTime()
      while (isActive) {
        Protocol.encodeInput2(
          out, t, seq.incrementAndGet(),
          phoneTimeMs = SystemClock.elapsedRealtime().toInt(),
          lx = axis(state.lx),
          ly = axis(state.ly),
          rx = axis(state.rx),
          ry = axis(state.ry),
          lt = (state.lt.coerceIn(0f, 1f) * 255f).roundToInt(),
          rt = (state.rt.coerceIn(0f, 1f) * 255f).roundToInt(),
          buttons = state.buttonBits(),
          lastRoundTripMs = _roundTripMs.value.coerceAtLeast(0),
          layout = layoutId,
        )
        runCatching { s.send(DatagramPacket(out, out.size, target.address, target.port)) }

        val ok = SystemClock.elapsedRealtime() - lastAckAt.get() < 1500
        val cur = _status.value
        if (cur is LinkStatus.Driving && cur.signalOk != ok) _status.value = cur.copy(signalOk = ok)

        next += periodNs
        val waitNs = next - System.nanoTime()
        if (waitNs > 0) delay(waitNs / 1_000_000L) else next = System.nanoTime()
      }
    }

    val receiver = scope.launch {
      val buf = ByteArray(64)
      var smoothed = -1f
      while (isActive) {
        val p = DatagramPacket(buf, buf.size)
        try {
          s.receive(p)
        } catch (_: SocketTimeoutException) {
          continue
        } catch (_: Exception) {
          if (s.isClosed) break else continue
        }
        if (p.address != target.address) continue
        val ack = Protocol.decodeAck(p.data, p.length) ?: continue
        val rtt = SystemClock.elapsedRealtime().toInt() - ack.phoneTimeMs
        if (rtt < 0 || rtt > 5000) continue
        val g = _game.value
        if (g.kind != ack.gameKind || g.name != ack.gameName) _game.value = GameInfo(ack.gameKind, ack.gameName)
        onRumble?.invoke(ack.rumbleBig, ack.rumbleSmall)
        lastAckAt.set(SystemClock.elapsedRealtime())
        smoothed = if (smoothed < 0) rtt.toFloat() else smoothed * 0.9f + rtt * 0.1f
        _roundTripMs.value = smoothed.roundToInt()
      }
    }
    driveJobs = listOf(sender, receiver)
  }

  /** Stops sending (for example when the app goes to the background) but keeps the pairing. */
  fun stopDriving() {
    val wasDriving = driveJobs.any { it.isActive }
    driveJobs.forEach { it.cancel() }
    driveJobs = emptyList()
    val s = socket
    val t = token
    val target = laptop
    if (wasDriving && s != null && t != null && target != null) {
      // One last "hands off" message so the car stops at once instead of after the laptop's timeout.
      scope.launch {
        val out = ByteArray(Protocol.INPUT2_SIZE)
        repeat(2) {
          Protocol.encodeInput2(out, t, seq.incrementAndGet(), SystemClock.elapsedRealtime().toInt(), 0, 0, 0, 0, 0, 0, 0, 0, layoutId)
          runCatching { s.send(DatagramPacket(out, out.size, target.address, target.port)) }
        }
      }
    }
    releaseWifiLock()
    onRumble?.invoke(0, 0)
    if (_status.value is LinkStatus.Driving) _status.value = LinkStatus.Idle
  }

  val isPaired: Boolean get() = socket != null && token != null

  /** Tells the laptop we are leaving, so it lets go of every pedal and button at once. */
  fun disconnect() {
    stopDriving()
    val s = socket
    val t = token
    val target = laptop
    socket = null
    token = null
    laptop = null
    _roundTripMs.value = -1
    _game.value = GameInfo(Protocol.GameKind.NONE, "")
    if (s != null && t != null && target != null) {
      scope.launch {
        val bye = Protocol.encodeBye(t)
        repeat(3) { runCatching { s.send(DatagramPacket(bye, bye.size, target.address, target.port)) } }
        s.close()
      }
    }
  }

  private fun axis(v: Float): Short = (v.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()

  private fun broadcastAddresses(): List<InetAddress> {
    val list = mutableListOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
    runCatching {
      for (nif in NetworkInterface.getNetworkInterfaces()) {
        if (!nif.isUp || nif.isLoopback) continue
        for (ia in nif.interfaceAddresses) {
          if (ia.address is Inet4Address) ia.broadcast?.let { list += it }
        }
      }
    }
    return list.distinct()
  }

  @Suppress("DEPRECATION")
  private fun acquireWifiLock() {
    if (wifiLock?.isHeld == true) return
    val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
    val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
    wifiLock = runCatching { wm.createWifiLock(mode, "PhoneWheel").apply { setReferenceCounted(false); acquire() } }.getOrNull()
  }

  private fun releaseWifiLock() {
    runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    wifiLock = null
  }
}
