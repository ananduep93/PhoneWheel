package com.anandu.phonewheel

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.anandu.phonewheel.ui.ConnectScreen
import com.anandu.phonewheel.ui.DriveScreen
import com.anandu.phonewheel.update.UpdatePrompt

class MainActivity : ComponentActivity() {
  private lateinit var settings: SettingsStore
  private val state = ControllerState()
  private lateinit var net: NetLink
  private lateinit var tilt: TiltSteering
  private lateinit var haptics: Haptics
  private var driving by mutableStateOf(false)
  private var layout by mutableStateOf(ControlLayout.TILT)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    settings = SettingsStore(this)
    net = NetLink(this, state)
    tilt = TiltSteering(this, state, settings)
    haptics = Haptics(this, settings)
    layout = settings.layout.let { if (it == ControlLayout.TILT && !tilt.available) ControlLayout.WHEEL else it }
    net.layoutId = layout.id
    net.onRumble = { big, small -> if (settings.gameRumble) haptics.rumble(big, small) }

    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
      hide(WindowInsetsCompat.Type.systemBars())
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    setContent {
      MaterialTheme(
        colorScheme = darkColorScheme(
          primary = Color(0xFFFF6A13),
          background = Color(0xFF0E1116),
          surface = Color(0xFF171B22),
        ),
      ) {
        if (driving) {
          DriveScreen(
            state = state,
            net = net,
            tilt = tilt,
            haptics = haptics,
            settings = settings,
            layout = layout,
            onLayoutChange = { changeLayout(it) },
            onDisconnect = {
              stopInput()
              net.disconnect()
              driving = false
            },
          )
        } else {
          ConnectScreen(
            net = net,
            settings = settings,
            onPaired = {
              driving = true
              startInput()
            },
          )
          // Never pops up while driving: only on the connect screen.
          UpdatePrompt()
        }
      }
    }
  }

  private fun changeLayout(next: ControlLayout) {
    // Let go of every button and stick first, so nothing stays held across layouts.
    state.releaseAll()
    layout = next
    settings.layout = next
    net.layoutId = next.id
    tilt.active = driving && next == ControlLayout.TILT
    haptics.bump()
  }

  private fun startInput() {
    tilt.active = layout == ControlLayout.TILT
    tilt.resume()
    net.startDriving()
  }

  private fun stopInput() {
    tilt.stop()
    haptics.stopRumble()
    state.releaseAll()
    net.stopDriving()
  }

  override fun onResume() {
    super.onResume()
    if (driving && net.isPaired) startInput()
  }

  override fun onPause() {
    // Let go of everything when the app leaves the screen, so the car never keeps accelerating.
    if (driving) stopInput()
    super.onPause()
  }

  override fun onDestroy() {
    if (isFinishing) net.disconnect()
    super.onDestroy()
  }
}
