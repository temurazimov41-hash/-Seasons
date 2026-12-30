package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.example.domain.EnvironmentState
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import com.example.domain.WeatherCondition
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-permission, low-CPU real-time procedural stereo ambient soundscape synthesizer using
 * Android AudioTrack. Works completely offline across all Android models (API 24–37+):
 *  - Multi-sample-rate (native / 22050 / 44100 / 48000 Hz) and stereo-to-mono fallback
 *  - Explicit AudioTrack initialization check and automatic recovery on output route changes
 *  - Dedicated AUDIO thread priority to avoid stuttering on big.LITTLE / budget devices
 *  - Safe AudioFocus handling with API 24/25 & 26+ support and graceful OEM fallback
 *  - Session token synchronization so rapid toggles or lifecycle events never overlap tracks
 */
class AmbientSoundEngine(context: Context? = null) {

    private val audioManager =
        context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()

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

    private var activeSession: PlaybackSession? = null
    private var workerThread: Thread? = null
    private var focusRequest: AudioFocusRequest? = null

    private class PlaybackSession(
        val active: AtomicBoolean = AtomicBoolean(true)
    )

    private data class AudioConfig(
        val sampleRate: Int,
        val channelMask: Int,
        val channelCount: Int,
        val minBufferBytes: Int
    )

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
        if (shouldPlay) {
            val needsStart = synchronized(stateLock) {
                activeSession?.active?.get() != true || workerThread?.isAlive != true
            }
            if (needsStart) {
                start()
            } else if (!hasAudioFocus && isDeviceInNormalAudioMode()) {
                // Re-try focus cleanly if a previous call/transient loss has cleared
                requestFocus()
            }
        } else {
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
        synchronized(stateLock) {
            if (activeSession?.active?.get() == true && workerThread?.isAlive == true) return
            activeSession?.active?.set(false)
            workerThread?.interrupt()

            requestFocusLocked()
            val session = PlaybackSession()
            activeSession = session
            workerThread = Thread({ renderLoop(session) }, "AmbientSoundThread").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stop() {
        synchronized(stateLock) {
            activeSession?.active?.set(false)
            activeSession = null
            workerThread?.interrupt()
            workerThread = null
            abandonFocusLocked()
        }
    }

    private fun isDeviceInNormalAudioMode(): Boolean {
        val am = audioManager ?: return true
        val mode = runCatching { am.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        return mode == AudioManager.MODE_NORMAL
    }

    private fun requestFocus() {
        synchronized(stateLock) {
            requestFocusLocked()
        }
    }

    private fun requestFocusLocked() {
        val am = audioManager ?: run {
            hasAudioFocus = true
            focusGainMultiplier = 1f
            return
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val result = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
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
        }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)

        when (result) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> {
                hasAudioFocus = true
                focusGainMultiplier = 1f
            }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                // Wait for AUDIOFOCUS_GAIN callback when system permits playback
                hasAudioFocus = false
                focusGainMultiplier = 0f
            }
            else -> {
                // On some OEM ROMs or virtual devices, focus requests may fail even when idle.
                // Stay silent during real calls/ringing, otherwise allow quiet media playback.
                val idle = isDeviceInNormalAudioMode()
                hasAudioFocus = idle
                focusGainMultiplier = if (idle) 1f else 0f
            }
        }
    }

