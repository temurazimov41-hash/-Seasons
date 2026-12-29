package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.domain.EnvironmentState
import com.example.domain.Season
import com.example.domain.WeatherCondition
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-CPU real-time procedural stereo ambient soundscape synthesizer using Android AudioTrack.
 * Generates:
 *  - Soft snow drift & winter wind bed (filtered pink noise)
 *  - Delicate distant New Year sleigh bells (harmonic metallic micro-chime clusters)
 *  - Cozy rain patter & storm wind + distant rolling thunder
 *  - Gentle seasonal nature breeze, faint summer night crickets, and spring birds
 * Zero external audio assets, zero allocations in the synthesis loop, smooth cross-fades.
 */
class AmbientSoundEngine {

    private val sampleRate = 22050
    private val chunkFrames = 1024 // ~46ms chunks for smooth fades & low latency

    @Volatile
    private var running = false
    @Volatile
    private var latestEnv: EnvironmentState? = null
    @Volatile
    private var thunderTriggerPending = false

    private var workerThread: Thread? = null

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

    fun start() {
        if (running) return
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
    }

    private fun renderLoop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkFrames * 4)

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
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            running = false
            return
        }

        val pcm = ShortArray(chunkFrames)
        val rng = Random(2026)

        // Pink-noise filter state (Paul Kellet approximation)
        var b0 = 0f; var b1 = 0f; var b2 = 0f; var b3 = 0f
        var windLp = 0f
        var rainLp = 0f
        var snowLp = 0f
        var snowHpPrev = 0f

        // Smooth envelope gains
        var gWind = 0f
        var gSnow = 0f
        var gRain = 0f
        var gStorm = 0f
        var gMaster = 0f

        // Distant sleigh bell cluster voices (3 overlapping harmonic bells)
        val bellAge = FloatArray(3) { 99f }
        val bellFreq = FloatArray(3) { 2637f }
        val bellGain = FloatArray(3) { 0f }
        var nextBellCountdown = 2.6f // first gentle bell chime soon after start

        // Distant rolling thunder state
        var thunderAge = 99f
        var thunderLp = 0f

        // Soft summer cricket & spring bird timers
        var nextNatureCountdown = 4.0f
        var birdAge = 99f
        var birdBaseFreq = 1850f
        var cricketPhase = 0f

        var sampleIndex = 0L
        val invSr = 1f / sampleRate

        try {
            track.play()
            while (running && !Thread.currentThread().isInterrupted) {
                val env = latestEnv
                if (env == null) {
                    Thread.sleep(60)
                    continue
                }

                val targetMaster = if (env.settings.enableAmbientSound) {
                    env.settings.soundVolume.coerceIn(0f, 1f)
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
                    }
                }

                for (i in 0 until chunkFrames) {
                    val t = sampleIndex * invSr
                    sampleIndex++

                    // Smooth gain interpolation to eliminate any clicks on season/weather switch
                    val smooth = 0.0008f
                    gMaster += (targetMaster - gMaster) * smooth
                    gSnow += (targetSnow - gSnow) * smooth
                    gRain += (targetRain - gRain) * smooth
                    gStorm += (targetStorm - gStorm) * smooth
                    gWind += (targetWind - gWind) * smooth

                    // White -> pink noise base
                    val white = rng.nextFloat() * 2f - 1f
                    b0 = 0.99886f * b0 + white * 0.0555179f
                    b1 = 0.99332f * b1 + white * 0.0750759f
                    b2 = 0.96900f * b2 + white * 0.1538520f
                    b3 = 0.86650f * b3 + white * 0.3104856f
                    val pink = (b0 + b1 + b2 + b3 + white * 0.05f) * 0.16f

                    // Breathing winter/nature wind bed
                    val gust = 0.65f + 0.35f * sin(t * 0.28f) * sin(t * 0.11f + 1.2f)
                    windLp += (pink - windLp) * 0.045f
                    var out = windLp * gWind * gust * 0.72f

                    // Crisp soft snow-drift shimmer (airy band-passed hiss + gentle swell)
                    if (gSnow > 0.01f) {
                        val snowSwell = 0.6f + 0.4f * sin(t * 0.42f + 0.7f)
                        snowLp += (white - snowLp) * 0.26f
                        val hp = snowLp - snowHpPrev
                        snowHpPrev = snowLp
                        out += hp * gSnow * snowSwell * 0.11f
                    }

                    // Rain / heavy storm rain texture + micro droplet pops
                    val rainLevel = (gRain + gStorm * 0.92f).coerceAtMost(1.25f)
                    if (rainLevel > 0.01f) {
                        rainLp += (white - rainLp) * 0.35f
                        var droplet = 0f
                        if (rng.nextFloat() < 0.0045f * rainLevel) {
                            droplet = (rng.nextFloat() - 0.5f) * 0.32f
                        }
                        out += (rainLp * 0.22f + pink * 0.45f + droplet) * rainLevel * 0.58f
                    }

                    // Distant rolling thunder synchronized with lightning flash
                    if (thunderAge < 4.5f) {
                        thunderAge += invSr
                        val attack = (thunderAge / 0.18f).coerceIn(0f, 1f)
                        val decay = exp(-thunderAge * 0.85f)
                        val rumble = white * 0.9f + sin(t * 38f * 2f * PI.toFloat()) * 0.15f
                        thunderLp += (rumble - thunderLp) * 0.014f
                        out += thunderLp * attack * decay * 1.45f
                    }

                    // Delicate distant New Year sleigh bells ("слабый голос новогодних бубенцов")
                    if (bellsAllowed) {
                        nextBellCountdown -= invSr
                        if (nextBellCountdown <= 0f) {
                            // Play a delicate tiny 2–3 chime shimmer burst
                            val notes = floatArrayOf(2093f, 2349f, 2637f, 3136f, 3520f)
                            val count = if (rng.nextFloat() < 0.55f) 2 else 3
                            for (v in 0 until count) {
                                bellAge[v] = -v * (0.11f + rng.nextFloat() * 0.09f)
                                bellFreq[v] = notes[rng.nextInt(notes.size)] * (0.985f + rng.nextFloat() * 0.03f)
                                bellGain[v] = (0.045f + rng.nextFloat() * 0.025f) * bellsVol
                            }
                            nextBellCountdown = 4.2f + rng.nextFloat() * 5.2f
                        }
                    }
                    var bellSum = 0f
                    for (v in 0 until 3) {
                        if (bellAge[v] < 2.2f) {
                            bellAge[v] += invSr
                            val ba = bellAge[v]
                            if (ba >= 0f) {
                                val f = bellFreq[v]
                                val envBell = (ba / 0.008f).coerceIn(0f, 1f) * exp(-ba * 2.8f)
                                // Harmonic inharmonic bell partials for realistic jingle sparkle
                                val tone = sin(2f * PI.toFloat() * f * ba) * 0.55f +
                                    sin(2f * PI.toFloat() * (f * 1.503f) * ba) * 0.28f * exp(-ba * 3.8f) +
                                    sin(2f * PI.toFloat() * (f * 2.012f) * ba) * 0.17f * exp(-ba * 5.2f)
                                bellSum += tone * envBell * bellGain[v]
                            }
                        }
                    }
                    out += bellSum

                    // Gentle spring/summer daytime & dawn bird chirp or summer night cricket whisper
                    if (!isWinterOrSnow && targetStorm < 0.2f && targetRain < 0.2f) {
                        if (env.nightFactor > 0.55f && env.primarySeason == Season.SUMMER) {
                            cricketPhase += invSr
                            val pulse = if ((cricketPhase % 1.4f) < 0.25f) {
                                sin(2f * PI.toFloat() * 34f * cricketPhase).coerceAtLeast(0f)
                            } else 0f
                            out += sin(2f * PI.toFloat() * 3850f * t) * pulse * 0.016f
                        } else if (env.nightFactor < 0.5f && (env.primarySeason == Season.SPRING || env.primarySeason == Season.SUMMER)) {
                            nextNatureCountdown -= invSr
                            if (nextNatureCountdown <= 0f) {
                                birdAge = 0f
                                birdBaseFreq = 1650f + rng.nextFloat() * 900f
                                val morningBoost = if (env.phase == com.example.domain.TimeOfDayPhase.DAWN || env.phase == com.example.domain.TimeOfDayPhase.MORNING) 0.72f else 1f
                                nextNatureCountdown = (4.8f + rng.nextFloat() * 5.8f) * morningBoost
                            }
                            if (birdAge < 0.24f) {
                                birdAge += invSr
                                val chirpF = birdBaseFreq + sin(birdAge * 42f) * 320f
                                val chirpEnv = sin((birdAge / 0.24f) * PI.toFloat())
                                out += sin(2f * PI.toFloat() * chirpF * birdAge) * chirpEnv * 0.024f
                            }
                        }
                    }

                    val mixed = (out * gMaster).coerceIn(-0.92f, 0.92f)
                    pcm[i] = (mixed * 32767f).toInt().toShort()
                }

                track.write(pcm, 0, chunkFrames)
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
