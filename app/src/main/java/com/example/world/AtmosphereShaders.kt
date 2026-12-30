package com.example.world

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * GPU-accelerated AGSL RuntimeShader atmospheric overlays for Android 13+ (API 33+),
 * inspired by Aether's lightweight layered weather shader architecture.
 * Automatically returns false on API 24–32 so callers fall back cleanly to Canvas rendering.
 */
class AtmosphereShaders {

    private var fogPaint: Paint? = null
    private var fogShader: Any? = null

    private var rainGlassPaint: Paint? = null
    private var rainGlassShader: Any? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val fs = RuntimeShader(FOG_AGSL)
                fogShader = fs
                fogPaint = Paint().apply { shader = fs }

                val rs = RuntimeShader(RAIN_GLASS_AGSL)
                rainGlassShader = rs
                rainGlassPaint = Paint().apply { shader = rs }
            }
        }
    }

    fun drawVolumetricFog(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        windDriftX: Float,
        intensity: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return drawFogApi33(canvas, width, height, timeSec, windDriftX, intensity)
    }

    fun drawRainOnGlass(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        intensity: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return drawRainGlassApi33(canvas, width, height, timeSec, intensity)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawFogApi33(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        windDriftX: Float,
        intensity: Float
    ): Boolean {
        val shader = fogShader as? RuntimeShader ?: return false
        val paint = fogPaint ?: return false
        shader.setFloatUniform("uResolution", width, height)
        shader.setFloatUniform("uTime", timeSec)
        shader.setFloatUniform("uWind", windDriftX)
        shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1f))
        canvas.drawRect(0f, 0f, width, height, paint)
        return true
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawRainGlassApi33(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSec: Float,
        intensity: Float
    ): Boolean {
        val shader = rainGlassShader as? RuntimeShader ?: return false
        val paint = rainGlassPaint ?: return false
        shader.setFloatUniform("uResolution", width, height)
        shader.setFloatUniform("uTime", timeSec)
        shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1f))
        canvas.drawRect(0f, 0f, width, height, paint)
        return true
    }

    companion object {
        // Lightweight 3-octave FBM drifting mist shader (zero textures, low ALU cost)
        private const val FOG_AGSL = """
            uniform float2 uResolution;
            uniform float uTime;
            uniform float uWind;
            uniform float uIntensity;

            float hash(float2 p) {
                return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
            }

            float noise(float2 p) {
                float2 i = floor(p);
                float2 f = fract(p);
                float2 u = f * f * (3.0 - 2.0 * f);
                float a = hash(i);
                float b = hash(i + float2(1.0, 0.0));
                float c = hash(i + float2(0.0, 1.0));
                float d = hash(i + float2(1.0, 1.0));
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
            }

            float fbm(float2 p) {
                float v = 0.0;
                float a = 0.5;
                v += a * noise(p); p *= 2.03; a *= 0.5;
                v += a * noise(p); p *= 2.01; a *= 0.5;
                v += a * noise(p);
                return v;
            }

            half4 main(float2 fragCoord) {
                float2 uv = fragCoord / max(uResolution, float2(1.0));
                float2 drift = float2(-uTime * 0.038 * uWind, sin(uTime * 0.08) * 0.015);
                float n = fbm(uv * float2(3.2, 4.4) + drift);
                float band = smoothstep(0.10, 0.58, uv.y) * (1.0 - smoothstep(0.75, 1.0, uv.y) * 0.45);
                float density = smoothstep(0.28, 0.82, n) * (0.38 + 0.62 * band) * uIntensity;
                float alpha = clamp(density * 0.58, 0.0, 0.62);
                half3 mistColor = half3(0.84, 0.89, 0.94);
                return half4(mistColor * alpha, alpha);
            }
        """

        // Subtle animated rain condensation droplets glistening near screen edges during RAIN / STORM
        private const val RAIN_GLASS_AGSL = """
            uniform float2 uResolution;
            uniform float uTime;
            uniform float uIntensity;

            float hash(float2 p) {
                return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
            }

            half4 main(float2 fragCoord) {
                float2 uv = fragCoord / max(uResolution, float2(1.0));
                // Concentrate subtle droplets toward left/right edges so village center stays sharp
                float edgeMask = smoothstep(0.18, 0.48, abs(uv.x - 0.5)) * 0.85 + 0.15;
                float2 grid = float2(14.0, 10.0);
                float2 st = uv * grid;
                float colRand = hash(float2(floor(st.x), 3.7));
                st.y -= uTime * (0.28 + colRand * 0.42);
                float2 id = floor(st);
                float2 f = fract(st) - 0.5;
                float rnd = hash(id);
                float active = step(0.68, rnd);
                float2 dropPos = float2((rnd - 0.5) * 0.5, (fract(rnd * 17.3) - 0.5) * 0.35);
                float2 d = f - dropPos;
                d.y *= 0.62;
                float r = length(d);
                float drop = smoothstep(0.11, 0.03, r) * active;
                float spec = smoothstep(0.055, 0.01, length(d + float2(0.025, 0.035))) * active;
                float alpha = clamp((drop * 0.16 + spec * 0.34) * uIntensity * edgeMask, 0.0, 0.36);
                half3 col = half3(0.88, 0.94, 1.0);
                return half4(col * alpha, alpha);
            }
        """
    }
}
