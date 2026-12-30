package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.domain.HolidayEvent
import com.example.domain.Season
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-detail stylized 3/4 isometric figurine renderer matched to the ~50° diorama camera angle.
 * Supports:
 *  - Procedural unique villager appearance (skin tone, hairstyle, beard, glasses, build, colors)
 *  - True seasonal wardrobe (Winter puffer/overcoat/parka w/ fur, Spring jacket/raincoat, Summer short-sleeve shirt, Autumn wool coat/beret)
 *  - Weather reactions (wind lean & scarf whip, holding hat in gusts, brushing snow, tilted umbrella, cold breath puffs, snow dusting)
 *  - Autonomous micro-event poses & props (greeting wave, steaming warm mug, feeding birds crumbs, warming hands under lamp, sweeping porch)
 *  - Dual-layer shadows (AO contact shadow + dynamic solar cast shadow) + warm lantern illumination & snow bounce
 * Zero per-frame object allocations: reuses Paint/Path/RectF primitives.
 */
class FigurinesRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val oval = RectF()

    var dynamicShadowOffsetX = 3.5f
    var dynamicShadowAlpha = 88
    var dynamicLampFactor = 0f
    var dynamicRimColor = Color.argb(0, 255, 255, 255)
    var windDriftX = 0.6f
    var windStrength = 0.15f // 0..1.25 normalized from windSpeedKmh
    var isSnowing = false
    var isRaining = false
    var temperatureC = 0f
    var elapsedSec = 0f
    var currentHoliday = HolidayEvent.NONE

    data class DrawnHand(val x: Float, val y: Float)

    fun drawPerson(
        canvas: Canvas,
        fx: Float,
        fy: Float,
        a: WorldAgent,
        unitScale: Float,
        season: Season,
        hasUmbrella: Boolean,
        showShadows: Boolean,
        scaleFactor: Float,
        isSeated: Boolean,
        isChild: Boolean
    ): DrawnHand {
        val ap = a.appearance
        val sz = unitScale * scaleFactor * ap.buildScale * 1.24f
        val wScale = ap.shoulderScale
        val facingRight = cos(a.headingRad) >= -0.08f
        val facingAway = sin(a.headingRad) < -0.58f
        val dir = if (facingRight) 1f else -1f

        val isSkating = a.pose == AgentPose.SKATE
        val isTalking = a.pose == AgentPose.TALK
        val isBuilding = a.pose == AgentPose.BUILD_SNOWMAN
        val isBrushingSnow = a.pose == AgentPose.BRUSH_SNOW
        val isHoldingHat = a.pose == AgentPose.HOLD_HAT
        val isWarmingHands = a.pose == AgentPose.WARM_HANDS
        val isGreeting = a.pose == AgentPose.GREET
        val isDrinkingCup = a.pose == AgentPose.DRINK_CUP
        val isFeedingBirds = a.pose == AgentPose.FEED_BIRDS
        val isSweeping = a.pose == AgentPose.SWEEP

        val isCelebrating = currentHoliday != HolidayEvent.NONE && !isSeated &&
            !isSkating && (a.role == AgentRole.VILLAGER || a.role == AgentRole.CHILD)

        val moving = !isSeated && !isTalking && !isBuilding && !isBrushingSnow &&
            !isWarmingHands && !isGreeting && !isDrinkingCup && !isFeedingBirds && !isSweeping &&
            (a.state == AgentState.WALK || a.state == AgentState.RUN || isSkating)

        // Wind lean pushes naturally along windDriftX when strong wind blows
        val windLean = if (windStrength > 0.42f && !isSeated) {
            (windDriftX.coerceIn(-1f, 1f) * (windStrength - 0.35f) * 9.5f)
        } else 0f

        val stride = when {
            isSkating -> sin(a.animPhase * 0.65f) * 4.2f * sz
            moving -> sin(a.animPhase) * (if (a.state == AgentState.RUN) 3.8f else 3.0f) * sz
            else -> 0f
        }
        val joyJump = if (isCelebrating) -abs(sin(a.animPhase * 1.15f + a.variant)) * 3.1f * sz else 0f
        val bodyLean = when {
            isSkating -> sin(a.animPhase * 0.65f) * 8.5f
            isBuilding -> dir * 13f
            isSweeping -> dir * 7f + sin(elapsedSec * 5.2f + a.variant) * 3.5f
            isHoldingHat -> windLean * 1.25f
            moving -> sin(a.animPhase) * 2.4f + windLean * 0.85f
            else -> windLean * 0.45f
        }
        val crouchY = if (isBuilding) (2.4f + sin(elapsedSec * 5.2f + a.variant) * 0.9f) * sz else 0f
        val bob = when {
            isCelebrating -> joyJump
            isSkating -> -abs(sin(a.animPhase * 0.65f)) * 1.6f * sz
            moving -> -abs(sin(a.animPhase)) * 1.45f * sz
            else -> sin(elapsedSec * 2.2f + a.variant) * 0.25f * sz
        } + crouchY

        // Seasonal wardrobe colors & garment details
        val coatColor = if (isRaining && season != Season.WINTER && ap.outerwearStyle == OuterwearStyle.PARKA) {
            // Subtle darker raincoat sheen during rain
            darkenColor(ap.coatColorFor(season), 0.92f)
        } else {
            ap.coatColorFor(season)
        }
        val coatDark = darkenColor(coatColor, 0.78f)
        val coatHighlight = lightenColor(coatColor, 1.18f)
        val pantsColor = if (season == Season.SUMMER) ap.summerPantsColor else ap.pantsColor
        val scarfColor = ap.scarfColor
        val scarfStripe = ap.scarfStripeColor
        val hatColor = if (season == Season.WINTER) ap.winterHatColor else ap.springAutumnHatColor
        val skinColor = ap.skinTone
        val hairColor = ap.hairColor
        val darkEdge = Color.argb(148, 16, 20, 26)
        val furColor = 0xFFE8DFD3.toInt()
        val bootColor = if (season == Season.SUMMER) lightenColor(ap.bootColor, 1.35f) else ap.bootColor
        val isWinter = season == Season.WINTER
        val isSummer = season == Season.SUMMER
        val isRainyOuter = isRaining && !isWinter && !isSummer

        // 1. Dual Shadow Pass: crisp AO contact shadow + dynamic solar cast shadow
        if (showShadows) {
            paint.color = Color.argb(dynamicShadowAlpha, 16, 26, 44)
            val sLeft = fx - 5.2f * sz * wScale + dynamicShadowOffsetX.coerceAtMost(0f) * sz
            val sRight = fx + 5.2f * sz * wScale + dynamicShadowOffsetX.coerceAtLeast(0f) * sz
            oval.set(sLeft, fy - 1.8f * sz, sRight, fy + 3.4f * sz)
            canvas.drawOval(oval, paint)

            paint.color = Color.argb((dynamicShadowAlpha * 0.9f).toInt().coerceIn(28, 110), 10, 18, 30)
            oval.set(fx - 3.9f * sz * wScale, fy - 1.1f * sz, fx + 3.9f * sz * wScale, fy + 1.8f * sz)
            canvas.drawOval(oval, paint)
        }

        canvas.save()
        canvas.translate(fx, fy)
        canvas.rotate(bodyLean)

        val hipY = -(if (isSeated) 3.8f else 7.2f) * sz + bob
        val shoulderY = hipY - 8.2f * sz
        val headY = shoulderY - 4.0f * sz

        // 2. Legs, winter boots with cuffed fur trim / summer shoes / ice skates
        strokePaint.color = pantsColor
        strokePaint.strokeWidth = 2.65f * sz
        if (isSeated) {
            canvas.drawLine(-1.5f * sz, hipY, dir * 2.8f * sz, -1.0f * sz, strokePaint)
            canvas.drawLine(1.5f * sz, hipY, dir * 4.4f * sz, -0.8f * sz, strokePaint)
            drawBoot(canvas, dir * 2.8f * sz, -0.8f * sz, sz, dir, bootColor, isWinter, furColor, false)
            drawBoot(canvas, dir * 4.4f * sz, -0.6f * sz, sz, dir, bootColor, isWinter, furColor, false)
        } else if (isSkating) {
            val backLift = abs(sin(a.animPhase * 0.65f)) * 2.6f * sz
            canvas.drawLine(-1.6f * sz, hipY, -2.8f * sz + stride * 0.65f, -0.8f * sz - backLift, strokePaint)
            canvas.drawLine(1.6f * sz, hipY, 2.6f * sz - stride * 0.65f, -0.6f * sz, strokePaint)
            drawBoot(canvas, -2.8f * sz + stride * 0.65f, -0.7f * sz - backLift, sz, dir, 0xFFEEECE8.toInt(), false, furColor, true)
            drawBoot(canvas, 2.6f * sz - stride * 0.65f, -0.5f * sz, sz, dir, 0xFFEEECE8.toInt(), false, furColor, true)
        } else {
            val liftL = if (moving && stride > 0f) stride * 0.25f else 0f
            val liftR = if (moving && stride < 0f) -stride * 0.25f else 0f
            canvas.drawLine(-1.75f * sz, hipY, -1.9f * sz + stride, -0.9f * sz - liftL, strokePaint)
            canvas.drawLine(1.75f * sz, hipY, 1.9f * sz - stride, -0.9f * sz - liftR, strokePaint)
            drawBoot(canvas, -1.9f * sz + stride, -0.7f * sz - liftL, sz, dir, bootColor, isWinter, furColor, false)
            drawBoot(canvas, 1.9f * sz - stride, -0.7f * sz - liftR, sz, dir, bootColor, isWinter, furColor, false)
        }

        // 2.5. Backpack (rendered behind torso when facing side/front, on top when facing away!)
        val showBackpack = ap.hasBackpack && !isSeated && !isSkating
        if (showBackpack && !facingAway) {
            drawBackpack(canvas, -dir * 4.2f * sz * wScale, shoulderY + 3.4f * sz, sz, coatDark, darkEdge)
        }

        // 3. Back arm (natural pose per activity & weather reaction!)
        val armSwing = if (moving) sin(a.animPhase + PI.toFloat()) * 2.8f * sz else 0f
        val cheerWave = if (isCelebrating) sin(elapsedSec * 9.5f + a.variant * 1.7f) * 2.6f * sz else 0f
        val talkGesture = if (isTalking) sin(elapsedSec * 6.5f + a.variant * 2.1f) * 2.2f * sz else 0f
        val handTint = if (isWinter) scarfColor else skinColor
        val sleeveColor = coatDark

        strokePaint.color = sleeveColor
        strokePaint.strokeWidth = (if (isSummer) 2.1f else 2.45f) * sz
        val sxL = -3.8f * sz * wScale
        when {
            isCelebrating && !hasUmbrella -> {
                val bx = -5.8f * sz + cheerWave * 0.5f
                val by = headY - 3.6f * sz
                drawArm(canvas, sxL, shoulderY + 1.0f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, handTint, isWinter)
            }
            isWarmingHands -> {
                val bx = dir * 1.4f * sz
                val by = shoulderY + 3.6f * sz + sin(elapsedSec * 14f) * 0.5f * sz
                drawArm(canvas, sxL, shoulderY + 1.0f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, handTint, isWinter)
            }
            isSkating -> {
                val bx = -7.8f * sz
                val by = shoulderY + 1.6f * sz + sin(a.animPhase * 0.65f) * 1.6f * sz
                drawArm(canvas, sxL, shoulderY + 0.9f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, scarfColor, true)
            }
            isBuilding -> {
                val bx = dir * 4.8f * sz
                val by = hipY + 1.6f * sz + sin(elapsedSec * 5.8f) * 1.4f * sz
                drawArm(canvas, -2.8f * sz, shoulderY + 1.2f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, handTint, isWinter)
            }
            isSweeping -> {
                val sw = sin(elapsedSec * 6.0f + a.variant) * 2.4f * sz
                val bx = dir * 3.8f * sz + sw * 0.5f
                val by = shoulderY + 5.2f * sz
                drawArm(canvas, sxL, shoulderY + 1.1f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, handTint, isWinter)
            }
            else -> {
                val bx = -4.9f * sz * wScale - armSwing * 0.55f
                val by = hipY + 0.2f * sz
                drawArm(canvas, sxL, shoulderY + 0.9f * sz, bx, by, sz, sleeveColor, skinColor, isSummer)
                drawMitten(canvas, bx, by, sz, handTint, isWinter)
            }
        }

        // 4. Sculpted Seasonal Garment Silhouette
        val halfW = 4.8f * sz * wScale
        path.reset()
        when {
            isSummer -> {
                // Light airy summer shirt / tunic (trimmer & slightly shorter hem)
                path.moveTo(-3.9f * sz * wScale, shoulderY + 0.2f * sz)
                path.lineTo(3.9f * sz * wScale, shoulderY + 0.2f * sz)
                path.lineTo(4.3f * sz * wScale, hipY + 0.9f * sz)
                path.lineTo(-4.3f * sz * wScale, hipY + 0.9f * sz)
            }
            ap.outerwearStyle == OuterwearStyle.WOOL_OVERCOAT || isRainyOuter -> {
                // Flared overcoat or rain trench coat silhouette
                path.moveTo(-3.9f * sz * wScale, shoulderY)
                path.lineTo(3.9f * sz * wScale, shoulderY)
                path.lineTo(5.6f * sz * wScale, hipY + 2.6f * sz)
                path.lineTo(-5.6f * sz * wScale, hipY + 2.6f * sz)
            }
            else -> {
                // Cozy rounded puffer / parka silhouette
                oval.set(-halfW, shoulderY - 0.6f * sz, halfW, hipY + 1.8f * sz)
                path.addRoundRect(oval, 3.2f * sz, 2.8f * sz, Path.Direction.CW)
            }
        }
        path.close()
        paint.color = coatColor
        canvas.drawPath(path, paint)

        // Side shading plane (3D figurine volume)
        paint.color = Color.argb(54, 12, 18, 30)
        oval.set(0.6f * sz * wScale, shoulderY, halfW, hipY + (if (ap.outerwearStyle == OuterwearStyle.WOOL_OVERCOAT && !isSummer) 2.4f else 1.4f) * sz)
        canvas.drawRoundRect(oval, 2f * sz, 2f * sz, paint)

        // Left highlight + snow bounce near bottom hem in winter
        paint.color = Color.argb(42, Color.red(coatHighlight), Color.green(coatHighlight), Color.blue(coatHighlight))
        oval.set(-4.1f * sz * wScale, shoulderY + 0.4f * sz, -0.5f * sz, hipY)
        canvas.drawRoundRect(oval, 1.8f * sz, 1.8f * sz, paint)
        if (isWinter) {
            paint.color = Color.argb(38, 224, 240, 255)
            canvas.drawRect(-4.2f * sz * wScale, hipY + 0.2f * sz, 4.2f * sz * wScale, hipY + 1.4f * sz, paint)
        }

        // Seasonal seam / button details
        if (isWinter && ap.outerwearStyle == OuterwearStyle.PUFFER) {
            strokePaint.color = Color.argb(72, 20, 26, 36)
            strokePaint.strokeWidth = 0.7f * sz
            canvas.drawLine(-4.2f * sz * wScale, shoulderY + 2.8f * sz, 4.2f * sz * wScale, shoulderY + 2.8f * sz, strokePaint)
            canvas.drawLine(-4.5f * sz * wScale, shoulderY + 5.6f * sz, 4.5f * sz * wScale, shoulderY + 5.6f * sz, strokePaint)
        } else if (!isSummer && (ap.outerwearStyle == OuterwearStyle.WOOL_OVERCOAT || isRainyOuter)) {
            paint.color = darkenColor(coatColor, 0.65f)
            canvas.drawRect(-4.4f * sz * wScale, shoulderY + 4.8f * sz, 4.4f * sz * wScale, shoulderY + 6.1f * sz, paint)
            if (!facingAway) {
                paint.color = if (isRainyOuter) 0xFFD9DEE6.toInt() else 0xFFE6C87E.toInt()
                canvas.drawCircle(dir * 0.4f * sz, shoulderY + 5.45f * sz, 0.75f * sz, paint)
                canvas.drawCircle(dir * 0.4f * sz, shoulderY + 2.5f * sz, 0.52f * sz, paint)
                canvas.drawCircle(dir * 0.4f * sz, shoulderY + 7.4f * sz, 0.52f * sz, paint)
            }
        } else if (isSummer && !facingAway) {
            // Clean summer V-collar / polo button detail
            paint.color = lightenColor(coatColor, 1.32f)
            canvas.drawCircle(0f, shoulderY + 1.2f * sz, 1.3f * sz, paint)
        }

        // Subtle snow dusting on shoulders while snowing
        if (isSnowing && isWinter) {
            paint.color = Color.argb(175, 244, 249, 255)
            oval.set(-4.3f * sz * wScale, shoulderY - 1.1f * sz, -0.8f * sz, shoulderY + 0.5f * sz)
            canvas.drawOval(oval, paint)
            oval.set(0.8f * sz, shoulderY - 1.1f * sz, 4.3f * sz * wScale, shoulderY + 0.5f * sz)
            canvas.drawOval(oval, paint)
        }

        // Crisp contour outline
        strokePaint.color = darkEdge
        strokePaint.strokeWidth = 0.85f * sz
        canvas.drawPath(path, strokePaint)

        // Backpack drawn on top if facing away
        if (showBackpack && facingAway) {
            drawBackpack(canvas, 0f, shoulderY + 3.8f * sz, sz, coatDark, darkEdge)
        }

        // 5. Front arm + hand + micro-event / weather reaction pose
        val raisingProp = isCelebrating && !hasUmbrella
        val handX: Float
        val handY: Float
        when {
            raisingProp -> {
                handX = 6.0f * sz - cheerWave * 0.45f
                handY = headY - 4.0f * sz
            }
            isHoldingHat -> {
                handX = dir * 3.8f * sz
                handY = headY - 2.6f * sz
            }
            isBrushingSnow -> {
                val scrub = sin(elapsedSec * 12f + a.variant) * 1.8f * sz
                handX = -dir * 2.2f * sz + scrub
                handY = shoulderY + 1.2f * sz
            }
            isWarmingHands -> {
                handX = dir * 3.4f * sz
                handY = shoulderY + 3.6f * sz - sin(elapsedSec * 14f) * 0.5f * sz
            }
            isGreeting -> {
                handX = dir * 5.8f * sz + sin(elapsedSec * 9.5f + a.variant) * 1.4f * sz
                handY = headY - 2.2f * sz
            }
            isDrinkingCup -> {
                val sipLift = (sin(elapsedSec * 2.2f + a.variant) * 0.5f + 0.5f) * 2.0f * sz
                handX = dir * 4.0f * sz
                handY = shoulderY + 2.2f * sz - sipLift
            }
            isFeedingBirds -> {
                val toss = sin(elapsedSec * 5.5f + a.variant) * 1.8f * sz
                handX = dir * 5.8f * sz + toss * 0.4f
                handY = shoulderY + 3.4f * sz - abs(toss) * 0.45f
            }
            isSweeping -> {
                val sw = sin(elapsedSec * 6.0f + a.variant) * 2.6f * sz
                handX = dir * 5.6f * sz + sw * 0.6f
                handY = hipY - 0.8f * sz
            }
            isTalking -> {
                handX = dir * 5.6f * sz
                handY = shoulderY + 2.4f * sz + talkGesture
            }
            isSkating -> {
                handX = 8.0f * sz
                handY = shoulderY + 1.0f * sz - sin(a.animPhase * 0.65f) * 1.6f * sz
            }
            isBuilding -> {
                handX = dir * 6.4f * sz
                handY = hipY + 0.8f * sz - sin(elapsedSec * 5.8f) * 1.8f * sz
            }
            else -> {
                handX = 4.9f * sz * wScale + armSwing * 0.55f
                handY = hipY + 0.2f * sz
            }
        }

        val sxR = 3.8f * sz * wScale
        drawArm(canvas, sxR, shoulderY + 0.9f * sz, handX, handY, sz, coatColor, skinColor, isSummer)
        drawMitten(canvas, handX, handY, sz, handTint, isWinter)

        // Snow brushing puffs
        if (isBrushingSnow) {
            paint.color = Color.argb(185, 245, 250, 255)
            for (k in 0..2) {
                val pPhase = (elapsedSec * 2.8f + k * 0.35f) % 1f
                val px = -dir * (3.2f + pPhase * 5.5f) * sz
                val py = shoulderY + (0.6f + pPhase * 4.5f) * sz
                canvas.drawCircle(px, py, (1.1f - pPhase * 0.5f) * sz, paint)
            }
        }

        // Plush fur collar (Winter only) + striped wool scarf blown by real wind
        if (!isSummer) {
            if (isWinter && (ap.outerwearStyle == OuterwearStyle.PUFFER || ap.outerwearStyle == OuterwearStyle.PARKA)) {
                paint.color = furColor
                oval.set(-4.3f * sz * wScale, shoulderY - 1.6f * sz, 4.3f * sz * wScale, shoulderY + 1.2f * sz)
                canvas.drawOval(oval, paint)
            }
            val wearsScarf = isWinter || season == Season.AUTUMN || (season == Season.SPRING && windStrength > 0.35f)
            if (wearsScarf) {
                paint.color = scarfColor
                oval.set(-3.5f * sz, shoulderY - 1.1f * sz, 3.5f * sz, shoulderY + 1.4f * sz)
                canvas.drawOval(oval, paint)
                val gustExtra = if (windStrength > 0.45f) windStrength * 2.8f else 0f
                val tailWind = windDriftX * (2.2f + gustExtra) * sz + sin(elapsedSec * (4.5f + windStrength * 5f) + a.variant) * (1.1f + windStrength * 0.8f) * sz
                val tailDrop = (4.9f - windStrength * 1.4f).coerceAtLeast(2.6f) * sz
                strokePaint.color = scarfColor
                strokePaint.strokeWidth = (if (isWinter) 2.2f else 1.7f) * sz
                canvas.drawLine(-dir * 1.2f * sz, shoulderY + 0.6f * sz, -dir * 2.2f * sz + tailWind, shoulderY + tailDrop, strokePaint)
                paint.color = scarfStripe
                canvas.drawCircle(-dir * 2.0f * sz + tailWind * 0.85f, shoulderY + tailDrop * 0.84f, 0.78f * sz, paint)
            }
        }

        // 6. Expressive Head with procedural Hair, Blinking Eyes, Rosy Cheeks, Beard, Glasses & Smile
        paint.color = if (facingAway) hairColor else skinColor
        canvas.drawCircle(0f, headY, 3.65f * sz, paint)

        // Warm rosy cheeks in cold winter air
        if (!facingAway && (isWinter || temperatureC < 3f)) {
            paint.color = Color.argb(95, 232, 118, 118)
            canvas.drawCircle(dir * 0.8f * sz - 1.5f * sz, headY + 1.0f * sz, 0.85f * sz, paint)
            canvas.drawCircle(dir * 0.8f * sz + 1.5f * sz, headY + 1.0f * sz, 0.85f * sz, paint)
        }

        // Side / long / bun / curly hairstyle details
        drawHairBase(canvas, headY, sz, dir, facingAway, ap.hairStyle, hairColor)

        // Optional beard
        if (!facingAway && ap.hasBeard) {
            paint.color = hairColor
            oval.set(-2.3f * sz, headY + 1.2f * sz, 2.3f * sz, headY + 3.85f * sz)
            canvas.drawOval(oval, paint)
        }

        // Head contour
        strokePaint.color = darkEdge
        strokePaint.strokeWidth = 0.72f * sz
        canvas.drawCircle(0f, headY, 3.65f * sz, strokePaint)

        // Rim lighting on head edge
        if (Color.alpha(dynamicRimColor) > 0) {
            strokePaint.color = dynamicRimColor
            strokePaint.strokeWidth = 1.05f * sz
            oval.set(-3.7f * sz, headY - 3.7f * sz, 3.7f * sz, headY + 3.7f * sz)
            canvas.drawArc(oval, if (dynamicShadowOffsetX >= 0f) 180f else -40f, 100f, false, strokePaint)
        }

        if (!facingAway) {
            val lookX = dir * 0.9f * sz
            val isBlinking = ((elapsedSec + a.variant * 1.7f) % 4.4f) < 0.14f
            paint.color = 0xFF231D1A.toInt()
            if (isBlinking) {
                strokePaint.color = 0xFF231D1A.toInt()
                strokePaint.strokeWidth = 0.55f * sz
                canvas.drawLine(lookX - 1.3f * sz, headY + 0.1f * sz, lookX - 0.5f * sz, headY + 0.1f * sz, strokePaint)
                canvas.drawLine(lookX + 0.5f * sz, headY + 0.1f * sz, lookX + 1.3f * sz, headY + 0.1f * sz, strokePaint)
            } else {
                canvas.drawCircle(lookX - 0.95f * sz, headY + 0.1f * sz, 0.54f * sz, paint)
                canvas.drawCircle(lookX + 0.95f * sz, headY + 0.1f * sz, 0.54f * sz, paint)
            }

            // Tiny round glasses
            if (ap.hasGlasses) {
                strokePaint.color = 0xFF2E2A27.toInt()
                strokePaint.strokeWidth = 0.45f * sz
                canvas.drawCircle(lookX - 0.95f * sz, headY + 0.1f * sz, 1.05f * sz, strokePaint)
                canvas.drawCircle(lookX + 0.95f * sz, headY + 0.1f * sz, 1.05f * sz, strokePaint)
                canvas.drawLine(lookX + 0.1f * sz, headY + 0.1f * sz, lookX - 0.1f * sz, headY + 0.1f * sz, strokePaint)
            }

            // Tiny joyful smile when celebrating, talking, greeting, or sipping cocoa
            if (isCelebrating || isTalking || isGreeting || isDrinkingCup) {
                strokePaint.color = 0xFF7A483E.toInt()
                strokePaint.strokeWidth = 0.55f * sz
                oval.set(lookX - 0.9f * sz, headY + 0.7f * sz, lookX + 0.9f * sz, headY + 1.8f * sz)
                canvas.drawArc(oval, 15f, 150f, false, strokePaint)
            }

            // Cold breath puffs when temperature drops below freezing!
            if (temperatureC < 2f && !isSummer) {
                val breathCycle = (elapsedSec * 0.55f + a.id * 0.73f) % 1f
                if (breathCycle < 0.45f) {
                    val bProg = breathCycle / 0.45f
                    val bAlpha = ((1f - bProg) * 115f).toInt().coerceIn(0, 120)
                    paint.color = Color.argb(bAlpha, 236, 244, 255)
                    val bx = dir * (2.6f + bProg * 3.8f) * sz + windDriftX * bProg * 2.2f * sz
                    val by = headY + (1.0f - bProg * 2.4f) * sz
                    canvas.drawCircle(bx, by, (0.7f + bProg * 1.15f) * sz, paint)
                }
            }
        }

        // 7. Seasonal / Holiday Headwear
        drawHeadwear(canvas, headY, sz, dir, season, a.variant, isChild, ap, hatColor, furColor, hairColor)

        // 8. Micro-event & Handheld Props
        when {
            isCelebrating && !hasUmbrella -> {
                drawHolidayHandProp(canvas, handX, handY, sz, a.variant, currentHoliday)
            }
            isDrinkingCup -> {
                drawSteamingCup(canvas, handX, handY, sz, a.id)
            }
            isSweeping -> {
                drawBroom(canvas, handX, handY, sz, dir, a.variant)
            }
            isFeedingBirds -> {
                drawGrainToss(canvas, handX, handY, sz, dir, a.variant)
            }
            a.carryItem && !isChild && !isSeated && !isSkating && !isTalking && !isGreeting && !isWarmingHands -> {
                if (dynamicLampFactor > 0.40f) {
                    drawHandheldLantern(canvas, handX, handY, sz, a.id)
                } else if (!hasUmbrella) {
                    drawWovenBasket(canvas, handX, handY, sz)
                }
            }
        }

        // 9. Talking minimal vector speech dots alternating above conversing neighbors
        if (isTalking) {
            val bubblePhase = (elapsedSec * 0.48f + a.variant * 0.5f) % 1f
            if (bubblePhase < 0.62f) {
                val bubbleY = headY - 9.8f * sz
                val bubbleAlpha = when {
                    bubblePhase < 0.08f -> (bubblePhase / 0.08f * 218f).toInt()
                    bubblePhase > 0.52f -> ((0.62f - bubblePhase) / 0.10f * 218f).toInt()
                    else -> 218
                }.coerceIn(0, 218)
                paint.color = Color.argb(bubbleAlpha, 250, 248, 242)
                oval.set(dir * 2f * sz - 4.8f * sz, bubbleY - 3.0f * sz, dir * 2f * sz + 4.8f * sz, bubbleY + 2.6f * sz)
                canvas.drawRoundRect(oval, 2.8f * sz, 2.8f * sz, paint)
                val activeDot = ((elapsedSec * 3.2f + a.variant).toInt()) % 3
                for (d in 0..2) {
                    val dx = dir * 2f * sz + (d - 1) * 2.2f * sz
                    paint.color = if (d == activeDot) {
                        Color.argb(bubbleAlpha, 62, 74, 89)
                    } else {
                        Color.argb(bubbleAlpha, 157, 167, 179)
                    }
                    canvas.drawCircle(dx, bubbleY - 0.2f * sz, 0.72f * sz, paint)
                }
            }
        } else if (isGreeting) {
            // Subtle warm waving cue arc above greeting neighbor
            val gy = headY - 8.6f * sz - sin(elapsedSec * 5f + a.variant) * 0.8f * sz
            strokePaint.color = Color.argb(200, 255, 224, 128)
            strokePaint.strokeWidth = 0.9f * sz
            oval.set(-3.2f * sz, gy - 2.0f * sz, 3.2f * sz, gy + 2.0f * sz)
            canvas.drawArc(oval, 200f, 140f, false, strokePaint)
        }

        // 10. Open domed umbrella during rain (tilts gently into real wind!)
        if (hasUmbrella) {
            val tilt = windDriftX * windStrength * 14f
            val umbY = headY - 5.2f * sz
            canvas.save()
            canvas.translate(0f, umbY)
            canvas.rotate(tilt)
            strokePaint.color = 0xFF2C2F33.toInt()
            strokePaint.strokeWidth = 0.95f * sz
            canvas.drawLine(handX, handY - umbY, 0f, 0f, strokePaint)
            paint.color = ap.umbrellaColor
            oval.set(-10.4f * sz, -5.4f * sz, 10.4f * sz, 3.8f * sz)
            canvas.drawArc(oval, 180f, 180f, true, paint)
            strokePaint.color = Color.argb(145, 24, 30, 38)
            strokePaint.strokeWidth = 0.85f * sz
            canvas.drawArc(oval, 180f, 180f, true, strokePaint)
            paint.color = Color.rgb(245, 247, 250)
            canvas.drawCircle(0f, -5.6f * sz, 1.05f * sz, paint)
            canvas.restore()
        }

        canvas.restore()

        val rad = Math.toRadians(bodyLean.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        return DrawnHand(
            x = fx + handX * cosR - handY * sinR,
            y = fy + handX * sinR + handY * cosR
        )
    }

    private fun drawArm(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        hx: Float,
        hy: Float,
        sz: Float,
        sleeveColor: Int,
        skinColor: Int,
        isSummer: Boolean
    ) {
        if (isSummer) {
            // Short sleeve shirt + bare forearm in summer!
            val midX = sx + (hx - sx) * 0.45f
            val midY = sy + (hy - sy) * 0.45f
            strokePaint.color = skinColor
            strokePaint.strokeWidth = 1.95f * sz
            canvas.drawLine(midX, midY, hx, hy, strokePaint)
            strokePaint.color = sleeveColor
            strokePaint.strokeWidth = 2.55f * sz
            canvas.drawLine(sx, sy, midX, midY, strokePaint)
        } else {
            strokePaint.color = sleeveColor
            strokePaint.strokeWidth = 2.45f * sz
            canvas.drawLine(sx, sy, hx, hy, strokePaint)
        }
    }

    private fun drawHairBase(
        canvas: Canvas,
        headY: Float,
        sz: Float,
        dir: Float,
        facingAway: Boolean,
        style: HairStyle,
        hairColor: Int
    ) {
        paint.color = hairColor
        when (style) {
            HairStyle.BOB -> {
                if (!facingAway) {
                    oval.set(-3.9f * sz, headY - 1.6f * sz, -2.0f * sz, headY + 2.5f * sz)
                    canvas.drawOval(oval, paint)
                    oval.set(2.0f * sz, headY - 1.6f * sz, 3.9f * sz, headY + 2.5f * sz)
                    canvas.drawOval(oval, paint)
                }
            }
            HairStyle.LONG -> {
                oval.set(-4.0f * sz, headY - 1.2f * sz, -1.8f * sz, headY + 4.4f * sz)
                canvas.drawOval(oval, paint)
                oval.set(1.8f * sz, headY - 1.2f * sz, 4.0f * sz, headY + 4.4f * sz)
                canvas.drawOval(oval, paint)
            }
            HairStyle.BUN -> {
                canvas.drawCircle(-dir * 3.1f * sz, headY - 2.2f * sz, 1.55f * sz, paint)
            }
            HairStyle.CURLY -> {
                canvas.drawCircle(-3.4f * sz, headY - 0.8f * sz, 1.35f * sz, paint)
                canvas.drawCircle(3.4f * sz, headY - 0.8f * sz, 1.35f * sz, paint)
                canvas.drawCircle(-2.6f * sz, headY - 2.4f * sz, 1.25f * sz, paint)
                canvas.drawCircle(2.6f * sz, headY - 2.4f * sz, 1.25f * sz, paint)
            }
            HairStyle.SIDES -> {
                if (!facingAway) {
                    oval.set(-3.9f * sz, headY - 0.8f * sz, -2.6f * sz, headY + 1.4f * sz)
                    canvas.drawOval(oval, paint)
                    oval.set(2.6f * sz, headY - 0.8f * sz, 3.9f * sz, headY + 1.4f * sz)
                    canvas.drawOval(oval, paint)
                }
            }
            HairStyle.SHORT -> Unit
        }
    }

    private fun drawBoot(
        canvas: Canvas,
        bx: Float,
        by: Float,
        sz: Float,
        dir: Float,
        bootColor: Int,
        furCuff: Boolean,
        furColor: Int,
        isSkate: Boolean
    ) {
        if (furCuff) {
            paint.color = furColor
            oval.set(bx - 1.9f * sz, by - 1.8f * sz, bx + 1.9f * sz, by - 0.1f * sz)
            canvas.drawOval(oval, paint)
        }
        paint.color = bootColor
        oval.set(bx - 1.5f * sz, by - 0.9f * sz, bx + 1.8f * sz + dir * 0.7f * sz, by + 1.1f * sz)
        canvas.drawOval(oval, paint)
        if (isSkate) {
            strokePaint.color = 0xFFD9ECFA.toInt()
            strokePaint.strokeWidth = 0.95f * sz
            canvas.drawLine(bx - 2.3f * sz, by + 1.4f * sz, bx + 2.6f * sz, by + 1.4f * sz, strokePaint)
        }
    }

    private fun drawMitten(canvas: Canvas, mx: Float, my: Float, sz: Float, color: Int, isMitten: Boolean) {
        paint.color = color
        canvas.drawCircle(mx, my, (if (isMitten) 1.32f else 1.05f) * sz, paint)
        strokePaint.color = Color.argb(110, 20, 24, 30)
        strokePaint.strokeWidth = 0.48f * sz
        canvas.drawCircle(mx, my, (if (isMitten) 1.32f else 1.05f) * sz, strokePaint)
    }

    private fun drawBackpack(canvas: Canvas, bx: Float, by: Float, sz: Float, packColor: Int, edge: Int) {
        paint.color = darkenColor(packColor, 0.85f)
        oval.set(bx - 2.4f * sz, by - 2.8f * sz, bx + 2.4f * sz, by + 3.0f * sz)
        canvas.drawRoundRect(oval, 1.4f * sz, 1.4f * sz, paint)
        paint.color = 0xFF8C6239.toInt()
        oval.set(bx - 2.2f * sz, by - 2.9f * sz, bx + 2.2f * sz, by - 0.6f * sz)
        canvas.drawRoundRect(oval, 1.0f * sz, 1.0f * sz, paint)
        strokePaint.color = edge
        strokePaint.strokeWidth = 0.65f * sz
        canvas.drawRoundRect(oval, 1.0f * sz, 1.0f * sz, strokePaint)
    }

    private fun drawHeadwear(
        canvas: Canvas,
        headY: Float,
        sz: Float,
        dir: Float,
        season: Season,
        variant: Int,
        isChild: Boolean,
        ap: VillagerAppearance,
        hatColor: Int,
        furColor: Int,
        hairColor: Int
    ) {
        if (currentHoliday.hasSantaHat && (variant % 2 == 0 || isChild)) {
            paint.color = 0xFFD93832.toInt()
            path.reset()
            path.moveTo(-3.8f * sz, headY - 1.6f * sz)
            path.lineTo(3.8f * sz, headY - 1.6f * sz)
            path.lineTo(-dir * 2.8f * sz, headY - 8.4f * sz)
            path.close()
            canvas.drawPath(path, paint)
            paint.color = Color.rgb(250, 252, 255)
            canvas.drawRoundRect(-4.2f * sz, headY - 2.7f * sz, 4.2f * sz, headY - 0.8f * sz, 1.1f * sz, 1.1f * sz, paint)
            canvas.drawCircle(-dir * 2.8f * sz, headY - 8.4f * sz, 1.4f * sz, paint)
            return
        }
        if (currentHoliday == HolidayEvent.HALLOWEEN && (variant % 2 == 0 || isChild)) {
            paint.color = 0xFF2B1C3D.toInt()
            oval.set(-5.6f * sz, headY - 2.6f * sz, 5.6f * sz, headY - 0.5f * sz)
            canvas.drawOval(oval, paint)
            path.reset()
            path.moveTo(-3.2f * sz, headY - 2.0f * sz)
            path.lineTo(3.2f * sz, headY - 2.0f * sz)
            path.lineTo(0f, headY - 9.0f * sz)
            path.close()
            canvas.drawPath(path, paint)
            paint.color = 0xFFFF8A33.toInt()
            canvas.drawRect(-2.7f * sz, headY - 2.8f * sz, 2.7f * sz, headY - 1.8f * sz, paint)
            return
        }

        when (season) {
            Season.WINTER -> {
                when (ap.winterHatType) {
                    WinterHatType.USHANKA -> {
                        paint.color = 0xFF5A4032.toInt()
                        oval.set(-4.0f * sz, headY - 4.2f * sz, 4.0f * sz, headY - 0.4f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = furColor
                        oval.set(-4.3f * sz, headY - 2.4f * sz, -2.5f * sz, headY + 1.8f * sz)
                        canvas.drawOval(oval, paint)
                        oval.set(2.5f * sz, headY - 2.4f * sz, 4.3f * sz, headY + 1.8f * sz)
                        canvas.drawOval(oval, paint)
                        canvas.drawRoundRect(-3.6f * sz, headY - 3.6f * sz, 3.6f * sz, headY - 1.4f * sz, 1f * sz, 1f * sz, paint)
                    }
                    WinterHatType.KNIT_TOQUE -> {
                        paint.color = hatColor
                        oval.set(-3.8f * sz, headY - 4.3f * sz, 3.8f * sz, headY - 0.4f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = lightenColor(hatColor, 1.15f)
                        canvas.drawRoundRect(-4.0f * sz, headY - 2.0f * sz, 4.0f * sz, headY - 0.6f * sz, 0.85f * sz, 0.85f * sz, paint)
                    }
                    WinterHatType.POM_BEANIE -> {
                        paint.color = hatColor
                        oval.set(-3.9f * sz, headY - 4.2f * sz, 3.9f * sz, headY - 0.3f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = lightenColor(hatColor, 1.15f)
                        canvas.drawRoundRect(-4.0f * sz, headY - 2.1f * sz, 4.0f * sz, headY - 0.6f * sz, 0.9f * sz, 0.9f * sz, paint)
                        paint.color = Color.rgb(248, 250, 252)
                        canvas.drawCircle(0f, headY - 4.5f * sz, 1.55f * sz, paint)
                    }
                }
                if (isSnowing) {
                    paint.color = Color.argb(185, 248, 252, 255)
                    oval.set(-2.6f * sz, headY - 4.3f * sz, 2.6f * sz, headY - 2.9f * sz)
                    canvas.drawOval(oval, paint)
                }
            }
            Season.SUMMER -> {
                when (ap.summerHatType) {
                    SummerHatType.STRAW_SUN -> {
                        paint.color = 0xFFE6C882.toInt()
                        oval.set(-5.3f * sz, headY - 2.6f * sz, 5.3f * sz, headY - 0.6f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = 0xFFD9B262.toInt()
                        oval.set(-3.1f * sz, headY - 4.0f * sz, 3.1f * sz, headY - 1.2f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = 0xFFC65D4E.toInt()
                        canvas.drawRect(-2.9f * sz, headY - 2.1f * sz, 2.9f * sz, headY - 1.5f * sz, paint)
                    }
                    SummerHatType.CAP -> {
                        paint.color = hatColor
                        oval.set(-3.7f * sz, headY - 3.9f * sz, 3.7f * sz, headY - 0.8f * sz)
                        canvas.drawOval(oval, paint)
                        // Visor brim facing travel direction
                        oval.set(dir * 0.6f * sz, headY - 2.0f * sz, dir * 5.0f * sz, headY - 0.9f * sz)
                        oval.sort()
                        canvas.drawOval(oval, paint)
                    }
                    SummerHatType.NONE -> {
                        if (ap.hairStyle != HairStyle.SIDES) {
                            paint.color = hairColor
                            oval.set(-3.65f * sz, headY - 3.9f * sz, 3.65f * sz, headY - 0.7f * sz)
                            canvas.drawOval(oval, paint)
                        }
                    }
                }
            }
            Season.SPRING, Season.AUTUMN -> {
                when (ap.springAutumnHatType) {
                    SpringAutumnHatType.BERET -> {
                        paint.color = hatColor
                        oval.set(-4.3f * sz, headY - 4.2f * sz, 4.1f * sz, headY - 0.8f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = darkenColor(hatColor, 0.78f)
                        oval.set(-3.8f * sz, headY - 2.0f * sz, 3.8f * sz, headY - 0.7f * sz)
                        canvas.drawRoundRect(oval, 0.9f * sz, 0.9f * sz, paint)
                    }
                    SpringAutumnHatType.FLAT_CAP -> {
                        paint.color = hatColor
                        oval.set(-3.9f * sz, headY - 3.9f * sz, 3.9f * sz, headY - 0.9f * sz)
                        canvas.drawOval(oval, paint)
                        paint.color = darkenColor(hatColor, 0.72f)
                        oval.set(dir * 0.2f * sz, headY - 2.1f * sz, dir * 4.8f * sz, headY - 0.9f * sz)
                        oval.sort()
                        canvas.drawOval(oval, paint)
                    }
                    SpringAutumnHatType.NONE -> {
                        if (ap.hairStyle != HairStyle.SIDES) {
                            paint.color = hairColor
                            oval.set(-3.65f * sz, headY - 3.9f * sz, 3.65f * sz, headY - 0.6f * sz)
                            canvas.drawOval(oval, paint)
                        }
                    }
                }
            }
        }
    }

    private fun drawSteamingCup(canvas: Canvas, handX: Float, handY: Float, sz: Float, id: Int) {
        val cx = handX
        val cy = handY - 0.6f * sz
        paint.color = 0xFFEFECE6.toInt()
        oval.set(cx - 1.5f * sz, cy - 1.6f * sz, cx + 1.5f * sz, cy + 1.4f * sz)
        canvas.drawRoundRect(oval, 0.6f * sz, 0.6f * sz, paint)
        paint.color = 0xFF6B3E26.toInt()
        canvas.drawRect(cx - 1.2f * sz, cy - 1.3f * sz, cx + 1.2f * sz, cy - 0.6f * sz, paint)
        // Soft rising steam curls
        strokePaint.color = Color.argb(145, 245, 248, 255)
        strokePaint.strokeWidth = 0.65f * sz
        for (i in 0..1) {
            val sp = (elapsedSec * 1.6f + i * 0.5f + id * 0.2f) % 1f
            val sx = cx + (-0.6f + i * 1.2f + sin(elapsedSec * 4f + i) * 0.5f) * sz
            val sy = cy - (2.0f + sp * 4.5f) * sz
            canvas.drawCircle(sx, sy, (0.45f + sp * 0.4f) * sz, strokePaint)
        }
    }

    private fun drawBroom(canvas: Canvas, handX: Float, handY: Float, sz: Float, dir: Float, variant: Int) {
        val sw = sin(elapsedSec * 6.0f + variant) * 2.5f * sz
        val tipX = handX + dir * 2.2f * sz + sw
        val tipY = handY + 7.5f * sz
        strokePaint.color = 0xFF6E4C2E.toInt()
        strokePaint.strokeWidth = 0.9f * sz
        canvas.drawLine(handX - dir * 1.6f * sz, handY - 3.6f * sz, tipX, tipY, strokePaint)
        paint.color = 0xFFD9B25B.toInt()
        path.reset()
        path.moveTo(tipX - 1.2f * sz, tipY - 1.0f * sz)
        path.lineTo(tipX + 1.2f * sz, tipY - 1.0f * sz)
        path.lineTo(tipX + 2.4f * sz, tipY + 1.8f * sz)
        path.lineTo(tipX - 2.4f * sz, tipY + 1.8f * sz)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawGrainToss(canvas: Canvas, handX: Float, handY: Float, sz: Float, dir: Float, variant: Int) {
        paint.color = 0xFFF2CF72.toInt()
        for (k in 0..3) {
            val t = (elapsedSec * 2.2f + k * 0.25f + variant * 0.1f) % 1f
            val gx = handX + dir * (1.2f + t * 8.5f + k * 0.6f) * sz
            val gy = handY - sin(t * PI).toFloat() * 3.8f * sz + t * 7.8f * sz
            canvas.drawCircle(gx, gy, 0.72f * sz, paint)
        }
    }

    private fun drawHandheldLantern(canvas: Canvas, handX: Float, handY: Float, sz: Float, id: Int) {
        val lx = handX + 1.0f * sz
        val ly = handY + 3.0f * sz
        val pulse = 0.86f + 0.14f * sin(elapsedSec * 4.4f + id)
        val haloR = 17f * sz * pulse
        RenderCache.drawCircleGlow(canvas, lx, ly, haloR, RenderCache.warmGlow, (dynamicLampFactor * 150f).toInt().coerceIn(0, 165))
        strokePaint.color = 0xFF3E3124.toInt()
        strokePaint.strokeWidth = 0.75f * sz
        canvas.drawLine(handX, handY, lx, ly - 2.2f * sz, strokePaint)
        paint.color = 0xFF453629.toInt()
        canvas.drawRect(lx - 1.8f * sz, ly - 2.3f * sz, lx + 1.8f * sz, ly - 1.4f * sz, paint)
        canvas.drawRect(lx - 1.6f * sz, ly + 1.5f * sz, lx + 1.6f * sz, ly + 2.2f * sz, paint)
        paint.color = Color.argb(255, 255, 238, 168)
        canvas.drawRoundRect(lx - 1.5f * sz, ly - 1.5f * sz, lx + 1.5f * sz, ly + 1.6f * sz, 0.5f * sz, 0.5f * sz, paint)
    }

    private fun drawWovenBasket(canvas: Canvas, handX: Float, handY: Float, sz: Float) {
        val bx = handX + 0.8f * sz
        val by = handY + 2.2f * sz
        strokePaint.color = 0xFF6B4625.toInt()
        strokePaint.strokeWidth = 0.8f * sz
        canvas.drawArc(bx - 1.8f * sz, by - 2.6f * sz, bx + 1.8f * sz, by + 0.4f * sz, 180f, 180f, false, strokePaint)
        paint.color = 0xFFB8834F.toInt()
        oval.set(bx - 2.2f * sz, by - 1.2f * sz, bx + 2.2f * sz, by + 2.2f * sz)
        canvas.drawRoundRect(oval, 0.8f * sz, 0.8f * sz, paint)
        strokePaint.strokeWidth = 0.6f * sz
        canvas.drawRoundRect(oval, 0.8f * sz, 0.8f * sz, strokePaint)
    }

    private fun drawHolidayHandProp(
        canvas: Canvas,
        handX: Float,
        handY: Float,
        sz: Float,
        variant: Int,
        holiday: HolidayEvent
    ) {
        when (holiday) {
            HolidayEvent.NEW_YEAR, HolidayEvent.CHRISTMAS, HolidayEvent.VICTORY_DAY -> {
                if (variant % 2 == 0) {
                    val sx = handX + 1.5f * sz
                    val sy = handY - 3.8f * sz
                    strokePaint.color = 0xFFB8C0CC.toInt()
                    strokePaint.strokeWidth = 0.7f * sz
                    canvas.drawLine(handX, handY, sx, sy, strokePaint)
                    val twinkle = 0.65f + 0.35f * sin(elapsedSec * 22f + variant * 3.1f)
                    val haloR = 7.5f * sz * twinkle
                    RenderCache.drawCircleGlow(canvas, sx, sy, haloR, RenderCache.warmGlow, 175)
                    paint.color = Color.argb(255, 255, 250, 224)
                    canvas.drawCircle(sx, sy, 1.5f * sz * twinkle, paint)
                }
            }
            HolidayEvent.VALENTINES -> {
                if (variant % 2 == 0) {
                    val bx = handX + sin(elapsedSec * 2.4f + variant) * 1.6f * sz
                    val by = handY - 12.5f * sz
                    strokePaint.color = Color.argb(160, 255, 225, 235)
                    strokePaint.strokeWidth = 0.65f * sz
                    canvas.drawLine(handX, handY, bx, by + 2f * sz, strokePaint)
                    paint.color = if (variant % 4 == 0) 0xFFFF4D7E.toInt() else 0xFFFF8FAB.toInt()
                    canvas.drawCircle(bx - 1.5f * sz, by - 1.0f * sz, 2.0f * sz, paint)
                    canvas.drawCircle(bx + 1.5f * sz, by - 1.0f * sz, 2.0f * sz, paint)
                    path.reset()
                    path.moveTo(bx - 3.3f * sz, by - 0.3f * sz)
                    path.lineTo(bx + 3.3f * sz, by - 0.3f * sz)
                    path.lineTo(bx, by + 3.6f * sz)
                    path.close()
                    canvas.drawPath(path, paint)
                }
            }
            HolidayEvent.WOMENS_DAY -> {
                if (variant % 2 == 0) {
                    strokePaint.color = 0xFF4CA66B.toInt()
                    strokePaint.strokeWidth = 1.0f * sz
                    canvas.drawLine(handX, handY, handX + 1.2f * sz, handY - 4.0f * sz, strokePaint)
                    paint.color = if (variant % 4 == 0) 0xFFFFE066.toInt() else 0xFFFF9EC2.toInt()
                    canvas.drawCircle(handX + 0.5f * sz, handY - 4.5f * sz, 1.8f * sz, paint)
                    paint.color = 0xFFFFB5C8.toInt()
                    canvas.drawCircle(handX + 2.2f * sz, handY - 3.9f * sz, 1.5f * sz, paint)
                }
            }
            HolidayEvent.HALLOWEEN -> {
                if (variant % 2 == 1) {
                    val px = handX + 1.0f * sz
                    val py = handY + 2.5f * sz
                    RenderCache.drawCircleGlow(canvas, px, py, 8f * sz, RenderCache.emberGlow, 135)
                    paint.color = 0xFFFF8822.toInt()
                    canvas.drawCircle(px, py, 2.2f * sz, paint)
                }
            }
            HolidayEvent.FESTIVAL, HolidayEvent.NAVRUZ, HolidayEvent.EASTER,
            HolidayEvent.EID, HolidayEvent.DIWALI, HolidayEvent.SUMMER_SOLSTICE -> {
                if (variant % 3 != 2) {
                    val col = holiday.palette[variant % holiday.palette.size]
                    val bx = handX + sin(elapsedSec * 2.6f + variant * 1.3f) * 2.0f * sz
                    val by = handY - 12.5f * sz
                    strokePaint.color = Color.argb(150, 240, 240, 245)
                    strokePaint.strokeWidth = 0.65f * sz
                    canvas.drawLine(handX, handY, bx, by + 2.6f * sz, strokePaint)
                    paint.color = col
                    oval.set(bx - 2.6f * sz, by - 3.4f * sz, bx + 2.6f * sz, by + 3.0f * sz)
                    canvas.drawOval(oval, paint)
                    paint.color = Color.argb(120, 255, 255, 255)
                    canvas.drawCircle(bx - 0.9f * sz, by - 1.3f * sz, 0.8f * sz, paint)
                }
            }
            HolidayEvent.NONE -> Unit
        }
    }

    private fun darkenColor(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    private fun lightenColor(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )
}
