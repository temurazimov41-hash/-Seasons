package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.SeasonAndTimeEngine
import com.example.domain.EnvironmentState
import com.example.domain.HolidayEvent
import com.example.domain.Season
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-allocation pooled atmospheric & weather particle engine:
 * chimney smoke plumes, snowflakes, rain streaks + ripples, swirling autumn leaves / spring petals,
 * golden summer fireflies, fog banks, and twinkling stars.
 */
class ParticleSystem(private val rng: Random = Random(1337)) {

    private class Particle {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var size = 1f
        var alpha = 1f
        var age = 0f
        var life = 1f
        var phase = 0f
        var color = Color.WHITE
        var active = false
        var kind = 0
    }

    private val smokePool = Array(56) { Particle() }
    private val precipPool = Array(140) { Particle() }
    private val floraPool = Array(36) { Particle() }
    private val fireflyPool = Array(26) { Particle() }
    private val ripplePool = Array(28) { Particle() }
    private val fogPool = Array(6) { Particle() }
    private val sparkPool = Array(120) { Particle() } // interactive tap sparkles & holiday fireworks
    private val rocketPool = Array(6) { Particle() } // rising firework rockets before burst
    private val holidayFloatPool = Array(32) { Particle() } // confetti, hearts, sky lanterns, embers

    private val shaders = AtmosphereShaders()

    private var elapsed = 0f
    private var smokeAccum = 0f
    private var rippleAccum = 0f
    private var shootingStarTimer = 11f
    private var shootingStarActive = false
    private var shootingStarX = 0f
    private var shootingStarY = 0f
    private var shootingStarAge = 0f
    private var fireworkTimer = 3.2f
    private var onFireworkBurst: (() -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        for (p in precipPool) {
            p.x = rng.nextFloat()
            p.y = rng.nextFloat()
            p.size = 0.7f + rng.nextFloat() * 1.4f
            p.phase = rng.nextFloat() * 6.28f
            p.active = true
        }
        for (p in floraPool) {
            p.x = rng.nextFloat()
            p.y = rng.nextFloat()
            p.size = 1.6f + rng.nextFloat() * 2.2f
            p.phase = rng.nextFloat() * 6.28f
            p.vx = 0.02f + rng.nextFloat() * 0.03f
            p.vy = 0.028f + rng.nextFloat() * 0.032f
            p.active = true
        }
        for (p in fireflyPool) {
            p.x = 0.08f + rng.nextFloat() * 0.84f
            p.y = 0.25f + rng.nextFloat() * 0.68f
            p.phase = rng.nextFloat() * 6.28f
            p.size = 1.8f + rng.nextFloat() * 1.8f
            p.active = true
        }
        for (i in fogPool.indices) {
            fogPool[i].x = rng.nextFloat() * 1.4f - 0.2f
            fogPool[i].y = 0.18f + i * 0.13f
            fogPool[i].size = 0.24f + rng.nextFloat() * 0.18f
            fogPool[i].vx = 0.008f + rng.nextFloat() * 0.009f
            fogPool[i].active = true
        }
        for (p in holidayFloatPool) {
            p.x = rng.nextFloat()
            p.y = rng.nextFloat()
            p.phase = rng.nextFloat() * 6.28f
            p.size = 2.0f + rng.nextFloat() * 2.2f
            p.vx = (rng.nextFloat() - 0.5f) * 0.024f
            p.vy = 0.032f + rng.nextFloat() * 0.028f
            p.active = true
        }
    }

    fun setFireworkBurstListener(listener: (() -> Unit)?) {
        onFireworkBurst = listener
    }

    fun triggerFireworkSalvo(holiday: HolidayEvent) {
        val activePalette = if (holiday == HolidayEvent.NONE) HolidayEvent.FESTIVAL.palette else holiday.palette
        val launchXs = floatArrayOf(0.24f, 0.50f, 0.76f)
        for (i in launchXs.indices) {
            launchRocket(
                startX = (launchXs[i] + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.14f, 0.86f),
                targetY = (0.07f + rng.nextFloat() * 0.11f).coerceIn(0.05f, 0.22f),
                delaySec = i * 0.28f,
                color = activePalette[rng.nextInt(activePalette.size)]
            )
        }
    }

