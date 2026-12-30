package com.example.domain

import java.util.Calendar
import java.util.SimpleTimeZone
import java.util.TimeZone

/**
 * All well-known seasonal, cultural, and festive holidays celebrated by the miniature village.
 * Each holiday drives unique lighting palettes, garlands, fireworks, floating effects,
 * festive props, headwear/hand props, and joyful villager animations.
 */
enum class HolidayEvent(
    val labelRu: String,
    val shortLabelRu: String,
    val subtitleRu: String,
    val accentColor: Int,
    val palette: IntArray,
    val preferredHourHint: Float = 21.5f
) {
    NONE(
        labelRu = "Нет",
        shortLabelRu = "Нет",
        subtitleRu = "Обычный спокойный день",
        accentColor = 0xFFFFD87A.toInt(),
        palette = intArrayOf(0xFFFFD87A.toInt(), 0xFFFFAE62.toInt())
    ),
    NEW_YEAR(
        labelRu = "Новый год",
        shortLabelRu = "Новый год",
        subtitleRu = "Салюты, гирлянды, подарки и хоровод",
        accentColor = 0xFFFFD86B.toInt(),
        palette = intArrayOf(0xFFFFD86B.toInt(), 0xFFFF5E5B.toInt(), 0xFF66E298.toInt(), 0xFF6EC8FF.toInt()),
        preferredHourHint = 22.8f
    ),
    CHRISTMAS(
        labelRu = "Рождество",
        shortLabelRu = "Рождество",
        subtitleRu = "Звезда на ёлке, свечи, подарки и золотые огни",
        accentColor = 0xFFFFD27D.toInt(),
        palette = intArrayOf(0xFFFFD27D.toInt(), 0xFFD94A4A.toInt(), 0xFF4CA873.toInt(), 0xFFFFF2CF.toInt()),
        preferredHourHint = 21.5f
    ),
    VALENTINES(
        labelRu = "День святого Валентина",
        shortLabelRu = "Валентин",
        subtitleRu = "Парящие сердца, розовые гирлянды и искорки",
        accentColor = 0xFFFF7AA2.toInt(),
        palette = intArrayOf(0xFFFF5C8A.toInt(), 0xFFFF9EBB.toInt(), 0xFFFFE5EC.toInt(), 0xFFE63963.toInt()),
        preferredHourHint = 20.5f
    ),
    WOMENS_DAY(
        labelRu = "8 Марта",
        shortLabelRu = "8 Марта",
        subtitleRu = "Букеты мимозы, лепестки и весенний салют",
        accentColor = 0xFFFFB5C8.toInt(),
        palette = intArrayOf(0xFFFFB5C8.toInt(), 0xFFFFE066.toInt(), 0xFFC79BFF.toInt(), 0xFF9BE7C4.toInt()),
        preferredHourHint = 17.8f
    ),
    NAVRUZ(
        labelRu = "Навруз",
        shortLabelRu = "Навруз",
        subtitleRu = "Весенний хоровод, конфетти и изумрудный салют",
        accentColor = 0xFF5CE1A6.toInt(),
        palette = intArrayOf(0xFF5CE1A6.toInt(), 0xFFFFD166.toInt(), 0xFF4CC9F0.toInt(), 0xFFFF9ECD.toInt()),
        preferredHourHint = 19.2f
    ),
    EASTER(
        labelRu = "Пасха",
        shortLabelRu = "Пасха",
        subtitleRu = "Пастельные гирлянды, крашенки и весенние искры",
        accentColor = 0xFFFFD6A5.toInt(),
        palette = intArrayOf(0xFFFFADAD.toInt(), 0xFFFFD6A5.toInt(), 0xFFCAFFBF.toInt(), 0xFFA0C4FF.toInt()),
        preferredHourHint = 14.5f
    ),
    VICTORY_DAY(
        labelRu = "День Победы",
        shortLabelRu = "9 Мая",
        subtitleRu = "Торжественный салют, огни и радостная площадь",
        accentColor = 0xFFFF6B57.toInt(),
        palette = intArrayOf(0xFFFF4D4D.toInt(), 0xFFFFD166.toInt(), 0xFFFFF3CC.toInt(), 0xFFFF8C42.toInt()),
        preferredHourHint = 22.0f
    ),
    SUMMER_SOLSTICE(
        labelRu = "Иван Купала",
        shortLabelRu = "Купала",
        subtitleRu = "Костёр на площади, огоньки на воде и фонарики",
        accentColor = 0xFFFFB74D.toInt(),
        palette = intArrayOf(0xFFFFB74D.toInt(), 0xFFFF7043.toInt(), 0xFFFFE082.toInt(), 0xFF81C784.toInt()),
        preferredHourHint = 21.8f
    ),
    HALLOWEEN(
        labelRu = "Хэллоуин",
        shortLabelRu = "Хэллоуин",
        subtitleRu = "Светящиеся тыквы, колпаки и мистические огни",
        accentColor = 0xFFFF8A33.toInt(),
        palette = intArrayOf(0xFFFF8A33.toInt(), 0xFF9B5DE5.toInt(), 0xFFFFD166.toInt(), 0xFF7AE582.toInt()),
        preferredHourHint = 21.2f
    ),
    DIWALI(
        labelRu = "Дивали",
        shortLabelRu = "Дивали",
        subtitleRu = "Фестиваль огней, лампадки и небесные фонарики",
        accentColor = 0xFFFFC857.toInt(),
        palette = intArrayOf(0xFFFFC857.toInt(), 0xFFFF6B35.toInt(), 0xFFFF4D9E.toInt(), 0xFF72EFDD.toInt()),
        preferredHourHint = 21.5f
    ),
    EID(
        labelRu = "Байрам",
        shortLabelRu = "Байрам",
        subtitleRu = "Изумрудные и золотые фонарики, салют и радость",
        accentColor = 0xFF4AD69D.toInt(),
        palette = intArrayOf(0xFF4AD69D.toInt(), 0xFFFFD166.toInt(), 0xFF38BDF8.toInt(), 0xFFFFF3CC.toInt()),
        preferredHourHint = 21.0f
    ),
    FESTIVAL(
        labelRu = "День города / Праздник",
        shortLabelRu = "Праздник",
        subtitleRu = "Большие салюты, шарики, конфетти и танцы",
        accentColor = 0xFFFFD166.toInt(),
        palette = intArrayOf(0xFFFFD166.toInt(), 0xFFFF595E.toInt(), 0xFF1982C4.toInt(), 0xFF8AC926.toInt(), 0xFFFF85A1.toInt()),
        preferredHourHint = 21.8f
    );

    val isFloatingLanternHoliday: Boolean
        get() = this == SUMMER_SOLSTICE || this == DIWALI || this == EID

    val isCircleDanceHoliday: Boolean
        get() = this == NEW_YEAR || this == NAVRUZ || this == SUMMER_SOLSTICE || this == FESTIVAL

    val isConfettiHoliday: Boolean
        get() = this == NEW_YEAR || this == FESTIVAL || this == VICTORY_DAY || this == NAVRUZ || this == EASTER

    val hasSantaHat: Boolean
        get() = this == NEW_YEAR || this == CHRISTMAS

    val hasFireworksAtNight: Boolean
        get() = this != NONE && this != VALENTINES
}

