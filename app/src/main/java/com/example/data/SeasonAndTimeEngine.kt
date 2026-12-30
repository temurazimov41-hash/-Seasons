package com.example.data

import com.example.domain.AppLanguage
import com.example.domain.CalendarModel
import com.example.domain.EnvironmentState
import com.example.domain.Hemisphere
import com.example.domain.HolidayCalendar
import com.example.domain.HolidayEvent
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import com.example.domain.UserSettings
import com.example.domain.WeatherData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

object SeasonAndTimeEngine {

    private val RU_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
    private val EN_LOCALE: Locale = Locale.US

    fun resolveTimeZone(utcOffsetSeconds: Int?): TimeZone {
        return if (utcOffsetSeconds != null) {
            val clampedMs = utcOffsetSeconds.coerceIn(-64800, 64800) * 1000
            SimpleTimeZone(clampedMs, "CITY")
        } else {
            TimeZone.getDefault()
        }
    }

    fun localDayKey(
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val cal = Calendar.getInstance(resolveTimeZone(utcOffsetSeconds)).apply {
            timeInMillis = nowMillis
        }
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    data class SeasonBlend(
        val primary: Season,
        val secondary: Season,
        val blend: Float
    )

    fun resolveCalendarSeason(
        hemisphere: Hemisphere,
        model: CalendarModel,
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SeasonBlend {
        val cal = Calendar.getInstance(resolveTimeZone(utcOffsetSeconds)).apply { timeInMillis = nowMillis }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_YEAR).toFloat()

        // Shift meteorological boundaries (~day 60, 152, 244, 335) vs astronomical (~80, 172, 266, 355)
        val offset = if (model == CalendarModel.METEOROLOGICAL) 0f else 20f
        val d = ((dayOfYear - offset) % totalDays + totalDays) % totalDays

        val transitionDays = 14f // smooth 2-week seasonal transition near boundaries
        val springStart = 60f
        val summerStart = 152f
        val autumnStart = 244f
        val winterStart = 335f

        var raw = when {
            d < springStart - transitionDays -> SeasonBlend(Season.WINTER, Season.WINTER, 0f)
            d < springStart -> SeasonBlend(
                Season.WINTER,
                Season.SPRING,
                (d - (springStart - transitionDays)) / transitionDays
            )
            d < summerStart - transitionDays -> SeasonBlend(Season.SPRING, Season.SPRING, 0f)
            d < summerStart -> SeasonBlend(
                Season.SPRING,
                Season.SUMMER,
                (d - (summerStart - transitionDays)) / transitionDays
            )
            d < autumnStart - transitionDays -> SeasonBlend(Season.SUMMER, Season.SUMMER, 0f)
            d < autumnStart -> SeasonBlend(
                Season.SUMMER,
                Season.AUTUMN,
                (d - (autumnStart - transitionDays)) / transitionDays
            )
            d < winterStart - transitionDays -> SeasonBlend(Season.AUTUMN, Season.AUTUMN, 0f)
            d < winterStart -> SeasonBlend(
                Season.AUTUMN,
                Season.WINTER,
                (d - (winterStart - transitionDays)) / transitionDays
            )
            else -> SeasonBlend(Season.WINTER, Season.WINTER, 0f)
        }

        if (hemisphere == Hemisphere.SOUTHERN) {
            raw = SeasonBlend(flipSeason(raw.primary), flipSeason(raw.secondary), raw.blend)
        }
        return raw
    }

    private fun flipSeason(s: Season): Season = when (s) {
        Season.WINTER -> Season.SUMMER
        Season.SPRING -> Season.AUTUMN
        Season.SUMMER -> Season.WINTER
        Season.AUTUMN -> Season.SPRING
    }

    fun currentLocalHour(
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Float {
        val cal = Calendar.getInstance(resolveTimeZone(utcOffsetSeconds)).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        return hour + minute / 60f + second / 3600f
    }

    fun resolveTimeOfDayPhase(hour: Float, sunrise: Float, sunset: Float): TimeOfDayPhase {
        return when {
            hour < sunrise - 0.8f -> TimeOfDayPhase.NIGHT
            hour < sunrise + 0.5f -> TimeOfDayPhase.DAWN
            hour < sunrise + 2.6f -> TimeOfDayPhase.MORNING
            hour < sunset - 1.6f -> TimeOfDayPhase.DAY
            hour < sunset - 0.4f -> TimeOfDayPhase.GOLDEN_HOUR
            hour < sunset + 0.7f -> TimeOfDayPhase.SUNSET
            hour < sunset + 1.8f -> TimeOfDayPhase.DUSK
            else -> TimeOfDayPhase.NIGHT
        }
    }

    fun computeSunElevation(hour: Float, sunrise: Float, sunset: Float): Float {
        val solarNoon = (sunrise + sunset) * 0.5f
        val dayLength = (sunset - sunrise).coerceAtLeast(4f)
        return if (hour in sunrise..sunset) {
            val t = ((hour - sunrise) / dayLength).coerceIn(0f, 1f)
            sin(t * PI).toFloat()
        } else {
            val hoursFromNoon = kotlin.math.abs(hour - solarNoon)
            val nightDist = ((hoursFromNoon - dayLength * 0.5f) / (12f - dayLength * 0.5f).coerceAtLeast(1f))
                .coerceIn(0f, 1f)
            -sin(nightDist * PI * 0.5f).toFloat()
        }
    }

    fun buildEnvironmentState(
        settings: UserSettings,
        weather: WeatherData,
        batterySaverActive: Boolean = false,
        overrideSeason: Season? = null,
        overrideHour: Float? = null,
        overrideWeather: WeatherData? = null,
        smoothSeasonTransition: SeasonBlend? = null
    ): EnvironmentState {
        val activeWeather = overrideWeather ?: if (!settings.autoWeather) {
            applyWeatherConditionProfile(weather, settings.manualWeather)
        } else {
            weather
        }
        val hour = (overrideHour ?: if (!settings.autoTimeOfDay) {
            settings.manualHour
        } else {
            currentLocalHour(activeWeather.utcOffsetSeconds)
        }).coerceIn(0f, 23.99f)
        val sunrise = activeWeather.sunriseHour.coerceIn(3f, 11f)
        val sunset = activeWeather.sunsetHour.coerceIn(13f, 23f)

        val seasonBlend = when {
            smoothSeasonTransition != null -> smoothSeasonTransition
            overrideSeason != null -> SeasonBlend(overrideSeason, overrideSeason, 0f)
            !settings.autoSeason -> SeasonBlend(settings.manualSeason, settings.manualSeason, 0f)
            else -> resolveCalendarSeason(settings.hemisphere, settings.calendarModel, activeWeather.utcOffsetSeconds)
        }

        val sunElev = computeSunElevation(hour, sunrise, sunset)
        val phase = resolveTimeOfDayPhase(hour, sunrise, sunset)

        // Smooth night curve from sun elevation
        val nightFactor = smoothstep(0.18f, -0.35f, sunElev)
        val overcastBoost = (activeWeather.cloudCoverPercent / 100f) * 0.24f
        val winterCozyBoost = seasonBlend.primary.let {
            if (it == Season.WINTER || seasonBlend.secondary == Season.WINTER) 0.14f else 0f
        }
        val activeHoliday = if (!settings.enableHolidayEvents) {
            HolidayEvent.NONE
        } else if (settings.autoHoliday) {
            HolidayCalendar.detectHoliday(activeWeather.utcOffsetSeconds)
        } else {
            settings.manualHoliday
        }
        val holidayLampBoost = if (activeHoliday != HolidayEvent.NONE) 0.28f else 0f
        val warmLampFactor = (nightFactor * 1.18f + overcastBoost + winterCozyBoost + holidayLampBoost).coerceIn(0f, 1f)

        return EnvironmentState(
            primarySeason = seasonBlend.primary,
            secondarySeason = seasonBlend.secondary,
            blendFactor = seasonBlend.blend.coerceIn(0f, 1f),
            timeOfDayHour = hour,
            phase = phase,
            sunElevation = sunElev,
            nightFactor = nightFactor,
            warmLampFactor = warmLampFactor,
            weather = activeWeather,
            settings = settings,
            batterySaverActive = batterySaverActive,
            activeHoliday = activeHoliday
        )
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun formatClock(hourFloat: Float, use24Hour: Boolean): Pair<String, String> {
        val safeHour = if (hourFloat.isFinite()) hourFloat else 0f
        val totalMinutes = ((floor(safeHour.toDouble() * 60.0 + 0.01).toInt()) % 1440 + 1440) % 1440
        val h24 = totalMinutes / 60
        val m = totalMinutes % 60
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", h24, m) to ""
        } else {
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            val suffix = if (h24 < 12) "AM" else "PM"
            String.format(Locale.US, "%d:%02d", h12, m) to suffix
        }
    }

    fun formatDate(
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis(),
        language: AppLanguage = AppLanguage.RU
    ): String {
        val locale = if (language == AppLanguage.EN) EN_LOCALE else RU_LOCALE
        val pattern = if (language == AppLanguage.EN) "EEE, MMMM d" else "EEE, d MMMM"
        val fmt = SimpleDateFormat(pattern, locale)
        fmt.timeZone = resolveTimeZone(utcOffsetSeconds)
        return fmt.format(Date(nowMillis)).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(locale) else it.toString()
        }
    }

    fun resolvePresetHour(
        preset: com.example.domain.TimeOfDayPreset,
        sunrise: Float,
        sunset: Float
    ): Float = when (preset) {
        com.example.domain.TimeOfDayPreset.DAWN -> (sunrise - 0.15f).coerceIn(3f, 10.5f)
        com.example.domain.TimeOfDayPreset.MORNING -> (sunrise + 1.4f).coerceIn(5.5f, 12f)
        com.example.domain.TimeOfDayPreset.DAY -> ((sunrise + sunset) * 0.5f).coerceIn(10f, 15.5f)
        com.example.domain.TimeOfDayPreset.SUNSET -> (sunset + 0.05f).coerceIn(14f, 22f)
        com.example.domain.TimeOfDayPreset.DUSK -> (sunset + 1.2f).coerceIn(15.5f, 23f)
        com.example.domain.TimeOfDayPreset.NIGHT -> 23.2f
    }

    fun computeCloudShadowAlpha(cloudCover: Int, nightFactor: Float): Float {
        return ((cloudCover / 100f) * 0.24f * (1f - nightFactor * 0.7f)).coerceIn(0f, 0.25f)
    }

    fun applyWeatherConditionProfile(
        base: WeatherData,
        condition: com.example.domain.WeatherCondition
    ): WeatherData = base.copy(
        condition = condition,
        cloudCoverPercent = when (condition) {
            com.example.domain.WeatherCondition.CLEAR -> 8
            com.example.domain.WeatherCondition.PARTLY_CLOUDY -> 42
            com.example.domain.WeatherCondition.OVERCAST -> 86
            com.example.domain.WeatherCondition.FOG -> 92
            com.example.domain.WeatherCondition.DRIZZLE -> 88
            com.example.domain.WeatherCondition.RAIN -> 94
            com.example.domain.WeatherCondition.SNOW -> 90
            com.example.domain.WeatherCondition.STORM -> 98
        },
        windSpeedKmh = when (condition) {
            com.example.domain.WeatherCondition.STORM -> 36.0
            com.example.domain.WeatherCondition.RAIN -> 22.0
            com.example.domain.WeatherCondition.SNOW -> 16.0
            com.example.domain.WeatherCondition.FOG -> 5.0
            else -> 10.0
        },
        precipitationMm = when (condition) {
            com.example.domain.WeatherCondition.STORM -> 4.8
            com.example.domain.WeatherCondition.RAIN -> 2.4
            com.example.domain.WeatherCondition.SNOW -> 1.4
            com.example.domain.WeatherCondition.DRIZZLE -> 0.5
            else -> 0.0
        }
    )

    /**
     * Computes real astronomical lunar synodic phase (0.0 = New Moon, 0.25 = First Quarter,
     * 0.5 = Full Moon, 0.75 = Last Quarter) using reference new moon 2000-01-06 18:14 UTC.
     */
    fun computeMoonPhase(nowMillis: Long = System.currentTimeMillis()): Float {
        val synodicDays = 29.53058867
        val epochMs = 947182440000L // 2000-01-06T18:14:00Z
        val daysSince = (nowMillis - epochMs) / 86_400_000.0
        val phase = ((daysSince % synodicDays) + synodicDays) % synodicDays / synodicDays
        return phase.toFloat()
    }

    /**
     * Converts meteorological wind direction (degrees FROM which wind blows: 0=N, 90=E, 180=S, 270=W)
     * into horizontal screen blow direction (-1.0 = blows left, +1.0 = blows right).
     */
    fun computeWindDriftX(windDirectionDeg: Double): Float {
        val blowTowardRad = Math.toRadians((windDirectionDeg + 180.0) % 360.0)
        val raw = sin(blowTowardRad).toFloat()
        // Keep slight readable slant even during pure north/south winds
        return if (kotlin.math.abs(raw) < 0.18f) {
            if (raw >= 0f) 0.18f else -0.18f
        } else raw
    }

    /**
     * True only on exact winter holiday dates (Dec 25, Dec 31, Jan 1, Jan 7) in the selected city's local date.
     */
    fun isHolidayWinterPeriod(
        utcOffsetSeconds: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val cal = Calendar.getInstance(resolveTimeZone(utcOffsetSeconds)).apply { timeInMillis = nowMillis }
        val month = cal.get(Calendar.MONTH) // 0=Jan, 11=Dec
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return (month == Calendar.DECEMBER && (day == 25 || day == 31)) ||
            (month == Calendar.JANUARY && (day == 1 || day == 7))
    }

    fun ambientWave(timeSec: Float, freq: Float, phase: Float): Float {
        return cos((timeSec * freq + phase).toDouble()).toFloat()
    }
}