    fun launchRocketAt(nx: Float, ny: Float, holiday: HolidayEvent) {
        val palette = if (holiday == HolidayEvent.NONE) HolidayEvent.FESTIVAL.palette else holiday.palette
        launchRocket(
            startX = nx.coerceIn(0.12f, 0.88f),
            targetY = ny.coerceIn(0.05f, 0.26f),
            delaySec = 0f,
            color = palette[rng.nextInt(palette.size)]
        )
    }

    private fun launchRocket(startX: Float, targetY: Float, delaySec: Float, color: Int) {
        val slot = rocketPool.firstOrNull { !it.active } ?: return
        slot.active = true
        slot.x = startX
        slot.y = 0.34f
        slot.vx = (rng.nextFloat() - 0.5f) * 0.04f
        slot.vy = -0.36f
        slot.age = -delaySec
        slot.life = ((0.34f - targetY) / 0.36f).coerceIn(0.32f, 0.95f)
        slot.color = color
    }

    fun update(dt: Float, env: EnvironmentState) {
        val clampedDt = dt.coerceIn(0f, 0.1f)
        elapsed += clampedDt

        val windFactor = (env.weather.windSpeedKmh.toFloat() / 22f).coerceIn(0.1f, 2.4f)
        val windDriftX = SeasonAndTimeEngine.computeWindDriftX(env.weather.windDirectionDeg)
        val density = (env.settings.particleDensity * env.effectiveQuality.particleScale).coerceIn(0.2f, 1f)

        // 1. Rising chimney smoke puffs from all 4 cottages drifting with real wind direction
        smokeAccum += clampedDt
        if (smokeAccum >= 0.18f) {
            smokeAccum = 0f
            for (chimney in WorldMap.chimneys) {
                val p = smokePool.firstOrNull { !it.active } ?: break
                p.active = true
                p.x = chimney.x + (rng.nextFloat() - 0.5f) * 0.005f
                p.y = chimney.y - 0.006f
                p.vx = 0.012f * windFactor * windDriftX + (rng.nextFloat() - 0.5f) * 0.005f
                p.vy = -0.022f - rng.nextFloat() * 0.010f
                p.size = 3.2f + rng.nextFloat() * 2.0f
                p.age = 0f
                p.life = 3.8f + rng.nextFloat() * 2.2f
                p.phase = rng.nextFloat() * 6.28f
            }
        }
        for (p in smokePool) {
            if (!p.active) continue
            p.age += clampedDt
            if (p.age >= p.life) {
                p.active = false
                continue
            }
            p.x += (p.vx + sin(elapsed * 1.4f + p.phase) * 0.004f) * clampedDt
            p.y += p.vy * clampedDt
            p.size += clampedDt * 5.2f
        }

        // 2. Precipitation (snow OR rain slanted by REAL wind direction!)
        val showSnow = env.weather.condition.hasSnow && env.settings.enableSnow
        val showRain = env.weather.condition.hasRain && env.settings.enableRain
        val isStorm = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val isDrizzle = env.weather.condition == com.example.domain.WeatherCondition.DRIZZLE
        val activePrecipCount = resolveActivePrecipCount(env)
        for (i in 0 until activePrecipCount) {
            val p = precipPool[i]
            if (showRain) {
                val speedMult = if (isStorm) 1.38f else if (isDrizzle) 0.72f else 1.0f
                p.x += (0.085f * windFactor * windDriftX * speedMult) * clampedDt
                p.y += ((0.85f + p.size * 0.25f) * speedMult) * clampedDt
            } else if (showSnow) {
                p.x += (0.032f * windFactor * windDriftX + sin(elapsed * 1.8f + p.phase) * 0.022f) * clampedDt
                p.y += (0.085f + p.size * 0.042f) * clampedDt
            }
            if (p.y > 1.04f) {
                p.y = -0.04f
                p.x = rng.nextFloat()
            }
            if (p.x > 1.08f) p.x -= 1.14f
            if (p.x < -0.06f) p.x += 1.14f
        }

        // 3. Seasonal flora drift (autumn leaves, spring petals, winter wind snow puffs)
        val floraSpeed = 0.7f + windFactor * 0.85f
        for (p in floraPool) {
            p.x += (p.vx * floraSpeed * windDriftX + sin(elapsed * 2.1f + p.phase) * 0.022f) * clampedDt
            p.y += (p.vy * floraSpeed) * clampedDt
            if (p.y > 1.04f) {
                p.y = -0.04f
                p.x = rng.nextFloat()
            }
            if (p.x > 1.06f) p.x = -0.04f
            if (p.x < -0.06f) p.x = 1.04f
        }

        // 4. Summer fireflies at dusk/night
        for (p in fireflyPool) {
            p.x += sin(elapsed * 0.65f + p.phase) * 0.008f * clampedDt
            p.y += cos(elapsed * 0.52f + p.phase * 1.3f) * 0.006f * clampedDt
        }

        // 5. Concentric rain ripples & calm lake water rings
        rippleAccum += clampedDt
        val rippleInterval = if (showRain) 0.14f else 0.75f
        if (rippleAccum >= rippleInterval) {
            rippleAccum = 0f
            val slot = ripplePool.firstOrNull { !it.active }
            if (slot != null) {
                slot.active = true
                slot.age = 0f
                slot.life = if (showRain) 0.95f else 2.0f
                slot.kind = 0
                if (showRain && rng.nextFloat() < 0.55f) {
                    val puddle = WorldMap.rainPuddles[rng.nextInt(WorldMap.rainPuddles.size)]
                    slot.x = puddle.x + (rng.nextFloat() - 0.5f) * 0.04f
                    slot.y = puddle.y + (rng.nextFloat() - 0.5f) * 0.03f
                } else {
                    slot.x = 0.09f + rng.nextFloat() * 0.25f
                    slot.y = 0.50f + rng.nextFloat() * 0.19f
                }
            }
        }
        for (p in ripplePool) {
            if (!p.active) continue
            p.age += clampedDt
            if (p.age >= p.life) p.active = false
        }

        // 6. Fog drift (API 24-32 fallback clouds)
        for (p in fogPool) {
            p.x += p.vx * windDriftX * (0.6f + windFactor * 0.5f) * clampedDt
            if (p.x > 1.35f) p.x = -0.35f
            if (p.x < -0.35f) p.x = 1.35f
        }

        // 7. Shooting stars on clear nights
        val clearNight = env.nightFactor > 0.55f && env.weather.cloudCoverPercent < 45
        if (shootingStarActive) {
            shootingStarAge += clampedDt
            if (shootingStarAge > 0.95f) shootingStarActive = false
        } else if (clearNight) {
            shootingStarTimer -= clampedDt
            if (shootingStarTimer <= 0f) {
                shootingStarActive = true
                shootingStarAge = 0f
                shootingStarX = 0.12f + rng.nextFloat() * 0.52f
                shootingStarY = 0.02f + rng.nextFloat() * 0.08f
                shootingStarTimer = 14f + rng.nextFloat() * 14f
            }
        }

        // 8. Holiday fireworks rockets over the pine ridge (for ALL active holidays!)
        val holiday = env.activeHoliday
        val fireworksAllowed = holiday != HolidayEvent.NONE &&
            holiday.hasFireworksAtNight &&
            !env.weather.condition.hasRain &&
            (env.nightFactor > 0.35f || holiday == HolidayEvent.FESTIVAL || holiday == HolidayEvent.VICTORY_DAY)
        if (fireworksAllowed) {
            fireworkTimer -= clampedDt
            if (fireworkTimer <= 0f) {
                val fx = 0.18f + rng.nextFloat() * 0.64f
                val fy = 0.06f + rng.nextFloat() * 0.12f
                val col = holiday.palette[rng.nextInt(holiday.palette.size)]
                launchRocket(fx, fy, delaySec = 0f, color = col)
                fireworkTimer = if (holiday == HolidayEvent.NEW_YEAR || holiday == HolidayEvent.VICTORY_DAY || holiday == HolidayEvent.FESTIVAL) {
                    2.6f + rng.nextFloat() * 3.4f
                } else {
                    4.8f + rng.nextFloat() * 5.2f
                }
            }
        }

        // 8.5. Update rising rockets -> explode into colorful multi-spark peonies!
        for (r in rocketPool) {
            if (!r.active) continue
            r.age += clampedDt
            if (r.age < 0f) continue
            r.x += r.vx * clampedDt
            r.y += r.vy * clampedDt
            if (r.age >= r.life) {
                r.active = false
                spawnFireworkBurst(r.x, r.y, r.color, holiday)
                onFireworkBurst?.invoke()
            }
        }

        // 8.8. Update floating holiday confetti, hearts, sky lanterns & embers
        if (holiday != HolidayEvent.NONE) {
            val risingMode = holiday == HolidayEvent.VALENTINES || holiday.isFloatingLanternHoliday || holiday == HolidayEvent.HALLOWEEN
            for (p in holidayFloatPool) {
                val wobble = sin(elapsed * 2.1f + p.phase) * 0.018f
                p.x += (p.vx * 0.45f + wobble) * clampedDt
                if (risingMode) {
                    p.y -= (p.vy * 0.72f) * clampedDt
                    if (p.y < -0.05f) {
                        p.y = 0.96f
                        p.x = rng.nextFloat()
                    }
                } else {
                    p.y += (p.vy * 1.15f) * clampedDt
                    if (p.y > 1.05f) {
                        p.y = -0.05f
                        p.x = rng.nextFloat()
                    }
                }
                if (p.x > 1.05f) p.x = -0.05f
                if (p.x < -0.05f) p.x = 1.05f
            }
        }

        // 9. Update spark/firework particles
        for (p in sparkPool) {
            if (!p.active) continue
            p.age += clampedDt
            if (p.age >= p.life) {
                p.active = false
                continue
            }
            p.vy += (if (p.kind == 1) 0.088f else 0.16f) * clampedDt
            p.vx *= (1f - clampedDt * 0.55f)
            p.x += p.vx * clampedDt
            p.y += p.vy * clampedDt
        }
    }