    private fun abandonFocusLocked() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    private fun createBestAudioTrack(): Pair<AudioTrack, AudioConfig>? {
        val nativeSr = runCatching {
            AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        }.getOrDefault(0)

        val candidateRates = LinkedHashSet<Int>(4).apply {
            add(22050)
            if (nativeSr in 22050..48000) add(nativeSr)
            add(44100)
            add(48000)
        }
        val candidateChannels = intArrayOf(
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.CHANNEL_OUT_MONO
        )

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        for (channelMask in candidateChannels) {
            val channelCount = if (channelMask == AudioFormat.CHANNEL_OUT_STEREO) 2 else 1
            for (sr in candidateRates) {
                val minBuf = runCatching {
                    AudioTrack.getMinBufferSize(sr, channelMask, AudioFormat.ENCODING_PCM_16BIT)
                }.getOrDefault(AudioTrack.ERROR)
                if (minBuf <= 0) continue

                val bytesPerFrame = channelCount * 2
                val targetChunkFrames = if (sr >= 44100) 2048 else 1024
                val bufferBytes = minBuf.coerceAtLeast(targetChunkFrames * bytesPerFrame * 4)

                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(channelMask)
                                .build()
                        )
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrNull()

                if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                    return track to AudioConfig(
                        sampleRate = sr,
                        channelMask = channelMask,
                        channelCount = channelCount,
                        minBufferBytes = bufferBytes
                    )
                } else {
                    runCatching { track?.release() }
                }
            }
        }
        return null
    }

    private fun renderLoop(session: PlaybackSession) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        var restartAttempts = 0
        try {
            while (session.active.get() && !Thread.currentThread().isInterrupted) {
                val created = createBestAudioTrack()
                if (created == null) {
                    restartAttempts++
                    if (restartAttempts >= MAX_INIT_RETRIES) {
                        clearSessionIfCurrent(session)
                        return
                    }
                    Thread.sleep(250L * restartAttempts)
                    continue
                }

                val (track, config) = created
                val needsRebuild = streamSession(session, track, config)
                if (!needsRebuild || !session.active.get()) {
                    return
                }

                // Output device likely changed (e.g. Bluetooth/headphones) — cleanly rebuild track
                restartAttempts++
                if (restartAttempts >= MAX_INIT_RETRIES) {
                    clearSessionIfCurrent(session)
                    return
                }
                Thread.sleep(180L)
            }
        } catch (_: InterruptedException) {
            // Clean exit on stop()
        } finally {
            clearSessionIfCurrent(session)
        }
    }

    private fun clearSessionIfCurrent(session: PlaybackSession) {
        synchronized(stateLock) {
            if (activeSession === session) {
                session.active.set(false)
                activeSession = null
                workerThread = null
                abandonFocusLocked()
            }
        }
    }

    /**
     * Streams synthesized ambient audio until stopped.
     * Returns true if the AudioTrack hit a recoverable error (e.g. ERROR_DEAD_OBJECT) and should be rebuilt.
     */
    private fun streamSession(
        session: PlaybackSession,
        track: AudioTrack,
        config: AudioConfig
    ): Boolean {
        val sampleRate = config.sampleRate
        val channelCount = config.channelCount
        val chunkFrames = if (sampleRate >= 44100) 2048 else 1024
        val pcm = ShortArray(chunkFrames * channelCount)
        val rng = Random(2026)

        // Independent L/R pink-noise filter state for natural stereo width
        var b0L = 0f; var b1L = 0f; var b2L = 0f; var b3L = 0f
        var b0R = 0f; var b1R = 0f; var b2R = 0f; var b3R = 0f
        var windLpL = 0f; var windLpR = 0f
        var rainLpL = 0f; var rainLpR = 0f
        var snowLpL = 0f; var snowHpPrevL = 0f
        var snowLpR = 0f; var snowHpPrevR = 0f

        // Smooth envelope gains scaled to sample rate so fades sound identical at 22k/44.1k/48k Hz
        val smooth = (17.64f / sampleRate).coerceIn(0.0002f, 0.002f)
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
        val dropProbScale = 22050f * invSr

        try {
            val started = runCatching { track.play() }.isSuccess
            if (!started) return true

            while (session.active.get() && !Thread.currentThread().isInterrupted) {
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
                    val vol = bellsVol.coerceAtLeast(0.28f)
                    for (v in 0 until 2) {
                        bellAge[v] = -v * 0.12f
                        bellFreq[v] = CHIME_NOTES[rng.nextInt(CHIME_NOTES.size)]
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
                        val dropChance = 0.0040f * rainLevel * dropProbScale
                        val dropL = if (rng.nextFloat() < dropChance) (rng.nextFloat() - 0.5f) * 0.30f else 0f
                        val dropR = if (rng.nextFloat() < dropChance) (rng.nextFloat() - 0.5f) * 0.30f else 0f
                        outL += (rainLpL * 0.22f + pinkL * 0.44f + dropL) * rainLevel * 0.56f
                        outR += (rainLpR * 0.22f + pinkR * 0.44f + dropR) * rainLevel * 0.56f
                    }

                    // Distant rolling thunder synchronized with lightning flash
                    if (thunderAge < 4.5f) {
                        thunderAge += invSr
                        val attack = (thunderAge / 0.18f).coerceIn(0f, 1f)
                        val decay = exp(-thunderAge * 0.85f)
                        val rumble = (whiteL + whiteR) * 0.45f + sin(t * 38f * TWO_PI) * 0.15f
                        thunderLp += (rumble - thunderLp) * 0.014f
                        val tOut = thunderLp * attack * decay * 1.45f
                        outL += tOut * (1f - thunderPan * 0.65f)
                        outR += tOut * (0.35f + thunderPan * 0.65f)
                    }

                    // Cozy distant firework thump + gentle sparkle crackle
                    if (fireworkAge < 1.35f) {
                        fireworkAge += invSr
                        val thumpEnv = exp(-fireworkAge * 6.5f)
                        val thumpRaw = (whiteL + whiteR) * 0.38f + sin(TWO_PI * 88f * fireworkAge) * 0.22f
                        fireworkLp += (thumpRaw - fireworkLp) * 0.065f
                        val crackle = if (fireworkAge in 0.08f..0.85f && rng.nextFloat() < 0.025f * dropProbScale) {
                            (rng.nextFloat() - 0.5f) * 0.38f * exp(-(fireworkAge - 0.08f) * 3.0f)
                        } else 0f
                        val fOut = fireworkLp * thumpEnv * 0.72f + crackle
                        outL += fOut * cos(fireworkPan * HALF_PI)
                        outR += fOut * sin(fireworkPan * HALF_PI)
                    }

                    // Delicate distant New Year sleigh bells
                    if (bellsAllowed) {
                        nextBellCountdown -= invSr
                        if (nextBellCountdown <= 0f) {
                            val count = if (rng.nextFloat() < 0.55f) 2 else 3
                            val clusterPan = 0.2f + rng.nextFloat() * 0.6f
                            for (v in 0 until count) {
                                bellAge[v] = -v * (0.11f + rng.nextFloat() * 0.09f)
                                bellFreq[v] = BELL_NOTES[rng.nextInt(BELL_NOTES.size)] * (0.985f + rng.nextFloat() * 0.03f)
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
                                val tone = sin(TWO_PI * f * ba) * 0.55f +
                                    sin(TWO_PI * (f * 1.503f) * ba) * 0.28f * exp(-ba * 3.8f) +
                                    sin(TWO_PI * (f * 2.012f) * ba) * 0.17f * exp(-ba * 5.2f)
                                val s = tone * envBell * bellGain[v]
                                val p = bellPan[v]
                                outL += s * cos(p * HALF_PI)
                                outR += s * sin(p * HALF_PI)
                            }
                        }
                    }

                    // Gentle spring/summer daytime bird chirp or summer night cricket whisper
                    if (!isWinterOrSnow && targetStorm < 0.2f && targetRain < 0.2f) {
                        if (env.nightFactor > 0.55f && env.primarySeason == Season.SUMMER) {
                            cricketPhase += invSr
                            val pulse = if ((cricketPhase % 1.4f) < 0.25f) {
                                sin(TWO_PI * 34f * cricketPhase).coerceAtLeast(0f)
                            } else 0f
                            val cSample = sin(TWO_PI * 3850f * t) * pulse * 0.016f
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
                                val bSample = sin(TWO_PI * chirpF * birdAge) * chirpEnv * 0.024f
                                outL += bSample * cos(birdPan * HALF_PI)
                                outR += bSample * sin(birdPan * HALF_PI)
                            }
                        }
                    }

                    val mixedL = (outL * gMaster).coerceIn(-0.92f, 0.92f)
                    val mixedR = (outR * gMaster).coerceIn(-0.92f, 0.92f)
                    if (channelCount == 2) {
                        pcm[i * 2] = (mixedL * 32767f).toInt().toShort()
                        pcm[i * 2 + 1] = (mixedR * 32767f).toInt().toShort()
                    } else {
                        pcm[i] = (((mixedL + mixedR) * 0.5f) * 32767f).toInt().toShort()
                    }
                }

                val written = runCatching { track.write(pcm, 0, pcm.size) }.getOrDefault(AudioTrack.ERROR)
                if (written < 0) {
                    return true
                }
            }
            return false
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.release() }
        }
    }

    private companion object {
        const val MAX_INIT_RETRIES = 4
        const val TWO_PI = (2.0 * PI).toFloat()
        const val HALF_PI = (0.5 * PI).toFloat()
        val CHIME_NOTES = floatArrayOf(2093f, 2637f, 3136f, 3520f)
        val BELL_NOTES = floatArrayOf(2093f, 2349f, 2637f, 3136f, 3520f)
    }
}
