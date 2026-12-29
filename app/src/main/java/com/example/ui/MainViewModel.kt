package com.example.ui

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SeasonAndTimeEngine
import com.example.data.SettingsRepository
import com.example.data.WeatherRepository
import com.example.domain.CityOption
import com.example.domain.DiagnosticsSnapshot
import com.example.domain.EnvironmentState
import com.example.domain.Season
import com.example.domain.UserSettings
import com.example.domain.WeatherCondition
import com.example.domain.WeatherData
import com.example.domain.WorldEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class AppRoute {
    HOME, PREVIEW, SETTINGS
}

data class MainUiState(
    val route: AppRoute = AppRoute.HOME,
    val settings: UserSettings = UserSettings(),
    val weather: WeatherData = WeatherData.initialEmpty(CityOption.defaultCity),
    val environment: EnvironmentState = SeasonAndTimeEngine.buildEnvironmentState(
        UserSettings(),
        WeatherData.initialEmpty(CityOption.defaultCity)
    ),
    val isRefreshingWeather: Boolean = false,
    val statusMessage: String? = null,
    val citySearchQuery: String = "",
    val citySearchResults: List<CityOption> = CityOption.presets,
    val isSearchingCities: Boolean = false,
    val diagnostics: DiagnosticsSnapshot = DiagnosticsSnapshot(),
    // Preview-only hour scrubber (null = live real solar time of the selected city)
    val previewHourOverride: Float? = null,
    val showPreviewClockOverlay: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val weatherRepo = WeatherRepository(settingsRepo)
    private val powerManager = application.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<WorldEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<WorldEvent> = _events.asSharedFlow()

    // Smooth seasonal cross-fade state (single cancellable coroutine job)
    private var transitionJob: Job? = null
    private var weatherFetchJob: Job? = null
    private var transitionFromSeason: Season? = null
    private var transitionToSeason: Season? = null
    private var transitionBlend: Float = 1f

    private val minuteTick = MutableStateFlow(System.currentTimeMillis())

    init {
        // Periodic time-of-day sync tick (every 20s)
        viewModelScope.launch {
            while (true) {
                delay(20_000L)
                minuteTick.value = System.currentTimeMillis()
            }
        }

        // Single source of truth: persistent DataStore settings + cached real Open-Meteo weather
        viewModelScope.launch {
            combine(
                settingsRepo.settingsFlow,
                settingsRepo.cachedWeatherFlow,
                minuteTick
            ) { settings, cachedWeather, _ ->
                settings to (cachedWeather ?: WeatherData.initialEmpty(settings.city))
            }.collect { (settings, weather) ->
                val cur = _uiState.value
                val env = buildEnv(
                    settings = settings,
                    weather = weather,
                    hourOverride = if (cur.route == AppRoute.PREVIEW) cur.previewHourOverride else null
                )
                _uiState.value = cur.copy(
                    settings = settings,
                    weather = weather,
                    environment = env
                )
            }
        }

        // Initial real Open-Meteo fetch on startup
        viewModelScope.launch {
            val initialSettings = settingsRepo.settingsFlow.first()
            refreshWeather(initialSettings.city)
        }
    }

    fun navigateTo(route: AppRoute) {
        val cur = _uiState.value
        val env = buildEnv(
            settings = cur.settings,
            weather = cur.weather,
            hourOverride = if (route == AppRoute.PREVIEW) cur.previewHourOverride else null
        )
        _uiState.value = cur.copy(route = route, environment = env)
    }

    fun refreshWeather(city: CityOption = _uiState.value.settings.city) {
        weatherFetchJob?.cancel()
        _uiState.value = _uiState.value.copy(isRefreshingWeather = true, statusMessage = null)
        weatherFetchJob = viewModelScope.launch {
            val result = weatherRepo.fetchWeather(city)
            result.onSuccess { fresh ->
                _events.tryEmit(WorldEvent.WeatherUpdated(fresh))
                val cur = _uiState.value
                _uiState.value = cur.copy(
                    weather = fresh,
                    isRefreshingWeather = false,
                    statusMessage = "Погода обновлена (${fresh.cityName})",
                    environment = buildEnv(
                        settings = cur.settings,
                        weather = fresh,
                        hourOverride = if (cur.route == AppRoute.PREVIEW) cur.previewHourOverride else null
                    )
                )
            }.onFailure {
                _events.tryEmit(WorldEvent.NetworkUnavailable)
                val cur = _uiState.value
                val msg = if (cur.weather.hasData) {
                    "Нет сети — показаны сохранённые данные"
                } else {
                    "Нет сети — не удалось загрузить погоду"
                }
                _uiState.value = cur.copy(
                    isRefreshingWeather = false,
                    statusMessage = msg
                )
            }
        }
    }

    /**
     * Applies optimistic UI update immediately (zero frame lag!) AND persists to DataStore.
     */
    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val cur = _uiState.value
        val previous = cur.settings
        val updated = transform(previous)

        val oldPrimary = cur.environment.primarySeason
        val newPrimary = if (updated.autoSeason) {
            SeasonAndTimeEngine.resolveCalendarSeason(updated.hemisphere, updated.calendarModel).primary
        } else {
            updated.manualSeason
        }

        val immediateEnv = buildEnv(
            settings = updated,
            weather = cur.weather,
            hourOverride = if (cur.route == AppRoute.PREVIEW) cur.previewHourOverride else null
        )
        _uiState.value = cur.copy(
            settings = updated,
            environment = immediateEnv
        )

        if (oldPrimary != newPrimary) {
            animateSeasonTransition(oldPrimary, newPrimary)
            _events.tryEmit(WorldEvent.SeasonChanged(newPrimary))
        }

        viewModelScope.launch {
            settingsRepo.updateSettings { updated }
            _events.tryEmit(WorldEvent.UserSettingsChanged(updated))
            if (updated.qualityProfile != previous.qualityProfile) {
                _events.tryEmit(WorldEvent.RenderQualityChanged(updated.qualityProfile))
            }
        }
    }

    fun selectCity(city: CityOption) {
        updateSettings { it.copy(city = city, autoWeather = true) }
        refreshWeather(city)
    }

    fun applyApproximateLocation(lat: Double, lon: Double) {
        val matched = weatherRepo.nearestCityName(lat, lon)
        selectCity(matched)
    }

    fun updateCitySearch(query: String) {
        _uiState.value = _uiState.value.copy(citySearchQuery = query, isSearchingCities = true)
        viewModelScope.launch {
            val result = weatherRepo.searchCities(query)
            _uiState.value = _uiState.value.copy(
                citySearchResults = result.getOrDefault(
                    CityOption.presets.filter { it.name.contains(query, ignoreCase = true) }
                        .ifEmpty { CityOption.presets }
                ),
                isSearchingCities = false
            )
        }
    }

    fun selectSeasonMode(season: Season?) {
        if (season == null) {
            updateSettings { it.copy(autoSeason = true) }
        } else {
            updateSettings { it.copy(autoSeason = false, manualSeason = season) }
        }
    }

    fun selectWeatherMode(condition: WeatherCondition?) {
        if (condition == null) {
            updateSettings { it.copy(autoWeather = true) }
        } else {
            updateSettings { it.copy(autoWeather = false, manualWeather = condition) }
        }
    }

    fun toggleAmbientSound() {
        updateSettings { it.copy(enableAmbientSound = !it.enableAmbientSound) }
    }

    fun setPreviewSeason(season: Season?) {
        selectSeasonMode(season)
    }

    fun setPreviewHour(hour: Float?) {
        val cur = _uiState.value
        val env = buildEnv(
            settings = cur.settings,
            weather = cur.weather,
            hourOverride = hour
        )
        _uiState.value = cur.copy(previewHourOverride = hour, environment = env)
    }

    fun setPreviewWeather(condition: WeatherCondition?) {
        selectWeatherMode(condition)
    }

    fun setShowPreviewClock(show: Boolean) {
        _uiState.value = _uiState.value.copy(showPreviewClockOverlay = show)
    }

    fun updateDiagnostics(snapshot: DiagnosticsSnapshot) {
        _uiState.value = _uiState.value.copy(diagnostics = snapshot)
    }

    fun deleteUserData() {
        viewModelScope.launch {
            settingsRepo.clearAllUserData()
            val emptyWeather = WeatherData.initialEmpty(CityOption.defaultCity)
            val defaultSettings = UserSettings()
            _uiState.value = _uiState.value.copy(
                settings = defaultSettings,
                weather = emptyWeather,
                environment = buildEnv(defaultSettings, emptyWeather, null),
                statusMessage = "Сохранённый город и настройки удалены"
            )
            refreshWeather(CityOption.defaultCity)
        }
    }

    private fun animateSeasonTransition(from: Season, to: Season) {
        transitionJob?.cancel()
        transitionFromSeason = from
        transitionToSeason = to
        transitionBlend = 0f
        transitionJob = viewModelScope.launch {
            val steps = 24
            for (i in 1..steps) {
                transitionBlend = i.toFloat() / steps.toFloat()
                val cur = _uiState.value
                _uiState.value = cur.copy(
                    environment = buildEnv(
                        settings = cur.settings,
                        weather = cur.weather,
                        hourOverride = if (cur.route == AppRoute.PREVIEW) cur.previewHourOverride else null
                    )
                )
                delay(24L)
            }
            transitionFromSeason = null
            transitionToSeason = null
            transitionBlend = 1f
            val cur = _uiState.value
            _uiState.value = cur.copy(
                environment = buildEnv(
                    settings = cur.settings,
                    weather = cur.weather,
                    hourOverride = if (cur.route == AppRoute.PREVIEW) cur.previewHourOverride else null
                )
            )
        }
    }

    private fun buildEnv(
        settings: UserSettings,
        weather: WeatherData,
        hourOverride: Float?
    ): EnvironmentState {
        val smoothBlend = if (transitionFromSeason != null && transitionToSeason != null) {
            SeasonAndTimeEngine.SeasonBlend(
                primary = transitionFromSeason!!,
                secondary = transitionToSeason!!,
                blend = transitionBlend
            )
        } else null

        // IMPORTANT: overrideWeather is null so SeasonAndTimeEngine cleanly honors
        // settings.autoWeather / settings.manualWeather as the single source of truth!
        return SeasonAndTimeEngine.buildEnvironmentState(
            settings = settings,
            weather = weather,
            batterySaverActive = powerManager?.isPowerSaveMode == true,
            overrideSeason = null,
            overrideHour = hourOverride,
            overrideWeather = null,
            smoothSeasonTransition = smoothBlend
        )
    }
}