object HolidayCalendar {

    /**
     * Automatically detects a well-known holiday from the selected city's local date,
     * including accurate lookup windows for floating lunar holidays (Easter, Diwali, Eid 2025–2030).
     */
    fun detectHoliday(
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): HolidayEvent {
        val tz = if (utcOffsetSeconds != null) {
            SimpleTimeZone(utcOffsetSeconds.coerceIn(-64800, 64800) * 1000, "CITY")
        } else {
            TimeZone.getDefault()
        }
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1 // 1..12
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val mmdd = month * 100 + day

        // Fixed-date major holidays
        return when {
            mmdd in 1227..1231 || mmdd in 101..105 -> HolidayEvent.NEW_YEAR
            mmdd in 106..108 || mmdd in 1224..1226 -> HolidayEvent.CHRISTMAS
            mmdd in 213..215 -> HolidayEvent.VALENTINES
            mmdd in 307..309 -> HolidayEvent.WOMENS_DAY
            mmdd in 320..322 -> HolidayEvent.NAVRUZ
            mmdd in 508..510 -> HolidayEvent.VICTORY_DAY
            mmdd in 621..624 -> HolidayEvent.SUMMER_SOLSTICE
            mmdd in 1028..1101 -> HolidayEvent.HALLOWEEN
            isInWindow(year, month, day, EASTER_DATES) -> HolidayEvent.EASTER
            isInWindow(year, month, day, EID_DATES) -> HolidayEvent.EID
            isInWindow(year, month, day, DIWALI_DATES) -> HolidayEvent.DIWALI
            mmdd in 1220..1223 || mmdd in 109..110 -> HolidayEvent.NEW_YEAR
            else -> HolidayEvent.NONE
        }
    }

    private fun isInWindow(year: Int, month: Int, day: Int, table: Map<Int, List<Pair<Int, Int>>>): Boolean {
        val entries = table[year] ?: return false
        val target = month * 31 + day
        return entries.any { (m, d) ->
            kotlin.math.abs((m * 31 + d) - target) <= 1
        }
    }

    // Approximate Orthodox / Spring Easter celebration windows (2025-2030)
    private val EASTER_DATES = mapOf(
        2025 to listOf(4 to 20),
        2026 to listOf(4 to 12),
        2027 to listOf(5 to 2),
        2028 to listOf(4 to 16),
        2029 to listOf(4 to 8),
        2030 to listOf(4 to 28)
    )

    // Eid al-Fitr & Eid al-Adha windows (2025-2030)
    private val EID_DATES = mapOf(
        2025 to listOf(3 to 30, 6 to 6),
        2026 to listOf(3 to 20, 5 to 27),
        2027 to listOf(3 to 9, 5 to 16),
        2028 to listOf(2 to 26, 5 to 5),
        2029 to listOf(2 to 14, 4 to 24),
        2030 to listOf(2 to 4, 4 to 13)
    )

    // Diwali festival of lights windows (2025-2030)
    private val DIWALI_DATES = mapOf(
        2025 to listOf(10 to 20),
        2026 to listOf(11 to 8),
        2027 to listOf(10 to 29),
        2028 to listOf(10 to 17),
        2029 to listOf(11 to 5),
        2030 to listOf(10 to 26)
    )
}
