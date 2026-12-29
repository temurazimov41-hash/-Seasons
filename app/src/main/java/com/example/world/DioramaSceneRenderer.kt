package com.example.world

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.R
import com.example.domain.DiagnosticsSnapshot
import com.example.domain.EnvironmentState
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import kotlin.math.max
import kotlin.math.sin

/**
 * Shared photorealistic miniature diorama renderer used identically by BOTH
 * the Jetpack Compose UI viewport and Android's native LivingSeasonsWallpaperService.
 * Guarantees pixel-locked aspect-preserving crop mapping across any display aspect ratio.
 */
class DioramaSceneRenderer(
    context: Context,
    private val onThunderTrigger: (() -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val bitmaps = HashMap<Season, Bitmap>(4)
    private var loadedSampleSize = 1

    private val characterSystem = CharacterSystem()
    private val particleSystem = ParticleSystem()

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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

    init {
        ensureBitmapsLoaded(sampleSize = 1)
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

        // Update simulation systems
        characterSystem.update(dtSec, env)
        particleSystem.update(dtSec, env)

        // Compute aspect-preserving center-crop rect (zero stretching!)
        val baseBmp = bitmaps[env.primarySeason] ?: bitmaps.values.firstOrNull() ?: return
        val bmpW = baseBmp.width.toFloat()
        val bmpH = baseBmp.height.toFloat()
        val scale = max(width / bmpW, height / bmpH)
        val drawW = bmpW * scale
        val drawH = bmpH * scale
        val left = (width - drawW) * 0.5f
        val top = (height - drawH) * 0.5f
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

        // 2. Lake water specular glints & shimmer
        if (env.settings.enableReflections) {
            drawLakeGlints(canvas, env, mapX, mapY, unitScale)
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

        // 6. Dynamic day/night atmospheric color grading + sky tint
        drawAtmosphericLighting(canvas, width, height, env, mapX, mapY, unitScale)

        // 7. Warm cottage windows, vintage street lampposts & festive central pine lights
        drawWarmLights(canvas, env, mapX, mapY, unitScale)

        // 8. Foreground weather particles (snow, rain, leaves, petals, fireflies, fog)
        particleSystem.drawWeatherForeground(canvas, width, height, env, mapX, mapY, unitScale)

        // 8.5. Storm lightning flashes + synchronized thunder audio hook
        val isStormActive = env.weather.condition == com.example.domain.WeatherCondition.STORM && env.settings.enableRain
        if (isStormActive) {
            if (!wasStorm) {
                lightningTimer = lightningTimer.coerceAtMost(1.2f)
            }
            lightningTimer -= dtSec
            if (lightningTimer <= 0f) {
                lightningFlashAlpha = 0.85f
                lightningTimer = 4.8f + (kotlin.math.abs(sin(elapsedSec * 7.3f)) * 5.2f)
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
            env.weather.condition == com.example.domain.WeatherCondition.SNOW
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

    private fun drawCloudShadows(canvas: Canvas, width: Float, height: Float, alpha: Float) {
        val a = (alpha * 255).toInt().coerceIn(0, 60)
        for (i in 0 until 2) {
            val offset = ((elapsedSec * (0.015f + i * 0.008f) + i * 0.55f) % 1.6f) - 0.3f
            val cx = offset * width
            val cy = height * (0.36f + i * 0.32f)
            val r = width * 0.55f
            fxPaint.shader = RadialGradient(
                cx, cy, r,
                Color.argb(a, 18, 30, 44),
                Color.argb(0, 18, 30, 44),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, fxPaint)
        }
        fxPaint.shader = null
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
        val isStorm = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val isFog = env.weather.condition == com.example.domain.WeatherCondition.FOG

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

        // Clear / bright daytime warm sunbeam glow from upper-left shifting slightly with time of day
        val dayBrightness = (1f - env.nightFactor / 0.45f).coerceIn(0f, 1f)
        if (dayBrightness > 0.05f && clearFrac > 0.25f && !isStorm && !isFog) {
            val sunXFrac = (0.14f + ((env.timeOfDayHour - 6f) / 12f).coerceIn(0f, 1f) * 0.72f)
            val sunYFrac = (0.18f - env.sunElevation.coerceAtLeast(0f) * 0.12f)
            val sunAlpha = (dayBrightness * clearFrac * 68f).toInt().coerceIn(0, 72)
            fxPaint.shader = RadialGradient(
                width * sunXFrac, height * sunYFrac, width * 0.88f,
                Color.argb(sunAlpha, 255, 240, 192),
                Color.argb(0, 255, 224, 156),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, fxPaint)
            fxPaint.shader = null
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
            fxPaint.shader = LinearGradient(
                0f, 0f, 0f, skyBottom,
                skyTopColor,
                Color.argb(0, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, skyBottom, fxPaint)
            fxPaint.shader = null
        }

        // Moon glow & stars (naturally dimmed by clouds/storm/fog)
        val skyClarity = (1f - cloudFrac * 0.85f).coerceIn(0f, 1f) * (if (isFog) 0.25f else 1f)
        if (env.nightFactor > 0.35f && skyClarity > 0.15f) {
            val nightVis = ((env.nightFactor - 0.35f) / 0.55f).coerceIn(0f, 1f) * skyClarity
            // Soft silver moon halo in upper sky
            val mx = width * 0.78f
            val my = height * 0.085f
            fxPaint.shader = RadialGradient(
                mx, my, width * 0.28f,
                Color.argb((nightVis * 92f).toInt().coerceIn(0, 110), 210, 228, 255),
                Color.argb(0, 168, 198, 242),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(mx, my, width * 0.28f, fxPaint)
            fxPaint.shader = null
            // Crisp little moon disc
            fxPaint.color = Color.argb((nightVis * 215f).toInt().coerceIn(0, 220), 240, 246, 255)
            canvas.drawCircle(mx, my, 9.5f * unitScale, fxPaint)

            // Twinkling stars
            WorldMap.starAnchors.forEachIndexed { idx, s ->
                val twinkle = 0.45f + 0.55f * sin(elapsedSec * 2.1f + idx * 1.4f)
                val alpha = (nightVis * twinkle * 230f).toInt().coerceIn(0, 235)
                fxPaint.color = Color.argb(alpha, 240, 246, 255)
                canvas.drawCircle(mapX(s.x), mapY(s.y), (1.1f + (idx % 2) * 0.6f) * unitScale, fxPaint)
            }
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
            fxPaint.shader = RadialGradient(
                sx, sy, radius,
                Color.argb((intensity * 130f).toInt(), 255, 200, 108),
                Color.argb(0, 255, 165, 64),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(sx, sy, radius, fxPaint)
            fxPaint.shader = null
            fxPaint.color = Color.argb((intensity * 190f).toInt(), 255, 224, 146)
            canvas.drawCircle(sx, sy, 2.2f * unitScale, fxPaint)
        }

        // Vintage street lampposts with warm pool on snow/cobblestones
        WorldMap.streetLamps.forEachIndexed { idx, lamp ->
            val flicker = 0.94f + 0.06f * sin(elapsedSec * 2.4f + idx * 1.7f)
            val intensity = (factor * flicker).coerceIn(0f, 1f)
            val sx = mapX(lamp.x)
            val sy = mapY(lamp.y)
            val haloR = (28f + factor * 24f) * unitScale
            fxPaint.shader = RadialGradient(
                sx, sy, haloR,
                Color.argb((intensity * 155f).toInt(), 255, 214, 130),
                Color.argb(0, 255, 175, 80),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(sx, sy, haloR, fxPaint)
            fxPaint.shader = null
            fxPaint.color = Color.argb((intensity * 235f).toInt(), 255, 240, 190)
            canvas.drawCircle(sx, sy, 2.5f * unitScale, fxPaint)
        }

        // Festive twinkling fairy lights on central square pine (strongest in winter dusk/night!)
        val festiveBoost = env.seasonWeight(Season.WINTER) * 0.65f + 0.35f
        val px = mapX(WorldMap.centralPine.x)
        val py = mapY(WorldMap.centralPine.y)
        for (i in 0 until 7) {
            val ang = i * 0.95f
            val rx = (4f + (i % 3) * 5.2f) * unitScale * sin(ang * 1.7f)
            val ry = ((i - 3) * 3.8f) * unitScale
            val twinkle = (0.4f + 0.6f * sin(elapsedSec * 3.4f + i * 1.8f).coerceAtLeast(0f))
            val alpha = (factor * festiveBoost * twinkle * 230f).toInt().coerceIn(0, 235)
            fxPaint.color = if (i % 2 == 0) Color.argb(alpha, 255, 224, 132) else Color.argb(alpha, 255, 168, 98)
            canvas.drawCircle(px + rx, py + ry, 1.8f * unitScale, fxPaint)
        }
    }

    private fun drawFrostVignette(canvas: Canvas, width: Float, height: Float) {
        fxPaint.shader = RadialGradient(
            width * 0.5f, height * 0.5f, max(width, height) * 0.72f,
            Color.argb(0, 200, 230, 255),
            Color.argb(58, 195, 225, 252),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fxPaint)
        fxPaint.shader = null
    }

    private fun drawSoftEdgeVignette(canvas: Canvas, width: Float, height: Float, nightFactor: Float) {
        val edgeAlpha = (48 + nightFactor * 36).toInt().coerceIn(40, 96)
        fxPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.14f,
            Color.argb(edgeAlpha, 8, 16, 28),
            Color.argb(0, 8, 16, 28),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height * 0.14f, fxPaint)

        fxPaint.shader = LinearGradient(
            0f, height * 0.84f, 0f, height,
            Color.argb(0, 8, 16, 28),
            Color.argb(edgeAlpha + 26, 8, 16, 28),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, height * 0.84f, width, height, fxPaint)
        fxPaint.shader = null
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