    fun triggerTapBurst(nx: Float, ny: Float, isLake: Boolean, env: EnvironmentState) {
        if (isLake) {
            repeat(2) { i ->
                val slot = ripplePool.firstOrNull { !it.active } ?: return@repeat
                slot.active = true
                slot.x = nx
                slot.y = ny
                slot.age = -i * 0.18f
                slot.life = 1.6f
                slot.kind = 1
            }
        }
        val snowBurst = env.primarySeason == Season.WINTER || env.weather.condition == com.example.domain.WeatherCondition.SNOW
        if (env.activeHoliday != HolidayEvent.NONE && ny < 0.30f) {
            launchRocketAt(nx, ny, env.activeHoliday)
        } else {
            val palette = if (env.activeHoliday != HolidayEvent.NONE) env.activeHoliday.palette else null
            spawnSparkBurst(
                nx, ny,
                count = if (isLake) 8 else 14,
                firework = env.activeHoliday != HolidayEvent.NONE || (!snowBurst && env.nightFactor > 0.5f),
                overrideColor = palette?.get(rng.nextInt(palette.size))
            )
        }
    }

    private fun spawnFireworkBurst(cx: Float, cy: Float, primaryColor: Int, holiday: HolidayEvent) {
        val palette = if (holiday != HolidayEvent.NONE) holiday.palette else HolidayEvent.FESTIVAL.palette
        val secondaryColor = palette[rng.nextInt(palette.size)]
        val count = 24
        for (i in 0 until count) {
            val slot = sparkPool.firstOrNull { !it.active } ?: break
            val ang = (i.toFloat() / count) * 6.28318f + (rng.nextFloat() - 0.5f) * 0.22f
            val innerRing = i % 3 == 0
            val speed = (if (innerRing) 0.048f else 0.088f) + rng.nextFloat() * 0.032f
            slot.active = true
            slot.x = cx
            slot.y = cy
            slot.vx = cos(ang) * speed
            slot.vy = sin(ang) * speed * 0.72f - 0.015f
            slot.age = 0f
            slot.life = 1.25f + rng.nextFloat() * 0.65f
            slot.size = (if (innerRing) 1.7f else 2.2f) + rng.nextFloat() * 1.1f
            slot.color = if (innerRing) secondaryColor else primaryColor
            slot.kind = 1
        }
    }

