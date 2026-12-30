package com.example.world

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface

/**
 * Low-power tilt sensor tracker driving subtle 2.5D diorama parallax.
 * Uses DisplayManager for rotation remapping across API 24-37+ and safely unregisters when paused.
 */
class ParallaxSensorTracker(
    context: Context,
    private val onTiltChanged: (tiltX: Float, tiltY: Float) -> Unit
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var basePitch = Float.NaN
    private var baseRoll = Float.NaN
    private var running = false

    fun start() {
        if (running || sensorManager == null) return
        val sensor = rotationSensor ?: accelSensor ?: return
        basePitch = Float.NaN
        baseRoll = Float.NaN
        running = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager?.unregisterListener(this)
        onTiltChanged(0f, 0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val rawPitch: Float
        val rawRoll: Float

        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)
            rawPitch = orientation[1]
            rawRoll = orientation[2]
        } else {
            val gx = event.values.getOrNull(0) ?: 0f
            val gy = event.values.getOrNull(1) ?: 0f
            when (rotation) {
                Surface.ROTATION_90 -> {
                    rawRoll = gy / SensorManager.GRAVITY_EARTH
                    rawPitch = -gx / SensorManager.GRAVITY_EARTH
                }
                Surface.ROTATION_180 -> {
                    rawRoll = gx / SensorManager.GRAVITY_EARTH
                    rawPitch = -gy / SensorManager.GRAVITY_EARTH
                }
                Surface.ROTATION_270 -> {
                    rawRoll = -gy / SensorManager.GRAVITY_EARTH
                    rawPitch = gx / SensorManager.GRAVITY_EARTH
                }
                else -> {
                    rawRoll = -gx / SensorManager.GRAVITY_EARTH
                    rawPitch = gy / SensorManager.GRAVITY_EARTH
                }
            }
        }

        if (basePitch.isNaN() || baseRoll.isNaN()) {
            basePitch = rawPitch
            baseRoll = rawRoll
        } else {
            // Very slow drift recentering so comfortable hand tilt always feels centered
            basePitch += (rawPitch - basePitch) * 0.008f
            baseRoll += (rawRoll - baseRoll) * 0.008f
        }

        val sensitivity = if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) 3.2f else 2.2f
        val tx = (-(rawRoll - baseRoll) * sensitivity).coerceIn(-1f, 1f)
        val ty = (-(rawPitch - basePitch) * sensitivity).coerceIn(-1f, 1f)
        onTiltChanged(tx, ty)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
