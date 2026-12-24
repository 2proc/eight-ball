package dev.eightball.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import dev.eightball.physics.MotionInput
import dev.eightball.physics.Vec3

/**
 * Reads the phone's motion and reports it in screen coordinates (x right, y up, z toward the
 * viewer) for the current display rotation.
 *
 * Uses the fused gravity and linear acceleration sensors when the phone has them; otherwise
 * splits the raw accelerometer with a low-pass filter.
 */
class MotionSensors(context: Context, private val onMotion: (MotionInput) -> Unit) : SensorEventListener {

    private val manager = context.getSystemService(SensorManager::class.java)
    private val accelerometer = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gravitySensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearSensor = manager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gyroscope = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val fused = gravitySensor != null && linearSensor != null

    private var rotation = Surface.ROTATION_0
    private var gravity = Vec3(0.0, 9.81, 0.0)
    private var linear = Vec3.Zero
    private var spin = Vec3.Zero
    private var lastAccelerometerNanos = 0L

    /** Whether shaking the phone can do anything at all. */
    val available: Boolean get() = accelerometer != null

    fun start(displayRotation: Int) {
        rotation = displayRotation
        val sensors = if (fused) listOf(gravitySensor, linearSensor, gyroscope) else listOf(accelerometer, gyroscope)
        sensors.filterNotNull().forEach { manager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        manager?.unregisterListener(this)
        lastAccelerometerNanos = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = Vec3(event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble())
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> gravity = v
            Sensor.TYPE_LINEAR_ACCELERATION -> linear = v
            Sensor.TYPE_GYROSCOPE -> spin = v
            Sensor.TYPE_ACCELEROMETER -> {
                val dt = if (lastAccelerometerNanos == 0L) 1.0 else (event.timestamp - lastAccelerometerNanos) / 1e9
                lastAccelerometerNanos = event.timestamp
                val blend = (dt / (GRAVITY_SMOOTHING + dt)).coerceIn(0.0, 1.0)
                gravity += (v - gravity) * blend
                linear = v - gravity
            }
        }
        // Report on each acceleration update; the gyroscope just refreshes its latest value.
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) return
        onMotion(
            MotionInput(
                up = toScreen(gravity).normalized().takeIf { it != Vec3.Zero } ?: Vec3.Y,
                linearAcceleration = toScreen(linear),
                angularVelocity = toScreen(spin),
            ),
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Remaps a device-axis vector to screen axes for the display rotation. */
    private fun toScreen(v: Vec3): Vec3 = when (rotation) {
        Surface.ROTATION_90 -> Vec3(v.y, -v.x, v.z)
        Surface.ROTATION_180 -> Vec3(-v.x, -v.y, v.z)
        Surface.ROTATION_270 -> Vec3(-v.y, v.x, v.z)
        else -> v
    }

    private companion object {
        const val GRAVITY_SMOOTHING = 0.2
    }
}
