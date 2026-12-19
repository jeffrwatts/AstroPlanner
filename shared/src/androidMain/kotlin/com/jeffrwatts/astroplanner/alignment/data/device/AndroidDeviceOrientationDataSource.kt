package com.jeffrwatts.astroplanner.alignment.data.device

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.jeffrwatts.astroplanner.alignment.model.SensorReliability
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * Android's rotation vector sensor: the platform's fusion of accelerometer, gyroscope and
 * magnetometer. The listener is registered only while [readings] is collected.
 */
internal class AndroidDeviceOrientationDataSource(context: Context) : DeviceOrientationDataSource {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    override val isAvailable: Boolean get() = sensor != null

    override fun readings(): Flow<OrientationReading> = callbackFlow {
        val rotationSensor = sensor ?: run { close(); return@callbackFlow }
        var reliability = SensorReliability.UNRELIABLE
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val matrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                // values[4]: estimated heading accuracy in radians, -1 when unknown.
                val headingAccuracy = event.values.getOrNull(4)?.takeIf { it >= 0f }?.let { Math.toDegrees(it.toDouble()) }
                reliability = event.accuracy.toReliability()
                trySend(OrientationReading(matrix.map { it.toDouble() }, headingAccuracy, reliability))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                reliability = accuracy.toReliability()
            }
        }
        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }.conflate()

    private fun Int.toReliability() = when (this) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorReliability.HIGH
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorReliability.MEDIUM
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorReliability.LOW
        else -> SensorReliability.UNRELIABLE
    }
}
