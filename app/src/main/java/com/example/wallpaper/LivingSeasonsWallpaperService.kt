package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.example.data.SeasonAndTimeEngine
import com.example.data.SettingsRepository
import com.example.data.WeatherRepository
import com.example.data.WeatherSyncJobService
import com.example.domain.UserSettings
import com.example.domain.WeatherData
import com.example.world.DioramaSceneRenderer
import com.example.world.ParallaxSensorTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Native Android Live Wallpaper Service hosting the shared DioramaSceneRenderer.
 * Automatically pauses rendering when hidden or when the screen turns off,
 * adapts FPS to Battery Saver / quality profile, supports touch reactions and 2.5D parallax,
 * and never performs network calls in the draw loop.
 */
class LivingSeasonsWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = LivingSeasonsEngine()

    inner class LivingSeasonsEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val settingsRepo by lazy { SettingsRepository(applicationContext) }
        private val weatherRepo by lazy { WeatherRepository(settingsRepo) }
        private val powerManager by lazy {
            getSystemService(Context.POWER_SERVICE) as? PowerManager
        }

        private var renderer: DioramaSceneRenderer? = null
        private var parallaxTracker: ParallaxSensorTracker? = null
        private var currentSettings = UserSettings()
        private var currentWeather = WeatherData.initialEmpty(currentSettings.city)
        private var isVisible = false
        private var isScreenOn = true
        private var lastFrameNanos = 0L
        private var lastWeatherRefreshMs = 0L
        private var launcherOffsetX = 0f
        private var sensorTiltX = 0f
        private var sensorTiltY = 0f

        private val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        isScreenOn = false
                        parallaxTracker?.stop()
                        stopRenderLoop()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        isScreenOn = true
                        if (isVisible) {
                            updateParallaxSensorState()
                            startRenderLoop()
                        }
                    }
                }
            }
        }

        private val drawRunnable = object : Runnable {
            override fun run() {
                if (!isVisible || !isScreenOn) return
                val nowNanos = System.nanoTime()
                val dtSec = if (lastFrameNanos == 0L) 0.04f else {
                    ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.01f, 0.1f)
                }
                lastFrameNanos = nowNanos

                val env = buildCurrentEnvironment()
                renderFrame(dtSec, env)
                maybeRefreshWeatherInBackground()

                val targetFps = env.effectiveQuality.targetFps.coerceIn(10, 30)
                val frameBudgetMs = (1000L / targetFps).coerceAtLeast(32L)
                handler.postDelayed(this, frameBudgetMs)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            WeatherSyncJobService.schedule(applicationContext)

            renderer = DioramaSceneRenderer(applicationContext)
            parallaxTracker = ParallaxSensorTracker(applicationContext) { tx, ty ->
                sensorTiltX = tx
                sensorTiltY = ty
                pushCombinedParallax()
            }

            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }

            scope.launch {
                settingsRepo.settingsFlow.collect { s ->
                    currentSettings = s
                    updateParallaxSensorState()
                }
            }
            scope.launch {
                settingsRepo.cachedWeatherFlow.collect { cached ->
                    if (cached != null) currentWeather = cached
                }
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            launcherOffsetX = ((0.5f - xOffset) * 1.4f).coerceIn(-1f, 1f)
            pushCombinedParallax()
        }

        override fun onTouchEvent(event: MotionEvent?) {
            super.onTouchEvent(event)
            if (event?.actionMasked == MotionEvent.ACTION_UP && currentSettings.enableTouchEffects) {
                val env = buildCurrentEnvironment()
                renderer?.onTap(event.x, event.y, env)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisible = visible
            if (visible && isScreenOn) {
                lastFrameNanos = 0L
                updateParallaxSensorState()
                startRenderLoop()
            } else {
                parallaxTracker?.stop()
                stopRenderLoop()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            parallaxTracker?.stop()
            stopRenderLoop()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            parallaxTracker?.stop()
            parallaxTracker = null
            stopRenderLoop()
            runCatching { unregisterReceiver(screenReceiver) }
            renderer?.release()
            renderer = null
            scope.cancel()
            super.onDestroy()
        }

        private fun updateParallaxSensorState() {
            if (isVisible && isScreenOn && currentSettings.enableParallax) {
                parallaxTracker?.start()
            } else {
                parallaxTracker?.stop()
            }
        }

        private fun pushCombinedParallax() {
            val combinedX = (launcherOffsetX * 0.65f + sensorTiltX * 0.65f).coerceIn(-1f, 1f)
            val combinedY = sensorTiltY.coerceIn(-1f, 1f)
            renderer?.setParallaxTarget(combinedX, combinedY)
        }

        private fun buildCurrentEnvironment(): com.example.domain.EnvironmentState {
            val batterySaver = powerManager?.isPowerSaveMode == true
            return SeasonAndTimeEngine.buildEnvironmentState(
                settings = currentSettings,
                weather = currentWeather,
                batterySaverActive = batterySaver
            )
        }

        private fun startRenderLoop() {
            handler.removeCallbacks(drawRunnable)
            handler.post(drawRunnable)
        }

        private fun stopRenderLoop() {
            handler.removeCallbacks(drawRunnable)
        }

        private fun renderFrame(dtSec: Float, env: com.example.domain.EnvironmentState) {
            val holder = surfaceHolder
            var canvas: android.graphics.Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { holder.lockHardwareCanvas() }.getOrElse { holder.lockCanvas() }
                } else {
                    holder.lockCanvas()
                }
                if (canvas != null) {
                    renderer?.stepAndDraw(
                        canvas = canvas,
                        width = canvas.width.toFloat(),
                        height = canvas.height.toFloat(),
                        dtSec = dtSec,
                        env = env
                    )
                }
            } finally {
                if (canvas != null) {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }
        }

        private fun maybeRefreshWeatherInBackground() {
            val now = System.currentTimeMillis()
            // Refresh at most once every 30 minutes outside the render frame budget
            if (now - lastWeatherRefreshMs < 30 * 60 * 1000L) return
            if (now - currentWeather.updatedAtMillis < 30 * 60 * 1000L) {
                lastWeatherRefreshMs = now
                return
            }
            lastWeatherRefreshMs = now
            scope.launch(Dispatchers.IO) {
                weatherRepo.fetchWeather(currentSettings.city).onSuccess { fresh ->
                    currentWeather = fresh
                }
            }
        }
    }
}
