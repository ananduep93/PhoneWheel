package com.anandu.phonewheel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.system.ErrnoException
import android.system.OsConstants
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Android 17 (API 37) blocks every app that targets it from talking to devices on the local
 * network (your laptop) until the user allows the "Nearby devices" permission. Without it, each
 * UDP send fails with "sendto failed: EPERM (Operation not permitted)".
 * See https://developer.android.com/privacy-and-security/local-network-permission
 */
object LocalNetwork {
  /** Written as text so the app also builds against SDKs that don't name it yet. */
  const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

  /** Phones before Android 17 don't have the permission and don't need it. */
  val needsPermission: Boolean get() = Build.VERSION.SDK_INT >= 37

  fun hasPermission(context: Context): Boolean =
    !needsPermission || context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

  /** Opens this app's page in Android Settings, where Permissions -> Nearby devices lives. */
  fun openAppSettings(context: Context) {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  /**
   * The Wi-Fi network the laptop is on. When the Wi-Fi has no internet (a college network that
   * needs a login, or a hotspot), Android may send everything over mobile data instead, so the
   * sockets are tied to the Wi-Fi network explicitly.
   */
  fun wifiNetworkFor(context: Context, target: InetAddress?): Network? {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
    @Suppress("DEPRECATION")
    val wifi = cm.allNetworks.filter { n ->
      val caps = cm.getNetworkCapabilities(n) ?: return@filter false
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
    if (wifi.isEmpty()) return null
    if (target == null) return wifi.first()
    // Prefer the Wi-Fi network whose address range contains the laptop's address.
    return wifi.firstOrNull { n ->
      cm.getLinkProperties(n)?.linkAddresses?.any { la ->
        val a = la.address
        a is Inet4Address && target is Inet4Address && sameSubnet(a, target, la.prefixLength)
      } == true
    }
  }

  /** Ties [socket] to the Wi-Fi network when there is a matching one. Never throws. */
  fun bindToWifi(context: Context, socket: DatagramSocket, target: InetAddress?) {
    val n = wifiNetworkFor(context, target) ?: return
    runCatching { n.bindSocket(socket) }
  }

  fun isVpnOn(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val active = cm.activeNetwork ?: return false
    return cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
  }

  fun isOnWifi(context: Context): Boolean = wifiNetworkFor(context, null) != null

  /** True when Android refused the send itself (not the laptop, not the Wi-Fi). */
  fun isPermissionDenied(e: Throwable): Boolean {
    var t: Throwable? = e
    while (t != null) {
      if (t is ErrnoException && t.errno == OsConstants.EPERM) return true
      if (t.message?.contains("EPERM") == true) return true
      t = t.cause
    }
    return false
  }

  private fun isUnreachable(e: Throwable): Boolean {
    var t: Throwable? = e
    while (t != null) {
      if (t is ErrnoException && (t.errno == OsConstants.ENETUNREACH || t.errno == OsConstants.EHOSTUNREACH)) return true
      val m = t.message ?: ""
      if ("ENETUNREACH" in m || "EHOSTUNREACH" in m) return true
      t = t.cause
    }
    return false
  }

  /** Turns a network error into words that say what to do. */
  fun explain(context: Context, e: Throwable): String = when {
    isPermissionDenied(e) && !hasPermission(context) ->
      "PhoneWheel isn't allowed to reach devices on your Wi-Fi. Tap \"Allow Nearby devices\" below, " +
        "or open Settings → Apps → PhoneWheel → Permissions → Nearby devices → Allow."
    isPermissionDenied(e) && isVpnOn(context) ->
      "Your phone blocked the connection because a VPN or firewall app is on. Turn it off (or let " +
        "PhoneWheel bypass it), then try again."
    isPermissionDenied(e) ->
      "Your phone blocked PhoneWheel from using the network. Check Settings → Apps → PhoneWheel: allow " +
        "Nearby devices, and make sure Wi-Fi data isn't turned off for the app. A VPN, firewall or " +
        "ad-blocker app can also cause this."
    isUnreachable(e) && !isOnWifi(context) ->
      "Your phone isn't on Wi-Fi. Connect it to the same Wi-Fi as the laptop (or connect the laptop " +
        "to your phone's hotspot), then try again."
    isUnreachable(e) ->
      "The phone can't reach that address. Check the address in PhoneWheel Helper and that both are " +
        "on the same Wi-Fi."
    else -> "Couldn't connect: ${e.message ?: "network error"}"
  }

  private fun sameSubnet(a: Inet4Address, b: Inet4Address, prefix: Int): Boolean {
    if (prefix !in 0..32) return false
    val x = a.address.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
    val y = b.address.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
    val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
    return (x and mask) == (y and mask)
  }
}
