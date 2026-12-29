package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.domain.EnvironmentState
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
    private val ripplePool = Array(22) { Particle() }
    private val fogPool = Array(6) { Particle() }

    private var elapsed = 0f
    private var smokeAccum = 0f
    private var rippleAccum = 0f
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
    }

    fun update(dt: Float, env: EnvironmentState) {
        val clampedDt = dt.coerceIn(0f, 0.1f)
        elapsed += clampedDt

        val windFactor = (env.weather.windSpeedKmh.toFloat() / 22f).coerceIn(0.1f, 2.4f)
        val density = (env.settings.particleDensity * env.effectiveQuality.particleScale).coerceIn(0.2f, 1f)

        // 1. Rising chimney smoke puffs from all 4 cottages
        smokeAccum += clampedDt
        if (smokeAccum >= 0.18f) {
            smokeAccum = 0f
            for (chimney in WorldMap.chimneys) {
                val p = smokePool.firstOrNull { !it.active } ?: break
                p.active = true
                p.x = chimney.x + (rng.nextFloat() - 0.5f) * 0.005f
                p.y = chimney.y - 0.006f
                p.vx = 0.010f * windFactor + (rng.nextFloat() - 0.4f) * 0.006f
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

        // 2. Precipitation (snow OR rain independently from temperature!)
        val showSnow = env.weather.condition.hasSnow && env.settings.enableSnow
        val showRain = env.weather.condition.hasRain && env.settings.enableRain
        val isStorm = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val isDrizzle = env.weather.condition == com.example.domain.WeatherCondition.DRIZZLE
        val activePrecipCount = resolveActivePrecipCount(env)
        for (i in 0 until activePrecipCount) {
            val p = precipPool[i]
            if (showRain) {
                val speedMult = if (isStorm) 1.38f else if (isDrizzle) 0.72f else 1.0f
                p.x += (0.075f * windFactor * speedMult) * clampedDt
                p.y += ((0.85f + p.size * 0.25f) * speedMult) * clampedDt
            } else if (showSnow) {
                p.x += (0.025f * windFactor + sin(elapsed * 1.8f + p.phase) * 0.022f) * clampedDt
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
            p.x += (p.vx * floraSpeed + sin(elapsed * 2.1f + p.phase) * 0.022f) * clampedDt
            p.y += (p.vy * floraSpeed) * clampedDt
            if (p.y > 1.04f) {
                p.y = -0.04f
                p.x = rng.nextFloat()
            }
            if (p.x > 1.06f) p.x = -0.04f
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

        // 6. Fog drift
        for (p in fogPool) {
            p.x += p.vx * (0.6f + windFactor * 0.5f) * clampedDt
            if (p.x > 1.35f) p.x = -0.35f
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
        // Water & puddle ripples
        val showWaterRipples = env.primarySeason != Season.WINTER || env.weather.condition.hasRain
        if (showWaterRipples && env.settings.enableReflections) {
            for (p in ripplePool) {
                if (!p.active) continue
                val t = p.age / p.life
                val r = (3f + t * 18f) * unitScale
                val alpha = ((1f - t) * (if (env.weather.condition.hasRain) 135f else 68f)).toInt().coerceIn(0, 150)
                strokePaint.color = Color.argb(alpha, 224, 244, 255)
                strokePaint.strokeWidth = 1.0f * unitScale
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

        // Fog drifting haze + mist banks lowering far contrast
        if (env.settings.enableFog && env.weather.condition == com.example.domain.WeatherCondition.FOG) {
            paint.color = Color.argb(66, 206, 218, 228)
            canvas.drawRect(0f, 0f, width, height, paint)
            for (p in fogPool) {
                val cx = p.x * width
                val cy = p.y * height
                val r = width * (p.size * 1.35f)
                paint.shader = RadialGradient(
                    cx, cy, r,
                    Color.argb(128, 224, 234, 242),
                    Color.argb(0, 224, 234, 242),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, r, paint)
            }
            paint.shader = null
        }

        // Snow or Rain streaks (strictly gated by weather code & user toggles)
        val showSnow = env.weather.condition.hasSnow && env.settings.enableSnow
        val showRain = env.weather.condition.hasRain && env.settings.enableRain
        val isStorm = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val isDrizzle = env.weather.condition == com.example.domain.WeatherCondition.DRIZZLE
        val activePrecipCount = resolveActivePrecipCount(env)
        if (showRain) {
            val windSlope = ((env.weather.windSpeedKmh.toFloat() / 20f).coerceIn(0.3f, 2.8f)) *
                (if (isStorm) 9.5f else 5.5f) * unitScale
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
    }
}