    private fun spawnSparkBurst(cx: Float, cy: Float, count: Int, firework: Boolean, overrideColor: Int? = null) {
        val colors = if (firework) {
            intArrayOf(0xFFFFD87A.toInt(), 0xFFFF866B.toInt(), 0xFF8BE0FF.toInt(), 0xFFFFF2C2.toInt())
        } else {
            intArrayOf(0xFFF4FAFF.toInt(), 0xFFDCEEFF.toInt(), 0xFFFFF0C8.toInt())
        }
        val baseColor = overrideColor ?: colors[rng.nextInt(colors.size)]
        for (i in 0 until count) {
            val slot = sparkPool.firstOrNull { !it.active } ?: break
            val ang = (i.toFloat() / count) * 6.28318f + (rng.nextFloat() - 0.5f) * 0.35f
            val speed = (if (firework) 0.045f else 0.032f) + rng.nextFloat() * 0.045f
            slot.active = true
            slot.x = cx
            slot.y = cy
            slot.vx = cos(ang) * speed
            slot.vy = sin(ang) * speed * 0.72f - (if (firework) 0.025f else 0.035f)
            slot.age = 0f
            slot.life = if (firework) (1.1f + rng.nextFloat() * 0.6f) else (0.55f + rng.nextFloat() * 0.35f)
            slot.size = if (firework) (1.6f + rng.nextFloat() * 1.4f) else (1.4f + rng.nextFloat() * 1.2f)
            slot.color = baseColor
            slot.kind = if (firework) 1 else 0
        }
    }

