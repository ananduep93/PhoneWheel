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
import kotlin.math.pow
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

  private var running = false
  private var rawAngle = 0f
  private var centerAngle = 0f
  private var smoothed = 0f

  /** Only the Tilt layout steers with the sensor. Other layouts steer with touch. */
  @Volatile var active: Boolean = false
    set(v) {
      field = v
      if (v) start() else stop()
    }

  /** The current tilt in degrees after recentering, for the on-screen indicator. */
  private val _angle = MutableStateFlow(0f)
  val angle: StateFlow<Float> = _angle

  val available: Boolean get() = sensor != null

  /** Called when the app comes back to the screen. Does nothing unless the Tilt layout is on. */
  fun resume() {
    if (active) start()
  }

  fun start() {
    if (running || !active) return
    sensor?.let { running = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
  }

  fun stop() {
    if (running) sensorManager.unregisterListener(this)
    running = false
    smoothed = 0f
    _angle.value = 0f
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

    // Smoothing removes sensor shake. More smoothing = calmer but a little slower.
    val follow = 1f - settings.tiltSmoothing
    smoothed += (deg - smoothed) * follow.coerceIn(0.1f, 1f)
    _angle.value = smoothed

    if (!active) return
    val dead = settings.deadZoneDeg
    val maxDeg = settings.maxTiltDeg
    val linear = ((abs(smoothed) - dead).coerceAtLeast(0f) / (maxDeg - dead).coerceAtLeast(1f)).coerceAtMost(1f)
    // The curve makes the middle gentler, so small wobbles don't jerk the car.
    val shaped = linear.pow(settings.tiltCurve)
    state.lx = sign(smoothed) * shaped
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
