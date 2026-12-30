package com.example.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocationFetchResult
import com.example.data.LocationHelper
import com.example.data.SeasonAndTimeEngine
import com.example.data.SettingsRepository
import com.example.data.WeatherRepository
import com.example.domain.AppLanguage
import com.example.domain.CityOption
import com.example.domain.DiagnosticsSnapshot
import com.example.domain.EnvironmentState
import com.example.domain.Hemisphere
import com.example.domain.HolidayEvent
import com.example.domain.Season
import com.example.domain.TimeOfDayPreset
import com.example.domain.UserSettings
import com.example.domain.WeatherCondition
import com.example.domain.WeatherData
import com.example.domain.WorldEvent
import com.example.ui.i18n.AppStrings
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
    val isLocating: Boolean = false,
    val locationError: String? = null,
    val statusMessage: String? = null,
    val citySearchQuery: String = "",
    val citySearchResults: List<CityOption> = CityOption.presets,
    val isSearchingCities: Boolean = false,
    val diagnostics: DiagnosticsSnapshot = DiagnosticsSnapshot(),
    val showPreviewClockOverlay: Boolean = true,
    val fireworkTriggerSeq: Int = 0,
    val currentTimeMillis: Long = System.currentTimeMillis()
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
    private var locationJob: Job? = null
    private var transitionFromSeason: Season? = null
    private var transitionToSeason: Season? = null
    private var transitionBlend: Float = 1f

    private val minuteTick = MutableStateFlow(System.currentTimeMillis())

    // Zero-permission system broadcasts keep clock & date locked to Android OS across all devices
    private val timeBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            minuteTick.value = System.currentTimeMillis()
        }
    }

    init {
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                application.registerReceiver(timeBroadcastReceiver, timeFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                application.registerReceiver(timeBroadcastReceiver, timeFilter)
            }
        }

        // Minute-boundary aligned backup tick in case a vendor ROM throttles broadcasts
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val delayMs = (60_000L - (now % 60_000L) + 50L).coerceIn(1_000L, 60_050L)
                delay(delayMs)
                minuteTick.value = System.currentTimeMillis()
            }
        }

        // Single source of truth: persistent DataStore settings + cached real Open-Meteo weather
        viewModelScope.launch {
            combine(
                settingsRepo.settingsFlow,
                settingsRepo.cachedWeatherFlow,
                minuteTick
            ) { settings, cachedWeather, nowMs ->
                Triple(settings, cachedWeather ?: WeatherData.initialEmpty(settings.city), nowMs)
            }.collect { (settings, weather, nowMs) ->
                val cur = _uiState.value
                val env = buildEnv(settings = settings, weather = weather)
                _uiState.value = cur.copy(
                    settings = settings,
                    weather = weather,
                    environment = env,
                    currentTimeMillis = nowMs
                )
            }
        }

        // Initial real Open-Meteo fetch on startup
        viewModelScope.launch {
            val initialSettings = settingsRepo.settingsFlow.first()
            refreshWeather(initialSettings.city)
        }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().unregisterReceiver(timeBroadcastReceiver) }
        super.onCleared()
    }

    fun onAppResumed() {
        val now = System.currentTimeMillis()
        minuteTick.value = now
        val cur = _uiState.value
        val staleMs = 15 * 60 * 1000L
        if (!cur.isRefreshingWeather && (!cur.weather.hasData || (now - cur.weather.updatedAtMillis) > staleMs)) {
            refreshWeather(cur.settings.city)
        }
    }

    fun navigateTo(route: AppRoute) {
        val cur = _uiState.value
        _uiState.value = cur.copy(
            route = route,
            environment = buildEnv(settings = cur.settings, weather = cur.weather)
        )
    }

    fun refreshWeather(city: CityOption = _uiState.value.settings.city) {
        weatherFetchJob?.cancel()
        _uiState.value = _uiState.value.copy(isRefreshingWeather = true, statusMessage = null)
        weatherFetchJob = viewModelScope.launch {
            val result = weatherRepo.fetchWeather(city)
            result.onSuccess { fresh ->
                _events.tryEmit(WorldEvent.WeatherUpdated(fresh))
                val cur = _uiState.value
                val s = AppStrings.forLanguage(cur.settings.language)
                val cityLabel = if (cur.settings.city.name == fresh.cityName) s.cityName(cur.settings.city) else fresh.cityName
                _uiState.value = cur.copy(
                    weather = fresh,
                    isRefreshingWeather = false,
                    statusMessage = s.statusWeatherUpdated(cityLabel),
                    environment = buildEnv(settings = cur.settings, weather = fresh)
                )
            }.onFailure {
                _events.tryEmit(WorldEvent.NetworkUnavailable)
                val cur = _uiState.value
                val s = AppStrings.forLanguage(cur.settings.language)
                val msg = if (cur.weather.hasData) {
                    s.statusOfflineCached
                } else {
                    s.statusOfflineNoData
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
            SeasonAndTimeEngine.resolveCalendarSeason(
                updated.hemisphere,
                updated.calendarModel,
                cur.weather.utcOffsetSeconds
            ).primary
        } else {
            updated.manualSeason
        }

        val immediateEnv = buildEnv(settings = updated, weather = cur.weather)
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
        val hemisphere = if (city.latitude < 0.0) Hemisphere.SOUTHERN else Hemisphere.NORTHERN
        val cur = _uiState.value
        // Clear stale timezone offset immediately so clock never flashes the previous city's time
        val resetWeather = cur.weather.copy(
            cityName = city.name,
            latitude = city.latitude,
            longitude = city.longitude,
            utcOffsetSeconds = null
        )
        _uiState.value = cur.copy(
            weather = resetWeather,
            locationError = null,
            environment = buildEnv(
                settings = cur.settings.copy(city = city, autoWeather = true, autoTimeOfDay = true, hemisphere = hemisphere),
                weather = resetWeather
            )
        )
        updateSettings { it.copy(city = city, autoWeather = true, autoTimeOfDay = true, hemisphere = hemisphere) }
        refreshWeather(city)
    }

    /**
     * Fetches a real GPS / Network / Fused location fix, reverse-geocodes the exact coordinates
     * to a Russian city label, updates hemisphere, and loads real Open-Meteo weather for those coordinates.
     */
    fun locateAndApplyWeather(context: Context) {
        if (_uiState.value.isLocating) return
        val lang = _uiState.value.settings.language
        val s = AppStrings.forLanguage(lang)
        locationJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isLocating = true,
            locationError = null,
            statusMessage = s.statusLocating
        )
        locationJob = viewModelScope.launch {
            when (val res = LocationHelper.fetchCurrentLocation(context)) {
                is LocationFetchResult.Success -> {
                    val city = LocationHelper.reverseGeocodeCity(context, res.latitude, res.longitude, lang)
                    val curStrings = AppStrings.forLanguage(_uiState.value.settings.language)
                    _uiState.value = _uiState.value.copy(
                        isLocating = false,
                        locationError = null,
                        statusMessage = curStrings.statusGeolocationFound(curStrings.cityName(city))
                    )
                    selectCity(city)
                }
                LocationFetchResult.PermissionDenied -> {
                    val msg = AppStrings.forLanguage(_uiState.value.settings.language).statusLocationDenied
                    _uiState.value = _uiState.value.copy(isLocating = false, locationError = msg, statusMessage = msg)
                }
                LocationFetchResult.ProvidersDisabled -> {
                    val msg = AppStrings.forLanguage(_uiState.value.settings.language).statusLocationDisabled
                    _uiState.value = _uiState.value.copy(isLocating = false, locationError = msg, statusMessage = msg)
                }
                LocationFetchResult.Unavailable -> {
                    val msg = AppStrings.forLanguage(_uiState.value.settings.language).statusLocationUnavailable
                    _uiState.value = _uiState.value.copy(isLocating = false, locationError = msg, statusMessage = msg)
                }
            }
        }
    }

    fun reportLocationError(message: String) {
        _uiState.value = _uiState.value.copy(isLocating = false, locationError = message, statusMessage = message)
    }

    fun updateCitySearch(query: String) {
        val lang = _uiState.value.settings.language
        _uiState.value = _uiState.value.copy(citySearchQuery = query, isSearchingCities = true)
        viewModelScope.launch {
            val langCode = if (lang == AppLanguage.EN) "en" else "ru"
            val result = weatherRepo.searchCities(query, langCode)
            val s = AppStrings.forLanguage(_uiState.value.settings.language)
            _uiState.value = _uiState.value.copy(
                citySearchResults = result.getOrDefault(
                    CityOption.presets.filter {
                        it.name.contains(query, ignoreCase = true) ||
                            s.cityName(it).contains(query, ignoreCase = true)
                    }.ifEmpty { CityOption.presets }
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

    fun selectTimeOfDayAuto() {
        minuteTick.value = System.currentTimeMillis()
        updateSettings { it.copy(autoTimeOfDay = true) }
    }

    fun selectTimeOfDayPreset(preset: TimeOfDayPreset) {
        val w = _uiState.value.weather
        val hour = SeasonAndTimeEngine.resolvePresetHour(preset, w.sunriseHour, w.sunsetHour)
        updateSettings { it.copy(autoTimeOfDay = false, manualHour = hour) }
    }

    fun setManualHour(hour: Float?) {
        if (hour == null) {
            selectTimeOfDayAuto()
        } else {
            val clamped = hour.coerceIn(0f, 23.95f)
            updateSettings { it.copy(autoTimeOfDay = false, manualHour = clamped) }
        }
    }

    fun toggleAmbientSound() {
        updateSettings { it.copy(enableAmbientSound = !it.enableAmbientSound) }
    }

    fun selectLanguage(language: AppLanguage) {
        if (_uiState.value.settings.language == language) return
        _uiState.value = _uiState.value.copy(statusMessage = null, locationError = null)
        updateSettings { it.copy(language = language) }
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.settings.language == AppLanguage.RU) AppLanguage.EN else AppLanguage.RU
        selectLanguage(next)
    }

    fun selectHolidayMode(holiday: HolidayEvent?) {
        val s = AppStrings.forLanguage(_uiState.value.settings.language)
        if (holiday == null) {
            updateSettings { it.copy(enableHolidayEvents = true, autoHoliday = true) }
            _uiState.value = _uiState.value.copy(statusMessage = s.statusHolidayAuto)
        } else if (holiday == HolidayEvent.NONE) {
            updateSettings { it.copy(autoHoliday = false, manualHoliday = HolidayEvent.NONE) }
            _uiState.value = _uiState.value.copy(statusMessage = s.statusHolidayOff)
        } else {
            updateSettings { it.copy(enableHolidayEvents = true, autoHoliday = false, manualHoliday = holiday) }
            _uiState.value = _uiState.value.copy(
                statusMessage = "${s.holidayLabel(holiday)}: ${s.holidaySubtitle(holiday)}",
                fireworkTriggerSeq = _uiState.value.fireworkTriggerSeq + 1
            )
        }
    }

    fun triggerFireworkSalvo() {
        _uiState.value = _uiState.value.copy(
            fireworkTriggerSeq = _uiState.value.fireworkTriggerSeq + 1
        )
    }

    fun setPreviewSeason(season: Season?) = selectSeasonMode(season)

    fun setPreviewHour(hour: Float?) = setManualHour(hour)

    fun setPreviewWeather(condition: WeatherCondition?) = selectWeatherMode(condition)

    fun setShowPreviewClock(show: Boolean) {
        _uiState.value = _uiState.value.copy(showPreviewClockOverlay = show)
    }

    fun updateDiagnostics(snapshot: DiagnosticsSnapshot) {
        _uiState.value = _uiState.value.copy(diagnostics = snapshot)
    }

    fun deleteUserData() {
        viewModelScope.launch {
            val lang = _uiState.value.settings.language
            val s = AppStrings.forLanguage(lang)
            settingsRepo.clearAllUserData()
            val emptyWeather = WeatherData.initialEmpty(CityOption.defaultCity)
            val defaultSettings = UserSettings(language = lang)
            settingsRepo.updateSettings { it.copy(language = lang) }
            _uiState.value = _uiState.value.copy(
                settings = defaultSettings,
                weather = emptyWeather,
                locationError = null,
                environment = buildEnv(defaultSettings, emptyWeather),
                statusMessage = s.statusDataCleared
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
                    environment = buildEnv(settings = cur.settings, weather = cur.weather)
                )
                delay(24L)
            }
            transitionFromSeason = null
            transitionToSeason = null
            transitionBlend = 1f
            val cur = _uiState.value
            _uiState.value = cur.copy(
                environment = buildEnv(settings = cur.settings, weather = cur.weather)
            )
        }
    }

    private fun buildEnv(
        settings: UserSettings,
        weather: WeatherData
    ): EnvironmentState {
        val smoothBlend = if (transitionFromSeason != null && transitionToSeason != null) {
            SeasonAndTimeEngine.SeasonBlend(
                primary = transitionFromSeason!!,
                secondary = transitionToSeason!!,
                blend = transitionBlend
            )
        } else null

        // Single source of truth: SeasonAndTimeEngine reads autoSeason, autoWeather, and autoTimeOfDay
        // directly from persisted UserSettings so Home, Preview, Settings, and Live Wallpaper always match.
        return SeasonAndTimeEngine.buildEnvironmentState(
            settings = settings,
            weather = weather,
            batterySaverActive = powerManager?.isPowerSaveMode == true,
            overrideSeason = null,
            overrideHour = null,
            overrideWeather = null,
            smoothSeasonTransition = smoothBlend
        )
    }
}
