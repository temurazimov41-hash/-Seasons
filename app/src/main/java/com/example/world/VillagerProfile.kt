package com.example.world

import com.example.domain.Season
import kotlin.random.Random

enum class VillagerPersonality(
    val speedFactor: Float,
    val pauseChance: Float,
    val nightSleepThreshold: Float,
    val shelterOnRain: Boolean,
    val socialChance: Float
) {
    EARLY_BIRD(
        speedFactor = 1.16f,
        pauseChance = 0.22f,
        nightSleepThreshold = 0.72f,
        shelterOnRain = false,
        socialChance = 0.35f
    ),
    STROLLER(
        speedFactor = 0.86f,
        pauseChance = 0.44f,
        nightSleepThreshold = 0.78f,
        shelterOnRain = false,
        socialChance = 0.45f
    ),
    SOCIALIZER(
        speedFactor = 1.02f,
        pauseChance = 0.34f,
        nightSleepThreshold = 0.84f,
        shelterOnRain = false,
        socialChance = 0.82f
    ),
    HOMEBODY(
        speedFactor = 0.96f,
        pauseChance = 0.30f,
        nightSleepThreshold = 0.64f,
        shelterOnRain = true,
        socialChance = 0.28f
    ),
    EXPLORER(
        speedFactor = 1.14f,
        pauseChance = 0.18f,
        nightSleepThreshold = 0.82f,
        shelterOnRain = false,
        socialChance = 0.30f
    ),
    CARETAKER(
        speedFactor = 0.94f,
        pauseChance = 0.38f,
        nightSleepThreshold = 0.76f,
        shelterOnRain = true,
        socialChance = 0.50f
    )
}

enum class HairStyle {
    SHORT, BOB, BUN, LONG, CURLY, SIDES
}

enum class WinterHatType {
    POM_BEANIE, USHANKA, KNIT_TOQUE
}

enum class SummerHatType {
    STRAW_SUN, CAP, NONE
}

enum class SpringAutumnHatType {
    BERET, FLAT_CAP, NONE
}

enum class OuterwearStyle {
    PUFFER, WOOL_OVERCOAT, PARKA
}

enum class MicroEventType {
    NONE,
    GREET_NEIGHBOR,
    DRINK_WARM_CUP,
    FEED_BIRDS,
    WARM_HANDS_LAMP,
    BRUSH_SNOW,
    HOLD_HAT_WIND,
    SWEEP_PORCH
}

/**
 * Procedurally generated, persistent appearance & personality blueprint for each villager.
 * Created once per agent so zero allocations occur during rendering.
 */
data class VillagerAppearance(
    val personality: VillagerPersonality,
    val buildScale: Float,
    val shoulderScale: Float,
    val skinTone: Int,
    val hairColor: Int,
    val hairStyle: HairStyle,
    val hasBeard: Boolean,
    val hasGlasses: Boolean,
    val hasBackpack: Boolean,
    val outerwearStyle: OuterwearStyle,
    val winterCoatColor: Int,
    val springCoatColor: Int,
    val summerOutfitColor: Int,
    val autumnCoatColor: Int,
    val scarfColor: Int,
    val scarfStripeColor: Int,
    val winterHatColor: Int,
    val springAutumnHatColor: Int,
    val winterHatType: WinterHatType,
    val summerHatType: SummerHatType,
    val springAutumnHatType: SpringAutumnHatType,
    val pantsColor: Int,
    val summerPantsColor: Int,
    val bootColor: Int,
    val umbrellaColor: Int,
    val prefersLantern: Boolean
) {
    fun coatColorFor(season: Season): Int = when (season) {
        Season.WINTER -> winterCoatColor
        Season.SPRING -> springCoatColor
        Season.SUMMER -> summerOutfitColor
        Season.AUTUMN -> autumnCoatColor
    }
}

object VillagerGenerator {

    private val skinTones = intArrayOf(
        0xFFF6D6BD.toInt(),
        0xFFF0C7A7.toInt(),
        0xFFE4B18D.toInt(),
        0xFFD19A72.toInt(),
        0xFFF8DECB.toInt()
    )

    private val hairColors = intArrayOf(
        0xFF3E291C.toInt(), // espresso
        0xFF231D1A.toInt(), // charcoal black
        0xFF7D502E.toInt(), // warm chestnut
        0xFFC29048.toInt(), // golden blonde
        0xFF8C432B.toInt(), // auburn
        0xFF9A9A96.toInt()  // silver grey
    )

    private val winterCoats = intArrayOf(
        0xFFB53B38.toInt(), 0xFF2E5D88.toInt(), 0xFF39664C.toInt(),
        0xFFC97B2E.toInt(), 0xFF6B486E.toInt(), 0xFF3B6678.toInt(),
        0xFF9C4B3B.toInt(), 0xFF4F5D75.toInt(), 0xFF733E4A.toInt(),
        0xFF365446.toInt()
    )

    private val springCoats = intArrayOf(
        0xFFE09E48.toInt(), 0xFF4C969A.toInt(), 0xFFD4647B.toInt(),
        0xFF6B9E6E.toInt(), 0xFF5376AD.toInt(), 0xFFAE795B.toInt(),
        0xFF8F7EB3.toInt(), 0xFFD88C54.toInt()
    )

    private val summerOutfits = intArrayOf(
        0xFFF0C64D.toInt(), 0xFF3FA8A0.toInt(), 0xFFE86F50.toInt(),
        0xFF65A8DE.toInt(), 0xFFE8EDF2.toInt(), 0xFF7FB56E.toInt(),
        0xFFE68CA5.toInt(), 0xFFED9A4A.toInt()
    )

