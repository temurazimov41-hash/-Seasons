package com.example.domain

import kotlin.math.roundToInt

enum class AppLanguage(val labelNative: String, val shortCode: String, val bcp47: String) {
    RU("Русский", "RU", "ru-RU"),
    EN("English", "EN", "en-US")
}

enum class Season(val labelRu: String, val accentHex: Long) {
    WINTER("Зима", 0xFF9ACAE2),
    SPRING("Весна", 0xFF77B49B),
    SUMMER("Лето", 0xFFF3B562),
    AUTUMN("Осень", 0xFFE07A4F)
}

enum class Hemisphere(val labelRu: String) {
    NORTHERN("Северное"),
    SOUTHERN("Южное")
}

enum class CalendarModel(val labelRu: String) {
    METEOROLOGICAL("Метеорологическая"),
    ASTRONOMICAL("Астрономическая")
}

enum class WeatherCondition(val labelRu: String) {
    CLEAR("Ясно"),
    PARTLY_CLOUDY("Облачно с прояснениями"),
    OVERCAST("Пасмурно"),
    FOG("Туман"),
    DRIZZLE("Морось"),
    RAIN("Дождь"),
    SNOW("Снег"),
    STORM("Гроза");

    val hasRain: Boolean
        get() = this == DRIZZLE || this == RAIN || this == STORM

    val hasSnow: Boolean
        get() = this == SNOW
}

enum class TemperatureUnit(val symbol: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F");

    fun format(celsius: Double): String {
        val value = if (this == CELSIUS) celsius else celsius * 9.0 / 5.0 + 32.0
        val rounded = value.roundToInt()
        val prefix = if (rounded > 0) "+" else ""
        return "$prefix$rounded°"
    }
}

enum class TimeOfDayPhase(val labelRu: String) {
    DAWN("Рассвет"),
    MORNING("Утро"),
    DAY("День"),
    GOLDEN_HOUR("Предзакат"),
    SUNSET("Закат"),
    DUSK("Сумерки"),
    NIGHT("Ночь")
}

enum class TimeOfDayPreset(val labelRu: String, val defaultHour: Float) {
    DAWN("Рассвет", 6.2f),
    MORNING("Утро", 8.8f),
    DAY("День", 13.0f),
    SUNSET("Закат", 18.2f),
    DUSK("Сумерки", 19.6f),
    NIGHT("Ночь", 23.0f)
}

enum class QualityProfile(
    val labelRu: String,
    val subtitleRu: String,
    val targetFps: Int,
    val particleScale: Float,
    val enableSoftShadows: Boolean,
    val sampleSize: Int
) {
    AUTO("Авто", "Адаптация к батарее", 24, 0.85f, true, 1),
    ECO("Экономичный", "15 FPS · минимум энергии", 15, 0.45f, false, 2),
    STANDARD("Стандартный", "24 FPS · баланс качества", 24, 0.80f, true, 1),
    HIGH("Высокий", "30 FPS · максимум деталей", 30, 1.0f, true, 1)
}

data class CityOption(
    val name: String,
    val region: String,
    val latitude: Double,
    val longitude: Double
) {
    companion object {
        val defaultCity = CityOption("Москва", "Россия", 55.7558, 37.6173)

        val presets = listOf(
            CityOption("Москва", "Россия", 55.7558, 37.6173),
            CityOption("Санкт-Петербург", "Россия", 59.9343, 30.3351),
            CityOption("Казань", "Россия", 55.7961, 49.1064),
            CityOption("Екатеринбург", "Россия", 56.8389, 60.6057),
            CityOption("Новосибирск", "Россия", 55.0084, 82.9357),
            CityOption("Сочи", "Россия", 43.6028, 39.7342),
            CityOption("Калининград", "Россия", 54.7104, 20.4522),
            CityOption("Минск", "Беларусь", 53.9045, 27.5615),
            CityOption("Алматы", "Казахстан", 43.2220, 76.8512),
            CityOption("Ташкент", "Узбекистан", 41.2995, 69.2401),
            CityOption("Рейкьявик", "Исландия", 64.1466, -21.9426),
            CityOption("Цюрих", "Швейцария", 47.3769, 8.5417)
        )
    }
}

