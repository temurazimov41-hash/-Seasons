package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.domain.EnvironmentState
import com.example.domain.Season
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class AgentState {
    IDLE, WALK, RUN, INTERACT, WORK, REST, REACT, SLEEP
}

enum class AgentRole {
    VILLAGER, SEATED_VILLAGER, CHILD, FISHERMAN, DOG, BIRD, SQUIRREL, CYCLIST, SWIMMER
}

class WorldAgent(
    val id: Int,
    val role: AgentRole,
    val variant: Int,
    var x: Float,
    var y: Float,
    var targetX: Float = x,
    var targetY: Float = y,
    var headingRad: Float = 0f,
    var state: AgentState = AgentState.IDLE,
    var stateTimer: Float = 1f,
    var animPhase: Float = 0f,
    var baseSpeed: Float = 0.035f,
    var nodeIdx: Int = 0,
    var prevNodeIdx: Int = -1,
    var altitude: Float = 0f,
    var actionProgress: Float = 0f,
    var carryItem: Boolean = false
)

data class SnowballProjectile(
    var active: Boolean = false,
    var startX: Float = 0f,
    var startY: Float = 0f,
    var endX: Float = 0f,
    var endY: Float = 0f,
    var progress: Float = 0f
)

data class Footprint(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var angle: Float = 0f,
    var age: Float = 0f,
    var isPaw: Boolean = false
)

/**
 * Finite State Machine driving a lively community of ~35 miniature 3/4 isometric figurines
 * matched to the exact camera elevation (~50°) and bench/door scale of the diorama.
 */
class CharacterSystem(private val rng: Random = Random(42)) {

    val agents: MutableList<WorldAgent> = mutableListOf()
    private val snowballs = Array(6) { SnowballProjectile() }
    private val footprints = Array(130) { Footprint() }
    private var footprintCursor = 0
    private var footprintSpawnAccum = 0f
    var snowmanGrowth: Float = 0.85f
    private var elapsedSec = 0f
    private var dynamicShadowOffsetX = 3.5f
    private var dynamicShadowAlpha = 88

    // Reusable drawing primitives (zero allocation in render loop)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val oval = RectF()

    init {
        // 8 strolling villagers spread evenly across the entire cobblestone path loop
        val villagerNodes = listOf(1, 3, 5, 8, 10, 11, 13, 16)
        villagerNodes.forEachIndexed { idx, node ->
            val p = WorldMap.pathNodes[node]
            val neighbors = WorldMap.pathEdges[node].orEmpty()
            val next = neighbors.firstOrNull() ?: node
            val target = WorldMap.pathNodes[next]
            agents += WorldAgent(
                id = idx,
                role = AgentRole.VILLAGER,
                variant = idx,
                x = p.x,
                y = p.y,
                targetX = target.x,
                targetY = target.y,
                state = if (idx % 3 == 1) AgentState.IDLE else AgentState.WALK,
                stateTimer = 0.8f + rng.nextFloat() * 3.5f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.025f + rng.nextFloat() * 0.011f,
                nodeIdx = next,
                prevNodeIdx = node,
                carryItem = idx % 3 == 0
            )
        }

        // 3 villagers seated nicely on the actual wooden benches!
        WorldMap.benches.forEachIndexed { idx, bench ->
            agents += WorldAgent(
                id = 100 + idx,
                role = AgentRole.SEATED_VILLAGER,
                variant = idx + 2,
                x = bench.x + (if (idx == 0) -0.008f else 0.006f),
                y = bench.y + 0.004f,
                headingRad = if (idx == 2) -2.2f else 0.8f,
                state = AgentState.REST,
                stateTimer = 999f,
                animPhase = idx * 1.4f
            )
        }

        // 6 lively children playing across the entire fenced playground clearing
        WorldMap.childPlaySpots.forEachIndexed { idx, spot ->
            agents += WorldAgent(
                id = 10 + idx,
                role = AgentRole.CHILD,
                variant = idx,
                x = spot.x,
                y = spot.y,
                targetX = spot.x,
                targetY = spot.y,
                state = when (idx % 3) {
                    0 -> AgentState.INTERACT
                    1 -> AgentState.RUN
                    else -> AgentState.WORK
                },
                stateTimer = 0.6f + rng.nextFloat() * 2.4f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.044f + rng.nextFloat() * 0.014f
            )
        }

        // 3 fishermen (ice holes in winter, pier tips & north shore in other seasons)
        WorldMap.iceFishingHoles.forEachIndexed { idx, spot ->
            agents += WorldAgent(
                id = 20 + idx,
                role = AgentRole.FISHERMAN,
                variant = idx,
                x = spot.x + 0.022f,
                y = spot.y - 0.008f,
                state = AgentState.WORK,
                stateTimer = 2.0f + rng.nextFloat() * 4.5f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.032f
            )
        }

        // 2 playful dogs bounding on cobblestone paths & playground gate
        listOf(6, 21).forEachIndexed { idx, node ->
            val p = WorldMap.pathNodes[node]
            agents += WorldAgent(
                id = 30 + idx,
                role = AgentRole.DOG,
                variant = idx,
                x = p.x,
                y = p.y,
                state = AgentState.RUN,
                stateTimer = 1.2f + rng.nextFloat() * 2.2f,
                baseSpeed = 0.056f + idx * 0.01f,
                nodeIdx = node
            )
        }

        // 2 cyclists riding on warm dry days
        listOf(2, 12).forEachIndexed { idx, node ->
            val p = WorldMap.pathNodes[node]
            agents += WorldAgent(
                id = 33 + idx,
                role = AgentRole.CYCLIST,
                variant = idx,
                x = p.x,
                y = p.y,
                state = AgentState.WALK,
                stateTimer = 1f,
                baseSpeed = 0.068f + idx * 0.008f,
                nodeIdx = node
            )
        }

        // 2 swimmers in the summer cove
        WorldMap.swimmerSpots.forEachIndexed { idx, s ->
            agents += WorldAgent(
                id = 35 + idx,
                role = AgentRole.SWIMMER,
                variant = idx,
                x = s.x,
                y = s.y,
                state = AgentState.INTERACT,
                stateTimer = 2f + rng.nextFloat() * 3f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.015f
            )
        }

        // 7 birds (soaring over rooftops & hopping on snow/grass)
        for (i in 0 until 7) {
            val perch = WorldMap.treePerches[(i * 2) % WorldMap.treePerches.size]
            agents += WorldAgent(
                id = 40 + i,
                role = AgentRole.BIRD,
                variant = i,
                x = perch.x,
                y = perch.y,
                state = if (i % 2 == 0) AgentState.IDLE else AgentState.RUN,
                stateTimer = 1.0f + rng.nextFloat() * 3.8f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.095f + rng.nextFloat() * 0.03f,
                altitude = if (i % 2 == 0) 0f else 0.7f
            )
        }

        // 3 squirrels near pine edges
        listOf(WorldMap.treePerches[3], WorldMap.treePerches[8], WorldMap.treePerches[10]).forEachIndexed { idx, p ->
            agents += WorldAgent(
                id = 50 + idx,
                role = AgentRole.SQUIRREL,
                variant = idx,
                x = p.x,
                y = p.y,
                state = AgentState.IDLE,
                stateTimer = 1.0f + rng.nextFloat() * 2.5f,
                baseSpeed = 0.055f
            )
        }
    }

