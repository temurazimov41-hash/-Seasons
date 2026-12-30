package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.example.domain.EnvironmentState
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import com.example.domain.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-CPU real-time procedural stereo ambient soundscape synthesizer using Android AudioTrack.
 * Generates:
 *  - Soft snow drift & winter wind bed with gentle stereo panning
 *  - Delicate distant New Year sleigh bells (harmonic metallic micro-chime clusters)
 *  - Cozy rain patter & storm wind + spatially panned distant rolling thunder
 *  - Gentle seasonal nature breeze, faint summer night crickets, and stereo spring birds
 * Integrates AudioFocusRequest so incoming calls, alarms, or music players pause/duck cleanly.
 */
class AmbientSoundEngine(context: Context? = null) {

    private val sampleRate = 22050
    private val chunkFrames = 1024 // ~46ms chunks for smooth fades & low latency
    private val audioManager = context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile
    private var running = false
    @Volatile
    private var latestEnv: EnvironmentState? = null
    @Volatile
    private var thunderTriggerPending = false
    @Volatile
    private var bellChimePending = false
    @Volatile
    private var fireworkPopPending = false
    @Volatile
    private var focusGainMultiplier = 1f
    @Volatile
    private var hasAudioFocus = true

    private var workerThread: Thread? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                focusGainMultiplier = 1f
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = true
                focusGainMultiplier = 0.25f
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                focusGainMultiplier = 0f
            }
        }
    }

    fun updateEnvironment(env: EnvironmentState) {
        latestEnv = env
        val shouldPlay = env.settings.enableAmbientSound && env.settings.soundVolume > 0.01f
        if (shouldPlay && !running) {
            start()
        } else if (!shouldPlay && running) {
            stop()
        }
    }

    fun triggerThunder() {
        thunderTriggerPending = true
    }

    fun triggerBellChime() {
        if (latestEnv?.settings?.enableAmbientSound == true) {
            bellChimePending = true
        }
    }

    fun triggerFireworkPop() {
        if (latestEnv?.settings?.enableAmbientSound == true) {
            fireworkPopPending = true
        }
    }

    fun start() {
        if (running) return
        requestFocus()
        running = true
        workerThread = Thread(::renderLoop, "AmbientSoundThread").apply {
            priority = Thread.MIN_PRIORITY + 1
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        val t = workerThread
        workerThread = null
        t?.interrupt()
        abandonFocus()
    }

    private fun requestFocus() {
        val am = audioManager ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
        hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        focusGainMultiplier = if (hasAudioFocus) 1f else 0f
    }

    private fun abandonFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun renderLoop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkFrames * 8)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            running = false
            return
        }

        val pcm = ShortArray(chunkFrames * 2) // interleaved stereo L, R
        val rng = Random(2026)

        // Independent L/R pink-noise filter state for natural stereo width
        var b0L = 0f; var b1L = 0f; var b2L = 0f; var b3L = 0f
        var b0R = 0f; var b1R = 0f; var b2R = 0f; var b3R = 0f
        var windLpL = 0f; var windLpR = 0f
        var rainLpL = 0f; var rainLpR = 0f
        var snowLpL = 0f; var snowHpPrevL = 0f
        var snowLpR = 0f; var snowHpPrevR = 0f

        // Smooth envelope gains
        var gWind = 0f
        var gSnow = 0f
        var gRain = 0f
        var gStorm = 0f
        var gMaster = 0f

        // Distant sleigh bell cluster voices (3 overlapping harmonic bells with stereo pan)
        val bellAge = FloatArray(3) { 99f }
        val bellFreq = FloatArray(3) { 2637f }
        val bellGain = FloatArray(3) { 0f }
        val bellPan = FloatArray(3) { 0.5f }
        var nextBellCountdown = 2.6f

        // Distant rolling thunder state
        var thunderAge = 99f
        var thunderLp = 0f
        var thunderPan = 0.5f

        // Distant firework muffled pop + crackle shimmer
        var fireworkAge = 99f
        var fireworkLp = 0f
        var fireworkPan = 0.5f

        // Soft summer cricket & spring bird timers
        var nextNatureCountdown = 4.0f
        var birdAge = 99f
        var birdBaseFreq = 1850f
        var birdPan = 0.35f
        var cricketPhase = 0f

        var sampleIndex = 0L
        val invSr = 1f / sampleRate

        try {
            track.play()
            while (running && !Thread.currentThread().isInterrupted) {
                val env = latestEnv
                if (env == null || !hasAudioFocus) {
                    Thread.sleep(80)
                    continue
                }

                val targetMaster = if (env.settings.enableAmbientSound) {
                    env.settings.soundVolume.coerceIn(0f, 1f) * focusGainMultiplier
                } else 0f

                val cond = env.weather.condition
                val isWinterOrSnow = env.primarySeason == Season.WINTER || cond == WeatherCondition.SNOW
                val targetSnow = if (cond == WeatherCondition.SNOW && env.settings.enableSnow) 0.55f
                else if (env.primarySeason == Season.WINTER) 0.24f else 0f
                val targetRain = if ((cond == WeatherCondition.RAIN || cond == WeatherCondition.DRIZZLE) && env.settings.enableRain) {
                    if (cond == WeatherCondition.DRIZZLE) 0.35f else 0.72f
                } else 0f
                val targetStorm = if (cond == WeatherCondition.STORM && env.settings.enableRain) 1.0f else 0f
                val targetWind = (0.14f + (env.weather.windSpeedKmh.toFloat() / 45f)).coerceIn(0.12f, 0.78f)
                val bellsAllowed = env.settings.enableSleighBells &&
                    isWinterOrSnow &&
                    cond != WeatherCondition.STORM &&
                    env.settings.bellsVolume > 0.01f
                val bellsVol = env.settings.bellsVolume.coerceIn(0f, 1f)

                if (thunderTriggerPending) {
                    thunderTriggerPending = false
                    if (targetStorm > 0.2f) {
                        thunderAge = 0f
                        thunderPan = 0.25f + rng.nextFloat() * 0.5f
                    }
                }

                if (bellChimePending) {
                    bellChimePending = false
                    val notes = floatArrayOf(2093f, 2637f, 3136f, 3520f)
                    val vol = bellsVol.coerceAtLeast(0.28f)
                    for (v in 0 until 2) {
                        bellAge[v] = -v * 0.12f
                        bellFreq[v] = notes[rng.nextInt(notes.size)]
                        bellGain[v] = 0.068f * vol
                        bellPan[v] = 0.22f + rng.nextFloat() * 0.56f
                    }
                }

                if (fireworkPopPending) {
                    fireworkPopPending = false
                    fireworkAge = 0f
                    fireworkPan = 0.22f + rng.nextFloat() * 0.56f
                }

                for (i in 0 until chunkFrames) {
                    val t = sampleIndex * invSr
                    sampleIndex++

                    val smooth = 0.0008f
                    gMaster += (targetMaster - gMaster) * smooth
                    gSnow += (targetSnow - gSnow) * smooth
                    gRain += (targetRain - gRain) * smooth
                    gStorm += (targetStorm - gStorm) * smooth
                    gWind += (targetWind - gWind) * smooth

                    // Stereo pink noise beds
                    val whiteL = rng.nextFloat() * 2f - 1f
                    b0L = 0.99886f * b0L + whiteL * 0.0555179f
                    b1L = 0.99332f * b1L + whiteL * 0.0750759f
                    b2L = 0.96900f * b2L + whiteL * 0.1538520f
                    b3L = 0.86650f * b3L + whiteL * 0.3104856f
                    val pinkL = (b0L + b1L + b2L + b3L + whiteL * 0.05f) * 0.16f

                    val whiteR = rng.nextFloat() * 2f - 1f
                    b0R = 0.99886f * b0R + whiteR * 0.0555179f
                    b1R = 0.99332f * b1R + whiteR * 0.0750759f
                    b2R = 0.96900f * b2R + whiteR * 0.1538520f
                    b3R = 0.86650f * b3R + whiteR * 0.3104856f
                    val pinkR = (b0R + b1R + b2R + b3R + whiteR * 0.05f) * 0.16f

                    // Breathing winter/nature wind bed slowly panning L <-> R
                    val gust = 0.65f + 0.35f * sin(t * 0.28f) * sin(t * 0.11f + 1.2f)
                    val panWave = 0.5f + 0.22f * sin(t * 0.19f)
                    windLpL += (pinkL - windLpL) * 0.045f
                    windLpR += (pinkR - windLpR) * 0.045f
                    var outL = windLpL * gWind * gust * 0.72f * (0.72f + (1f - panWave) * 0.45f)
                    var outR = windLpR * gWind * gust * 0.72f * (0.72f + panWave * 0.45f)

                    // Crisp soft stereo snow-drift shimmer
                    if (gSnow > 0.01f) {
                        val snowSwell = 0.6f + 0.4f * sin(t * 0.42f + 0.7f)
                        snowLpL += (whiteL - snowLpL) * 0.26f
                        val hpL = snowLpL - snowHpPrevL
                        snowHpPrevL = snowLpL
                        snowLpR += (whiteR - snowLpR) * 0.24f
                        val hpR = snowLpR - snowHpPrevR
                        snowHpPrevR = snowLpR
                        outL += hpL * gSnow * snowSwell * 0.11f
                        outR += hpR * gSnow * snowSwell * 0.11f
                    }

                    // Stereo rain & storm patter
                    val rainLevel = (gRain + gStorm * 0.92f).coerceAtMost(1.25f)
                    if (rainLevel > 0.01f) {
                        rainLpL += (whiteL - rainLpL) * 0.35f
                        rainLpR += (whiteR - rainLpR) * 0.35f
                        val dropL = if (rng.nextFloat() < 0.0040f * rainLevel) (rng.nextFloat() - 0.5f) * 0.30f else 0f
                        val dropR = if (rng.nextFloat() < 0.0040f * rainLevel) (rng.nextFloat() - 0.5f) * 0.30f else 0f
                        outL += (rainLpL * 0.22f + pinkL * 0.44f + dropL) * rainLevel * 0.56f
                        outR += (rainLpR * 0.22f + pinkR * 0.44f + dropR) * rainLevel * 0.56f
                    }

                    // Distant rolling thunder synchronized with lightning flash
                    if (thunderAge < 4.5f) {
                        thunderAge += invSr
                        val attack = (thunderAge / 0.18f).coerceIn(0f, 1f)
                        val decay = exp(-thunderAge * 0.85f)
                        val rumble = (whiteL + whiteR) * 0.45f + sin(t * 38f * 2f * PI.toFloat()) * 0.15f
                        thunderLp += (rumble - thunderLp) * 0.014f
                        val tOut = thunderLp * attack * decay * 1.45f
                        outL += tOut * (1f - thunderPan * 0.65f)
                        outR += tOut * (0.35f + thunderPan * 0.65f)
                    }

                    // Cozy distant firework thump + gentle sparkle crackle
                    if (fireworkAge < 1.35f) {
                        fireworkAge += invSr
                        val thumpEnv = exp(-fireworkAge * 6.5f)
                        val thumpRaw = (whiteL + whiteR) * 0.38f + sin(2f * PI.toFloat() * 88f * fireworkAge) * 0.22f
                        fireworkLp += (thumpRaw - fireworkLp) * 0.065f
                        val crackle = if (fireworkAge in 0.08f..0.85f && rng.nextFloat() < 0.025f) {
                            (rng.nextFloat() - 0.5f) * 0.38f * exp(-(fireworkAge - 0.08f) * 3.0f)
                        } else 0f
                        val fOut = fireworkLp * thumpEnv * 0.72f + crackle
                        outL += fOut * cos(fireworkPan * PI.toFloat() * 0.5f)
                        outR += fOut * sin(fireworkPan * PI.toFloat() * 0.5f)
                    }

                    // Delicate distant New Year sleigh bells
                    if (bellsAllowed) {
                        nextBellCountdown -= invSr
                        if (nextBellCountdown <= 0f) {
                            val notes = floatArrayOf(2093f, 2349f, 2637f, 3136f, 3520f)
                            val count = if (rng.nextFloat() < 0.55f) 2 else 3
                            val clusterPan = 0.2f + rng.nextFloat() * 0.6f
                            for (v in 0 until count) {
                                bellAge[v] = -v * (0.11f + rng.nextFloat() * 0.09f)
                                bellFreq[v] = notes[rng.nextInt(notes.size)] * (0.985f + rng.nextFloat() * 0.03f)
                                bellGain[v] = (0.045f + rng.nextFloat() * 0.025f) * bellsVol
                                bellPan[v] = (clusterPan + (v - 1) * 0.12f).coerceIn(0.1f, 0.9f)
                            }
                            nextBellCountdown = 4.2f + rng.nextFloat() * 5.2f
                        }
                    }
                    for (v in 0 until 3) {
                        if (bellAge[v] < 2.2f) {
                            bellAge[v] += invSr
                            val ba = bellAge[v]
                            if (ba >= 0f) {
                                val f = bellFreq[v]
                                val envBell = (ba / 0.008f).coerceIn(0f, 1f) * exp(-ba * 2.8f)
                                val tone = sin(2f * PI.toFloat() * f * ba) * 0.55f +
                                    sin(2f * PI.toFloat() * (f * 1.503f) * ba) * 0.28f * exp(-ba * 3.8f) +
                                    sin(2f * PI.toFloat() * (f * 2.012f) * ba) * 0.17f * exp(-ba * 5.2f)
                                val s = tone * envBell * bellGain[v]
                                val p = bellPan[v]
                                outL += s * cos(p * PI.toFloat() * 0.5f)
                                outR += s * sin(p * PI.toFloat() * 0.5f)
                            }
                        }
                    }

                    // Gentle spring/summer daytime bird chirp or summer night cricket whisper
                    if (!isWinterOrSnow && targetStorm < 0.2f && targetRain < 0.2f) {
                        if (env.nightFactor > 0.55f && env.primarySeason == Season.SUMMER) {
                            cricketPhase += invSr
                            val pulse = if ((cricketPhase % 1.4f) < 0.25f) {
                                sin(2f * PI.toFloat() * 34f * cricketPhase).coerceAtLeast(0f)
                            } else 0f
                            val cSample = sin(2f * PI.toFloat() * 3850f * t) * pulse * 0.016f
                            outL += cSample * 0.38f
                            outR += cSample * 0.86f
                        } else if (env.nightFactor < 0.5f && (env.primarySeason == Season.SPRING || env.primarySeason == Season.SUMMER)) {
                            nextNatureCountdown -= invSr
                            if (nextNatureCountdown <= 0f) {
                                birdAge = 0f
                                birdBaseFreq = 1650f + rng.nextFloat() * 900f
                                birdPan = 0.15f + rng.nextFloat() * 0.7f
                                val morningBoost = if (env.phase == TimeOfDayPhase.DAWN || env.phase == TimeOfDayPhase.MORNING) 0.72f else 1f
                                nextNatureCountdown = (4.8f + rng.nextFloat() * 5.8f) * morningBoost
                            }
                            if (birdAge < 0.24f) {
                                birdAge += invSr
                                val chirpF = birdBaseFreq + sin(birdAge * 42f) * 320f
                                val chirpEnv = sin((birdAge / 0.24f) * PI.toFloat())
                                val bSample = sin(2f * PI.toFloat() * chirpF * birdAge) * chirpEnv * 0.024f
                                outL += bSample * cos(birdPan * PI.toFloat() * 0.5f)
                                outR += bSample * sin(birdPan * PI.toFloat() * 0.5f)
                            }
                        }
                    }

                    val mixedL = (outL * gMaster).coerceIn(-0.92f, 0.92f)
                    val mixedR = (outR * gMaster).coerceIn(-0.92f, 0.92f)
                    pcm[i * 2] = (mixedL * 32767f).toInt().toShort()
                    pcm[i * 2 + 1] = (mixedR * 32767f).toInt().toShort()
                }

                track.write(pcm, 0, chunkFrames * 2)
            }
        } catch (_: InterruptedException) {
            // Clean thread exit
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.release() }
        }
    }
}
