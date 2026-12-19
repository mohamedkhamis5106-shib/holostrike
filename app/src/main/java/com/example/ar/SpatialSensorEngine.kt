package com.example.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI

data class OrientationState(
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val hasHardwareSensor: Boolean = false,
)

/**
 * Tracks real-world device heading (yaw) and elevation (pitch) using Android's Rotation Vector sensor.
 * Supports smooth manual drag offset when hardware gyro/rotation sensors are unavailable (e.g. emulator).
 */
class SpatialSensorEngine(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var smoothYaw = 0f
    private var smoothPitch = 0f
    private var manualYaw = 0f
    private var manualPitch = 0f
    private var initialized = false

    private val _state = MutableStateFlow(OrientationState(hasHardwareSensor = rotationSensor != null))
    val state: StateFlow<OrientationState> = _state.asStateFlow()

    fun start() {
        rotationSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun addManualLookDelta(deltaYawDeg: Float, deltaPitchDeg: Float) {
        manualYaw = normalizeYaw(manualYaw + deltaYawDeg)
        manualPitch = (manualPitch + deltaPitchDeg).coerceIn(-65f, 65f)
        if (rotationSensor == null) {
            _state.value = OrientationState(
                yawDeg = manualYaw,
                pitchDeg = manualPitch,
                hasHardwareSensor = false,
            )
        }
    }

    fun recenter() {
        manualYaw = 0f
        manualPitch = 0f
        if (rotationSensor == null) {
            _state.value = OrientationState(0f, 0f, hasHardwareSensor = false)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        // Remap for portrait camera looking out the back of the device
        SensorManager.remapCoordinateSystem(
            rotationMatrix,
            SensorManager.AXIS_X,
            SensorManager.AXIS_Z,
            remappedMatrix,
        )
        SensorManager.getOrientation(remappedMatrix, orientationAngles)
        val rawYaw = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        val rawPitch = -Math.toDegrees(orientationAngles[1].toDouble()).toFloat()

        if (!initialized) {
            smoothYaw = rawYaw
            smoothPitch = rawPitch
            initialized = true
        } else {
            val alpha = 0.22f
            val dy = angleDelta(smoothYaw, rawYaw)
            smoothYaw = normalizeYaw(smoothYaw + dy * alpha)
            smoothPitch += (rawPitch - smoothPitch) * alpha
        }
        _state.value = OrientationState(
            yawDeg = normalizeYaw(smoothYaw + manualYaw),
            pitchDeg = (smoothPitch + manualPitch).coerceIn(-75f, 75f),
            hasHardwareSensor = true,
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        fun normalizeYaw(deg: Float): Float {
            var d = deg % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }

        fun angleDelta(fromDeg: Float, toDeg: Float): Float = normalizeYaw(toDeg - fromDeg)

        /**
         * Projects a spherical world anchor (yaw, pitch) into normalized screen coordinates [0..1],
         * or null if outside the camera horizontal/vertical field of view.
         */
        fun projectToViewport(
            cameraYaw: Float,
            cameraPitch: Float,
            targetYaw: Float,
            targetPitch: Float,
            hFovDeg: Float = 62f,
            vFovDeg: Float = 84f,
        ): Pair<Float, Float>? {
            val dx = angleDelta(cameraYaw, targetYaw)
            val dy = targetPitch - cameraPitch
            if (kotlin.math.abs(dx) > hFovDeg * 0.62f || kotlin.math.abs(dy) > vFovDeg * 0.62f) {
                return null
            }
            val nx = 0.5f + (dx / hFovDeg)
            val ny = 0.5f - (dy / vFovDeg)
            return nx to ny
        }

        @Suppress("unused")
        const val RADIANS = PI
    }
}
