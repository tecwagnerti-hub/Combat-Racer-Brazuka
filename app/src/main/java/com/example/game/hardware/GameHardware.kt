package com.example.game.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Surface
import android.view.WindowManager
import com.example.game.engine.SoundCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class GyroSteeringTracker(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    @Volatile
    private var smoothedTilt = 0f

    @Volatile
    private var calibrationOffset = 0f

    @Volatile
    private var lastRawTilt = 0f

    private var active = false

    fun start() {
        if (active || accelSensor == null) return
        active = true
        sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!active) return
        active = false
        sensorManager.unregisterListener(this)
        smoothedTilt = 0f
    }

    fun recalibrate() {
        calibrationOffset = lastRawTilt
    }

    fun currentSteer(sensitivity: Float): Float {
        if (!active) return 0f
        val delta = smoothedTilt - calibrationOffset
        val deadzone = 0.05f
        val adjusted = when {
            delta > deadzone -> delta - deadzone
            delta < -deadzone -> delta + deadzone
            else -> 0f
        }
        return (adjusted * sensitivity * 2.1f).coerceIn(-1f, 1f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_90
        // In landscape: ROTATION_90 has +Y pointing left/down depending on device tilt
        val rawG = when (rotation) {
            Surface.ROTATION_270 -> -event.values[1] / 9.81f
            Surface.ROTATION_0 -> -event.values[0] / 9.81f
            Surface.ROTATION_180 -> event.values[0] / 9.81f
            else -> event.values[1] / 9.81f
        }
        lastRawTilt = rawG.coerceIn(-1f, 1f)
        smoothedTilt += (lastRawTilt - smoothedTilt) * 0.28f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

class GameHaptics(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun pulse(durationMs: Int, enabled: Boolean) {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return
        val ms = durationMs.toLong().coerceIn(15L, 200L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    }
}

class ArcadeSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050
    private val pcmCache = HashMap<SoundCue, ShortArray>()

    init {
        // Pre-synthesize compact arcade PCM tones in memory
        pcmCache[SoundCue.COUNTDOWN_TICK] = synthTone(520f, 520f, 0.14f, 0.45f)
        pcmCache[SoundCue.COUNTDOWN_GO] = synthTone(880f, 1320f, 0.30f, 0.55f)
        pcmCache[SoundCue.ORB_PICKUP] = synthTone(540f, 1080f, 0.12f, 0.40f)
        pcmCache[SoundCue.NITRO_BOOST] = synthTone(180f, 760f, 0.38f, 0.50f)
        pcmCache[SoundCue.SHUNT_FIRE] = synthTone(640f, 260f, 0.22f, 0.48f)
        pcmCache[SoundCue.BOLT_FIRE] = synthTone(1100f, 440f, 0.14f, 0.42f)
        pcmCache[SoundCue.BARGE_BLAST] = synthTone(160f, 55f, 0.32f, 0.65f)
        pcmCache[SoundCue.MINE_DROP] = synthTone(300f, 140f, 0.14f, 0.38f)
        pcmCache[SoundCue.SHOCK_CAST] = synthTone(780f, 1480f, 0.26f, 0.44f)
        pcmCache[SoundCue.SHIELD_ON] = synthTone(420f, 840f, 0.24f, 0.38f)
        pcmCache[SoundCue.REPAIR_ON] = synthTone(480f, 960f, 0.22f, 0.38f)
        pcmCache[SoundCue.HIT_IMPACT] = synthTone(140f, 45f, 0.24f, 0.65f)
        pcmCache[SoundCue.CAR_WRECK] = synthTone(110f, 35f, 0.42f, 0.72f)
        pcmCache[SoundCue.LAP_COMPLETE] = synthTone(660f, 1120f, 0.28f, 0.45f)
        pcmCache[SoundCue.RACE_FINISH] = synthTone(523f, 1568f, 0.45f, 0.52f)
    }

    fun play(cue: SoundCue, enabled: Boolean) {
        if (!enabled) return
        val samples = pcmCache[cue] ?: return
        scope.launch {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                kotlinx.coroutines.delay((samples.size * 1000L / sampleRate) + 40L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio hardware contention gracefully
            }
        }
    }

    private fun synthTone(startHz: Float, endHz: Float, durationSec: Float, amp: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt().coerceAtLeast(256)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count.toFloat()
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 3.5f)
            val wave = sin(phase) + 0.25 * sin(phase * 2.0)
            out[i] = (wave * env * amp * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }
}