    private fun resolveActivePrecipCount(env: EnvironmentState): Int {
        val density = (env.settings.particleDensity * env.effectiveQuality.particleScale).coerceIn(0.2f, 1f)
        return when (env.weather.condition) {
            com.example.domain.WeatherCondition.STORM -> precipPool.size
            com.example.domain.WeatherCondition.DRIZZLE ->
                (precipPool.size * density * 0.55f).toInt().coerceAtLeast(18)
            else -> (precipPool.size * density).toInt().coerceAtLeast(24)
        }
    }

    fun countActiveParticles(env: EnvironmentState): Int {
        var total = smokePool.count { it.active }
        val density = (env.settings.particleDensity * env.effectiveQuality.particleScale).coerceIn(0.2f, 1f)
        if ((env.weather.condition.hasSnow && env.settings.enableSnow) ||
            (env.weather.condition.hasRain && env.settings.enableRain)
        ) {
            total += resolveActivePrecipCount(env)
        }
        if (env.primarySeason == Season.AUTUMN || env.primarySeason == Season.SPRING) {
            total += (floraPool.size * density * 0.6f).toInt()
        }
        if (env.primarySeason == Season.SUMMER && env.nightFactor > 0.35f) {
            total += fireflyPool.size
        }
        return total
    }

    fun drawSmokeAndRipples(
        canvas: Canvas,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        // Water & puddle ripples (plus larger interactive tap ripples)
        val showWaterRipples = env.primarySeason != Season.WINTER || env.weather.condition.hasRain
        if (env.settings.enableReflections) {
            for (p in ripplePool) {
                if (!p.active || p.age < 0f) continue
                if (p.kind == 0 && !showWaterRipples) continue
                val t = (p.age / p.life).coerceIn(0f, 1f)
                val maxR = if (p.kind == 1) 28f else 18f
                val r = (3f + t * maxR) * unitScale
                val baseAlpha = if (p.kind == 1) 185f else if (env.weather.condition.hasRain) 135f else 68f
                val alpha = ((1f - t) * baseAlpha).toInt().coerceIn(0, 195)
                strokePaint.color = Color.argb(alpha, 224, 244, 255)
                strokePaint.strokeWidth = (if (p.kind == 1) 1.5f else 1.0f) * unitScale
                canvas.drawOval(
                    mapX(p.x) - r,
                    mapY(p.y) - r * 0.56f,
                    mapX(p.x) + r,
                    mapY(p.y) + r * 0.56f,
                    strokePaint
                )
            }
        }

        // Soft curling chimney smoke (cozier in winter/autumn/night)
        val smokeBoost = if (env.primarySeason == Season.WINTER || env.primarySeason == Season.AUTUMN) 1f else 0.55f
        for (p in smokePool) {
            if (!p.active) continue
            val t = p.age / p.life
            val alpha = (sin(t * PI) * 85f * smokeBoost).toInt().coerceIn(0, 100)
            if (alpha <= 2) continue
            val lum = (232 - (env.nightFactor * 75f)).toInt().coerceIn(130, 240)
            paint.color = Color.argb(alpha, lum, lum + 3, (lum + 10).coerceAtMost(255))
            canvas.drawCircle(mapX(p.x), mapY(p.y), p.size * unitScale, paint)
        }
    }

