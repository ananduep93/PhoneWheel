package com.anandu.phonewheel

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign

/**
 * Turns the phone into a steering wheel. Hold it in landscape like a wheel and
 * rotate it left or right. Uses the gravity sensor (built from the gyroscope and
 * accelerometer), and the plain accelerometer on phones that lack it.
 */
class TiltSteering(
  private val context: Context,
  private val state: ControllerState,
  private val settings: SettingsStore,
) : SensorEventListener {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val sensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  private var rawAngle = 0f
  private var centerAngle = 0f
  private var smoothed = 0f

  /** The current tilt in degrees after recentering, for the on-screen indicator. */
  private val _angle = MutableStateFlow(0f)
  val angle: StateFlow<Float> = _angle

  val available: Boolean get() = sensor != null

  fun start() {
    sensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
  }

  fun stop() {
    sensorManager.unregisterListener(this)
    state.steer = 0f
  }

  /** Makes the way you hold the phone right now count as "straight ahead". */
  fun recenter() {
    centerAngle = rawAngle
    smoothed = 0f
  }

  override fun onSensorChanged(event: SensorEvent) {
    val gx = event.values[0]
    val gy = event.values[1]
    // Turn the sensor's axes into the screen's axes for the way the phone is held.
    val rotation = ContextCompat.getDisplayOrDefault(context).rotation
    val (sx, sy) = when (rotation) {
      Surface.ROTATION_90 -> -gy to -gx
      Surface.ROTATION_270 -> gy to gx
      Surface.ROTATION_180 -> -gx to -gy
      else -> gx to gy
    }
    // Angle of "up" in the screen's plane. Turning the phone clockwise (steering right) makes it positive.
    rawAngle = Math.toDegrees(atan2(-sx.toDouble(), sy.toDouble())).toFloat()

    var deg = rawAngle - centerAngle
    if (deg > 180f) deg -= 360f
    if (deg < -180f) deg += 360f
    if (settings.invertSteering) deg = -deg

    // Light smoothing removes sensor shake without adding noticeable delay.
    smoothed += (deg - smoothed) * 0.5f
    _angle.value = smoothed

    val dead = settings.deadZoneDeg
    val maxDeg = settings.maxTiltDeg
    val mag = (abs(smoothed) - dead).coerceAtLeast(0f) / (maxDeg - dead).coerceAtLeast(1f)
    state.steer = if (settings.tiltEnabled) (sign(smoothed) * mag.coerceAtMost(1f)) else state.steer
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