data class WeatherData(
    val cityName: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val condition: WeatherCondition,
    val precipitationMm: Double,
    val cloudCoverPercent: Int,
    val windSpeedKmh: Double,
    val windDirectionDeg: Double = 245.0,
    val humidityPercent: Int,
    val pressureHpa: Int,
    val visibilityKm: Double,
    val sunriseHour: Float,
    val sunsetHour: Float,
    val updatedAtMillis: Long,
    val isCachedOffline: Boolean = false,
    val utcOffsetSeconds: Int? = null
) {
    val hasData: Boolean
        get() = updatedAtMillis > 0L

    companion object {
        fun initialEmpty(city: CityOption): WeatherData = WeatherData(
            cityName = city.name,
            latitude = city.latitude,
            longitude = city.longitude,
            temperatureC = 0.0,
            feelsLikeC = 0.0,
            condition = WeatherCondition.CLEAR,
            precipitationMm = 0.0,
            cloudCoverPercent = 0,
            windSpeedKmh = 0.0,
            windDirectionDeg = 245.0,
            humidityPercent = 0,
            pressureHpa = 0,
            visibilityKm = 0.0,
            sunriseHour = 7.0f,
            sunsetHour = 18.0f,
            updatedAtMillis = 0L,
            isCachedOffline = false,
            utcOffsetSeconds = null
        )
    }
}

data class UserSettings(
    val city: CityOption = CityOption.defaultCity,
    val autoSeason: Boolean = true,
    val manualSeason: Season = Season.WINTER,
    val autoWeather: Boolean = true,
    val manualWeather: WeatherCondition = WeatherCondition.SNOW,
    val autoTimeOfDay: Boolean = true,
    val manualHour: Float = 13.0f,
    val hemisphere: Hemisphere = Hemisphere.NORTHERN,
    val calendarModel: CalendarModel = CalendarModel.METEOROLOGICAL,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val use24HourClock: Boolean = true,
    val showDate: Boolean = true,
    val showCity: Boolean = true,
    val showExtraMetrics: Boolean = true,
    val clockTextLight: Boolean = true,
    val enableSnow: Boolean = true,
    val enableRain: Boolean = true,
    val enableFog: Boolean = true,
    val enableReflections: Boolean = true,
    val enableShadows: Boolean = true,
    val enableDepthBlur: Boolean = true,
    val enableParallax: Boolean = true,
    val enableTouchEffects: Boolean = true,
    val enableHolidayEvents: Boolean = true,
    val autoHoliday: Boolean = true,
    val manualHoliday: HolidayEvent = HolidayEvent.NONE,
    val particleDensity: Float = 0.85f,
    val qualityProfile: QualityProfile = QualityProfile.STANDARD,
    val enableAmbientSound: Boolean = true,
    val enableSleighBells: Boolean = true,
    val soundVolume: Float = 0.55f,
    val bellsVolume: Float = 0.35f,
    val language: AppLanguage = AppLanguage.RU
)

data class EnvironmentState(
    val primarySeason: Season,
    val secondarySeason: Season,
    val blendFactor: Float, // 0f = 100% primarySeason, 1f = 100% secondarySeason
    val timeOfDayHour: Float, // 0f..24f
    val phase: TimeOfDayPhase,
    val sunElevation: Float, // -1f (midnight) .. +1f (noon)
    val nightFactor: Float, // 0f (day) .. 1f (deep night)
    val warmLampFactor: Float, // 0f (bright noon) .. 1f (night/dusk/overcast)
    val weather: WeatherData,
    val settings: UserSettings,
    val batterySaverActive: Boolean = false,
    val activeHoliday: HolidayEvent = HolidayEvent.NONE
) {
    fun seasonWeight(season: Season): Float = when {
        primarySeason == season && secondarySeason == season -> 1f
        primarySeason == season -> (1f - blendFactor).coerceIn(0f, 1f)
        secondarySeason == season -> blendFactor.coerceIn(0f, 1f)
        else -> 0f
    }

    val effectiveQuality: QualityProfile
        get() = when {
            batterySaverActive -> QualityProfile.ECO
            settings.qualityProfile == QualityProfile.AUTO -> QualityProfile.STANDARD
            else -> settings.qualityProfile
        }
}

sealed interface WorldEvent {
    data class WeatherUpdated(val weather: WeatherData) : WorldEvent
    data class SeasonChanged(val season: Season) : WorldEvent
    data class TimeOfDayChanged(val phase: TimeOfDayPhase) : WorldEvent
    data class BatterySaverEnabled(val enabled: Boolean) : WorldEvent
    data class WallpaperVisibilityChanged(val visible: Boolean) : WorldEvent
    data class UserSettingsChanged(val settings: UserSettings) : WorldEvent
    data object NetworkUnavailable : WorldEvent
    data class RenderQualityChanged(val profile: QualityProfile) : WorldEvent
}

data class DiagnosticsSnapshot(
    val fps: Int = 0,
    val activeCharacters: Int = 0,
    val activeParticles: Int = 0,
    val effectiveProfile: QualityProfile = QualityProfile.STANDARD,
    val lastWeatherSyncMillis: Long = 0L,
    val isOfflineCache: Boolean = false,
    val memoryMb: Int = 0
)
