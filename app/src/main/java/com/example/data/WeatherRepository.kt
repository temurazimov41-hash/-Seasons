package com.example.data

import com.example.domain.CityOption
import com.example.domain.WeatherCondition
import com.example.domain.WeatherData
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class WeatherRepository(private val settingsRepository: SettingsRepository) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoForecastApi::class.java)

    private val geocodingApi: OpenMeteoGeocodingApi = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoGeocodingApi::class.java)

    suspend fun fetchWeather(city: CityOption): Result<WeatherData> = withContext(Dispatchers.IO) {
        runCatching {
            val res = forecastApi.getForecast(
                latitude = city.latitude,
                longitude = city.longitude
            )
            val current = res.current ?: error("Empty weather payload")
            val sunrise = parseIsoHour(res.daily?.sunrise?.firstOrNull(), 7.0f)
            val sunset = parseIsoHour(res.daily?.sunset?.firstOrNull(), 18.0f)
            val condition = mapWmoCodeToCondition(current.weatherCode ?: 0)
            val temp = current.temperatureC ?: 0.0
            val wind = current.windSpeedKmh ?: 0.0
            val precip = current.precipitationMm ?: 0.0
            val data = WeatherData(
                cityName = city.name,
                latitude = city.latitude,
                longitude = city.longitude,
                temperatureC = temp,
                feelsLikeC = current.apparentTemperatureC ?: temp,
                condition = condition,
                precipitationMm = precip,
                cloudCoverPercent = (current.cloudCoverPercent ?: 0).coerceIn(0, 100),
                windSpeedKmh = wind.coerceAtLeast(0.0),
                windDirectionDeg = (current.windDirectionDeg ?: 245.0).let { ((it % 360.0) + 360.0) % 360.0 },
                humidityPercent = (current.humidityPercent ?: 50).coerceIn(0, 100),
                pressureHpa = (current.pressureHpa ?: 0.0).toInt(),
                visibilityKm = ((current.visibilityMeters ?: 0.0) / 1000.0).coerceAtLeast(0.0),
                sunriseHour = sunrise,
                sunsetHour = sunset,
                updatedAtMillis = System.currentTimeMillis(),
                isCachedOffline = false,
                utcOffsetSeconds = res.utcOffsetSeconds
            )
            settingsRepository.cacheWeather(data)
            data
        }
    }

    suspend fun searchCities(query: String, languageCode: String = "ru"): Result<List<CityOption>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            return@withContext Result.success(CityOption.presets)
        }
        runCatching {
            val res = geocodingApi.searchCity(name = trimmed, language = languageCode)
            val remote = res.results.orEmpty().map { dto ->
                val region = listOfNotNull(dto.admin1, dto.country)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")
                CityOption(
                    name = dto.name,
                    region = region,
                    latitude = dto.latitude,
                    longitude = dto.longitude
                )
            }
            if (remote.isNotEmpty()) remote else {
                CityOption.presets.filter {
                    it.name.contains(trimmed, ignoreCase = true) ||
                        it.region.contains(trimmed, ignoreCase = true)
                }
            }
        }
    }

    /**
     * Maps WMO weather interpretation codes strictly to sky/precipitation condition,
     * keeping temperature and precipitation completely independent.
     */
    private fun mapWmoCodeToCondition(code: Int): WeatherCondition = when (code) {
        0 -> WeatherCondition.CLEAR
        1, 2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.OVERCAST
        45, 48 -> WeatherCondition.FOG
        51, 53, 55, 56, 57 -> WeatherCondition.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
        95, 96, 99 -> WeatherCondition.STORM
        else -> WeatherCondition.PARTLY_CLOUDY
    }

    private fun parseIsoHour(iso: String?, fallback: Float): Float {
        if (iso == null) return fallback
        val tIdx = iso.indexOf('T')
        if (tIdx < 0 || tIdx + 5 >= iso.length) return fallback
        val parts = iso.substring(tIdx + 1, tIdx + 6).split(':')
        if (parts.size != 2) return fallback
        val h = parts[0].toIntOrNull() ?: return fallback
        val m = parts[1].toIntOrNull() ?: return fallback
        return (h + m / 60f).coerceIn(0f, 24f)
    }

    fun buildGeoCityOption(lat: Double, lon: Double): CityOption {
        val nearbyPreset = CityOption.presets.minByOrNull { city ->
            val dLat = city.latitude - lat
            val dLon = city.longitude - lon
            dLat * dLat + dLon * dLon
        }?.takeIf { city ->
            val dLat = city.latitude - lat
            val dLon = city.longitude - lon
            (dLat * dLat + dLon * dLon) < 0.05
        }
        return if (nearbyPreset != null) {
            CityOption(
                name = nearbyPreset.name,
                region = nearbyPreset.region,
                latitude = lat,
                longitude = lon
            )
        } else {
            CityOption(
                name = String.format(java.util.Locale.US, "%.2f°, %.2f°", lat, lon),
                region = "По геолокации",
                latitude = lat,
                longitude = lon
            )
        }
    }
}
