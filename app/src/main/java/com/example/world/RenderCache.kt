package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * Shared process-wide cache of normalized unit-space shaders.
 * Eliminates ~1,000+ RadialGradient/LinearGradient heap allocations per second at 60 FPS
 * while keeping soft atmospheric lighting smooth across live wallpaper & preview surfaces.
 */
object RenderCache {

    val warmGlow: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 255, 212, 128),
        Color.argb(0, 255, 168, 68),
        Shader.TileMode.CLAMP
    )

    val emberGlow: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 255, 152, 52),
        Color.argb(0, 255, 96, 20),
        Shader.TileMode.CLAMP
    )

    val moonGlow: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 210, 228, 255),
        Color.argb(0, 168, 198, 242),
        Shader.TileMode.CLAMP
    )

    val sunGlow: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 255, 240, 192),
        Color.argb(0, 255, 224, 156),
        Shader.TileMode.CLAMP
    )

    val fogMist: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 224, 234, 242),
        Color.argb(0, 224, 234, 242),
        Shader.TileMode.CLAMP
    )

    val cloudShadow: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(255, 18, 30, 44),
        Color.argb(0, 18, 30, 44),
        Shader.TileMode.CLAMP
    )

    val frostVignette: RadialGradient = RadialGradient(
        0f, 0f, 1f,
        Color.argb(0, 200, 230, 255),
        Color.argb(255, 195, 225, 252),
        Shader.TileMode.CLAMP
    )

    val downLampCone: LinearGradient = LinearGradient(
        0f, 0f, 0f, 1f,
        Color.argb(255, 255, 220, 142),
        Color.argb(0, 255, 195, 102),
        Shader.TileMode.CLAMP
    )

    val topEdgeFade: LinearGradient = LinearGradient(
        0f, 0f, 0f, 1f,
        Color.argb(255, 8, 16, 28),
        Color.argb(0, 8, 16, 28),
        Shader.TileMode.CLAMP
    )

    val bottomEdgeFade: LinearGradient = LinearGradient(
        0f, 0f, 0f, 1f,
        Color.argb(0, 8, 16, 28),
        Color.argb(255, 8, 16, 28),
        Shader.TileMode.CLAMP
    )

    private val skyFadeCache = HashMap<Int, LinearGradient>(8)
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawRadial(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        shader: Shader,
        alpha: Int
    ) {
        if (alpha <= 0 || rx <= 0.5f || ry <= 0.5f) return
        shaderPaint.shader = shader
        shaderPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, shaderPaint)
        canvas.restore()
    }

    fun drawCircleGlow(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        shader: Shader,
        alpha: Int
    ) = drawRadial(canvas, cx, cy, radius, radius, shader, alpha)

    fun drawVerticalFade(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        shader: Shader,
        alpha: Int
    ) {
        if (alpha <= 0 || bottom <= top) return
        shaderPaint.shader = shader
        shaderPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(right - left, bottom - top)
        canvas.drawRect(0f, 0f, 1f, 1f, shaderPaint)
        canvas.restore()
    }

    fun drawSkyGradient(
        canvas: Canvas,
        width: Float,
        skyBottom: Float,
        topColor: Int
    ) {
        val a = Color.alpha(topColor)
        if (a <= 0 || skyBottom <= 1f) return
        val rgbKey = topColor and 0x00FFFFFF
        val shader = skyFadeCache.getOrPut(rgbKey) {
            LinearGradient(
                0f, 0f, 0f, 1f,
                Color.argb(255, Color.red(topColor), Color.green(topColor), Color.blue(topColor)),
                Color.argb(0, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
        }
        drawVerticalFade(canvas, 0f, 0f, width, skyBottom, shader, a)
    }

    fun drawFrostRect(canvas: Canvas, width: Float, height: Float, radius: Float, alpha: Int) {
        if (alpha <= 0) return
        shaderPaint.shader = frostVignette
        shaderPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.translate(width * 0.5f, height * 0.5f)
        canvas.scale(radius, radius)
        canvas.drawRect(-1f, -1f, 1f, 1f, shaderPaint)
        canvas.restore()
    }
}