    fun drawWeatherForeground(
        canvas: Canvas,
        width: Float,
        height: Float,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        val density = (env.settings.particleDensity * env.effectiveQuality.particleScale).coerceIn(0.2f, 1f)

        // Summer twilight/night glowing fireflies
        val summerW = env.seasonWeight(Season.SUMMER)
        if (summerW > 0.2f && env.nightFactor > 0.28f) {
            val ffVis = summerW * ((env.nightFactor - 0.28f) / 0.5f).coerceIn(0f, 1f)
            for (p in fireflyPool) {
                val pulse = (0.35f + 0.65f * sin(elapsed * 2.8f + p.phase).coerceAtLeast(0f))
                val alpha = (pulse * ffVis * 220f).toInt().coerceIn(0, 230)
                if (alpha < 10) continue
                val sx = mapX(p.x)
                val sy = mapY(p.y)
                paint.color = Color.argb((alpha * 0.35f).toInt(), 255, 224, 105)
                canvas.drawCircle(sx, sy, p.size * 3.8f * unitScale, paint)
                paint.color = Color.argb(alpha, 255, 245, 168)
                canvas.drawCircle(sx, sy, p.size * 0.9f * unitScale, paint)
            }
        }

        // Swirling autumn leaves / spring petals
        val autumnW = env.seasonWeight(Season.AUTUMN)
        val springW = env.seasonWeight(Season.SPRING)
        val windyBoost = env.weather.windSpeedKmh > 18.0
        if (autumnW > 0.2f || springW > 0.25f || (env.primarySeason == Season.WINTER && windyBoost)) {
            val floraCount = (floraPool.size * density * (if (windyBoost) 1f else 0.55f)).toInt()
            for (i in 0 until floraCount) {
                val p = floraPool[i]
                val sx = p.x * width
                val sy = p.y * height
                when {
                    autumnW >= springW && autumnW > 0.2f -> {
                        val leafColor = when (i % 3) {
                            0 -> Color.argb((215 * autumnW).toInt(), 218, 92, 42)
                            1 -> Color.argb((215 * autumnW).toInt(), 238, 168, 56)
                            else -> Color.argb((215 * autumnW).toInt(), 178, 54, 42)
                        }
                        paint.color = leafColor
                        canvas.save()
                        canvas.translate(sx, sy)
                        canvas.rotate(elapsed * 95f + p.phase * 57f)
                        canvas.drawOval(-p.size * unitScale, -p.size * 0.5f * unitScale, p.size * unitScale, p.size * 0.5f * unitScale, paint)
                        canvas.restore()
                    }
                    springW > 0.25f -> {
                        paint.color = Color.argb((190 * springW).toInt(), 255, 214, 226)
                        canvas.drawCircle(sx, sy, p.size * 0.72f * unitScale, paint)
                    }
                    else -> {
                        // Winter pine wind snow gust puff
                        paint.color = Color.argb(115, 240, 248, 255)
                        canvas.drawCircle(sx, sy, p.size * 0.85f * unitScale, paint)
                    }
                }
            }
        }

        // Shooting star gliding across clear night sky
        if (shootingStarActive && env.nightFactor > 0.45f) {
            val t = (shootingStarAge / 0.95f).coerceIn(0f, 1f)
            val sx = mapX(shootingStarX + t * 0.24f)
            val sy = mapY(shootingStarY + t * 0.11f)
            val tailX = sx - 32f * unitScale
            val tailY = sy - 14f * unitScale
            val alpha = (sin(t * PI) * 235f).toInt().coerceIn(0, 240)
            strokePaint.color = Color.argb(alpha, 242, 248, 255)
            strokePaint.strokeWidth = 1.6f * unitScale
            canvas.drawLine(tailX, tailY, sx, sy, strokePaint)
            paint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawCircle(sx, sy, 2.2f * unitScale, paint)
        }

        // Fog volumetric haze: GPU AGSL FBM shader on API 33+, layered Canvas mist fallback on API 24–32
        if (env.settings.enableFog && env.weather.condition == com.example.domain.WeatherCondition.FOG) {
            val windDriftX = SeasonAndTimeEngine.computeWindDriftX(env.weather.windDirectionDeg)
            val renderedByShader = shaders.drawVolumetricFog(
                canvas, width, height, elapsed, windDriftX, intensity = 0.92f
            )
            if (!renderedByShader) {
                paint.color = Color.argb(66, 206, 218, 228)
                canvas.drawRect(0f, 0f, width, height, paint)
                for (p in fogPool) {
                    val cx = p.x * width
                    val cy = p.y * height
                    val r = width * (p.size * 1.35f)
                    RenderCache.drawCircleGlow(canvas, cx, cy, r, RenderCache.fogMist, 128)
                }
            }
        }

        // Snow or Rain streaks slanted by real Open-Meteo wind_direction_10m
        val showSnow = env.weather.condition.hasSnow && env.settings.enableSnow
        val showRain = env.weather.condition.hasRain && env.settings.enableRain
        val isStorm = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val isDrizzle = env.weather.condition == com.example.domain.WeatherCondition.DRIZZLE
        val windDriftX = SeasonAndTimeEngine.computeWindDriftX(env.weather.windDirectionDeg)
        val activePrecipCount = resolveActivePrecipCount(env)
        if (showRain) {
            val windSlope = ((env.weather.windSpeedKmh.toFloat() / 20f).coerceIn(0.3f, 2.8f)) *
                windDriftX * (if (isStorm) 9.8f else 5.8f) * unitScale
            strokePaint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until activePrecipCount) {
                val p = precipPool[i]
                val sx = p.x * width
                val sy = p.y * height
                val len = (if (isStorm) 16f else if (isDrizzle) 8f else 11f + p.size * 8f) * unitScale
                val alpha = if (isStorm) {
                    (150 + (p.size * 42).toInt()).coerceAtMost(230)
                } else {
                    (115 + (p.size * 35).toInt()).coerceAtMost(195)
                }
                strokePaint.color = Color.argb(alpha, 212, 234, 250)
                strokePaint.strokeWidth = (if (isStorm) 1.25f else 0.85f) * unitScale
                canvas.drawLine(sx, sy, sx + windSlope, sy + len, strokePaint)
            }
            // Subtle rain droplets on glass edges (GPU AGSL shader, API 33+ only)
            shaders.drawRainOnGlass(canvas, width, height, elapsed, if (isStorm) 0.95f else 0.55f)
        } else if (showSnow) {
            for (i in 0 until activePrecipCount) {
                val p = precipPool[i]
                val sx = p.x * width
                val sy = p.y * height
                val alpha = (165 + (p.size * 45).toInt()).coerceAtMost(250)
                paint.color = Color.argb(alpha, 245, 250, 255)
                canvas.drawCircle(sx, sy, p.size * 1.85f * unitScale, paint)
            }
        }

