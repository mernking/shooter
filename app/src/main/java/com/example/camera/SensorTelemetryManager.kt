package com.example.camera

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.sqrt

data class HardwareEnvironmentTelemetry(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val batteryPercent: Int = 85,
    val freeStorageGb: Float = 64f,
)

class SensorTelemetryManager(private val context: Context) {

    fun observeTelemetry(): Flow<HardwareEnvironmentTelemetry> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var smoothedRoll = 0f
        var smoothedPitch = 0f
        var lastEmit = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val norm = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(0.001f)
                val gx = ax / norm
                val gy = ay / norm
                val gz = az / norm

                val rawRoll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                val rawPitch = Math.toDegrees(atan2(gz.toDouble(), sqrt((gx * gx + gy * gy).toDouble()))).toFloat()

                // Low-pass filter for silky spirit-level needle
                smoothedRoll = smoothedRoll * 0.8f + rawRoll * 0.2f
                smoothedPitch = smoothedPitch * 0.8f + rawPitch * 0.2f

                val now = System.currentTimeMillis()
                if (now - lastEmit >= 65L) {
                    lastEmit = now
                    trySend(
                        HardwareEnvironmentTelemetry(
                            rollDegrees = smoothedRoll,
                            pitchDegrees = smoothedPitch,
                            batteryPercent = readBatteryPercent(),
                            freeStorageGb = readFreeStorageGb(),
                        )
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        // Emit initial snapshot immediately
        trySend(
            HardwareEnvironmentTelemetry(
                rollDegrees = 0f,
                pitchDegrees = 0f,
                batteryPercent = readBatteryPercent(),
                freeStorageGb = readFreeStorageGb(),
            )
        )

        if (gravitySensor != null) {
            sensorManager?.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
        }

        awaitClose {
            sensorManager?.unregisterListener(listener)
        }
    }

    private fun readBatteryPercent(): Int {
        return runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (cap in 0..100) return cap
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) (level * 100) / scale else 85
        }.getOrDefault(85)
    }

    private fun readFreeStorageGb(): Float {
        return runCatching {
            val path = Environment.getExternalStorageDirectory() ?: context.filesDir
            val stat = StatFs(path.path)
            val bytes = stat.availableBytes
            bytes / (1024f * 1024f * 1024f)
        }.getOrDefault(64f)
    }
}
