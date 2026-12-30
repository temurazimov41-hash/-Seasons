package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.audio.AmbientSoundEngine
import com.example.domain.DiagnosticsSnapshot
import com.example.domain.EnvironmentState
import com.example.world.DioramaSceneRenderer
import com.example.world.ParallaxSensorTracker

/**
 * Full-bleed Compose viewport rendering the live animated miniature diorama via DioramaSceneRenderer,
 * handling interactive taps & gyroscope 2.5D parallax, and driving the stereo AmbientSoundEngine.
 */
@Composable
fun DioramaViewport(
    environmentState: EnvironmentState,
    modifier: Modifier = Modifier,
    fireworkTriggerSeq: Int = 0,
    onDiagnosticsUpdated: ((DiagnosticsSnapshot) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val soundEngine = remember { AmbientSoundEngine(context) }
    val renderer = remember {
        DioramaSceneRenderer(
            context = context,
            onThunderTrigger = { soundEngine.triggerThunder() },
            onInteractiveChime = { soundEngine.triggerBellChime() },
            onFireworkBurst = { soundEngine.triggerFireworkPop() }
        )
    }
    val parallaxTracker = remember {
        ParallaxSensorTracker(context) { tx, ty ->
            renderer.setParallaxTarget(tx, ty)
        }
    }
    val latestEnv by rememberUpdatedState(environmentState)

    LaunchedEffect(fireworkTriggerSeq) {
        if (fireworkTriggerSeq > 0) {
            renderer.triggerFireworkSalvo(latestEnv)
        }
    }

    var frameTick by remember { mutableLongStateOf(0L) }
    var lastDtSec by remember { mutableStateOf(0.033f) }
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    LaunchedEffect(environmentState, isResumed) {
        if (isResumed) {
            soundEngine.updateEnvironment(environmentState)
            if (environmentState.settings.enableParallax) {
                parallaxTracker.start()
            } else {
                parallaxTracker.stop()
            }
        } else {
            soundEngine.stop()
            parallaxTracker.stop()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> isResumed
            }
            if (!isResumed) {
                soundEngine.stop()
                parallaxTracker.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            parallaxTracker.stop()
            soundEngine.stop()
            renderer.release()
        }
    }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastDrawnNanos = 0L
        var lastDiagMs = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val targetIntervalNs = (1_000_000_000L / latestEnv.effectiveQuality.targetFps.coerceIn(10, 30))
                if (lastDrawnNanos == 0L || (frameNanos - lastDrawnNanos) >= targetIntervalNs) {
                    val dt = if (lastDrawnNanos == 0L) 0.033f else {
                        ((frameNanos - lastDrawnNanos) / 1_000_000_000f).coerceIn(0.01f, 0.1f)
                    }
                    lastDrawnNanos = frameNanos
                    lastDtSec = dt
                    frameTick = frameNanos

                    val nowMs = System.currentTimeMillis()
                    if (onDiagnosticsUpdated != null && nowMs - lastDiagMs > 1200L) {
                        lastDiagMs = nowMs
                        onDiagnosticsUpdated(renderer.getDiagnostics(latestEnv))
                    }
                }
            }
        }
    }

    Canvas(
        modifier = modifier.pointerInput(latestEnv.settings.enableTouchEffects) {
            if (!latestEnv.settings.enableTouchEffects) return@pointerInput
            detectTapGestures { offset ->
                renderer.onTap(offset.x, offset.y, latestEnv)
            }
        }
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        drawIntoCanvas { composeCanvas ->
            renderer.stepAndDraw(
                canvas = composeCanvas.nativeCanvas,
                width = size.width,
                height = size.height,
                dtSec = lastDtSec,
                env = latestEnv
            )
        }
    }
}