        // Festive holiday floating confetti, hearts, sky lanterns, petals & embers
        val holiday = env.activeHoliday
        if (holiday != HolidayEvent.NONE) {
            val floatCount = (holidayFloatPool.size * density).toInt().coerceAtLeast(10)
            for (i in 0 until floatCount) {
                val p = holidayFloatPool[i]
                val sx = p.x * width
                val sy = p.y * height
                val col = holiday.palette[i % holiday.palette.size]
                when {
                    holiday == HolidayEvent.VALENTINES -> {
                        val r = p.size * 1.4f * unitScale
                        paint.color = Color.argb(190, Color.red(col), Color.green(col), Color.blue(col))
                        canvas.drawCircle(sx - r * 0.45f, sy - r * 0.2f, r * 0.55f, paint)
                        canvas.drawCircle(sx + r * 0.45f, sy - r * 0.2f, r * 0.55f, paint)
                        canvas.drawCircle(sx, sy + r * 0.3f, r * 0.52f, paint)
                    }
                    holiday.isFloatingLanternHoliday -> {
                        // Soft glowing warm sky lantern floating upward
                        val glowR = p.size * 4.4f * unitScale
                        RenderCache.drawCircleGlow(canvas, sx, sy, glowR, RenderCache.emberGlow, 115)
                        paint.color = Color.argb(235, 255, 240, 185)
                        val lw = p.size * 1.1f * unitScale
                        val lh = p.size * 1.5f * unitScale
                        canvas.drawRoundRect(sx - lw, sy - lh, sx + lw, sy + lh, 1.2f * unitScale, 1.2f * unitScale, paint)
                    }
                    holiday == HolidayEvent.HALLOWEEN -> {
                        paint.color = Color.argb(195, Color.red(col), Color.green(col), Color.blue(col))
                        canvas.drawCircle(sx, sy, p.size * 0.95f * unitScale, paint)
                    }
                    holiday == HolidayEvent.WOMENS_DAY -> {
                        paint.color = Color.argb(215, Color.red(col), Color.green(col), Color.blue(col))
                        canvas.save()
                        canvas.translate(sx, sy)
                        canvas.rotate(elapsed * 80f + p.phase * 57f)
                        canvas.drawOval(-p.size * unitScale, -p.size * 0.55f * unitScale, p.size * unitScale, p.size * 0.55f * unitScale, paint)
                        canvas.restore()
                    }
                    else -> {
                        // Tumbling festive confetti!
                        paint.color = Color.argb(220, Color.red(col), Color.green(col), Color.blue(col))
                        canvas.save()
                        canvas.translate(sx, sy)
                        canvas.rotate(elapsed * 140f + p.phase * 57f)
                        val w = p.size * 1.15f * unitScale
                        val h = p.size * 0.52f * unitScale
                        canvas.drawRect(-w, -h, w, h, paint)
                        canvas.restore()
                    }
                }
            }
        }