    private val autumnCoats = intArrayOf(
        0xFFC4562B.toInt(), 0xFF9C3530.toInt(), 0xFFB8842E.toInt(),
        0xFF435D4B.toInt(), 0xFF6B4F3E.toInt(), 0xFF7E4A62.toInt(),
        0xFF4E6270.toInt(), 0xFFA66B37.toInt()
    )

    private val scarves = intArrayOf(
        0xFFF2D69B.toInt(), 0xFFE05A47.toInt(), 0xFF9EC5E6.toInt(),
        0xFFE9E2CF.toInt(), 0xFF89C298.toInt(), 0xFFD98CB3.toInt()
    )

    private val hats = intArrayOf(
        0xFFD64B41.toInt(), 0xFF335B7D.toInt(), 0xFFE3A842.toInt(),
        0xFF5B4A68.toInt(), 0xFF47785B.toInt(), 0xFF8C4E3A.toInt()
    )

    private val pants = intArrayOf(
        0xFF28323D.toInt(), 0xFF3B322C.toInt(), 0xFF34414F.toInt(), 0xFF443A35.toInt()
    )

    private val summerPants = intArrayOf(
        0xFF4B6780.toInt(), 0xFF8A7761.toInt(), 0xFF53695C.toInt(), 0xFF6B7785.toInt()
    )

    private val boots = intArrayOf(
        0xFF3E2A1E.toInt(), 0xFF242A33.toInt(), 0xFF593825.toInt()
    )

    private val umbrellas = intArrayOf(
        0xFFE05242.toInt(), 0xFF3976AE.toInt(), 0xFFE5AE3E.toInt(),
        0xFF4A9475.toInt(), 0xFF8C5BA8.toInt()
    )

    fun generate(
        id: Int,
        role: AgentRole,
        variant: Int,
        seed: Long = 2026L
    ): VillagerAppearance {
        val r = Random(seed + id * 7919L + variant * 131L)
        val isChild = role == AgentRole.CHILD
        val personality = when {
            role == AgentRole.FISHERMAN -> VillagerPersonality.STROLLER
            role == AgentRole.VILLAGER && id == 0 -> VillagerPersonality.EARLY_BIRD // Dog walker
            role == AgentRole.VILLAGER && (id == 5 || id == 6) -> VillagerPersonality.SOCIALIZER // Talking pair
            role == AgentRole.VILLAGER && id == 3 -> VillagerPersonality.CARETAKER // Plaza caretaker w/ lantern
            role == AgentRole.VILLAGER && id == 7 -> VillagerPersonality.HOMEBODY // Evening lantern neighbor
            else -> VillagerPersonality.entries[r.nextInt(VillagerPersonality.entries.size)]
        }

        val hairStyles = HairStyle.entries
        val hairStyle = if (isChild) {
            listOf(HairStyle.SHORT, HairStyle.BOB, HairStyle.CURLY)[r.nextInt(3)]
        } else {
            hairStyles[r.nextInt(hairStyles.size)]
        }
        val hairColor = if (isChild && hairColors[r.nextInt(hairColors.size)] == hairColors[5]) {
            hairColors[r.nextInt(5)]
        } else {
            hairColors[r.nextInt(hairColors.size)]
        }

        val scarf = scarves[r.nextInt(scarves.size)]
        val stripe = scarves[(r.nextInt(scarves.size - 1) + 1 + scarves.indexOf(scarf)) % scarves.size]

        val outerwear = OuterwearStyle.entries[r.nextInt(OuterwearStyle.entries.size)]
        val hasBackpack = when {
            role == AgentRole.SKATER || role == AgentRole.SEATED_VILLAGER -> false
            personality == VillagerPersonality.EXPLORER -> true
            isChild -> r.nextFloat() < 0.45f
            else -> outerwear == OuterwearStyle.PARKA && r.nextFloat() < 0.65f
        }

        return VillagerAppearance(
            personality = personality,
            buildScale = 0.92f + r.nextFloat() * 0.16f,
            shoulderScale = 0.93f + r.nextFloat() * 0.15f,
            skinTone = skinTones[r.nextInt(skinTones.size)],
            hairColor = hairColor,
            hairStyle = hairStyle,
            hasBeard = !isChild && r.nextFloat() < 0.24f &&
                (hairStyle == HairStyle.SHORT || hairStyle == HairStyle.SIDES || hairStyle == HairStyle.CURLY),
            hasGlasses = !isChild && r.nextFloat() < 0.22f,
            hasBackpack = hasBackpack,
            outerwearStyle = outerwear,
            winterCoatColor = winterCoats[r.nextInt(winterCoats.size)],
            springCoatColor = springCoats[r.nextInt(springCoats.size)],
            summerOutfitColor = summerOutfits[r.nextInt(summerOutfits.size)],
            autumnCoatColor = autumnCoats[r.nextInt(autumnCoats.size)],
            scarfColor = scarf,
            scarfStripeColor = stripe,
            winterHatColor = hats[r.nextInt(hats.size)],
            springAutumnHatColor = hats[r.nextInt(hats.size)],
            winterHatType = if (isChild) WinterHatType.POM_BEANIE else WinterHatType.entries[r.nextInt(WinterHatType.entries.size)],
            summerHatType = SummerHatType.entries[r.nextInt(SummerHatType.entries.size)],
            springAutumnHatType = SpringAutumnHatType.entries[r.nextInt(SpringAutumnHatType.entries.size)],
            pantsColor = pants[r.nextInt(pants.size)],
            summerPantsColor = summerPants[r.nextInt(summerPants.size)],
            bootColor = boots[r.nextInt(boots.size)],
            umbrellaColor = umbrellas[r.nextInt(umbrellas.size)],
            prefersLantern = (role == AgentRole.VILLAGER) && (id == 3 || id == 7 || personality == VillagerPersonality.HOMEBODY)
        )
    }
}