    fun update(dt: Float, env: EnvironmentState) {
        val clampedDt = dt.coerceIn(0f, 0.1f)
        elapsedSec += clampedDt
        footprintSpawnAccum += clampedDt

        val season = env.primarySeason
        val isNight = env.nightFactor > 0.78f
        val rainNow = env.weather.condition.hasRain

        for (sb in snowballs) {
            if (!sb.active) continue
            sb.progress += clampedDt * 1.4f
            if (sb.progress >= 1f) sb.active = false
        }

        for (fp in footprints) {
            if (!fp.active) continue
            fp.age += clampedDt
            if (fp.age > 16f) fp.active = false
        }

        for (a in agents) {
            a.animPhase += clampedDt * (if (a.state == AgentState.RUN) 9.8f else 6.0f)
            a.stateTimer -= clampedDt

            when (a.role) {
                AgentRole.VILLAGER -> updateVillager(a, clampedDt, isNight, season, rainNow, env.weather.condition == com.example.domain.WeatherCondition.STORM)
                AgentRole.SEATED_VILLAGER -> a.state = if (isNight && a.variant % 2 == 0) AgentState.SLEEP else AgentState.REST
                AgentRole.CHILD -> updateChild(a, clampedDt, isNight, season)
                AgentRole.FISHERMAN -> updateFisherman(a, clampedDt, isNight, season)
                AgentRole.DOG -> updateDog(a, clampedDt, isNight, season)
                AgentRole.CYCLIST -> updateCyclist(a, clampedDt, season, rainNow, isNight)
                AgentRole.SWIMMER -> updateSwimmer(a, clampedDt, season, isNight)
                AgentRole.BIRD -> updateBird(a, clampedDt, season)
                AgentRole.SQUIRREL -> updateSquirrel(a, clampedDt, isNight)
            }
        }

        if (season == Season.WINTER) {
            snowmanGrowth = (snowmanGrowth + clampedDt * 0.004f).coerceIn(0.8f, 1.08f)
        }
    }

    private fun updateVillager(
        a: WorldAgent,
        dt: Float,
        isNight: Boolean,
        season: Season,
        rainNow: Boolean,
        stormNow: Boolean
    ) {
        if (isNight && a.variant % 3 == 0) {
            a.state = AgentState.SLEEP
            return
        }
        val speedScale = when {
            stormNow -> 1.55f
            rainNow -> 1.28f
            else -> 1f
        }
        when (a.state) {
            AgentState.SLEEP -> {
                if (!isNight) {
                    a.state = AgentState.WALK
                    pickNextPathNode(a)
                    a.stateTimer = 3f
                }
            }
            AgentState.IDLE, AgentState.REST, AgentState.WORK -> {
                if (a.stateTimer <= 0f) {
                    a.state = AgentState.WALK
                    pickNextPathNode(a)
                    a.stateTimer = 4f
                }
            }
            AgentState.WALK, AgentState.RUN, AgentState.INTERACT, AgentState.REACT -> {
                val arrived = moveToward(a, a.targetX, a.targetY, a.baseSpeed * speedScale, dt)
                if (season == Season.WINTER && footprintSpawnAccum > 0.25f) {
                    spawnFootprint(a.x, a.y, a.headingRad, isPaw = false)
                }
                if (arrived) {
                    if (rng.nextFloat() < 0.30f && !rainNow) {
                        a.state = AgentState.IDLE
                        a.stateTimer = 1.6f + rng.nextFloat() * 3.8f
                    } else {
                        pickNextPathNode(a)
                    }
                }
            }
        }
    }

