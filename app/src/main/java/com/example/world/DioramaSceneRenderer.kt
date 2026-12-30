package com.example.world

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import com.example.R
import com.example.data.SeasonAndTimeEngine
import com.example.domain.DiagnosticsSnapshot
import com.example.domain.EnvironmentState
import com.example.domain.HolidayEvent
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import com.example.domain.WeatherCondition
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Shared photorealistic miniature diorama renderer used identically by BOTH
 * the Jetpack Compose UI viewport and Android's native LivingSeasonsWallpaperService.
 * Guarantees pixel-locked aspect-preserving crop mapping across any display aspect ratio.
 */
class DioramaSceneRenderer(
    context: Context,
    private val onThunderTrigger: (() -> Unit)? = null,
    private val onInteractiveChime: (() -> Unit)? = null,
    private val onFireworkBurst: (() -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val bitmaps = HashMap<Season, Bitmap>(4)
    private var loadedSampleSize = 1

    private val characterSystem = CharacterSystem()
    private val particleSystem = ParticleSystem()

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()

    private var elapsedSec = 0f
    private var fpsAccumSec = 0f
    private var fpsFrames = 0
    private var measuredFps = 24
    private var currentDrawRect = RectF(0f, 0f, 1080f, 1920f)
    private var lightningTimer = 5.5f
    private var lightningFlashAlpha = 0f
    private var wasStorm = false

    @Volatile
    private var targetParallaxX = 0f
    @Volatile
    private var targetParallaxY = 0f
    private var parallaxX = 0f
    private var parallaxY = 0f

    init {
        ensureBitmapsLoaded(sampleSize = 1)
        particleSystem.setFireworkBurstListener {
            onFireworkBurst?.invoke()
        }
    }

    fun triggerFireworkSalvo(env: EnvironmentState) {
        particleSystem.triggerFireworkSalvo(env.activeHoliday)
        onInteractiveChime?.invoke()
    }

    fun setParallaxTarget(x: Float, y: Float) {
        targetParallaxX = x.coerceIn(-1f, 1f)
        targetParallaxY = y.coerceIn(-1f, 1f)
    }

    fun onTap(screenX: Float, screenY: Float, env: EnvironmentState) {
        if (!env.settings.enableTouchEffects) return
        val w = currentDrawRect.width()
        val h = currentDrawRect.height()
        if (w <= 1f || h <= 1f) return
        val nx = ((screenX - currentDrawRect.left) / w).coerceIn(0f, 1f)
        val ny = ((screenY - currentDrawRect.top) / h).coerceIn(0f, 1f)
        val isLake = nx in WorldMap.lakeBoundsX && ny in WorldMap.lakeBoundsY
        val hitCharacter = characterSystem.triggerTapInteraction(nx, ny, env)
        particleSystem.triggerTapBurst(nx, ny, isLake, env)

        val dxPine = nx - WorldMap.centralPine.x
        val dyPine = ny - WorldMap.centralPine.y
        val nearPine = (dxPine * dxPine + dyPine * dyPine) < 0.012f
        val isWinter = env.primarySeason == Season.WINTER || env.weather.condition == WeatherCondition.SNOW
        if (env.settings.enableAmbientSound && env.settings.enableSleighBells && (nearPine || (isWinter && (hitCharacter || !isLake)))) {
            onInteractiveChime?.invoke()
        }
    }

    private fun ensureBitmapsLoaded(sampleSize: Int) {
        if (bitmaps.size == 4 && loadedSampleSize == sampleSize) return
        loadedSampleSize = sampleSize
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val mapping = mapOf(
            Season.WINTER to R.drawable.diorama_winter,
            Season.SPRING to R.drawable.diorama_spring,
            Season.SUMMER to R.drawable.diorama_summer,
            Season.AUTUMN to R.drawable.diorama_autumn
        )
        for ((season, resId) in mapping) {
            bitmaps[season]?.recycle()
            bitmaps[season] = BitmapFactory.decodeResource(appContext.resources, resId, opts)
        }
    }

    fun stepAndDraw(canvas: Canvas, width: Float, height: Float, dtSec: Float, env: EnvironmentState) {
        if (width <= 0f || height <= 0f) return
        val desiredSample = env.effectiveQuality.sampleSize
        if (desiredSample != loadedSampleSize) {
            ensureBitmapsLoaded(desiredSample)
        }

        elapsedSec += dtSec
        fpsAccumSec += dtSec
        fpsFrames++
        if (fpsAccumSec >= 1f) {
            measuredFps = (fpsFrames / fpsAccumSec).toInt().coerceIn(1, 60)
            fpsAccumSec = 0f
            fpsFrames = 0
        }

        // Smoothly damp 2.5D parallax toward sensor/launcher target
        val smooth = (dtSec * 6.5f).coerceIn(0.05f, 0.35f)
        if (env.settings.enableParallax) {
            parallaxX += (targetParallaxX - parallaxX) * smooth
            parallaxY += (targetParallaxY - parallaxY) * smooth
        } else {
            parallaxX += (0f - parallaxX) * smooth
            parallaxY += (0f - parallaxY) * smooth
        }

        // Update simulation systems
        characterSystem.update(dtSec, env)
        particleSystem.update(dtSec, env)

        // Compute aspect-preserving center-crop rect with subtle overscan for edge-safe 2.5D parallax
        val baseBmp = bitmaps[env.primarySeason] ?: bitmaps.values.firstOrNull() ?: return
        val bmpW = baseBmp.width.toFloat()
        val bmpH = baseBmp.height.toFloat()
        val overscan = if (env.settings.enableParallax) 1.045f else 1.0f
        val scale = max(width / bmpW, height / bmpH) * overscan
        val drawW = bmpW * scale
        val drawH = bmpH * scale
        val maxShiftX = ((drawW - width) * 0.45f).coerceAtLeast(0f)
        val maxShiftY = ((drawH - height) * 0.45f).coerceAtLeast(0f)
        val left = (width - drawW) * 0.5f + parallaxX * maxShiftX
        val top = (height - drawH) * 0.5f + parallaxY * maxShiftY
        currentDrawRect.set(left, top, left + drawW, top + drawH)
        srcRect.set(0, 0, baseBmp.width, baseBmp.height)

        val mapX: (Float) -> Float = { nx -> currentDrawRect.left + nx * currentDrawRect.width() }
        val mapY: (Float) -> Float = { ny -> currentDrawRect.top + ny * currentDrawRect.height() }
        val unitScale = (currentDrawRect.width() / 390f).coerceIn(0.6f, 3.0f)

        // 1. Primary & cross-faded secondary seasonal diorama layers
        bitmapPaint.alpha = 255
        canvas.drawBitmap(baseBmp, srcRect, currentDrawRect, bitmapPaint)
        if (env.secondarySeason != env.primarySeason && env.blendFactor > 0.01f) {
            val secBmp = bitmaps[env.secondarySeason]
            if (secBmp != null) {
                srcRect.set(0, 0, secBmp.width, secBmp.height)
                bitmapPaint.alpha = (env.blendFactor * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(secBmp, srcRect, currentDrawRect, bitmapPaint)
                bitmapPaint.alpha = 255
            }
        }

        // 2. Lake water specular glints & warm window/pine reflections
        if (env.settings.enableReflections) {
            drawLakeGlints(canvas, env, mapX, mapY, unitScale)
            if (env.warmLampFactor > 0.25f) {
                drawLakeLightReflections(canvas, env, mapX, mapY, unitScale)
            }
        }

        // 3. Soft drifting cloud shadows during cloudy daylight
        val cloudAlpha = ((env.weather.cloudCoverPercent / 100f) * 0.20f * (1f - env.nightFactor * 0.75f))
            .coerceIn(0f, 0.22f)
        if (cloudAlpha > 0.02f) {
            drawCloudShadows(canvas, width, height, cloudAlpha)
        }

        // 4. Water ripples & rising wind-drifted chimney smoke
        particleSystem.drawSmokeAndRipples(canvas, env, mapX, mapY, unitScale)

        // 5. Real-time FSM top-down characters (villagers, children, fishermen, dog, cyclist, swimmers, birds, squirrels)
        characterSystem.draw(
            canvas = canvas,
            env = env,
            mapX = mapX,
            mapY = mapY,
            unitScale = unitScale,
            showShadows = env.settings.enableShadows && env.effectiveQuality.enableSoftShadows
        )

        // 6. Dynamic day/night atmospheric color grading, moon phase, stars & rainbow
        drawAtmosphericLighting(canvas, width, height, env, mapX, mapY, unitScale)

        // 7. Warm cottage windows, volumetric streetlamps, central pine & holiday garlands
        drawWarmLights(canvas, env, mapX, mapY, unitScale)

        // 8. Foreground weather particles (snow, rain, leaves, petals, fireflies, fog, sparks, fireworks, shaders)
        particleSystem.drawWeatherForeground(canvas, width, height, env, mapX, mapY, unitScale)

        // 8.5. Storm lightning flashes + synchronized thunder audio hook
        val isStormActive = env.weather.condition == WeatherCondition.STORM && env.settings.enableRain
        if (isStormActive) {
            if (!wasStorm) {
                lightningTimer = lightningTimer.coerceAtMost(1.2f)
            }
            lightningTimer -= dtSec
            if (lightningTimer <= 0f) {
                lightningFlashAlpha = 0.85f
                lightningTimer = 4.8f + (abs(sin(elapsedSec * 7.3f)) * 5.2f)
                onThunderTrigger?.invoke()
            }
        }
        wasStorm = isStormActive
        if (lightningFlashAlpha > 0.01f) {
            val a = (lightningFlashAlpha * 165f).toInt().coerceIn(0, 175)
            fxPaint.color = Color.argb(a, 224, 240, 255)
            canvas.drawRect(0f, 0f, width, height, fxPaint)
            lightningFlashAlpha = (lightningFlashAlpha - dtSec * 3.2f).coerceAtLeast(0f)
        }

        // 9. Subtle frost vignette in deep cold / snow
        if ((env.weather.temperatureC <= -5.0 && env.primarySeason == Season.WINTER) ||
            env.weather.condition == WeatherCondition.SNOW
        ) {
            drawFrostVignette(canvas, width, height)
        }

        // 10. Subtle miniature tilt-shift edge framing (optional)
        if (env.settings.enableDepthBlur) {
            drawSoftEdgeVignette(canvas, width, height, env.nightFactor)
        }
    }

    private fun drawLakeGlints(
        canvas: Canvas,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        val glintIntensity = (1f - env.weather.cloudCoverPercent / 130f).coerceIn(0.15f, 1f)
        val tintColor = if (env.nightFactor > 0.5f) {
            Color.rgb(185, 222, 255) // moonlight shimmer
        } else {
            Color.rgb(255, 248, 225) // sunlit sparkles
        }
        val count = if (env.primarySeason == Season.WINTER) 7 else 14
        for (i in 0 until count) {
            val phase = i * 1.73f
            val wave = sin(elapsedSec * (1.2f + (i % 3) * 0.35f) + phase)
            if (wave < 0.25f) continue
            val gx = 0.08f + ((i * 0.137f) % 0.26f)
            val gy = 0.49f + ((i * 0.091f) % 0.19f)
            val alpha = ((wave - 0.25f) * 185f * glintIntensity).toInt().coerceIn(0, 175)
            fxPaint.color = Color.argb(alpha, Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor))
            val len = (3.5f + (i % 3) * 2.1f) * unitScale
            canvas.drawOval(
                mapX(gx) - len,
                mapY(gy) - 0.9f * unitScale,
                mapX(gx) + len,
                mapY(gy) + 0.9f * unitScale,
                fxPaint
            )
        }
    }

    private fun drawLakeLightReflections(
        canvas: Canvas,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        val factor = ((env.warmLampFactor - 0.25f) / 0.75f).coerceIn(0f, 1f)
        val iceDamp = if (env.primarySeason == Season.WINTER) 0.48f else 1f
        val baseAlpha = (factor * iceDamp * 64f).toInt().coerceIn(0, 72)
        if (baseAlpha < 4) return

        // Soft vertically-shimmering amber reflections of cottage windows & festive pine on lake water
        var i = 0
        while (i < lakeReflectionSpots.size) {
            val rx = mapX(lakeReflectionSpots[i]) + sin(elapsedSec * 1.6f + i) * 2.2f * unitScale
            val ry = mapY(lakeReflectionSpots[i + 1])
            val shimmer = 0.65f + 0.35f * sin(elapsedSec * 2.8f + i * 1.4f)
            val radX = (9f + (i % 3) * 3f) * unitScale
            val radY = (18f + (i % 2) * 8f) * unitScale
            RenderCache.drawRadial(canvas, rx, ry, radX, radY, RenderCache.warmGlow, (baseAlpha * shimmer).toInt())
            i += 2
        }
    }

    private fun drawCloudShadows(canvas: Canvas, width: Float, height: Float, alpha: Float) {
        val a = (alpha * 255).toInt().coerceIn(0, 60)
        for (i in 0 until 2) {
            val offset = ((elapsedSec * (0.015f + i * 0.008f) + i * 0.55f) % 1.6f) - 0.3f
            val cx = offset * width
            val cy = height * (0.36f + i * 0.32f)
            val r = width * 0.55f
            RenderCache.drawCircleGlow(canvas, cx, cy, r, RenderCache.cloudShadow, a)
        }
    }

    private fun drawAtmosphericLighting(
        canvas: Canvas,
        width: Float,
        height: Float,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        val cloudFrac = (env.weather.cloudCoverPercent / 100f).coerceIn(0f, 1f)
        val clearFrac = 1f - cloudFrac
        val isStorm = env.weather.condition == WeatherCondition.STORM
        val isFog = env.weather.condition == WeatherCondition.FOG

        // Phase-specific color grading overlay driven by real solar elevation + phase
        val overlayColor = when (env.phase) {
            TimeOfDayPhase.DAWN -> Color.argb((54 * (0.45f + 0.55f * clearFrac)).toInt(), 255, 162, 128)
            TimeOfDayPhase.MORNING -> Color.argb((26 * (0.4f + 0.6f * clearFrac)).toInt(), 255, 236, 198)
            TimeOfDayPhase.DAY -> Color.argb(0, 0, 0, 0)
            TimeOfDayPhase.GOLDEN_HOUR -> Color.argb((58 * (0.45f + 0.55f * clearFrac)).toInt(), 248, 158, 76)
            TimeOfDayPhase.SUNSET -> Color.argb((78 * (0.45f + 0.55f * clearFrac)).toInt(), 228, 98, 66)
            TimeOfDayPhase.DUSK -> Color.argb(92, 30, 44, 90)
            TimeOfDayPhase.NIGHT -> Color.argb((136 * env.nightFactor).toInt().coerceIn(78, 150), 9, 20, 44)
        }
        if (Color.alpha(overlayColor) > 0) {
            fxPaint.color = overlayColor
            canvas.drawRect(0f, 0f, width, height, fxPaint)
        }

        // Clear / bright daytime warm sunbeam glow shifting smoothly with solar hour
        val dayBrightness = (1f - env.nightFactor / 0.45f).coerceIn(0f, 1f)
        if (dayBrightness > 0.05f && clearFrac > 0.25f && !isStorm && !isFog) {
            val sunXFrac = (0.14f + ((env.timeOfDayHour - 6f) / 12f).coerceIn(0f, 1f) * 0.72f)
            val sunYFrac = (0.18f - env.sunElevation.coerceAtLeast(0f) * 0.12f)
            val sunAlpha = (dayBrightness * clearFrac * 68f).toInt().coerceIn(0, 72)
            RenderCache.drawCircleGlow(canvas, width * sunXFrac, height * sunYFrac, width * 0.88f, RenderCache.sunGlow, sunAlpha)
        }

        // Cool desaturated tint on heavy overcast/rain, brooding storm darkness on STORM
        if (isStorm) {
            val stormAlpha = if (env.nightFactor > 0.5f) 110 else 92
            fxPaint.color = Color.argb(stormAlpha, 16, 26, 40)
            canvas.drawRect(0f, 0f, width, height, fxPaint)
        } else if (env.weather.cloudCoverPercent > 65 && env.nightFactor < 0.7f) {
            val overcastAlpha = (((env.weather.cloudCoverPercent - 65) / 35f) * 48f).toInt().coerceIn(0, 54)
            fxPaint.color = Color.argb(overcastAlpha, 66, 84, 106)
            canvas.drawRect(0f, 0f, width, height, fxPaint)
        }

        // Sky gradient band above distant pine ridge reacting smoothly to phase & weather
        val skyBottom = height * 0.26f
        val skyTopColor = when (env.phase) {
            TimeOfDayPhase.DAWN -> Color.argb((148 * (0.5f + 0.5f * clearFrac)).toInt(), 255, 168, 134)
            TimeOfDayPhase.MORNING -> Color.argb((72 * clearFrac).toInt(), 184, 218, 252)
            TimeOfDayPhase.GOLDEN_HOUR -> Color.argb((118 * (0.5f + 0.5f * clearFrac)).toInt(), 250, 180, 102)
            TimeOfDayPhase.SUNSET -> Color.argb((162 * (0.5f + 0.5f * clearFrac)).toInt(), 238, 106, 70)
            TimeOfDayPhase.DUSK -> Color.argb(165, 24, 34, 74)
            TimeOfDayPhase.NIGHT -> Color.argb((205 * env.nightFactor).toInt().coerceIn(96, 212), 8, 16, 36)
            TimeOfDayPhase.DAY -> Color.argb(0, 0, 0, 0)
        }
        if (Color.alpha(skyTopColor) > 0) {
            RenderCache.drawSkyGradient(canvas, width, skyBottom, skyTopColor)
        }

        // Soft translucent rainbow arc during light rain/drizzle or humid partly-cloudy low sun
        val showRainbow = env.sunElevation in 0.05f..0.72f && env.nightFactor < 0.3f && (
            ((env.weather.condition == WeatherCondition.DRIZZLE || env.weather.condition == WeatherCondition.RAIN) &&
                env.weather.cloudCoverPercent < 92) ||
                (env.weather.condition == WeatherCondition.PARTLY_CLOUDY && env.weather.humidityPercent > 75)
            )
        if (showRainbow) {
            drawRainbowArc(canvas, width, height, unitScale)
        }

        // Real astronomical moon phase & twinkling stars with subtle depth parallax
        val skyClarity = (1f - cloudFrac * 0.85f).coerceIn(0f, 1f) * (if (isFog) 0.25f else 1f)
        if (env.nightFactor > 0.35f && skyClarity > 0.15f) {
            val nightVis = ((env.nightFactor - 0.35f) / 0.55f).coerceIn(0f, 1f) * skyClarity
            val moonPhase = SeasonAndTimeEngine.computeMoonPhase()
            val illumination = (0.5f - 0.5f * cos(moonPhase * 2f * Math.PI)).toFloat()
            val mx = width * 0.78f + parallaxX * 5f * unitScale
            val my = height * 0.085f + parallaxY * 3f * unitScale
            val mr = 10.5f * unitScale

            // Halo scaled by lunar illumination
            val haloAlpha = (nightVis * (26f + illumination * 78f)).toInt().coerceIn(0, 115)
            RenderCache.drawCircleGlow(canvas, mx, my, width * (0.16f + illumination * 0.14f), RenderCache.moonGlow, haloAlpha)

            // Faint earthshine disc + clipped illuminated lunar phase
            fxPaint.color = Color.argb((nightVis * 52f).toInt().coerceIn(10, 62), 160, 182, 220)
            canvas.drawCircle(mx, my, mr, fxPaint)

            if (illumination > 0.03f) {
                canvas.save()
                clipPath.reset()
                clipPath.addCircle(mx, my, mr, Path.Direction.CW)
                canvas.clipPath(clipPath)

                val litColor = Color.argb((nightVis * 228f).toInt().coerceIn(0, 232), 242, 247, 255)
                val darkColor = Color.argb((nightVis * 210f).toInt().coerceIn(0, 215), 14, 24, 48)
                val waxing = moonPhase < 0.5f
                dstRect.set(mx - mr, my - mr, mx + mr, my + mr)

                // Lit semicircle on the sunward side
                fxPaint.color = litColor
                canvas.drawArc(dstRect, if (waxing) -90f else 90f, 180f, true, fxPaint)

                // Terminator ellipse carving crescent or extending gibbous phase
                val cosP = cos(moonPhase * 2f * Math.PI).toFloat()
                val rx = kotlin.math.abs(cosP) * mr
                if (rx > 0.35f) {
                    val isGibbous = illumination > 0.5f
                    fxPaint.color = if (isGibbous) litColor else darkColor
                    dstRect.set(mx - rx, my - mr, mx + rx, my + mr)
                    canvas.drawOval(dstRect, fxPaint)
                }
                canvas.restore()
            }

            // Twinkling stars with lighter parallax than the foreground village
            val starShiftX = -parallaxX * 8f * unitScale
            val starShiftY = -parallaxY * 5f * unitScale
            WorldMap.starAnchors.forEachIndexed { idx, s ->
                val twinkle = 0.45f + 0.55f * sin(elapsedSec * 2.1f + idx * 1.4f)
                val alpha = (nightVis * twinkle * 230f).toInt().coerceIn(0, 235)
                fxPaint.color = Color.argb(alpha, 240, 246, 255)
                canvas.drawCircle(
                    mapX(s.x) + starShiftX,
                    mapY(s.y) + starShiftY,
                    (1.1f + (idx % 2) * 0.6f) * unitScale,
                    fxPaint
                )
            }
        }
    }

    private fun drawRainbowArc(canvas: Canvas, width: Float, height: Float, unitScale: Float) {
        val cx = width * 0.50f
        val cy = height * 0.31f
        val baseRadius = width * 0.58f
        val bandW = 4.2f * unitScale
        strokePaint.strokeWidth = bandW
        for (idx in rainbowColors.indices) {
            val r = baseRadius - idx * (bandW * 0.85f)
            strokePaint.color = rainbowColors[idx]
            dstRect.set(cx - r, cy - r * 0.56f, cx + r, cy + r * 0.56f)
            canvas.drawArc(dstRect, 195f, 150f, false, strokePaint)
        }
    }

    private fun drawWarmLights(
        canvas: Canvas,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        val factor = env.warmLampFactor
        if (factor < 0.08f) return

        // Cozy flickering cottage windows
        WorldMap.windows.forEachIndexed { idx, w ->
            val flicker = 0.90f + 0.10f * sin(elapsedSec * 3.1f + idx * 2.3f)
            val intensity = (factor * flicker).coerceIn(0f, 1f)
            val sx = mapX(w.x)
            val sy = mapY(w.y)
            val radius = (16f + factor * 16f) * unitScale
            RenderCache.drawCircleGlow(canvas, sx, sy, radius, RenderCache.warmGlow, (intensity * 130f).toInt())
            fxPaint.color = Color.argb((intensity * 190f).toInt(), 255, 224, 146)
            canvas.drawCircle(sx, sy, 2.2f * unitScale, fxPaint)
        }

        // Vintage street lampposts with volumetric light cones & warm ground pool
        WorldMap.streetLamps.forEachIndexed { idx, lamp ->
            val flicker = 0.94f + 0.06f * sin(elapsedSec * 2.4f + idx * 1.7f)
            val intensity = (factor * flicker).coerceIn(0f, 1f)
            val sx = mapX(lamp.x)
            val sy = mapY(lamp.y)

            // Subtle downward volumetric cone at dusk/night
            if (intensity > 0.25f) {
                canvas.save()
                clipPath.reset()
                clipPath.moveTo(sx - 2f * unitScale, sy)
                clipPath.lineTo(sx + 2f * unitScale, sy)
                clipPath.lineTo(sx + 20f * unitScale, sy + 28f * unitScale)
                clipPath.lineTo(sx - 20f * unitScale, sy + 28f * unitScale)
                clipPath.close()
                canvas.clipPath(clipPath)
                RenderCache.drawVerticalFade(
                    canvas,
                    sx - 20f * unitScale, sy,
                    sx + 20f * unitScale, sy + 28f * unitScale,
                    RenderCache.downLampCone,
                    (intensity * 54f).toInt()
                )
                canvas.restore()
            }

            val haloR = (28f + factor * 24f) * unitScale
            RenderCache.drawCircleGlow(canvas, sx, sy, haloR, RenderCache.warmGlow, (intensity * 155f).toInt())
            fxPaint.color = Color.argb((intensity * 235f).toInt(), 255, 240, 190)
            canvas.drawCircle(sx, sy, 2.5f * unitScale, fxPaint)
        }

        // Festive twinkling fairy lights on central square pine (ALL active holidays!)
        val holiday = env.activeHoliday
        val isHoliday = holiday != HolidayEvent.NONE
        val festiveBoost = if (isHoliday) 1.0f else (env.seasonWeight(Season.WINTER) * 0.65f + 0.35f)
        val px = mapX(WorldMap.centralPine.x)
        val py = mapY(WorldMap.centralPine.y)
        val pineBulbs = if (isHoliday) 14 else 7
        val activePalette = if (isHoliday) holiday.palette else defaultPinePalette
        for (i in 0 until pineBulbs) {
            val ang = i * 0.85f
            val rx = (4f + (i % 4) * 4.5f) * unitScale * sin(ang * 1.6f)
            val ry = ((i - pineBulbs * 0.5f) * (24f / pineBulbs)) * unitScale
            val twinkle = 0.42f + 0.58f * sin(elapsedSec * 3.4f + i * 1.6f).coerceAtLeast(0f)
            val alpha = (factor * festiveBoost * twinkle * 240f).toInt().coerceIn(0, 250)
            val c = activePalette[i % activePalette.size]
            fxPaint.color = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
            canvas.drawCircle(px + rx, py + ry, (if (isHoliday) 2.2f else 1.8f) * unitScale, fxPaint)
        }

        // Shining golden star topper on the central pine for New Year / Christmas!
        if (holiday == HolidayEvent.NEW_YEAR || holiday == HolidayEvent.CHRISTMAS) {
            val starY = py - 15f * unitScale
            val starPulse = 0.85f + 0.15f * sin(elapsedSec * 4.5f)
            RenderCache.drawCircleGlow(canvas, px, starY, 14f * unitScale * starPulse, RenderCache.warmGlow, 185)
            fxPaint.color = Color.argb(255, 255, 246, 198)
            canvas.drawCircle(px, starY, 3.2f * unitScale, fxPaint)
        }

        // Themed holiday garland strings along all 4 cottage eaves
        if (isHoliday) {
            for (sIdx in holidayEaveSpans.indices) {
                val span = holidayEaveSpans[sIdx]
                val ax = span[0]
                val ay = span[1]
                val bx = span[2]
                val by = span[3]
                for (bIdx in 0..4) {
                    val t = bIdx / 4f
                    val gx = mapX(ax + (bx - ax) * t)
                    val sag = sin(t * Math.PI).toFloat() * 3.5f * unitScale
                    val gy = mapY(ay + (by - ay) * t) + sag
                    val twinkle = 0.5f + 0.5f * sin(elapsedSec * 2.9f + sIdx * 1.3f + bIdx * 0.9f)
                    val alpha = (factor * twinkle * 230f).toInt().coerceIn(0, 240)
                    val col = activePalette[(sIdx + bIdx) % activePalette.size]
                    fxPaint.color = Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col))
                    canvas.drawCircle(gx, gy, 1.7f * unitScale, fxPaint)
                }
            }
        }
    }

    private fun drawFrostVignette(canvas: Canvas, width: Float, height: Float) {
        RenderCache.drawFrostRect(canvas, width, height, max(width, height) * 0.72f, 58)
    }

    private fun drawSoftEdgeVignette(canvas: Canvas, width: Float, height: Float, nightFactor: Float) {
        val edgeAlpha = (48 + nightFactor * 36).toInt().coerceIn(40, 96)
        RenderCache.drawVerticalFade(canvas, 0f, 0f, width, height * 0.14f, RenderCache.topEdgeFade, edgeAlpha)
        RenderCache.drawVerticalFade(canvas, 0f, height * 0.84f, width, height, RenderCache.bottomEdgeFade, edgeAlpha + 26)
    }

    companion object {
        private val lakeReflectionSpots = floatArrayOf(0.24f, 0.56f, 0.29f, 0.52f, 0.32f, 0.61f, 0.19f, 0.62f)
        private val rainbowColors = intArrayOf(
            Color.argb(26, 255, 110, 96),
            Color.argb(24, 255, 186, 86),
            Color.argb(22, 248, 240, 120),
            Color.argb(22, 118, 224, 152),
            Color.argb(22, 102, 178, 248),
            Color.argb(20, 166, 126, 240)
        )
        private val defaultPinePalette = intArrayOf(
            Color.rgb(255, 224, 132),
            Color.rgb(255, 168, 98)
        )
        private val holidayEaveSpans = arrayOf(
            floatArrayOf(0.540f, 0.342f, 0.610f, 0.348f),
            floatArrayOf(0.654f, 0.286f, 0.735f, 0.292f),
            floatArrayOf(0.758f, 0.338f, 0.832f, 0.348f),
            floatArrayOf(0.796f, 0.478f, 0.874f, 0.486f)
        )
    }

    fun getDiagnostics(env: EnvironmentState): DiagnosticsSnapshot {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt().coerceAtLeast(1)
        return DiagnosticsSnapshot(
            fps = measuredFps,
            activeCharacters = characterSystem.countActiveCharacters(),
            activeParticles = particleSystem.countActiveParticles(env),
            effectiveProfile = env.effectiveQuality,
            lastWeatherSyncMillis = env.weather.updatedAtMillis,
            isOfflineCache = env.weather.isCachedOffline,
            memoryMb = usedMb
        )
    }

    fun release() {
        for (bmp in bitmaps.values) {
            if (!bmp.isRecycled) bmp.recycle()
        }
        bitmaps.clear()
    }
}
