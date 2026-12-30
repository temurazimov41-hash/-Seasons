package com.example.world

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.data.SeasonAndTimeEngine
import com.example.domain.EnvironmentState
import com.example.domain.HolidayEvent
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

enum class AgentPose {
    IDLE, WALK, RUN, SKATE, TALK, BUILD_SNOWMAN,
    BRUSH_SNOW, HOLD_HAT, WARM_HANDS, GREET, DRINK_CUP, FEED_BIRDS, SWEEP
}

enum class AgentRole {
    VILLAGER, SEATED_VILLAGER, CHILD, SKATER, FISHERMAN, DOG, BIRD, SQUIRREL, CYCLIST, SWIMMER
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
    var pose: AgentPose = AgentPose.IDLE,
    var stateTimer: Float = 1f,
    var animPhase: Float = 0f,
    var baseSpeed: Float = 0.035f,
    var nodeIdx: Int = 0,
    var prevNodeIdx: Int = -1,
    var altitude: Float = 0f,
    var actionProgress: Float = 0f,
    var carryItem: Boolean = false,
    val appearance: VillagerAppearance = VillagerGenerator.generate(id, role, variant),
    var microEvent: MicroEventType = MicroEventType.NONE,
    var microEventTimer: Float = 0f,
    var microEventCooldown: Float = 5f + (id % 5) * 2.1f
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

private data class SkateTrail(
    var active: Boolean = false,
    var x1: Float = 0f,
    var y1: Float = 0f,
    var x2: Float = 0f,
    var y2: Float = 0f,
    var age: Float = 0f
)

/**
 * Finite State Machine driving a lively community of ~37 miniature 3/4 isometric figurines
 * matched to the exact camera elevation (~50°) and bench/door scale of the diorama.
 */
class CharacterSystem(private val rng: Random = Random(42)) {

    val agents: MutableList<WorldAgent> = mutableListOf()
    private val figurines = FigurinesRenderer()
    private val snowballs = Array(6) { SnowballProjectile() }
    private val footprints = Array(130) { Footprint() }
    private val skateTrails = Array(90) { SkateTrail() }
    private var footprintCursor = 0
    private var footprintSpawnAccum = 0f
    private var skateTrailCursor = 0
    private var skateTrailAccum = 0f
    private val skaterPrevX = FloatArray(2) { -1f }
    private val skaterPrevY = FloatArray(2) { -1f }
    var snowmanGrowth: Float = 0.85f
    private var elapsedSec = 0f
    private var dynamicShadowOffsetX = 3.5f
    private var dynamicShadowAlpha = 88
    private var dynamicLampFactor = 0f
    private var dynamicRimColor = Color.argb(0, 255, 255, 255)
    private var currentHoliday = HolidayEvent.NONE
    private var feedingActive = false
    private var feedingX = 0.62f
    private var feedingY = 0.50f
    private val agentsBuffer = ArrayList<WorldAgent>(48)
    private var windDriftXNow = 0.6f
    private var windStrengthNow = 0.15f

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
        // 8 strolling villagers: #0 walks a dog on a leash, #5 & #6 chat outside cottage 1, #3 & #7 carry lanterns
        val villagerNodes = listOf(6, 3, 5, 8, 10, 11, 11, 16)
        villagerNodes.forEachIndexed { idx, node ->
            val p = WorldMap.pathNodes[node]
            val neighbors = WorldMap.pathEdges[node].orEmpty()
            val next = neighbors.firstOrNull() ?: node
            val target = WorldMap.pathNodes[next]
            val isTalkingPair = idx == 5 || idx == 6
            val startX = when (idx) {
                5 -> 0.562f
                6 -> 0.598f
                else -> p.x
            }
            val startY = when (idx) {
                5 -> 0.415f
                6 -> 0.418f
                else -> p.y
            }
            agents += WorldAgent(
                id = idx,
                role = AgentRole.VILLAGER,
                variant = idx,
                x = startX,
                y = startY,
                targetX = if (isTalkingPair) startX else target.x,
                targetY = if (isTalkingPair) startY else target.y,
                headingRad = when (idx) {
                    5 -> 0.08f
                    6 -> PI.toFloat() - 0.08f
                    else -> 0f
                },
                state = when {
                    isTalkingPair -> AgentState.INTERACT
                    idx == 0 -> AgentState.WALK
                    idx % 3 == 1 -> AgentState.IDLE
                    else -> AgentState.WALK
                },
                pose = when {
                    isTalkingPair -> AgentPose.TALK
                    idx == 0 -> AgentPose.WALK
                    idx % 3 == 1 -> AgentPose.IDLE
                    else -> AgentPose.WALK
                },
                stateTimer = 0.8f + rng.nextFloat() * 3.5f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.025f + rng.nextFloat() * 0.011f,
                nodeIdx = next,
                prevNodeIdx = node,
                carryItem = (idx == 3 || idx == 7)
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
                pose = AgentPose.IDLE,
                stateTimer = 999f,
                animPhase = idx * 1.4f
            )
        }

        // 6 lively children: #2 builds the snowman, #4 plays right around the central pine
        WorldMap.childPlaySpots.forEachIndexed { idx, spot ->
            val startX = when (idx) {
                2 -> WorldMap.snowmanSpot.x - 0.031f
                4 -> WorldMap.centralPine.x + 0.036f
                else -> spot.x
            }
            val startY = when (idx) {
                2 -> WorldMap.snowmanSpot.y + 0.008f
                4 -> WorldMap.centralPine.y + 0.020f
                else -> spot.y
            }
            agents += WorldAgent(
                id = 10 + idx,
                role = AgentRole.CHILD,
                variant = idx,
                x = startX,
                y = startY,
                targetX = startX,
                targetY = startY,
                headingRad = if (idx == 2) 0.25f else 0f,
                state = when (idx) {
                    2 -> AgentState.WORK
                    4 -> AgentState.RUN
                    else -> when (idx % 3) {
                        0 -> AgentState.INTERACT
                        1 -> AgentState.RUN
                        else -> AgentState.WORK
                    }
                },
                pose = when (idx) {
                    2 -> AgentPose.BUILD_SNOWMAN
                    4 -> AgentPose.RUN
                    else -> AgentPose.IDLE
                },
                stateTimer = 0.6f + rng.nextFloat() * 2.4f,
                animPhase = rng.nextFloat() * 6.28f,
                baseSpeed = 0.044f + rng.nextFloat() * 0.014f
            )
        }

