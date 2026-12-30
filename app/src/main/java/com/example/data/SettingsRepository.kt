package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppLanguage
import com.example.domain.CalendarModel
import com.example.domain.CityOption
import com.example.domain.Hemisphere
import com.example.domain.HolidayEvent
import com.example.domain.QualityProfile
import com.example.domain.Season
import com.example.domain.TemperatureUnit
import com.example.domain.UserSettings
import com.example.domain.WeatherCondition
import com.example.domain.WeatherData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.livingSeasonsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "living_seasons_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CITY_NAME = stringPreferencesKey("city_name")
        val CITY_REGION = stringPreferencesKey("city_region")
        val CITY_LAT = doublePreferencesKey("city_lat")
        val CITY_LON = doublePreferencesKey("city_lon")

        val AUTO_SEASON = booleanPreferencesKey("auto_season")
        val MANUAL_SEASON = stringPreferencesKey("manual_season")
        val AUTO_WEATHER = booleanPreferencesKey("auto_weather")
        val MANUAL_WEATHER = stringPreferencesKey("manual_weather")
        val AUTO_TIME_OF_DAY = booleanPreferencesKey("auto_time_of_day")
        val MANUAL_HOUR = floatPreferencesKey("manual_hour")
        val HEMISPHERE = stringPreferencesKey("hemisphere")
        val CALENDAR_MODEL = stringPreferencesKey("calendar_model")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")

        val USE_24H = booleanPreferencesKey("use_24h")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val SHOW_CITY = booleanPreferencesKey("show_city")
        val SHOW_EXTRA = booleanPreferencesKey("show_extra")
        val CLOCK_LIGHT = booleanPreferencesKey("clock_light")

        val ENABLE_SNOW = booleanPreferencesKey("enable_snow")
        val ENABLE_RAIN = booleanPreferencesKey("enable_rain")
        val ENABLE_FOG = booleanPreferencesKey("enable_fog")
        val ENABLE_REFLECTIONS = booleanPreferencesKey("enable_reflections")
        val ENABLE_SHADOWS = booleanPreferencesKey("enable_shadows")
        val ENABLE_DEPTH_BLUR = booleanPreferencesKey("enable_depth_blur")
        val ENABLE_PARALLAX = booleanPreferencesKey("enable_parallax")
        val ENABLE_TOUCH_FX = booleanPreferencesKey("enable_touch_fx")
        val ENABLE_HOLIDAY_EVENTS = booleanPreferencesKey("enable_holiday_events")
        val AUTO_HOLIDAY = booleanPreferencesKey("auto_holiday")
        val MANUAL_HOLIDAY = stringPreferencesKey("manual_holiday")
        val PARTICLE_DENSITY = floatPreferencesKey("particle_density")
        val QUALITY_PROFILE = stringPreferencesKey("quality_profile")

        val ENABLE_SOUND = booleanPreferencesKey("enable_sound")
        val ENABLE_BELLS = booleanPreferencesKey("enable_bells")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val BELLS_VOLUME = floatPreferencesKey("bells_volume")
        val APP_LANGUAGE = stringPreferencesKey("app_language")

        // Cached weather
        val W_CITY = stringPreferencesKey("w_city")
        val W_LAT = doublePreferencesKey("w_lat")
        val W_LON = doublePreferencesKey("w_lon")
        val W_TEMP = doublePreferencesKey("w_temp")
        val W_FEELS = doublePreferencesKey("w_feels")
        val W_COND = stringPreferencesKey("w_cond")
        val W_PRECIP = doublePreferencesKey("w_precip")
        val W_CLOUD = intPreferencesKey("w_cloud")
        val W_WIND = doublePreferencesKey("w_wind")
        val W_WIND_DIR = doublePreferencesKey("w_wind_dir")
        val W_HUMID = intPreferencesKey("w_humid")
        val W_PRESSURE = intPreferencesKey("w_pressure")
        val W_VIS = doublePreferencesKey("w_vis")
        val W_SUNRISE = floatPreferencesKey("w_sunrise")
        val W_SUNSET = floatPreferencesKey("w_sunset")
        val W_UPDATED = longPreferencesKey("w_updated")
        val W_UTC_OFFSET = intPreferencesKey("w_utc_offset")
    }

    val settingsFlow: Flow<UserSettings> = context.livingSeasonsDataStore.data.map { p ->
        val city = CityOption(
            name = p[Keys.CITY_NAME] ?: CityOption.defaultCity.name,
            region = p[Keys.CITY_REGION] ?: CityOption.defaultCity.region,
            latitude = p[Keys.CITY_LAT] ?: CityOption.defaultCity.latitude,
            longitude = p[Keys.CITY_LON] ?: CityOption.defaultCity.longitude
        )
        UserSettings(
            city = city,
            autoSeason = p[Keys.AUTO_SEASON] ?: true,
            manualSeason = parseEnum(p[Keys.MANUAL_SEASON], Season.WINTER),
            autoWeather = p[Keys.AUTO_WEATHER] ?: true,
            manualWeather = parseEnum(p[Keys.MANUAL_WEATHER], WeatherCondition.SNOW),
            autoTimeOfDay = p[Keys.AUTO_TIME_OF_DAY] ?: true,
            manualHour = (p[Keys.MANUAL_HOUR] ?: 13.0f).coerceIn(0f, 23.95f),
            hemisphere = parseEnum(p[Keys.HEMISPHERE], Hemisphere.NORTHERN),
            calendarModel = parseEnum(p[Keys.CALENDAR_MODEL], CalendarModel.METEOROLOGICAL),
            temperatureUnit = parseEnum(p[Keys.TEMP_UNIT], TemperatureUnit.CELSIUS),
            use24HourClock = p[Keys.USE_24H] ?: true,
            showDate = p[Keys.SHOW_DATE] ?: true,
            showCity = p[Keys.SHOW_CITY] ?: true,
            showExtraMetrics = p[Keys.SHOW_EXTRA] ?: true,
            clockTextLight = p[Keys.CLOCK_LIGHT] ?: true,
            enableSnow = p[Keys.ENABLE_SNOW] ?: true,
            enableRain = p[Keys.ENABLE_RAIN] ?: true,
            enableFog = p[Keys.ENABLE_FOG] ?: true,
            enableReflections = p[Keys.ENABLE_REFLECTIONS] ?: true,
            enableShadows = p[Keys.ENABLE_SHADOWS] ?: true,
            enableDepthBlur = p[Keys.ENABLE_DEPTH_BLUR] ?: true,
            enableParallax = p[Keys.ENABLE_PARALLAX] ?: true,
            enableTouchEffects = p[Keys.ENABLE_TOUCH_FX] ?: true,
            enableHolidayEvents = p[Keys.ENABLE_HOLIDAY_EVENTS] ?: true,
            autoHoliday = p[Keys.AUTO_HOLIDAY] ?: true,
            manualHoliday = parseEnum(p[Keys.MANUAL_HOLIDAY], HolidayEvent.NONE),
            particleDensity = p[Keys.PARTICLE_DENSITY] ?: 0.85f,
            qualityProfile = parseEnum(p[Keys.QUALITY_PROFILE], QualityProfile.STANDARD),
            enableAmbientSound = p[Keys.ENABLE_SOUND] ?: true,
            enableSleighBells = p[Keys.ENABLE_BELLS] ?: true,
            soundVolume = p[Keys.SOUND_VOLUME] ?: 0.55f,
            bellsVolume = p[Keys.BELLS_VOLUME] ?: 0.35f,
            language = parseEnum(p[Keys.APP_LANGUAGE], AppLanguage.RU)
        )
    }

    val cachedWeatherFlow: Flow<WeatherData?> = context.livingSeasonsDataStore.data.map { p ->
        val updated = p[Keys.W_UPDATED] ?: return@map null
        if (updated <= 0L) return@map null
        WeatherData(
            cityName = p[Keys.W_CITY] ?: CityOption.defaultCity.name,
            latitude = p[Keys.W_LAT] ?: CityOption.defaultCity.latitude,
            longitude = p[Keys.W_LON] ?: CityOption.defaultCity.longitude,
            temperatureC = p[Keys.W_TEMP] ?: 0.0,
            feelsLikeC = p[Keys.W_FEELS] ?: 0.0,
            condition = parseEnum(p[Keys.W_COND], WeatherCondition.CLEAR),
            precipitationMm = p[Keys.W_PRECIP] ?: 0.0,
            cloudCoverPercent = p[Keys.W_CLOUD] ?: 20,
            windSpeedKmh = p[Keys.W_WIND] ?: 5.0,
            windDirectionDeg = p[Keys.W_WIND_DIR] ?: 245.0,
            humidityPercent = p[Keys.W_HUMID] ?: 50,
            pressureHpa = p[Keys.W_PRESSURE] ?: 1013,
            visibilityKm = p[Keys.W_VIS] ?: 10.0,
            sunriseHour = p[Keys.W_SUNRISE] ?: 7.0f,
            sunsetHour = p[Keys.W_SUNSET] ?: 18.5f,
            updatedAtMillis = updated,
            isCachedOffline = true,
            utcOffsetSeconds = p[Keys.W_UTC_OFFSET]
        )
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.livingSeasonsDataStore.edit { p ->
            val current = UserSettings(
                city = CityOption(
                    name = p[Keys.CITY_NAME] ?: CityOption.defaultCity.name,
                    region = p[Keys.CITY_REGION] ?: CityOption.defaultCity.region,
                    latitude = p[Keys.CITY_LAT] ?: CityOption.defaultCity.latitude,
                    longitude = p[Keys.CITY_LON] ?: CityOption.defaultCity.longitude
                ),
                autoSeason = p[Keys.AUTO_SEASON] ?: true,
                manualSeason = parseEnum(p[Keys.MANUAL_SEASON], Season.WINTER),
                autoWeather = p[Keys.AUTO_WEATHER] ?: true,
                manualWeather = parseEnum(p[Keys.MANUAL_WEATHER], WeatherCondition.SNOW),
                autoTimeOfDay = p[Keys.AUTO_TIME_OF_DAY] ?: true,
                manualHour = (p[Keys.MANUAL_HOUR] ?: 13.0f).coerceIn(0f, 23.95f),
                hemisphere = parseEnum(p[Keys.HEMISPHERE], Hemisphere.NORTHERN),
                calendarModel = parseEnum(p[Keys.CALENDAR_MODEL], CalendarModel.METEOROLOGICAL),
                temperatureUnit = parseEnum(p[Keys.TEMP_UNIT], TemperatureUnit.CELSIUS),
                use24HourClock = p[Keys.USE_24H] ?: true,
                showDate = p[Keys.SHOW_DATE] ?: true,
                showCity = p[Keys.SHOW_CITY] ?: true,
                showExtraMetrics = p[Keys.SHOW_EXTRA] ?: true,
                clockTextLight = p[Keys.CLOCK_LIGHT] ?: true,
                enableSnow = p[Keys.ENABLE_SNOW] ?: true,
                enableRain = p[Keys.ENABLE_RAIN] ?: true,
                enableFog = p[Keys.ENABLE_FOG] ?: true,
                enableReflections = p[Keys.ENABLE_REFLECTIONS] ?: true,
                enableShadows = p[Keys.ENABLE_SHADOWS] ?: true,
                enableDepthBlur = p[Keys.ENABLE_DEPTH_BLUR] ?: true,
                enableParallax = p[Keys.ENABLE_PARALLAX] ?: true,
                enableTouchEffects = p[Keys.ENABLE_TOUCH_FX] ?: true,
                enableHolidayEvents = p[Keys.ENABLE_HOLIDAY_EVENTS] ?: true,
                autoHoliday = p[Keys.AUTO_HOLIDAY] ?: true,
                manualHoliday = parseEnum(p[Keys.MANUAL_HOLIDAY], HolidayEvent.NONE),
                particleDensity = p[Keys.PARTICLE_DENSITY] ?: 0.85f,
                qualityProfile = parseEnum(p[Keys.QUALITY_PROFILE], QualityProfile.STANDARD),
                enableAmbientSound = p[Keys.ENABLE_SOUND] ?: true,
                enableSleighBells = p[Keys.ENABLE_BELLS] ?: true,
                soundVolume = p[Keys.SOUND_VOLUME] ?: 0.55f,
                bellsVolume = p[Keys.BELLS_VOLUME] ?: 0.35f,
                language = parseEnum(p[Keys.APP_LANGUAGE], AppLanguage.RU)
            )
            val updated = transform(current)
            p[Keys.CITY_NAME] = updated.city.name
            p[Keys.CITY_REGION] = updated.city.region
            p[Keys.CITY_LAT] = updated.city.latitude
            p[Keys.CITY_LON] = updated.city.longitude
            p[Keys.AUTO_SEASON] = updated.autoSeason
            p[Keys.MANUAL_SEASON] = updated.manualSeason.name
            p[Keys.AUTO_WEATHER] = updated.autoWeather
            p[Keys.MANUAL_WEATHER] = updated.manualWeather.name
            p[Keys.AUTO_TIME_OF_DAY] = updated.autoTimeOfDay
            p[Keys.MANUAL_HOUR] = updated.manualHour.coerceIn(0f, 23.95f)
            p[Keys.HEMISPHERE] = updated.hemisphere.name
            p[Keys.CALENDAR_MODEL] = updated.calendarModel.name
            p[Keys.TEMP_UNIT] = updated.temperatureUnit.name
            p[Keys.USE_24H] = updated.use24HourClock
            p[Keys.SHOW_DATE] = updated.showDate
            p[Keys.SHOW_CITY] = updated.showCity
            p[Keys.SHOW_EXTRA] = updated.showExtraMetrics
            p[Keys.CLOCK_LIGHT] = updated.clockTextLight
            p[Keys.ENABLE_SNOW] = updated.enableSnow
            p[Keys.ENABLE_RAIN] = updated.enableRain
            p[Keys.ENABLE_FOG] = updated.enableFog
            p[Keys.ENABLE_REFLECTIONS] = updated.enableReflections
            p[Keys.ENABLE_SHADOWS] = updated.enableShadows
            p[Keys.ENABLE_DEPTH_BLUR] = updated.enableDepthBlur
            p[Keys.ENABLE_PARALLAX] = updated.enableParallax
            p[Keys.ENABLE_TOUCH_FX] = updated.enableTouchEffects
            p[Keys.ENABLE_HOLIDAY_EVENTS] = updated.enableHolidayEvents
            p[Keys.AUTO_HOLIDAY] = updated.autoHoliday
            p[Keys.MANUAL_HOLIDAY] = updated.manualHoliday.name
            p[Keys.PARTICLE_DENSITY] = updated.particleDensity.coerceIn(0.2f, 1f)
            p[Keys.QUALITY_PROFILE] = updated.qualityProfile.name
            p[Keys.ENABLE_SOUND] = updated.enableAmbientSound
            p[Keys.ENABLE_BELLS] = updated.enableSleighBells
            p[Keys.SOUND_VOLUME] = updated.soundVolume.coerceIn(0f, 1f)
            p[Keys.BELLS_VOLUME] = updated.bellsVolume.coerceIn(0f, 1f)
            p[Keys.APP_LANGUAGE] = updated.language.name
        }
    }

    suspend fun cacheWeather(w: WeatherData) {
        context.livingSeasonsDataStore.edit { p ->
            p[Keys.W_CITY] = w.cityName
            p[Keys.W_LAT] = w.latitude
            p[Keys.W_LON] = w.longitude
            p[Keys.W_TEMP] = w.temperatureC
            p[Keys.W_FEELS] = w.feelsLikeC
            p[Keys.W_COND] = w.condition.name
            p[Keys.W_PRECIP] = w.precipitationMm
            p[Keys.W_CLOUD] = w.cloudCoverPercent
            p[Keys.W_WIND] = w.windSpeedKmh
            p[Keys.W_WIND_DIR] = w.windDirectionDeg
            p[Keys.W_HUMID] = w.humidityPercent
            p[Keys.W_PRESSURE] = w.pressureHpa
            p[Keys.W_VIS] = w.visibilityKm
            p[Keys.W_SUNRISE] = w.sunriseHour
            p[Keys.W_SUNSET] = w.sunsetHour
            p[Keys.W_UPDATED] = w.updatedAtMillis
            if (w.utcOffsetSeconds != null) {
                p[Keys.W_UTC_OFFSET] = w.utcOffsetSeconds
            } else {
                p.remove(Keys.W_UTC_OFFSET)
            }
        }
    }

    suspend fun clearAllUserData() {
        context.livingSeasonsDataStore.edit { it.clear() }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
