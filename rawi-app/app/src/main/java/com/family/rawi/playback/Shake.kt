package com.family.rawi.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.sqrt

/** Notices a deliberate shake: three strong movements within a second. Only listens when asked to. */
class Shake(private val context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rawi:shake").apply { setReferenceCounted(false) }
    private val hits = ArrayDeque<Long>()
    private var until = 0L
    private var on = false

    fun listen(ms: Long) {
        until = SystemClock.elapsedRealtime() + ms
        awake.acquire(ms)
        if (on) return
        val s = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        on = sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (on) sensors?.unregisterListener(this)
        if (awake.isHeld) awake.release()
        on = false
        hits.clear()
    }

    fun confirm() {
        @Suppress("DEPRECATION")
        runCatching { (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    override fun onSensorChanged(e: SensorEvent) {
        val now = SystemClock.elapsedRealtime()
        if (now > until) return stop()
        val (x, y, z) = e.values
        if (sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH < 1.9f) return
        if (hits.isNotEmpty() && now - hits.last() < 100) return
        hits.addLast(now)
        while (now - hits.first() > 1000) hits.removeFirst()
        if (hits.size >= 3) { stop(); onShake() }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
}