        // Rising firework rockets leaving bright golden trails
        for (r in rocketPool) {
            if (!r.active || r.age < 0f) continue
            val rx = mapX(r.x)
            val ry = mapY(r.y)
            strokePaint.color = Color.argb(185, 255, 232, 168)
            strokePaint.strokeWidth = 1.6f * unitScale
            canvas.drawLine(rx, ry, rx - r.vx * 40f * unitScale, ry + 14f * unitScale, strokePaint)
            paint.color = Color.argb(255, 255, 250, 224)
            canvas.drawCircle(rx, ry, 2.2f * unitScale, paint)
        }

        // Interactive tap sparkles & multi-ring holiday fireworks
        for (p in sparkPool) {
            if (!p.active) continue
            val t = (p.age / p.life).coerceIn(0f, 1f)
            val alpha = ((1f - t) * 248f).toInt().coerceIn(0, 255)
            val sx = mapX(p.x)
            val sy = mapY(p.y)
            if (p.kind == 1) {
                paint.color = Color.argb((alpha * 0.36f).toInt(), Color.red(p.color), Color.green(p.color), Color.blue(p.color))
                canvas.drawCircle(sx, sy, p.size * 2.8f * unitScale, paint)
                strokePaint.color = Color.argb((alpha * 0.48f).toInt(), Color.red(p.color), Color.green(p.color), Color.blue(p.color))
                strokePaint.strokeWidth = 1.1f * unitScale
                canvas.drawLine(sx, sy, sx - p.vx * 24f * unitScale, sy - p.vy * 24f * unitScale, strokePaint)
            }
            paint.color = Color.argb(alpha, Color.red(p.color), Color.green(p.color), Color.blue(p.color))
            canvas.drawCircle(sx, sy, p.size * (1f - t * 0.40f) * unitScale, paint)
        }
    }
}