    private fun updateChild(a: WorldAgent, dt: Float, isNight: Boolean, season: Season) {
        if (isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.INTERACT
            a.stateTimer = 1.5f
        }
        val spot = WorldMap.childPlaySpots[a.variant % WorldMap.childPlaySpots.size]
        if (a.stateTimer <= 0f) {
            val roll = rng.nextFloat()
            when {
                roll < 0.38f -> {
                    a.state = AgentState.RUN
                    a.targetX = (spot.x + (rng.nextFloat() - 0.5f) * 0.14f).coerceIn(0.54f, 0.85f)
                    a.targetY = (spot.y + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0.73f, 0.90f)
                    a.stateTimer = 1.8f + rng.nextFloat() * 2.2f
                }
                roll < 0.78f -> {
                    a.state = AgentState.INTERACT
                    a.stateTimer = 1.8f + rng.nextFloat() * 2.4f
                    if (season == Season.WINTER) {
                        val other = agents.firstOrNull {
                            it.role == AgentRole.CHILD && it.id != a.id && it.state != AgentState.SLEEP
                        }
                        if (other != null) {
                            launchSnowball(a.x, a.y - 0.014f, other.x, other.y - 0.012f)
                            a.headingRad = atan2(other.y - a.y, other.x - a.x)
                        }
                    }
                }
                else -> {
                    a.state = AgentState.WORK
                    a.targetX = WorldMap.snowmanSpot.x + (rng.nextFloat() - 0.5f) * 0.06f
                    a.targetY = WorldMap.snowmanSpot.y + (rng.nextFloat() - 0.5f) * 0.04f
                    a.stateTimer = 2.6f + rng.nextFloat() * 2.8f
                }
            }
        }
        if (a.state == AgentState.RUN || a.state == AgentState.WORK) {
            moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)
        }
    }

    private fun updateFisherman(a: WorldAgent, dt: Float, isNight: Boolean, season: Season) {
        val anchor = if (season == Season.WINTER) {
            WorldMap.iceFishingHoles[a.variant % WorldMap.iceFishingHoles.size]
        } else {
            WorldMap.pierFishingSpots[a.variant % WorldMap.pierFishingSpots.size]
        }
        moveToward(a, anchor.x + 0.022f, anchor.y - 0.008f, 0.036f, dt)
        a.headingRad = atan2(anchor.y - a.y, anchor.x - a.x)

        if (isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.WORK
            a.stateTimer = 3.5f
        }
        if (a.stateTimer <= 0f) {
            if (a.state == AgentState.WORK) {
                a.state = AgentState.REACT
                a.actionProgress = 0f
                a.stateTimer = 2.5f
            } else {
                a.state = AgentState.WORK
                a.stateTimer = 4.5f + rng.nextFloat() * 6.5f
            }
        }
        if (a.state == AgentState.REACT) {
            a.actionProgress = (a.actionProgress + dt * 0.45f).coerceIn(0f, 1f)
        }
    }

    private fun updateDog(a: WorldAgent, dt: Float, isNight: Boolean, season: Season) {
        if (isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.RUN
            pickNextPathNode(a)
        }
        if (a.state == AgentState.IDLE) {
            if (a.stateTimer <= 0f) {
                a.state = AgentState.RUN
                pickNextPathNode(a)
            }
            return
        }
        val arrived = moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)
        if (season == Season.WINTER && footprintSpawnAccum > 0.22f) {
            spawnFootprint(a.x, a.y, a.headingRad, isPaw = true)
            footprintSpawnAccum = 0f
        }
        if (arrived) {
            if (rng.nextFloat() < 0.25f) {
                a.state = AgentState.IDLE
                a.stateTimer = 1.2f + rng.nextFloat() * 2.2f
            } else {
                pickNextPathNode(a)
            }
        }
    }

    private fun updateCyclist(
        a: WorldAgent,
        dt: Float,
        season: Season,
        rainNow: Boolean,
        isNight: Boolean
    ) {
        if ((season != Season.SUMMER && season != Season.SPRING && season != Season.AUTUMN) || rainNow || isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.WALK
            pickNextPathNode(a)
        }
        if (moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)) {
            pickNextPathNode(a)
        }
    }

    private fun updateSwimmer(a: WorldAgent, dt: Float, season: Season, isNight: Boolean) {
        if (season != Season.SUMMER || isNight) {
            a.state = AgentState.SLEEP
            return
        }
        val base = WorldMap.swimmerSpots[a.variant % WorldMap.swimmerSpots.size]
        a.state = AgentState.INTERACT
        a.x = base.x + sin(elapsedSec * 0.65f + a.variant * 2.1f) * 0.028f
        a.y = base.y + cos(elapsedSec * 0.48f + a.variant * 1.4f) * 0.018f
        a.headingRad = atan2(
            cos(elapsedSec * 0.48f + a.variant * 1.4f) * 0.018f,
            cos(elapsedSec * 0.65f + a.variant * 2.1f) * 0.028f
        )
    }

    private fun updateBird(a: WorldAgent, dt: Float, season: Season) {
        if (a.state == AgentState.WALK || a.state == AgentState.RUN) {
            val arrived = moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)
            val dx = a.targetX - a.x
            val dy = a.targetY - a.y
            val dist = sqrt(dx * dx + dy * dy)
            a.altitude = (dist * 5.2f).coerceIn(0f, 1f)
            if (arrived) {
                a.altitude = 0f
                a.state = AgentState.IDLE
                a.stateTimer = 1.6f + rng.nextFloat() * 4.5f
                a.carryItem = season == Season.SPRING && rng.nextFloat() < 0.55f
            }
        } else {
            a.altitude = (a.altitude - dt * 2f).coerceAtLeast(0f)
            if (a.stateTimer <= 0f) {
                val next = WorldMap.treePerches[rng.nextInt(WorldMap.treePerches.size)]
                a.targetX = (next.x + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.06f, 0.94f)
                a.targetY = (next.y + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.14f, 0.92f)
                a.state = AgentState.RUN
                a.stateTimer = 4f
            }
        }
    }

    private fun updateSquirrel(a: WorldAgent, dt: Float, isNight: Boolean) {
        if (isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.IDLE
            a.stateTimer = 2f
        }
        if (a.state == AgentState.RUN) {
            if (moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)) {
                a.state = AgentState.IDLE
                a.stateTimer = 1.8f + rng.nextFloat() * 3.2f
            }
        } else if (a.stateTimer <= 0f) {
            val base = WorldMap.treePerches[when (a.variant) {
                0 -> 3
                1 -> 8
                else -> 10
            }]
            a.targetX = (base.x + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0.06f, 0.92f)
            a.targetY = (base.y + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.22f, 0.92f)
            a.state = AgentState.RUN
        }
    }

    private fun pickNextPathNode(a: WorldAgent) {
        val neighbors = WorldMap.pathEdges[a.nodeIdx] ?: return
        val candidates = if (neighbors.size > 1) {
            neighbors.filter { it != a.prevNodeIdx }
        } else neighbors
        val nextIdx = candidates[rng.nextInt(candidates.size)]
        a.prevNodeIdx = a.nodeIdx
        a.nodeIdx = nextIdx
        val target = WorldMap.pathNodes[nextIdx]
        a.targetX = target.x + (rng.nextFloat() - 0.5f) * 0.010f
        a.targetY = target.y + (rng.nextFloat() - 0.5f) * 0.008f
    }

    private fun moveToward(a: WorldAgent, tx: Float, ty: Float, speed: Float, dt: Float): Boolean {
        val dx = tx - a.x
        val dy = ty - a.y
        val dist = sqrt(dx * dx + dy * dy)
        if (dist < 0.004f) {
            a.x = tx
            a.y = ty
            return true
        }
        val step = (speed * dt).coerceAtMost(dist)
        a.x += (dx / dist) * step
        a.y += (dy / dist) * step
        a.headingRad = atan2(dy, dx)
        return false
    }

    private fun launchSnowball(sx: Float, sy: Float, ex: Float, ey: Float) {
        val slot = snowballs.firstOrNull { !it.active } ?: return
        slot.active = true
        slot.startX = sx
        slot.startY = sy
        slot.endX = ex
        slot.endY = ey
        slot.progress = 0f
    }

    private fun spawnFootprint(x: Float, y: Float, angle: Float, isPaw: Boolean) {
        val fp = footprints[footprintCursor]
        footprintCursor = (footprintCursor + 1) % footprints.size
        fp.active = true
        fp.x = x
        fp.y = y
        fp.angle = angle
        fp.age = 0f
        fp.isPaw = isPaw
    }

    fun countActiveCharacters(): Int = agents.count { it.state != AgentState.SLEEP }

    fun draw(
        canvas: Canvas,
        env: EnvironmentState,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float,
        showShadows: Boolean
    ) {
        val season = env.primarySeason
        val winterWeight = env.seasonWeight(Season.WINTER)
        val springWeight = env.seasonWeight(Season.SPRING)
        val autumnWeight = env.seasonWeight(Season.AUTUMN)
        val summerWeight = env.seasonWeight(Season.SUMMER)

        // Dynamic solar cast shadow vector reacting to time of day & overcast
        val dayProgress = ((env.timeOfDayHour - env.weather.sunriseHour) /
            (env.weather.sunsetHour - env.weather.sunriseHour).coerceAtLeast(4f)).coerceIn(0f, 1f)
        dynamicShadowOffsetX = ((dayProgress - 0.5f) * 14f).coerceIn(-8f, 8f)
        val cloudSoft = (1f - env.weather.cloudCoverPercent / 145f).coerceIn(0.32f, 1f)
        dynamicShadowAlpha = ((1f - env.nightFactor * 0.62f) * cloudSoft * 98f).toInt().coerceIn(24, 102)

        // 1. Snow footprints on paths
        if (winterWeight > 0.25f) {
            for (fp in footprints) {
                if (!fp.active) continue
                val alpha = ((1f - fp.age / 16f) * 95f * winterWeight).toInt().coerceIn(0, 115)
                if (alpha <= 4) continue
                paint.color = Color.argb(alpha, 95, 118, 146)
                val r = (if (fp.isPaw) 1.5f else 2.0f) * unitScale
                canvas.drawOval(mapX(fp.x) - r, mapY(fp.y) - r * 0.6f, mapX(fp.x) + r, mapY(fp.y) + r * 0.6f, paint)
            }
        }

        // 2. Seasonal ground props
        if (winterWeight > 0.15f) {
            drawSnowman(canvas, mapX(WorldMap.snowmanSpot.x), mapY(WorldMap.snowmanSpot.y), unitScale, winterWeight, showShadows)
        }
        if (autumnWeight > 0.15f) {
            for (pile in WorldMap.autumnLeafPiles) {
                drawLeafPile(canvas, mapX(pile.x), mapY(pile.y), unitScale, autumnWeight)
            }
        }
        if (springWeight > 0.2f) {
            drawPaperBoats(canvas, mapX, mapY, unitScale, springWeight)
        }
        if (summerWeight > 0.25f) {
            drawPicnicBlanket(canvas, mapX(WorldMap.summerPicnicSpot.x), mapY(WorldMap.summerPicnicSpot.y), unitScale, summerWeight)
        }

        // 3. Y-sorted upright 3/4 isometric figurines
        val groundAgents = agents.filter { it.role != AgentRole.BIRD || it.altitude < 0.1f }
            .sortedBy { it.y }

        for (a in groundAgents) {
            if (a.state == AgentState.SLEEP) continue
            val sx = mapX(a.x)
            val sy = mapY(a.y)
            when (a.role) {
                AgentRole.VILLAGER -> drawIsometricPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = env.weather.condition.hasRain && env.settings.enableRain,
                    showShadows = showShadows,
                    scaleFactor = 1.0f,
                    isSeated = false,
                    isChild = false
                )
                AgentRole.SEATED_VILLAGER -> drawIsometricPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = env.weather.condition.hasRain && env.settings.enableRain,
                    showShadows = showShadows,
                    scaleFactor = 0.96f,
                    isSeated = true,
                    isChild = false
                )
                AgentRole.CHILD -> drawIsometricPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = false,
                    showShadows = showShadows,
                    scaleFactor = 0.78f,
                    isSeated = false,
                    isChild = true
                )
                AgentRole.FISHERMAN -> drawFisherman(canvas, sx, sy, a, unitScale, season, showShadows)
                AgentRole.DOG -> drawDog(canvas, sx, sy, a, unitScale, showShadows)
                AgentRole.CYCLIST -> drawCyclist(canvas, sx, sy, a, unitScale, showShadows)
                AgentRole.SWIMMER -> drawSwimmer(canvas, sx, sy, a, unitScale)
                AgentRole.SQUIRREL -> drawSquirrel(canvas, sx, sy, a, unitScale, showShadows)
                AgentRole.BIRD -> drawBird(canvas, sx, sy, a, unitScale, showShadows)
            }
        }

        // 4. Flying snowballs in Winter
        if (winterWeight > 0.2f) {
            for (sb in snowballs) {
                if (!sb.active) continue
                val t = sb.progress
                val x = mapX(sb.startX + (sb.endX - sb.startX) * t)
                val arc = sin(t * PI).toFloat() * 24f * unitScale
                val y = mapY(sb.startY + (sb.endY - sb.startY) * t) - arc
                if (showShadows) {
                    paint.color = Color.argb(70, 26, 44, 68)
                    canvas.drawCircle(x + 2f * unitScale, y + arc + 3f * unitScale, 2.2f * unitScale, paint)
                }
                paint.color = Color.argb(250, 250, 253, 255)
                canvas.drawCircle(x, y, 2.8f * unitScale, paint)
                outlinePaint.color = Color.argb(120, 120, 148, 178)
                outlinePaint.strokeWidth = 0.7f * unitScale
                canvas.drawCircle(x, y, 2.8f * unitScale, outlinePaint)
            }
        }

        // 5. Airborne birds rendered on top of rooftops & trees
        for (a in agents) {
            if (a.role == AgentRole.BIRD && a.altitude >= 0.1f) {
                drawBird(canvas, mapX(a.x), mapY(a.y), a, unitScale, showShadows)
            }
        }
    }

    /**
     * Upright 3/4 isometric miniature figurine anchored at ground contact (fx, fy),
     * matching the ~50° camera tilt of the diorama cottages, doors, and wooden benches.
     */
    private fun drawIsometricPerson(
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
    ) {
        val sz = unitScale * scaleFactor * 1.15f
        val facingRight = cos(a.headingRad) >= -0.1f
        val facingAway = sin(a.headingRad) < -0.55f
        val moving = !isSeated && (a.state == AgentState.WALK || a.state == AgentState.RUN)
        val stride = if (moving) sin(a.animPhase) * 2.8f * sz else 0f
        val bob = if (moving) -kotlin.math.abs(sin(a.animPhase)) * 1.4f * sz else 0f

        val coatPalette = when (season) {
            Season.WINTER -> intArrayOf(
                0xFFB83A35.toInt(), 0xFF2F5E87.toInt(), 0xFF3E6B4F.toInt(),
                0xFFD98E32.toInt(), 0xFF724872.toInt(), 0xFF47697D.toInt()
            )
            Season.SPRING -> intArrayOf(
                0xFFE09E48.toInt(), 0xFF4C969A.toInt(), 0xFFD4647B.toInt(),
                0xFF6B9E6E.toInt(), 0xFF5376AD.toInt(), 0xFFAE795B.toInt()
            )
            Season.SUMMER -> intArrayOf(
                0xFFF0C64D.toInt(), 0xFF3FA8A0.toInt(), 0xFFE86F50.toInt(),
                0xFF65A8DE.toInt(), 0xFFD8E4EB.toInt(), 0xFF83B872.toInt()
            )
            Season.AUTUMN -> intArrayOf(
                0xFFC4562B.toInt(), 0xFF9C3530.toInt(), 0xFFB8842E.toInt(),
                0xFF435D4B.toInt(), 0xFF6B4F3E.toInt(), 0xFF7E4A62.toInt()
            )
        }
        val coatColor = coatPalette[(a.variant + (if (isChild) 3 else 0)) % coatPalette.size]
        val pantsColor = if (season == Season.SUMMER && a.variant % 2 == 0) 0xFF4A6275.toInt() else 0xFF2B3540.toInt()
        val scarfPalette = intArrayOf(0xFFF2D69B.toInt(), 0xFFE05A47.toInt(), 0xFF9EC5E6.toInt(), 0xFFD9E6C3.toInt())
        val scarfColor = scarfPalette[a.variant % scarfPalette.size]
        val hatPalette = intArrayOf(0xFFD64B41.toInt(), 0xFF335B7D.toInt(), 0xFFE3A842.toInt(), 0xFF3F4B56.toInt(), 0xFF527D60.toInt())
        val hatColor = hatPalette[(a.variant + (if (isChild) 1 else 0)) % hatPalette.size]
        val skinColor = if (a.variant % 3 == 0) 0xFFEEC5A4.toInt() else 0xFFF3CFB2.toInt()
        val darkEdge = Color.argb(135, 18, 22, 28)

        // 1. Directional cast shadow shifting smoothly with real solar position
        if (showShadows) {
            paint.color = Color.argb(dynamicShadowAlpha, 16, 26, 40)
            val sLeft = fx - 4.4f * sz + dynamicShadowOffsetX.coerceAtMost(0f) * sz
            val sRight = fx + 4.4f * sz + dynamicShadowOffsetX.coerceAtLeast(0f) * sz
            oval.set(
                sLeft,
                fy - 1.9f * sz,
                sRight,
                fy + 3.2f * sz
            )
            canvas.drawOval(oval, paint)
        }

        val hipY = fy - (if (isSeated) 3.8f else 6.8f) * sz + bob
        val shoulderY = hipY - 7.8f * sz
        val headY = shoulderY - 3.6f * sz

        // 2. Legs & dark miniature boots
        outlinePaint.color = pantsColor
        outlinePaint.strokeWidth = 2.4f * sz
        if (isSeated) {
            val legDir = if (facingRight) 1f else -1f
            canvas.drawLine(fx - 1.4f * sz, hipY, fx + legDir * 2.6f * sz, fy - 1.0f * sz, outlinePaint)
            canvas.drawLine(fx + 1.4f * sz, hipY, fx + legDir * 4.2f * sz, fy - 0.8f * sz, outlinePaint)
            paint.color = 0xFF1F242B.toInt()
            canvas.drawCircle(fx + legDir * 2.8f * sz, fy - 0.8f * sz, 1.3f * sz, paint)
            canvas.drawCircle(fx + legDir * 4.4f * sz, fy - 0.6f * sz, 1.3f * sz, paint)
        } else {
            canvas.drawLine(fx - 1.7f * sz, hipY, fx - 1.8f * sz + stride, fy - 0.8f * sz, outlinePaint)
            canvas.drawLine(fx + 1.7f * sz, hipY, fx + 1.8f * sz - stride, fy - 0.8f * sz, outlinePaint)
            paint.color = 0xFF1E2228.toInt()
            canvas.drawCircle(fx - 1.8f * sz + stride, fy - 0.6f * sz, 1.3f * sz, paint)
            canvas.drawCircle(fx + 1.8f * sz - stride, fy - 0.6f * sz, 1.3f * sz, paint)
        }

        // 3. Back arm
        val armSwing = if (moving) sin(a.animPhase + PI.toFloat()) * 2.5f * sz else 0f
        outlinePaint.color = darkenColor(coatColor, 0.82f)
        outlinePaint.strokeWidth = 2.2f * sz
        canvas.drawLine(fx - 3.6f * sz, shoulderY + 0.8f * sz, fx - 4.6f * sz - armSwing * 0.6f, hipY + 0.2f * sz, outlinePaint)

        // 4. Tapered coat / torso with subtle 3D shading + crisp dark outline
        path.reset()
        path.moveTo(fx - 3.8f * sz, shoulderY)
        path.lineTo(fx + 3.8f * sz, shoulderY)
        path.lineTo(fx + 4.7f * sz, hipY + 1.2f * sz)
        path.lineTo(fx - 4.7f * sz, hipY + 1.2f * sz)
        path.close()
        paint.color = coatColor
        canvas.drawPath(path, paint)

        // Right-side torso shadow plane for figurine depth
        path.reset()
        path.moveTo(fx + 0.4f * sz, shoulderY)
        path.lineTo(fx + 3.8f * sz, shoulderY)
        path.lineTo(fx + 4.7f * sz, hipY + 1.2f * sz)
        path.lineTo(fx + 0.8f * sz, hipY + 1.2f * sz)
        path.close()
        paint.color = Color.argb(46, 12, 18, 28)
        canvas.drawPath(path, paint)

        // Subtle outline so figure pops cleanly against snow and stone
        path.reset()
        path.moveTo(fx - 3.8f * sz, shoulderY)
        path.lineTo(fx + 3.8f * sz, shoulderY)
        path.lineTo(fx + 4.7f * sz, hipY + 1.2f * sz)
        path.lineTo(fx - 4.7f * sz, hipY + 1.2f * sz)
        path.close()
        outlinePaint.color = darkEdge
        outlinePaint.strokeWidth = 0.8f * sz
        canvas.drawPath(path, outlinePaint)

        // 5. Front arm + tiny mitten/basket
        outlinePaint.color = coatColor
        outlinePaint.strokeWidth = 2.2f * sz
        val handX = fx + 4.6f * sz + armSwing * 0.6f
        val handY = hipY + 0.3f * sz
        canvas.drawLine(fx + 3.6f * sz, shoulderY + 0.8f * sz, handX, handY, outlinePaint)
        paint.color = if (season == Season.WINTER) scarfColor else skinColor
        canvas.drawCircle(handX, handY, 1.15f * sz, paint)

        // Carry woven basket for selected villagers
        if (a.carryItem && !isChild && !isSeated && !hasUmbrella) {
            paint.color = 0xFFB07D4B.toInt()
            canvas.drawCircle(handX + 0.8f * sz, handY + 1.8f * sz, 2.0f * sz, paint)
            outlinePaint.color = 0xFF6B4625.toInt()
            outlinePaint.strokeWidth = 0.7f * sz
            canvas.drawCircle(handX + 0.8f * sz, handY + 1.8f * sz, 2.0f * sz, outlinePaint)
        }

        // 6. Cozy scarf (Winter / Autumn / Spring)
        if (season != Season.SUMMER) {
            paint.color = scarfColor
            oval.set(fx - 3.3f * sz, shoulderY - 1.2f * sz, fx + 3.3f * sz, shoulderY + 1.4f * sz)
            canvas.drawOval(oval, paint)
            val scarfDir = if (facingRight) -1f else 1f
            canvas.drawRoundRect(
                fx + scarfDir * 0.8f * sz - 1.1f * sz,
                shoulderY + 0.4f * sz,
                fx + scarfDir * 0.8f * sz + 1.1f * sz,
                shoulderY + 4.2f * sz,
                0.8f * sz, 0.8f * sz,
                paint
            )
        }

        // 7. Head + subtle face / hair
        paint.color = if (facingAway) 0xFF473326.toInt() else skinColor
        canvas.drawCircle(fx, headY, 3.25f * sz, paint)
        outlinePaint.color = darkEdge
        outlinePaint.strokeWidth = 0.7f * sz
        canvas.drawCircle(fx, headY, 3.25f * sz, outlinePaint)

        // Tiny eyes when visible from front/side
        if (!facingAway) {
            val lookX = if (facingRight) 0.9f * sz else -0.9f * sz
            paint.color = 0xFF28201B.toInt()
            canvas.drawCircle(fx + lookX - 0.8f * sz, headY + 0.2f * sz, 0.48f * sz, paint)
            canvas.drawCircle(fx + lookX + 0.8f * sz, headY + 0.2f * sz, 0.48f * sz, paint)
        }

        // 8. Seasonal headwear (winter beanie with pom-pom, summer hat, autumn cap)
        when (season) {
            Season.WINTER -> {
                paint.color = hatColor
                oval.set(fx - 3.5f * sz, headY - 3.8f * sz, fx + 3.5f * sz, headY - 0.2f * sz)
                canvas.drawOval(oval, paint)
                paint.color = Color.rgb(248, 250, 252)
                canvas.drawCircle(fx, headY - 4.1f * sz, 1.35f * sz, paint)
            }
            Season.SUMMER -> {
                if (a.variant % 2 == 0) {
                    paint.color = 0xFFE6C882.toInt() // straw sun hat
                    oval.set(fx - 4.8f * sz, headY - 2.6f * sz, fx + 4.8f * sz, headY - 0.7f * sz)
                    canvas.drawOval(oval, paint)
                    paint.color = 0xFFD9B262.toInt()
                    oval.set(fx - 2.9f * sz, headY - 3.8f * sz, fx + 2.9f * sz, headY - 1.2f * sz)
                    canvas.drawOval(oval, paint)
                } else {
                    paint.color = if (a.variant % 3 == 0) 0xFF6B4226.toInt() else 0xFF2D2622.toInt()
                    oval.set(fx - 3.3f * sz, headY - 3.6f * sz, fx + 3.3f * sz, headY - 0.5f * sz)
                    canvas.drawOval(oval, paint)
                }
            }
            Season.AUTUMN, Season.SPRING -> {
                paint.color = hatColor
                oval.set(fx - 3.4f * sz, headY - 3.7f * sz, fx + 3.4f * sz, headY - 0.7f * sz)
                canvas.drawOval(oval, paint)
            }
        }

        // 9. Open domed umbrella during rain
        if (hasUmbrella) {
            val umbColors = intArrayOf(0xFFE05242.toInt(), 0xFF3976AE.toInt(), 0xFFE5AE3E.toInt(), 0xFF4A9475.toInt())
            val umbY = headY - 4.8f * sz
            outlinePaint.color = 0xFF2C2F33.toInt()
            outlinePaint.strokeWidth = 0.9f * sz
            canvas.drawLine(handX, handY, fx, umbY, outlinePaint)

            paint.color = umbColors[a.variant % umbColors.size]
            oval.set(fx - 9.8f * sz, umbY - 5.2f * sz, fx + 9.8f * sz, umbY + 3.6f * sz)
            canvas.drawArc(oval, 180f, 180f, true, paint)
            outlinePaint.color = Color.argb(140, 24, 30, 38)
            outlinePaint.strokeWidth = 0.8f * sz
            canvas.drawArc(oval, 180f, 180f, true, outlinePaint)
            paint.color = Color.rgb(245, 247, 250)
            canvas.drawCircle(fx, umbY - 5.4f * sz, 1.0f * sz, paint)
        }
    }

    private fun drawFisherman(
        canvas: Canvas,
        fx: Float,
        fy: Float,
        a: WorldAgent,
        unitScale: Float,
        season: Season,
        showShadows: Boolean
    ) {
        val sz = unitScale * 1.15f
        val holeX = fx - 16f * sz
        val holeY = fy + 4f * sz

        if (season == Season.WINTER) {
            // Ice fishing hole
            paint.color = Color.argb(210, 20, 52, 78)
            oval.set(holeX - 6.0f * sz, holeY - 3.6f * sz, holeX + 6.0f * sz, holeY + 3.6f * sz)
            canvas.drawOval(oval, paint)
            outlinePaint.color = Color.argb(215, 218, 238, 252)
            outlinePaint.strokeWidth = 1.2f * sz
            canvas.drawOval(oval, outlinePaint)
            // Tiny wooden stool
            paint.color = 0xFF6B4D33.toInt()
            canvas.drawRect(fx - 3.5f * sz, fy - 4.0f * sz, fx + 3.5f * sz, fy - 0.8f * sz, paint)
        }

        // Catch bucket
        paint.color = 0xFF475C6E.toInt()
        canvas.drawRoundRect(fx + 5.5f * sz, fy - 5.5f * sz, fx + 10.5f * sz, fy + 0.5f * sz, 1.2f * sz, 1.2f * sz, paint)

        // Seated fisherman figurine
        drawIsometricPerson(
            canvas, fx, fy, a, unitScale, season,
            hasUmbrella = false, showShadows = showShadows,
            scaleFactor = 1.0f, isSeated = (season == Season.WINTER), isChild = false
        )

        // Angled fishing rod with flexing bite animation
        val biteLift = if (a.state == AgentState.REACT) sin(a.actionProgress * PI).toFloat() * 10f * sz else 0f
        val rodStartX = fx - 3.2f * sz
        val rodStartY = fy - 11.2f * sz
        val rodTipX = holeX + 1.5f * sz
        val rodTipY = fy - 15.5f * sz - biteLift

        outlinePaint.color = 0xFF3E2A1A.toInt()
        outlinePaint.strokeWidth = 1.5f * sz
        canvas.drawLine(rodStartX, rodStartY, rodTipX, rodTipY, outlinePaint)

        // Fishing line down to water/hole
        outlinePaint.color = Color.argb(185, 232, 244, 252)
        outlinePaint.strokeWidth = 0.8f * sz
        val bobberY = holeY - biteLift * 0.4f
        canvas.drawLine(rodTipX, rodTipY, holeX, bobberY, outlinePaint)

        // Red-white bobber or caught silver fish!
        if (a.state == AgentState.REACT && a.actionProgress in 0.18f..0.92f) {
            paint.color = Color.rgb(214, 236, 250)
            oval.set(holeX - 3.5f * sz, bobberY - 2.0f * sz, holeX + 3.5f * sz, bobberY + 2.0f * sz)
            canvas.drawOval(oval, paint)
        } else {
            paint.color = 0xFFE64C3C.toInt()
            canvas.drawCircle(holeX, bobberY, 1.4f * sz, paint)
        }
    }

    private fun drawDog(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float, showShadows: Boolean) {
        val sz = unitScale * 1.15f
        val dir = if (cos(a.headingRad) >= 0f) 1f else -1f
        val legSwing = if (a.state == AgentState.RUN) sin(elapsedSec * 15f + a.variant) * 2.2f * sz else 0f

        if (showShadows) {
            paint.color = Color.argb(78, 14, 24, 38)
            oval.set(fx - 5.2f * sz, fy - 1.6f * sz, fx + 6.8f * sz, fy + 2.4f * sz)
            canvas.drawOval(oval, paint)
        }
        // Legs
        outlinePaint.color = 0xFF8C5D32.toInt()
        outlinePaint.strokeWidth = 1.6f * sz
        canvas.drawLine(fx - 3.2f * sz, fy - 3.2f * sz, fx - 3.4f * sz + legSwing, fy - 0.5f * sz, outlinePaint)
        canvas.drawLine(fx + 3.2f * sz, fy - 3.2f * sz, fx + 3.4f * sz - legSwing, fy - 0.5f * sz, outlinePaint)

        // Wagging tail
        val wag = sin(elapsedSec * 16f + a.variant * 2f) * 2.6f * sz
        outlinePaint.color = 0xFFC89154.toInt()
        outlinePaint.strokeWidth = 1.6f * sz
        canvas.drawLine(fx - dir * 4.8f * sz, fy - 4.5f * sz, fx - dir * 7.8f * sz, fy - 7.0f * sz + wag * 0.4f, outlinePaint)

        // Upright miniature dog torso
        paint.color = if (a.variant == 0) 0xFFD09858.toInt() else 0xFF7D5A3E.toInt()
        oval.set(fx - 5.2f * sz, fy - 6.8f * sz, fx + 5.2f * sz, fy - 2.2f * sz)
        canvas.drawOval(oval, paint)

        // Head + floppy ear
        canvas.drawCircle(fx + dir * 4.6f * sz, fy - 6.8f * sz, 2.7f * sz, paint)
        paint.color = if (a.variant == 0) 0xFF9C6937.toInt() else 0xFF4D3624.toInt()
        canvas.drawCircle(fx + dir * 3.4f * sz, fy - 6.2f * sz, 1.4f * sz, paint)
    }

    private fun drawCyclist(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float, showShadows: Boolean) {
        val sz = unitScale * 1.15f
        val dir = if (cos(a.headingRad) >= 0f) 1f else -1f

        if (showShadows) {
            paint.color = Color.argb(78, 14, 24, 38)
            oval.set(fx - 9f * sz, fy - 2f * sz, fx + 12f * sz, fy + 3f * sz)
            canvas.drawOval(oval, paint)
        }
        // Two bicycle wheels
        outlinePaint.color = 0xFF222A32.toInt()
        outlinePaint.strokeWidth = 1.5f * sz
        canvas.drawCircle(fx - 5.8f * sz, fy - 3.6f * sz, 3.6f * sz, outlinePaint)
        canvas.drawCircle(fx + 5.8f * sz, fy - 3.6f * sz, 3.6f * sz, outlinePaint)
        // Frame
        outlinePaint.color = 0xFFD9534F.toInt()
        outlinePaint.strokeWidth = 1.4f * sz
        canvas.drawLine(fx - 5.8f * sz, fy - 3.6f * sz, fx, fy - 7.8f * sz, outlinePaint)
        canvas.drawLine(fx, fy - 7.8f * sz, fx + 5.8f * sz, fy - 3.6f * sz, outlinePaint)
        canvas.drawLine(fx - 5.8f * sz, fy - 3.6f * sz, fx + 3.2f * sz, fy - 7.6f * sz, outlinePaint)

        // Upright rider
        drawIsometricPerson(
            canvas, fx - dir * 0.5f * sz, fy - 4.0f * sz, a, unitScale,
            season = Season.SUMMER, hasUmbrella = false, showShadows = false,
            scaleFactor = 0.85f, isSeated = true, isChild = false
        )
    }

    private fun drawSwimmer(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float) {
        val sz = unitScale * 1.1f
        val ringR = (5f + (elapsedSec * 7.5f + a.variant * 4f) % 12f) * sz
        val ringAlpha = ((1f - (ringR / (17f * sz))) * 165f).toInt().coerceIn(0, 165)
        outlinePaint.color = Color.argb(ringAlpha, 232, 248, 255)
        outlinePaint.strokeWidth = 1.2f * sz
        canvas.drawOval(fx - ringR, fy - ringR * 0.58f, fx + ringR, fy + ringR * 0.58f, outlinePaint)
        paint.color = if (a.variant == 0) 0xFFEC7063.toInt() else 0xFFF5B041.toInt()
        canvas.drawCircle(fx, fy - 1.2f * sz, 3.2f * sz, paint)
    }

    private fun drawSquirrel(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float, showShadows: Boolean) {
        val sz = unitScale * 1.1f
        val dir = if (cos(a.headingRad) >= 0f) 1f else -1f
        if (showShadows) {
            paint.color = Color.argb(60, 14, 24, 38)
            canvas.drawCircle(fx + 1.5f * sz, fy + 1.0f * sz, 2.4f * sz, paint)
        }
        paint.color = 0xFFA65726.toInt()
        // Fluffy curled tail
        oval.set(fx - dir * 4.5f * sz - 1.8f * sz, fy - 7.5f * sz, fx - dir * 2.5f * sz + 1.8f * sz, fy - 1.8f * sz)
        canvas.drawOval(oval, paint)
        // Body + head
        canvas.drawCircle(fx, fy - 2.6f * sz, 2.2f * sz, paint)
        canvas.drawCircle(fx + dir * 1.8f * sz, fy - 4.4f * sz, 1.6f * sz, paint)
    }

    private fun drawBird(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float, showShadows: Boolean) {
        val lift = a.altitude * 28f * unitScale
        if (showShadows && a.altitude > 0.05f) {
            paint.color = Color.argb((60 * (1f - a.altitude * 0.4f)).toInt(), 12, 20, 32)
            canvas.drawCircle(fx + lift * 0.35f, fy + lift * 0.42f, 2.8f * unitScale, paint)
        }
        val bx = fx
        val by = fy - lift
        val size = (3.4f + a.altitude * 2.5f) * unitScale
        val wingFlap = sin(elapsedSec * 15f + a.id * 1.9f) * (if (a.altitude > 0.05f) 4.6f * unitScale else 0.7f * unitScale)

        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(Math.toDegrees(a.headingRad.toDouble()).toFloat())

        val birdColor = if (a.variant % 3 == 0) 0xFF28323E.toInt() else 0xFFF2F6FA.toInt()
        outlinePaint.color = birdColor
        outlinePaint.strokeWidth = 1.9f * unitScale
        canvas.drawLine(-size * 0.6f, -size - wingFlap * 0.3f, size * 0.3f, 0f, outlinePaint)
        canvas.drawLine(-size * 0.6f, size + wingFlap * 0.3f, size * 0.3f, 0f, outlinePaint)

        if (a.carryItem) {
            outlinePaint.color = 0xFF7B5634.toInt()
            outlinePaint.strokeWidth = 1.1f * unitScale
            canvas.drawLine(size * 0.4f, -2f * unitScale, size * 0.9f, 2f * unitScale, outlinePaint)
        }
        canvas.restore()
    }

    private fun drawSnowman(canvas: Canvas, fx: Float, fy: Float, unitScale: Float, weight: Float, showShadows: Boolean) {
        val sz = unitScale * 1.2f * snowmanGrowth
        val alpha = (weight * 255).toInt().coerceIn(0, 255)
        if (showShadows) {
            paint.color = Color.argb((90 * weight).toInt(), 20, 36, 56)
            oval.set(fx - 7f * sz, fy - 2.5f * sz, fx + 15f * sz, fy + 4.5f * sz)
            canvas.drawOval(oval, paint)
        }
        // Bottom snowball
        paint.color = Color.argb(alpha, 238, 245, 252)
        canvas.drawCircle(fx, fy - 5.2f * sz, 6.2f * sz, paint)
        outlinePaint.color = Color.argb((alpha * 0.45f).toInt(), 110, 138, 168)
        outlinePaint.strokeWidth = 0.8f * sz
        canvas.drawCircle(fx, fy - 5.2f * sz, 6.2f * sz, outlinePaint)
        // Middle snowball
        paint.color = Color.argb(alpha, 244, 249, 254)
        canvas.drawCircle(fx, fy - 12.6f * sz, 4.6f * sz, paint)
        canvas.drawCircle(fx, fy - 12.6f * sz, 4.6f * sz, outlinePaint)
        // Red scarf
        paint.color = Color.argb(alpha, 206, 56, 48)
        canvas.drawRoundRect(fx - 4.0f * sz, fy - 16.5f * sz, fx + 4.0f * sz, fy - 14.2f * sz, 1.2f * sz, 1.2f * sz, paint)
        canvas.drawRoundRect(fx + 1.2f * sz, fy - 14.8f * sz, fx + 3.4f * sz, fy - 10.0f * sz, 1.0f * sz, 1.0f * sz, paint)
        // Head snowball
        paint.color = Color.argb(alpha, 250, 253, 255)
        canvas.drawCircle(fx, fy - 18.8f * sz, 3.3f * sz, paint)
        canvas.drawCircle(fx, fy - 18.8f * sz, 3.3f * sz, outlinePaint)
        // Carrot nose & eyes
        paint.color = Color.argb(alpha, 235, 128, 38)
        canvas.drawCircle(fx + 2.8f * sz, fy - 18.6f * sz, 1.1f * sz, paint)
        paint.color = Color.argb(alpha, 32, 36, 42)
        canvas.drawCircle(fx - 1.1f * sz, fy - 19.6f * sz, 0.55f * sz, paint)
        canvas.drawCircle(fx + 1.1f * sz, fy - 19.6f * sz, 0.55f * sz, paint)
        // Cozy dark bucket hat
        paint.color = Color.argb(alpha, 46, 56, 68)
        canvas.drawRect(fx - 3.0f * sz, fy - 24.4f * sz, fx + 3.0f * sz, fy - 21.2f * sz, paint)
    }

    private fun drawLeafPile(canvas: Canvas, sx: Float, sy: Float, scale: Float, weight: Float) {
        val alpha = (weight * 225).toInt().coerceIn(0, 225)
        paint.color = Color.argb(alpha, 198, 92, 42)
        oval.set(sx - 9f * scale, sy - 4.5f * scale, sx + 9f * scale, sy + 4.5f * scale)
        canvas.drawOval(oval, paint)
        paint.color = Color.argb(alpha, 224, 148, 48)
        canvas.drawCircle(sx + 3.5f * scale, sy - 2.2f * scale, 4.8f * scale, paint)
        paint.color = Color.argb(alpha, 165, 58, 36)
        canvas.drawCircle(sx - 3.2f * scale, sy + 1.6f * scale, 4.2f * scale, paint)
    }

    private fun drawPaperBoats(
        canvas: Canvas,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        scale: Float,
        weight: Float
    ) {
        val alpha = (weight * 245).toInt().coerceIn(0, 245)
        WorldMap.paperBoatSpots.forEachIndexed { idx, p ->
            val bx = mapX(p.x) + sin(elapsedSec * 0.7f + idx * 1.9f) * 6f * scale
            val by = mapY(p.y) + cos(elapsedSec * 0.5f + idx * 1.3f) * 3.5f * scale
            canvas.save()
            canvas.translate(bx, by)
            canvas.rotate(sin(elapsedSec * 0.9f + idx) * 14f)
            path.reset()
            path.moveTo(-6f * scale, 0f)
            path.lineTo(6f * scale, 0f)
            path.lineTo(3.5f * scale, 3.2f * scale)
            path.lineTo(-3.5f * scale, 3.2f * scale)
            path.close()
            paint.color = Color.argb(alpha, 248, 244, 232)
            canvas.drawPath(path, paint)
            path.reset()
            path.moveTo(0f, -5.5f * scale)
            path.lineTo(2.6f * scale, 0f)
            path.lineTo(-2.6f * scale, 0f)
            path.close()
            canvas.drawPath(path, paint)
            canvas.restore()
        }
    }

    private fun drawPicnicBlanket(canvas: Canvas, sx: Float, sy: Float, scale: Float, weight: Float) {
        val alpha = (weight * 225).toInt().coerceIn(0, 225)
        paint.color = Color.argb(alpha, 210, 74, 62)
        oval.set(sx - 12f * scale, sy - 7.5f * scale, sx + 12f * scale, sy + 7.5f * scale)
        canvas.drawRoundRect(oval, 2f * scale, 2f * scale, paint)
        paint.color = Color.argb((alpha * 0.85f).toInt(), 248, 240, 224)
        canvas.drawRect(sx - 12f * scale, sy - 1.8f * scale, sx + 12f * scale, sy + 1.8f * scale, paint)
        canvas.drawRect(sx - 2.2f * scale, sy - 7.5f * scale, sx + 2.2f * scale, sy + 7.5f * scale, paint)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