        // 2 graceful ice skaters gliding on the frozen lake in WINTER
        for (idx in 0 until 2) {
            agents += WorldAgent(
                id = 60 + idx,
                role = AgentRole.SKATER,
                variant = idx + 1,
                x = 0.215f + (if (idx == 0) -0.055f else 0.055f),
                y = 0.610f + (if (idx == 0) -0.022f else 0.022f),
                state = AgentState.WALK,
                pose = AgentPose.SKATE,
                stateTimer = 4f,
                animPhase = idx * 2.8f,
                baseSpeed = 0.052f + idx * 0.008f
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
        skateTrailAccum += clampedDt

        val season = env.primarySeason
        val holiday = env.activeHoliday
        currentHoliday = holiday
        val isCelebrating = holiday != HolidayEvent.NONE
        val nightFactor = env.nightFactor
        val isNight = nightFactor > 0.78f && !isCelebrating
        val rainNow = env.weather.condition.hasRain && env.settings.enableRain
        val snowNow = env.weather.condition.hasSnow && env.settings.enableSnow
        val stormNow = env.weather.condition == com.example.domain.WeatherCondition.STORM
        val tempC = env.weather.temperatureC.toFloat()
        windDriftXNow = SeasonAndTimeEngine.computeWindDriftX(env.weather.windDirectionDeg)
        windStrengthNow = (env.weather.windSpeedKmh / 28.0).toFloat().coerceIn(0f, 1.25f)
        feedingActive = false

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

        for (tr in skateTrails) {
            if (!tr.active) continue
            tr.age += clampedDt
            if (tr.age > 5.5f) tr.active = false
        }

        for (a in agents) {
            val animSpeed = when {
                a.role == AgentRole.SKATER -> 5.4f
                isCelebrating && (a.role == AgentRole.VILLAGER || a.role == AgentRole.CHILD) -> 8.2f
                a.state == AgentState.RUN -> 9.8f
                else -> 6.0f * a.appearance.personality.speedFactor
            }
            a.animPhase += clampedDt * animSpeed
            a.stateTimer -= clampedDt
            a.microEventCooldown = (a.microEventCooldown - clampedDt).coerceAtLeast(0f)

            when (a.role) {
                AgentRole.VILLAGER -> {
                    val personalNight = nightFactor > a.appearance.personality.nightSleepThreshold && !isCelebrating
                    updateVillager(a, clampedDt, personalNight, season, rainNow, snowNow, stormNow, windStrengthNow, tempC, holiday)
                }
                AgentRole.SEATED_VILLAGER -> {
                    val personalNight = nightFactor > a.appearance.personality.nightSleepThreshold && !isCelebrating
                    a.state = if (personalNight && a.variant % 2 == 0) AgentState.SLEEP else AgentState.REST
                    if (a.state == AgentState.REST) {
                        if (a.microEvent == MicroEventType.DRINK_WARM_CUP) {
                            a.microEventTimer -= clampedDt
                            a.pose = AgentPose.DRINK_CUP
                            if (a.microEventTimer <= 0f) {
                                a.microEvent = MicroEventType.NONE
                                a.pose = AgentPose.IDLE
                                a.microEventCooldown = 14f + rng.nextFloat() * 12f
                            }
                        } else {
                            a.pose = AgentPose.IDLE
                            val coolWeather = season == Season.WINTER || season == Season.AUTUMN || tempC < 12f
                            if (coolWeather && !rainNow && a.microEventCooldown <= 0f && rng.nextFloat() < clampedDt * 0.25f) {
                                a.microEvent = MicroEventType.DRINK_WARM_CUP
                                a.microEventTimer = 5.5f + rng.nextFloat() * 4.5f
                                a.pose = AgentPose.DRINK_CUP
                            }
                        }
                    }
                }
                AgentRole.CHILD -> updateChild(a, clampedDt, isNight, season, holiday)
                AgentRole.SKATER -> updateSkater(a, clampedDt, nightFactor > 0.78f && !isCelebrating, season)
                AgentRole.FISHERMAN -> updateFisherman(a, clampedDt, nightFactor > 0.78f, season)
                AgentRole.DOG -> updateDog(a, clampedDt, isNight, season)
                AgentRole.CYCLIST -> updateCyclist(a, clampedDt, season, rainNow, nightFactor > 0.78f)
                AgentRole.SWIMMER -> updateSwimmer(a, clampedDt, season, nightFactor > 0.78f)
                AgentRole.BIRD -> updateBird(a, clampedDt, season)
                AgentRole.SQUIRREL -> updateSquirrel(a, clampedDt, nightFactor > 0.78f)
            }
        }

        if (skateTrailAccum > 0.08f) {
            skateTrailAccum = 0f
        }
        if (footprintSpawnAccum > 0.28f) {
            footprintSpawnAccum = 0f
        }

        // Steering separation pass: prevents villagers, children, and dogs from overlapping identically
        applyGroundSeparation(clampedDt)

        if (season == Season.WINTER) {
            snowmanGrowth = (snowmanGrowth + clampedDt * 0.004f).coerceIn(0.8f, 1.08f)
        }
    }

    /**
     * Gentle boids-inspired separation steering between ground mobile agents.
     */
    private fun applyGroundSeparation(dt: Float) {
        val minSep = 0.032f
        val minSepSq = minSep * minSep
        for (i in agents.indices) {
            val a = agents[i]
            if (a.state == AgentState.SLEEP ||
                a.pose == AgentPose.TALK ||
                a.pose == AgentPose.BUILD_SNOWMAN ||
                a.microEvent != MicroEventType.NONE ||
                (a.role == AgentRole.DOG && a.id == 30) ||
                (a.role != AgentRole.VILLAGER && a.role != AgentRole.CHILD && a.role != AgentRole.DOG)
            ) continue
            var pushX = 0f
            var pushY = 0f
            for (j in agents.indices) {
                if (i == j) continue
                val b = agents[j]
                if (b.state == AgentState.SLEEP ||
                    b.pose == AgentPose.TALK ||
                    b.pose == AgentPose.BUILD_SNOWMAN ||
                    b.microEvent != MicroEventType.NONE ||
                    (b.role == AgentRole.DOG && b.id == 30) ||
                    (b.role != AgentRole.VILLAGER && b.role != AgentRole.CHILD && b.role != AgentRole.DOG)
                ) continue
                val dx = a.x - b.x
                val dy = a.y - b.y
                val dSq = dx * dx + dy * dy
                if (dSq in 0.000001f..minSepSq) {
                    val d = sqrt(dSq)
                    val strength = (minSep - d) / minSep
                    pushX += (dx / d) * strength
                    pushY += (dy / d) * strength
                }
            }
            if (pushX != 0f || pushY != 0f) {
                a.x = (a.x + pushX * dt * 0.022f).coerceIn(0.05f, 0.95f)
                a.y = (a.y + pushY * dt * 0.018f).coerceIn(0.18f, 0.96f)
            }
        }
    }

    /**
     * Handles user taps on the diorama: startles nearby birds into a flock, launches a winter
     * snowball volley when tapping near children, triggers a fish bite, or pauses villagers.
     */
    fun triggerTapInteraction(nx: Float, ny: Float, env: EnvironmentState): Boolean {
        var reacted = false
        for (a in agents) {
            val dx = a.x - nx
            val dy = a.y - ny
            val distSq = dx * dx + dy * dy
            when (a.role) {
                AgentRole.BIRD -> {
                    if (distSq < 0.028f) {
                        val away = atan2(dy, dx) + (rng.nextFloat() - 0.5f) * 0.6f
                        a.targetX = (a.x + cos(away) * 0.28f).coerceIn(0.06f, 0.94f)
                        a.targetY = (a.y + sin(away) * 0.22f).coerceIn(0.12f, 0.88f)
                        a.state = AgentState.RUN
                        a.altitude = a.altitude.coerceAtLeast(0.35f)
                        a.stateTimer = 3.5f
                        reacted = true
                    }
                }
                AgentRole.CHILD -> {
                    if (distSq < 0.020f && a.state != AgentState.SLEEP && env.primarySeason == Season.WINTER) {
                        val other = agents.firstOrNull {
                            it.role == AgentRole.CHILD && it.id != a.id && it.state != AgentState.SLEEP
                        }
                        if (other != null) {
                            launchSnowball(a.x, a.y - 0.014f, other.x, other.y - 0.012f)
                            a.state = AgentState.INTERACT
                            a.stateTimer = 2.0f
                            reacted = true
                        }
                    }
                }
                AgentRole.FISHERMAN -> {
                    if (distSq < 0.020f && a.state != AgentState.SLEEP) {
                        a.state = AgentState.REACT
                        a.actionProgress = 0f
                        a.stateTimer = 2.6f
                        reacted = true
                    }
                }
                AgentRole.SKATER -> {
                    if (distSq < 0.024f && a.state != AgentState.SLEEP) {
                        a.state = AgentState.REACT
                        a.stateTimer = 1.8f
                        reacted = true
                    }
                }
                AgentRole.VILLAGER -> {
                    if (distSq < 0.014f && a.state == AgentState.WALK && a.pose != AgentPose.TALK) {
                        a.state = AgentState.IDLE
                        a.pose = AgentPose.IDLE
                        a.stateTimer = 1.6f
                        reacted = true
                    }
                }
                else -> Unit
            }
        }
        return reacted
    }

    private fun updateVillager(
        a: WorldAgent,
        dt: Float,
        isNight: Boolean,
        season: Season,
        rainNow: Boolean,
        snowNow: Boolean,
        stormNow: Boolean,
        windStrength: Float,
        tempC: Float,
        holiday: HolidayEvent
    ) {
        val persona = a.appearance.personality
        if (isNight && persona != VillagerPersonality.SOCIALIZER && a.id != 3 && a.id != 7) {
            a.state = AgentState.SLEEP
            a.microEvent = MicroEventType.NONE
            return
        }
        // Storytelling scene: two neighbors chatting outside cottage 1 with gestures & speech dots
        if ((a.variant == 5 || a.variant == 6) && !stormNow) {
            val anchorX = if (a.variant == 5) 0.562f else 0.598f
            val anchorY = if (a.variant == 5) 0.415f else 0.418f
            val arrived = moveToward(a, anchorX, anchorY, 0.032f, dt)
            if (arrived) {
                a.headingRad = if (a.variant == 5) 0.08f else PI.toFloat() - 0.08f
                a.state = AgentState.INTERACT
                a.pose = AgentPose.TALK
            } else {
                a.state = AgentState.WALK
                a.pose = AgentPose.WALK
            }
            return
        }
        // Joyful circle dance ("хоровод") on the open central plaza during festive holidays!
        if (holiday != HolidayEvent.NONE && a.variant < 5 && !stormNow) {
            a.microEvent = MicroEventType.NONE
            val plazaX = 0.655f
            val plazaY = 0.462f
            val ang = elapsedSec * (if (holiday.isCircleDanceHoliday) 0.75f else 0.25f) + (a.variant / 5f) * (2f * PI.toFloat())
            val rx = if (holiday.isCircleDanceHoliday) 0.052f else 0.068f
            val ry = if (holiday.isCircleDanceHoliday) 0.028f else 0.036f
            val tx = plazaX + cos(ang) * rx
            val ty = plazaY + sin(ang) * ry
            val arrived = moveToward(a, tx, ty, if (holiday.isCircleDanceHoliday) 0.044f else 0.036f, dt)
            if (arrived && !holiday.isCircleDanceHoliday) {
                a.state = AgentState.REACT
                a.pose = AgentPose.IDLE
                a.headingRad = atan2(WorldMap.centralPine.y - a.y, WorldMap.centralPine.x - a.x)
            } else {
                a.state = if (holiday.isCircleDanceHoliday) AgentState.INTERACT else AgentState.WALK
                a.pose = AgentPose.WALK
            }
            return
        }

        // Active autonomous micro-event or weather reaction pose!
        if (a.microEvent != MicroEventType.NONE && a.state != AgentState.SLEEP) {
            a.microEventTimer -= dt
            a.pose = when (a.microEvent) {
                MicroEventType.GREET_NEIGHBOR -> AgentPose.GREET
                MicroEventType.DRINK_WARM_CUP -> AgentPose.DRINK_CUP
                MicroEventType.FEED_BIRDS -> {
                    feedingActive = true
                    feedingX = a.x + cos(a.headingRad) * 0.028f
                    feedingY = a.y + sin(a.headingRad) * 0.020f
                    AgentPose.FEED_BIRDS
                }
                MicroEventType.WARM_HANDS_LAMP -> AgentPose.WARM_HANDS
                MicroEventType.BRUSH_SNOW -> AgentPose.BRUSH_SNOW
                MicroEventType.HOLD_HAT_WIND -> AgentPose.HOLD_HAT
                MicroEventType.SWEEP_PORCH -> AgentPose.SWEEP
                MicroEventType.NONE -> AgentPose.IDLE
            }
            if (a.microEventTimer <= 0f) {
                a.microEvent = MicroEventType.NONE
                a.microEventCooldown = 7f + rng.nextFloat() * 10f
                a.state = AgentState.WALK
                a.pose = AgentPose.WALK
            }
            return
        }

        // Homebody villagers hurry to shelter near cottage porches during heavy rain or storm
        val shelterMode = (rainNow || stormNow) && persona.shelterOnRain && a.id != 0
        val headwindFactor = if (windStrength > 0.45f && cos(a.headingRad) * windDriftXNow < -0.25f) 0.82f else 1.0f
        val speedScale = persona.speedFactor * headwindFactor * when {
            stormNow -> 1.50f
            rainNow -> 1.24f
            holiday != HolidayEvent.NONE -> 1.15f
            else -> 1f
        }

        when (a.state) {
            AgentState.SLEEP -> {
                if (!isNight) {
                    a.state = AgentState.WALK
                    a.pose = AgentPose.WALK
                    pickNextPathNode(a)
                    a.stateTimer = 3f
                }
            }
            AgentState.IDLE, AgentState.REST, AgentState.WORK -> {
                a.pose = AgentPose.IDLE
                if (a.stateTimer <= 0f) {
                    a.state = AgentState.WALK
                    a.pose = AgentPose.WALK
                    if (shelterMode) {
                        val shelterNode = shelterNodes[a.variant % shelterNodes.size]
                        a.nodeIdx = shelterNode
                        val pt = WorldMap.pathNodes[shelterNode]
                        a.targetX = pt.x
                        a.targetY = pt.y
                    } else {
                        pickNextPathNode(a)
                    }
                    a.stateTimer = 4f
                }
            }
            AgentState.WALK, AgentState.RUN, AgentState.INTERACT, AgentState.REACT -> {
                a.pose = if (stormNow) AgentPose.RUN else AgentPose.WALK
                val arrived = moveToward(a, a.targetX, a.targetY, a.baseSpeed * speedScale, dt)
                if (season == Season.WINTER && footprintSpawnAccum > 0.25f) {
                    spawnFootprint(a.x, a.y, a.headingRad, isPaw = false)
                }

                // Autonomous micro-events while strolling!
                if (a.microEventCooldown <= 0f && a.id != 0) {
                    if (tryStartMicroEvent(a, dt, season, rainNow, snowNow, windStrength, tempC)) {
                        return
                    }
                }

                if (arrived) {
                    if (shelterMode && a.nodeIdx in shelterNodes) {
                        a.state = AgentState.IDLE
                        a.pose = AgentPose.IDLE
                        a.stateTimer = 4.5f + rng.nextFloat() * 4f
                    } else if (rng.nextFloat() < persona.pauseChance && !rainNow) {
                        a.state = AgentState.IDLE
                        a.pose = AgentPose.IDLE
                        a.stateTimer = 1.6f + rng.nextFloat() * 3.8f
                    } else {
                        pickNextPathNode(a)
                    }
                }
            }
        }
    }

    private fun tryStartMicroEvent(
        a: WorldAgent,
        dt: Float,
        season: Season,
        rainNow: Boolean,
        snowNow: Boolean,
        windStrength: Float,
        tempC: Float
    ): Boolean {
        val persona = a.appearance.personality
        // 1. Strong wind reaction: hold hat while bracing against gusts
        if (windStrength > 0.56f && !rainNow && rng.nextFloat() < dt * 0.48f) {
            a.microEvent = MicroEventType.HOLD_HAT_WIND
            a.microEventTimer = 2.4f + rng.nextFloat() * 1.6f
            a.pose = AgentPose.HOLD_HAT
            return true
        }
        // 2. Heavy snow reaction: stop briefly to brush snow off shoulders
        if (snowNow && season == Season.WINTER && rng.nextFloat() < dt * 0.34f) {
            a.microEvent = MicroEventType.BRUSH_SNOW
            a.microEventTimer = 2.5f + rng.nextFloat() * 1.5f
            a.pose = AgentPose.BRUSH_SNOW
            return true
        }
        // 3. Socializers & neighbors stop to greet passing villagers!
        if (!rainNow && rng.nextFloat() < dt * persona.socialChance * 0.95f) {
            val neighbor = agents.firstOrNull {
                it.role == AgentRole.VILLAGER && it.id != a.id && it.id != 0 &&
                    it.state != AgentState.SLEEP && it.microEvent == MicroEventType.NONE &&
                    it.pose != AgentPose.TALK &&
                    ((it.x - a.x) * (it.x - a.x) + (it.y - a.y) * (it.y - a.y)) < 0.0042f
            }
            if (neighbor != null) {
                a.microEvent = MicroEventType.GREET_NEIGHBOR
                a.microEventTimer = 2.8f
                a.headingRad = atan2(neighbor.y - a.y, neighbor.x - a.x)
                a.pose = AgentPose.GREET
                neighbor.microEvent = MicroEventType.GREET_NEIGHBOR
                neighbor.microEventTimer = 2.8f
                neighbor.headingRad = atan2(a.y - neighbor.y, a.x - neighbor.x)
                neighbor.pose = AgentPose.GREET
                return true
            }
        }
        // 4. Cold evening/night near a glowing streetlamp: warm hands under the lamp!
        if ((season == Season.WINTER || tempC < 3f) && dynamicLampFactor > 0.45f && !rainNow) {
            val nearLamp = WorldMap.streetLamps.any {
                ((it.x - a.x) * (it.x - a.x) + (it.y - a.y) * (it.y - a.y)) < 0.0048f
            }
            if (nearLamp && rng.nextFloat() < dt * 0.42f) {
                a.microEvent = MicroEventType.WARM_HANDS_LAMP
                a.microEventTimer = 3.8f + rng.nextFloat() * 2.5f
                a.pose = AgentPose.WARM_HANDS
                return true
            }
        }
        // 5. Caretaker feeds birds on the plaza or sweeps cottage porch!
        if (persona == VillagerPersonality.CARETAKER && !rainNow) {
            val nearPlaza = ((a.x - 0.62f) * (a.x - 0.62f) + (a.y - 0.50f) * (a.y - 0.50f)) < 0.012f
            if (nearPlaza && rng.nextFloat() < dt * 0.42f) {
                a.microEvent = MicroEventType.FEED_BIRDS
                a.microEventTimer = 5.0f
                a.pose = AgentPose.FEED_BIRDS
                return true
            }
            val nearPorch = a.nodeIdx in porchNodes
            if (nearPorch && (season == Season.AUTUMN || season == Season.WINTER) && rng.nextFloat() < dt * 0.36f) {
                a.microEvent = MicroEventType.SWEEP_PORCH
                a.microEventTimer = 4.6f
                a.pose = AgentPose.SWEEP
                return true
            }
        }
        // 6. Stroller pauses to enjoy a warm steaming cup of cocoa/tea
        if (persona == VillagerPersonality.STROLLER && !rainNow && (season == Season.WINTER || season == Season.AUTUMN || tempC < 10f)) {
            if (rng.nextFloat() < dt * 0.28f) {
                a.microEvent = MicroEventType.DRINK_WARM_CUP
                a.microEventTimer = 4.2f
                a.pose = AgentPose.DRINK_CUP
                return true
            }
        }
        return false
    }

    private fun updateChild(a: WorldAgent, dt: Float, isNight: Boolean, season: Season, holiday: HolidayEvent) {
        if (isNight) {
            a.state = AgentState.SLEEP
            return
        }
        if (a.state == AgentState.SLEEP) {
            a.state = AgentState.INTERACT
            a.pose = AgentPose.IDLE
            a.stateTimer = 1.5f
        }
        // Storytelling scene: child #2 builds the snowman in Winter!
        if (a.variant == 2 && season == Season.WINTER) {
            val buildX = WorldMap.snowmanSpot.x - 0.031f
            val buildY = WorldMap.snowmanSpot.y + 0.008f
            val arrived = moveToward(a, buildX, buildY, a.baseSpeed * 0.9f, dt)
            if (arrived) {
                a.headingRad = atan2(WorldMap.snowmanSpot.y - a.y, WorldMap.snowmanSpot.x - a.x)
                a.state = AgentState.WORK
                a.pose = AgentPose.BUILD_SNOWMAN
            } else {
                a.state = AgentState.WALK
                a.pose = AgentPose.WALK
            }
            return
        }
        // Storytelling scene: child #4 playfully circles around the central pine!
        if (a.variant == 4) {
            val cx = WorldMap.centralPine.x
            val cy = WorldMap.centralPine.y + 0.020f
            val ang = elapsedSec * 1.15f + 0.7f
            val tx = cx + cos(ang) * 0.036f
            val ty = cy + sin(ang) * 0.022f
            moveToward(a, tx, ty, a.baseSpeed * 1.12f, dt)
            a.state = AgentState.RUN
            a.pose = AgentPose.RUN
            if (season == Season.WINTER && footprintSpawnAccum > 0.28f) {
                spawnFootprint(a.x, a.y, a.headingRad, isPaw = false)
            }
            return
        }

        val spot = WorldMap.childPlaySpots[a.variant % WorldMap.childPlaySpots.size]
        if (a.stateTimer <= 0f) {
            val roll = rng.nextFloat()
            when {
                holiday != HolidayEvent.NONE && roll < 0.55f -> {
                    // Children excitedly run and jump around the plaza edge watching fireworks!
                    a.state = AgentState.REACT
                    a.pose = AgentPose.RUN
                    val ang = a.variant * 1.1f + rng.nextFloat() * 0.8f
                    a.targetX = (0.66f + cos(ang) * 0.08f).coerceIn(0.54f, 0.82f)
                    a.targetY = (0.48f + sin(ang) * 0.045f + if (a.variant % 2 == 0) 0.25f else 0f).coerceIn(0.43f, 0.86f)
                    a.stateTimer = 1.6f + rng.nextFloat() * 1.8f
                }
                roll < 0.38f -> {
                    a.state = AgentState.RUN
                    a.pose = AgentPose.RUN
                    a.targetX = (spot.x + (rng.nextFloat() - 0.5f) * 0.14f).coerceIn(0.54f, 0.85f)
                    a.targetY = (spot.y + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0.73f, 0.90f)
                    a.stateTimer = 1.8f + rng.nextFloat() * 2.2f
                }
                roll < 0.78f -> {
                    a.state = AgentState.INTERACT
                    a.pose = AgentPose.IDLE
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
                    if (season == Season.WINTER) {
                        a.state = AgentState.WORK
                        a.pose = AgentPose.BUILD_SNOWMAN
                        a.targetX = WorldMap.snowmanSpot.x + (rng.nextFloat() - 0.5f) * 0.06f
                        a.targetY = WorldMap.snowmanSpot.y + (rng.nextFloat() - 0.5f) * 0.04f
                    } else if (season == Season.AUTUMN && WorldMap.autumnLeafPiles.isNotEmpty()) {
                        val pile = WorldMap.autumnLeafPiles[a.variant % WorldMap.autumnLeafPiles.size]
                        a.state = AgentState.RUN
                        a.pose = AgentPose.RUN
                        a.targetX = pile.x + (rng.nextFloat() - 0.5f) * 0.04f
                        a.targetY = pile.y + (rng.nextFloat() - 0.5f) * 0.03f
                    } else if (season == Season.SUMMER) {
                        a.state = AgentState.RUN
                        a.pose = AgentPose.RUN
                        a.targetX = WorldMap.summerPicnicSpot.x + (rng.nextFloat() - 0.5f) * 0.07f
                        a.targetY = WorldMap.summerPicnicSpot.y + (rng.nextFloat() - 0.5f) * 0.05f
                    } else {
                        a.state = AgentState.RUN
                        a.pose = AgentPose.RUN
                        a.targetX = spot.x + (rng.nextFloat() - 0.5f) * 0.09f
                        a.targetY = spot.y + (rng.nextFloat() - 0.5f) * 0.06f
                    }
                    a.stateTimer = 2.6f + rng.nextFloat() * 2.8f
                }
            }
        }
        if (a.state == AgentState.RUN || a.state == AgentState.WORK || a.state == AgentState.REACT) {
            moveToward(a, a.targetX, a.targetY, a.baseSpeed * (if (holiday != HolidayEvent.NONE) 1.25f else 1f), dt)
        }
    }

    private fun updateSkater(a: WorldAgent, dt: Float, isNight: Boolean, season: Season) {
        val idx = (a.id - 60).coerceIn(0, 1)
        if (season != Season.WINTER || isNight) {
            a.state = AgentState.SLEEP
            skaterPrevX[idx] = -1f
            return
        }
        val isTwirling = a.state == AgentState.REACT && a.stateTimer > 0f
        a.state = if (isTwirling) AgentState.REACT else AgentState.WALK
        a.pose = AgentPose.SKATE

        val speed = if (idx == 0) 0.58f else -0.46f
        val phase = elapsedSec * speed + idx * PI.toFloat()
        // Smooth figure-8 / sweeping ellipse safely inside the frozen lake open ice
        val tx = 0.212f + sin(phase) * (if (idx == 0) 0.088f else 0.072f)
        val ty = 0.608f + sin(phase * (if (idx == 0) 2f else 1f)) * (if (idx == 0) 0.042f else 0.056f) +
            (if (idx == 1) cos(phase) * 0.018f else 0f)

        val dx = tx - a.x
        val dy = ty - a.y
        if (dx * dx + dy * dy > 0.000001f) {
            a.headingRad = if (isTwirling) a.headingRad + dt * 11f else atan2(dy, dx)
        }
        a.x = tx.coerceIn(0.11f, 0.32f)
        a.y = ty.coerceIn(0.53f, 0.69f)

        if (skateTrailAccum > 0.07f) {
            val px = skaterPrevX[idx]
            val py = skaterPrevY[idx]
            if (px >= 0f) {
                val tr = skateTrails[skateTrailCursor]
                tr.active = true
                tr.x1 = px
                tr.y1 = py
                tr.x2 = a.x
                tr.y2 = a.y
                tr.age = 0f
                skateTrailCursor = (skateTrailCursor + 1) % skateTrails.size
            }
            skaterPrevX[idx] = a.x
            skaterPrevY[idx] = a.y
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
        a.pose = AgentPose.IDLE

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
        // Storytelling scene: dog #30 walks faithfully on a leather leash ahead of villager #0!
        if (a.id == 30) {
            val owner = agents.firstOrNull { it.role == AgentRole.VILLAGER && it.id == 0 }
            if (owner == null || owner.state == AgentState.SLEEP || isNight) {
                a.state = AgentState.SLEEP
                return
            }
            val trotOffset = sin(elapsedSec * 4.2f) * 0.005f
            val leadDist = 0.028f
            val cosH = cos(owner.headingRad)
            val sinH = sin(owner.headingRad)
            val tx = (owner.x + cosH * leadDist - sinH * trotOffset).coerceIn(0.06f, 0.94f)
            val ty = (owner.y + sinH * leadDist * 0.72f + cosH * trotOffset).coerceIn(0.20f, 0.95f)
            val distSq = (tx - a.x) * (tx - a.x) + (ty - a.y) * (ty - a.y)
            if (distSq > 0.00001f) {
                moveToward(a, tx, ty, (owner.baseSpeed * 2.1f).coerceAtLeast(0.055f), dt)
                a.state = if (owner.state == AgentState.IDLE) AgentState.IDLE else AgentState.RUN
            } else {
                a.headingRad = owner.headingRad
                a.state = AgentState.IDLE
            }
            if (season == Season.WINTER && a.state == AgentState.RUN && footprintSpawnAccum > 0.24f) {
                spawnFootprint(a.x, a.y, a.headingRad, isPaw = true)
            }
            return
        }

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
            // Boids flocking forces (cohesion + alignment + separation) with neighboring airborne birds
            var avgX = 0f; var avgY = 0f
            var alignX = 0f; var alignY = 0f
            var sepX = 0f; var sepY = 0f
            var neighbors = 0
            for (other in agents) {
                if (other.id == a.id || other.role != AgentRole.BIRD || other.altitude < 0.08f) continue
                val dx = other.x - a.x
                val dy = other.y - a.y
                val dSq = dx * dx + dy * dy
                if (dSq < 0.045f && dSq > 0.00001f) {
                    avgX += other.x
                    avgY += other.y
                    alignX += cos(other.headingRad)
                    alignY += sin(other.headingRad)
                    if (dSq < 0.004f) {
                        val d = sqrt(dSq)
                        sepX -= (dx / d) * (1f - d / 0.063f)
                        sepY -= (dy / d) * (1f - d / 0.063f)
                    }
                    neighbors++
                }
            }
            if (neighbors > 0) {
                val inv = 1f / neighbors
                val cohX = (avgX * inv - a.x) * 0.25f
                val cohY = (avgY * inv - a.y) * 0.25f
                val alX = alignX * inv * 0.04f
                val alY = alignY * inv * 0.04f
                a.targetX = (a.targetX + (cohX + alX + sepX * 0.08f) * dt * 2.2f).coerceIn(0.05f, 0.95f)
                a.targetY = (a.targetY + (cohY + alY + sepY * 0.08f) * dt * 2.2f).coerceIn(0.10f, 0.90f)
            }

            val arrived = moveToward(a, a.targetX, a.targetY, a.baseSpeed, dt)
            val dx = a.targetX - a.x
            val dy = a.targetY - a.y
            val dist = sqrt(dx * dx + dy * dy)
            a.altitude = (dist * 5.2f).coerceIn(0f, 1f)
            if (arrived || a.stateTimer <= -1.5f) {
                a.altitude = 0f
                a.state = AgentState.IDLE
                a.stateTimer = 1.6f + rng.nextFloat() * 4.5f
                a.carryItem = season == Season.SPRING && rng.nextFloat() < 0.55f
            }
        } else {
            a.altitude = (a.altitude - dt * 2f).coerceAtLeast(0f)
            if (a.stateTimer <= 0f) {
                if (feedingActive && rng.nextFloat() < 0.65f) {
                    a.targetX = (feedingX + (rng.nextFloat() - 0.5f) * 0.045f).coerceIn(0.08f, 0.92f)
                    a.targetY = (feedingY + (rng.nextFloat() - 0.5f) * 0.032f).coerceIn(0.20f, 0.90f)
                } else {
                    val next = WorldMap.treePerches[rng.nextInt(WorldMap.treePerches.size)]
                    a.targetX = (next.x + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.06f, 0.94f)
                    a.targetY = (next.y + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.14f, 0.92f)
                }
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
        dynamicLampFactor = env.warmLampFactor
        dynamicRimColor = when {
            env.nightFactor > 0.5f -> Color.argb(110, 190, 220, 255)
            env.phase == com.example.domain.TimeOfDayPhase.SUNSET ||
                env.phase == com.example.domain.TimeOfDayPhase.GOLDEN_HOUR ||
                env.phase == com.example.domain.TimeOfDayPhase.DAWN -> Color.argb(125, 255, 210, 140)
            else -> Color.argb(0, 255, 255, 255)
        }

        // Sync dynamic lighting & weather parameters to the figurine renderer
        figurines.dynamicShadowOffsetX = dynamicShadowOffsetX
        figurines.dynamicShadowAlpha = dynamicShadowAlpha
        figurines.dynamicLampFactor = dynamicLampFactor
        figurines.dynamicRimColor = dynamicRimColor
        figurines.windDriftX = windDriftXNow
        figurines.windStrength = windStrengthNow
        figurines.isSnowing = env.weather.condition.hasSnow && env.settings.enableSnow
        figurines.isRaining = env.weather.condition.hasRain && env.settings.enableRain
        figurines.temperatureC = env.weather.temperatureC.toFloat()
        figurines.elapsedSec = elapsedSec
        figurines.currentHoliday = currentHoliday

        // Scattered golden breadcrumbs when the caretaker feeds plaza birds
        if (feedingActive) {
            paint.color = 0xFFF2CF72.toInt()
            val fx0 = mapX(feedingX)
            val fy0 = mapY(feedingY)
            for (k in 0..4) {
                val ox = (k - 2) * 3.8f * unitScale + sin(k * 2.1f) * 2.5f * unitScale
                val oy = cos(k * 1.9f) * 2.8f * unitScale
                canvas.drawCircle(fx0 + ox, fy0 + oy, 1.0f * unitScale, paint)
            }
        }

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

            // 1.5. Curved fading ice skate blade trails across the frozen lake
            outlinePaint.strokeWidth = 1.05f * unitScale
            for (tr in skateTrails) {
                if (!tr.active) continue
                val alpha = ((1f - tr.age / 5.5f) * 145f * winterWeight).toInt().coerceIn(0, 155)
                if (alpha <= 6) continue
                outlinePaint.color = Color.argb(alpha, 232, 246, 255)
                canvas.drawLine(mapX(tr.x1), mapY(tr.y1), mapX(tr.x2), mapY(tr.y2), outlinePaint)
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

        // 2.5. Festive holiday ground props (gifts, pumpkins, bonfire, diya lamps, eggs, floating wreaths)
        if (env.activeHoliday != HolidayEvent.NONE) {
            drawHolidayProps(canvas, env.activeHoliday, mapX, mapY, unitScale)
        }

        // 3. Y-sorted upright 3/4 isometric figurines (zero-allocation in-place insertion sort)
        agentsBuffer.clear()
        for (i in agents.indices) {
            val agent = agents[i]
            if (agent.state == AgentState.SLEEP) continue
            if (agent.role != AgentRole.BIRD || agent.altitude < 0.1f) {
                agentsBuffer.add(agent)
            }
        }
        for (i in 1 until agentsBuffer.size) {
            val key = agentsBuffer[i]
            val keyY = key.y
            var j = i - 1
            while (j >= 0 && agentsBuffer[j].y > keyY) {
                agentsBuffer[j + 1] = agentsBuffer[j]
                j--
            }
            agentsBuffer[j + 1] = key
        }

        var dogWalkerHand: FigurinesRenderer.DrawnHand? = null
        var dogCollarX = -1f
        var dogCollarY = -1f

        for (i in agentsBuffer.indices) {
            val a = agentsBuffer[i]
            val sx = mapX(a.x)
            val sy = mapY(a.y)
            when (a.role) {
                AgentRole.VILLAGER -> {
                    val hand = figurines.drawPerson(
                        canvas, sx, sy, a, unitScale, season,
                        hasUmbrella = env.weather.condition.hasRain && env.settings.enableRain,
                        showShadows = showShadows,
                        scaleFactor = 1.0f,
                        isSeated = false,
                        isChild = false
                    )
                    if (a.id == 0) {
                        dogWalkerHand = hand
                    }
                }
                AgentRole.SEATED_VILLAGER -> figurines.drawPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = env.weather.condition.hasRain && env.settings.enableRain,
                    showShadows = showShadows,
                    scaleFactor = 0.96f,
                    isSeated = true,
                    isChild = false
                )
                AgentRole.CHILD -> figurines.drawPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = false,
                    showShadows = showShadows,
                    scaleFactor = 0.78f,
                    isSeated = false,
                    isChild = true
                )
                AgentRole.SKATER -> figurines.drawPerson(
                    canvas, sx, sy, a, unitScale, season,
                    hasUmbrella = false,
                    showShadows = showShadows,
                    scaleFactor = 0.96f,
                    isSeated = false,
                    isChild = false
                )
                AgentRole.FISHERMAN -> drawFisherman(canvas, sx, sy, a, unitScale, season, showShadows)
                AgentRole.DOG -> {
                    drawDog(canvas, sx, sy, a, unitScale, showShadows)
                    if (a.id == 30) {
                        val sz = unitScale * 1.15f
                        val dir = if (cos(a.headingRad) >= 0f) 1f else -1f
                        dogCollarX = sx + dir * 3.8f * sz
                        dogCollarY = sy - 6.0f * sz
                    }
                }
                AgentRole.CYCLIST -> drawCyclist(canvas, sx, sy, a, unitScale, showShadows)
                AgentRole.SWIMMER -> drawSwimmer(canvas, sx, sy, a, unitScale)
                AgentRole.SQUIRREL -> drawSquirrel(canvas, sx, sy, a, unitScale, showShadows)
                AgentRole.BIRD -> drawBird(canvas, sx, sy, a, unitScale, showShadows)
            }
        }

        // 3.5. Curved sagging leather leash connecting villager #0's hand to dog #30's collar
        if (dogWalkerHand != null && dogCollarX >= 0f) {
            val hx = dogWalkerHand.x
            val hy = dogWalkerHand.y
            val midX = (hx + dogCollarX) * 0.5f
            val midY = (hy + dogCollarY) * 0.5f + 6.8f * unitScale
            path.reset()
            path.moveTo(hx, hy)
            path.quadTo(midX, midY, dogCollarX, dogCollarY)
            outlinePaint.color = 0xFF4B301E.toInt()
            outlinePaint.strokeWidth = 1.05f * unitScale
            canvas.drawPath(path, outlinePaint)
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
        figurines.drawPerson(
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
            paint.color = Color.argb(dynamicShadowAlpha, 14, 24, 38)
            val sLeft = fx - 5.4f * sz + dynamicShadowOffsetX.coerceAtMost(0f) * 0.9f * sz
            val sRight = fx + 5.4f * sz + dynamicShadowOffsetX.coerceAtLeast(0f) * 0.9f * sz
            oval.set(sLeft, fy - 1.6f * sz, sRight, fy + 2.4f * sz)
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

        // Red leather collar on the leashed companion dog
        if (a.id == 30) {
            outlinePaint.color = 0xFFC63D35.toInt()
            outlinePaint.strokeWidth = 1.4f * sz
            canvas.drawLine(fx + dir * 3.1f * sz, fy - 7.0f * sz, fx + dir * 4.2f * sz, fy - 4.6f * sz, outlinePaint)
        }

        // Head + floppy ear
        canvas.drawCircle(fx + dir * 4.6f * sz, fy - 6.8f * sz, 2.7f * sz, paint)
        paint.color = if (a.variant == 0) 0xFF9C6937.toInt() else 0xFF4D3624.toInt()
        canvas.drawCircle(fx + dir * 3.4f * sz, fy - 6.2f * sz, 1.4f * sz, paint)
    }

    private fun drawCyclist(canvas: Canvas, fx: Float, fy: Float, a: WorldAgent, unitScale: Float, showShadows: Boolean) {
        val sz = unitScale * 1.15f
        val dir = if (cos(a.headingRad) >= 0f) 1f else -1f

        if (showShadows) {
            paint.color = Color.argb(dynamicShadowAlpha, 14, 24, 38)
            val sLeft = fx - 9.2f * sz + dynamicShadowOffsetX.coerceAtMost(0f) * sz
            val sRight = fx + 9.2f * sz + dynamicShadowOffsetX.coerceAtLeast(0f) * sz
            oval.set(sLeft, fy - 2f * sz, sRight, fy + 3f * sz)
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
        figurines.drawPerson(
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
            paint.color = Color.argb((dynamicShadowAlpha * 0.72f).toInt(), 14, 24, 38)
            canvas.drawCircle(fx + dynamicShadowOffsetX * 0.25f * sz, fy + 1.0f * sz, 2.5f * sz, paint)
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
            paint.color = Color.argb((dynamicShadowAlpha * weight).toInt().coerceIn(0, 110), 20, 36, 56)
            val sLeft = fx - 7.5f * sz + dynamicShadowOffsetX.coerceAtMost(0f) * 1.4f * sz
            val sRight = fx + 7.5f * sz + dynamicShadowOffsetX.coerceAtLeast(0f) * 1.4f * sz
            oval.set(sLeft, fy - 2.5f * sz, sRight, fy + 4.5f * sz)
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

    private fun drawHolidayProps(
        canvas: Canvas,
        holiday: HolidayEvent,
        mapX: (Float) -> Float,
        mapY: (Float) -> Float,
        unitScale: Float
    ) {
        when (holiday) {
            HolidayEvent.NEW_YEAR, HolidayEvent.CHRISTMAS -> {
                val px = mapX(WorldMap.centralPine.x)
                val py = mapY(WorldMap.centralPine.y) + 12f * unitScale
                val s = 4.2f * unitScale
                for (i in giftOffsetsX.indices) {
                    val gx = px + giftOffsetsX[i] * unitScale
                    val gy = py + giftOffsetsY[i] * unitScale
                    paint.color = giftColors[i]
                    canvas.drawRect(gx - s, gy - s, gx + s, gy + s * 0.7f, paint)
                    paint.color = 0xFFFFE58F.toInt()
                    canvas.drawRect(gx - 0.9f * unitScale, gy - s, gx + 0.9f * unitScale, gy + s * 0.7f, paint)
                    canvas.drawRect(gx - s, gy - 0.9f * unitScale, gx + s, gy + 0.9f * unitScale, paint)
                }
            }
            HolidayEvent.HALLOWEEN -> {
                for (idx in halloweenSpots.indices) {
                    val p = halloweenSpots[idx]
                    val px = mapX(p.x)
                    val py = mapY(p.y)
                    val glow = 0.78f + 0.22f * sin(elapsedSec * 5.2f + idx * 1.9f)
                    RenderCache.drawCircleGlow(canvas, px, py, 16f * unitScale, RenderCache.emberGlow, (120 * glow).toInt())
                    paint.color = 0xFFF27D16.toInt()
                    oval.set(px - 4.8f * unitScale, py - 3.8f * unitScale, px + 4.8f * unitScale, py + 3.2f * unitScale)
                    canvas.drawOval(oval, paint)
                    paint.color = 0xFF3E6B32.toInt()
                    canvas.drawRect(px - 0.9f * unitScale, py - 5.4f * unitScale, px + 0.9f * unitScale, py - 3.2f * unitScale, paint)
                    paint.color = 0xFFFFE57F.toInt()
                    canvas.drawCircle(px - 1.6f * unitScale, py - 0.8f * unitScale, 0.9f * unitScale, paint)
                    canvas.drawCircle(px + 1.6f * unitScale, py - 0.8f * unitScale, 0.9f * unitScale, paint)
                }
            }
            HolidayEvent.SUMMER_SOLSTICE -> {
                val bx = mapX(0.655f)
                val by = mapY(0.462f)
                val flicker = 0.82f + 0.18f * sin(elapsedSec * 12f)
                RenderCache.drawCircleGlow(canvas, bx, by, 28f * unitScale * flicker, RenderCache.emberGlow, 145)
                paint.color = 0xFFFF8C2B.toInt()
                canvas.drawCircle(bx, by - 2f * unitScale, 4.8f * unitScale * flicker, paint)
                paint.color = 0xFFFFE57F.toInt()
                canvas.drawCircle(bx, by - 3.2f * unitScale, 2.8f * unitScale * flicker, paint)

                for (idx in solsticeWreaths.indices) {
                    val w = solsticeWreaths[idx]
                    val wx = mapX(w.x) + sin(elapsedSec * 0.8f + idx * 1.7f) * 4f * unitScale
                    val wy = mapY(w.y) + cos(elapsedSec * 0.6f + idx) * 2f * unitScale
                    paint.color = 0xFF4F9D5A.toInt()
                    canvas.drawCircle(wx, wy, 3.2f * unitScale, paint)
                    paint.color = 0xFFFFE28A.toInt()
                    canvas.drawCircle(wx, wy - 0.8f * unitScale, 1.5f * unitScale, paint)
                }
            }
            HolidayEvent.DIWALI, HolidayEvent.EID -> {
                for (idx in diwaliLamps.indices) {
                    val l = diwaliLamps[idx]
                    val lx = mapX(l.x)
                    val ly = mapY(l.y)
                    val glow = 0.72f + 0.28f * sin(elapsedSec * 5.6f + idx * 1.3f)
                    RenderCache.drawCircleGlow(canvas, lx, ly, 12f * unitScale, RenderCache.warmGlow, (128 * glow).toInt())
                    paint.color = 0xFFFFE590.toInt()
                    canvas.drawCircle(lx, ly, 1.8f * unitScale, paint)
                }
            }
            HolidayEvent.EASTER -> {
                for (i in easterEggColors.indices) {
                    val p = easterEggSpots[i]
                    val sx = mapX(p.x)
                    val sy = mapY(p.y)
                    paint.color = easterEggColors[i]
                    oval.set(sx - 2.2f * unitScale, sy - 2.8f * unitScale, sx + 2.2f * unitScale, sy + 2.2f * unitScale)
                    canvas.drawOval(oval, paint)
                }
            }
            else -> Unit
        }
    }

    companion object {
        private val shelterNodes = intArrayOf(11, 12, 13, 16)
        private val porchNodes = intArrayOf(11, 12, 16)
        private val giftOffsetsX = floatArrayOf(-9f, 1f, 9f, -3f)
        private val giftOffsetsY = floatArrayOf(2f, 4f, 1f, -2f)
        private val giftColors = intArrayOf(0xFFD94343.toInt(), 0xFF3E8E63.toInt(), 0xFF3D74B8.toInt(), 0xFFE6A93C.toInt())
        private val halloweenSpots = arrayOf(
            WorldMap.Pt(0.612f, 0.488f),
            WorldMap.Pt(0.708f, 0.478f),
            WorldMap.Pt(0.678f, 0.772f),
            WorldMap.Pt(0.562f, 0.422f)
        )
        private val solsticeWreaths = arrayOf(
            WorldMap.Pt(0.18f, 0.59f),
            WorldMap.Pt(0.26f, 0.63f),
            WorldMap.Pt(0.15f, 0.65f)
        )
        private val diwaliLamps = arrayOf(
            WorldMap.Pt(0.59f, 0.50f),
            WorldMap.Pt(0.63f, 0.52f),
            WorldMap.Pt(0.68f, 0.51f),
            WorldMap.Pt(0.72f, 0.48f),
            WorldMap.Pt(0.62f, 0.42f),
            WorldMap.Pt(0.67f, 0.41f)
        )
        private val easterEggSpots = arrayOf(
            WorldMap.Pt(0.635f, 0.785f),
            WorldMap.Pt(0.652f, 0.794f),
            WorldMap.Pt(0.622f, 0.796f),
            WorldMap.Pt(0.742f, 0.806f)
        )
        private val easterEggColors = intArrayOf(
            0xFFFF8FAB.toInt(),
            0xFF90DBF4.toInt(),
            0xFFFFE066.toInt(),
            0xFF98F5E1.toInt()
        )
    }
}
