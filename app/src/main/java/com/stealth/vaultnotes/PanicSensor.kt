package com.stealth.vaultnotes

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt

internal object VaultSettings {
    private const val PREFS_NAME = "vault_security_settings"
    private const val KEY_PANIC_FLIP = "panic_flip_enabled"
    private const val KEY_PANIC_SHAKE = "panic_shake_enabled"
    private const val KEY_AUTO_LOCK_MINUTES = "auto_lock_minutes"

    val AUTO_LOCK_OPTIONS = listOf(0, 1, 3, 5)

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPanicFlipEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_PANIC_FLIP, true)

    fun setPanicFlipEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_PANIC_FLIP, enabled).apply()
    }

    fun isPanicShakeEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_PANIC_SHAKE, true)

    fun setPanicShakeEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_PANIC_SHAKE, enabled).apply()
    }

    fun getAutoLockMinutes(context: Context): Int =
        preferences(context).getInt(KEY_AUTO_LOCK_MINUTES, 0).takeIf { it in AUTO_LOCK_OPTIONS } ?: 0

    fun setAutoLockMinutes(context: Context, minutes: Int) {
        preferences(context).edit()
            .putInt(KEY_AUTO_LOCK_MINUTES, minutes.takeIf { it in AUTO_LOCK_OPTIONS } ?: 0)
            .apply()
    }

    fun getAutoLockTimeoutMs(context: Context): Long = getAutoLockMinutes(context) * 60_000L
}

class PanicSensor(
    context: Context,
    private val onPanicTriggered: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile private var flipEnabled = true
    @Volatile private var shakeEnabled = true

    private var lastTriggerElapsed = 0L
    private var wasFaceUp = false
    private var faceDownReadings = 0
    private var firstShakeElapsed = 0L
    private var shakeCount = 0
    private var isShakePulseActive = false

    fun updateSettings(flipEnabled: Boolean, shakeEnabled: Boolean) {
        this.flipEnabled = flipEnabled
        this.shakeEnabled = shakeEnabled
        if (!flipEnabled) {
            wasFaceUp = false
            faceDownReadings = 0
        }
        if (!shakeEnabled) {
            shakeCount = 0
            firstShakeElapsed = 0L
            isShakePulseActive = false
        }
    }

    fun start() {
        if (!flipEnabled && !shakeEnabled) {
            stop()
            return
        }
        sensorManager?.unregisterListener(this)
        wasFaceUp = false
        faceDownReadings = 0
        shakeCount = 0
        firstShakeElapsed = 0L
        isShakePulseActive = false
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
        wasFaceUp = false
        faceDownReadings = 0
        shakeCount = 0
        firstShakeElapsed = 0L
        isShakePulseActive = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerElapsed < 1200L) return

        val gX = x / SensorManager.GRAVITY_EARTH
        val gY = y / SensorManager.GRAVITY_EARTH
        val gZ = z / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        if (flipEnabled) {
            // رصد أن الهاتف كان في وضع معتدل أو قائم بشكل طبيعي أولاً (حتى يعمل القلب من الوضع الرأسي ولا يغلق أثناء الاستلقاء مقلوبًا)
            if (z > 1.5f || (z > -3.0f && abs(y) > 4.5f)) {
                wasFaceUp = true
                faceDownReadings = 0
            }

            // 1. Flip Face Down: يتطلب انتقالاً فعلياً من وضع معتدل/قائم إلى مقلوب بالكامل لـ 3 قراءات متتالية
            if (wasFaceUp && z < -8.8f && abs(x) < 3.5f && abs(y) < 3.5f && gForce in 0.8f..1.25f) {
                faceDownReadings++
                if (faceDownReadings >= 3) {
                    lastTriggerElapsed = now
                    wasFaceUp = false
                    faceDownReadings = 0
                    onPanicTriggered()
                    return
                }
            } else if (z > -7.0f) {
                faceDownReadings = 0
            }
        }

        if (shakeEnabled) {
            // 2. Hard Shake: count distinct high-acceleration pulses, not repeated sensor samples
            // from one prolonged movement. Re-arm only after acceleration settles.
            if (gForce < 1.8f) {
                isShakePulseActive = false
            } else if (gForce > 2.65f && !isShakePulseActive) {
                isShakePulseActive = true
                if (firstShakeElapsed == 0L || now - firstShakeElapsed > 550L) {
                    firstShakeElapsed = now
                    shakeCount = 1
                } else if (now - firstShakeElapsed >= 90L) {
                    shakeCount++
                    if (shakeCount >= 2) {
                        lastTriggerElapsed = now
                        firstShakeElapsed = 0L
                        shakeCount = 0
                        isShakePulseActive = false
                        onPanicTriggered()
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}