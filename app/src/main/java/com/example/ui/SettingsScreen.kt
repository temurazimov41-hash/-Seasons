package com.example.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.LocationHelper
import com.example.data.SeasonAndTimeEngine
import com.example.domain.AppLanguage
import com.example.domain.CalendarModel
import com.example.domain.CityOption
import com.example.domain.Hemisphere
import com.example.domain.HolidayEvent
import com.example.domain.QualityProfile
import com.example.domain.Season
import com.example.domain.TemperatureUnit
import com.example.domain.TimeOfDayPreset
import com.example.domain.UserSettings
import com.example.domain.WeatherCondition
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AlpineInk
import com.example.ui.theme.FrostedBorder
import com.example.ui.theme.GlassDarkHeavy
import com.example.ui.theme.GlassLight
import com.example.ui.theme.HearthAmber
import com.example.ui.theme.MistText
import com.example.ui.theme.SnowText
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectCity: (CityOption) -> Unit,
    onSearchCities: (String) -> Unit,
    onRequestLocation: () -> Unit,
    onLocationError: (String) -> Unit,
    onSelectTimeAuto: () -> Unit,
    onSelectTimePreset: (TimeOfDayPreset) -> Unit,
    onSetManualHour: (Float) -> Unit,
    onSelectHoliday: (HolidayEvent?) -> Unit,
    onLaunchFireworks: () -> Unit,
    onRefreshWeather: () -> Unit,
    onDeleteUserData: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val settings = state.settings
    var showLocationRationale by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            onRequestLocation()
        } else {
            onLocationError(s.statusLocationDenied)
        }
    }

    Surface(
        color = AlpineInk.copy(alpha = 0.88f),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = s.actionBack,
                        tint = SnowText
                    )
                }
                Text(
                    text = s.actionSettings,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SnowText,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshWeather,
                    modifier = Modifier.testTag("settings_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = s.actionRefresh,
                        tint = HearthAmber
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 0. Language selector (RU / EN)
                item {
                    SettingsSectionCard(title = s.settingsLanguageTitle) {
                        Text(
                            text = s.settingsLanguageSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MistText
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = settings.language == lang
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text("${lang.labelNative} (${lang.shortCode})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HearthAmber,
                                        selectedLabelColor = AlpineInk,
                                        containerColor = GlassLight,
                                        labelColor = SnowText
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = FrostedBorder,
                                        selectedBorderColor = HearthAmber
                                    ),
                                    modifier = Modifier.testTag("settings_lang_${lang.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // 1. Weather & City
                item {
                    SettingsSectionCard(title = s.settingsWeatherCityTitle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = HearthAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = s.cityName(settings.city),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SnowText
                                    )
                                    Text(
                                        text = "${s.cityRegion(settings.city)} · ${formatWeatherSyncLabel(state.weather.updatedAtMillis, state.weather.isCachedOffline, settings.use24HourClock, s)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MistText
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (LocationHelper.hasLocationPermission(context)) {
                                        onRequestLocation()
                                    } else {
                                        showLocationRationale = true
                                    }
                                },
                                enabled = !state.isLocating,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, FrostedBorder),
                                modifier = Modifier.testTag("settings_auto_location_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = null,
                                    tint = HearthAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.isLocating) s.settingsSearching else s.settingsNearby, color = SnowText)
                            }
                        }

                        if (state.locationError != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.locationError,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = state.citySearchQuery,
                            onValueChange = onSearchCities,
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = MistText)
                            },
                            placeholder = {
                                Text(s.settingsCitySearchPlaceholder, color = MistText.copy(alpha = 0.7f))
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HearthAmber,
                                unfocusedBorderColor = FrostedBorder,
                                focusedTextColor = SnowText,
                                unfocusedTextColor = SnowText
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_city_search_input")
                        )

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.citySearchResults.take(10).forEach { city ->
                                val selected = city.name == settings.city.name
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectCity(city) },
                                    label = { Text(s.cityName(city), style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HearthAmber,
                                        selectedLabelColor = AlpineInk,
                                        containerColor = GlassLight,
                                        labelColor = SnowText
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = FrostedBorder,
                                        selectedBorderColor = HearthAmber
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Text(s.settingsTempUnits, style = MaterialTheme.typography.bodyMedium, color = SnowText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TemperatureUnit.entries.forEach { unit ->
                                    val sel = settings.temperatureUnit == unit
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(temperatureUnit = unit) } },
                                        label = { Text(unit.symbol) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        SettingSwitchRow(
                            title = s.settingsAutoWeatherTitle,
                            subtitle = s.settingsAutoWeatherSub,
                            checked = settings.autoWeather,
                            onCheckedChange = { checked -> onUpdateSettings { it.copy(autoWeather = checked) } },
                            tag = "settings_auto_weather_switch"
                        )
                        if (!settings.autoWeather) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    WeatherCondition.SNOW,
                                    WeatherCondition.RAIN,
                                    WeatherCondition.STORM,
                                    WeatherCondition.CLEAR,
                                    WeatherCondition.OVERCAST,
                                    WeatherCondition.FOG
                                ).forEach { cond ->
                                    val sel = settings.manualWeather == cond
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(manualWeather = cond) } },
                                        label = { Text(s.weatherLabel(cond)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 1.5. Time of Day & Atmosphere
                item {
                    val env = state.environment
                    val (clockDigits, clockSuffix) = SeasonAndTimeEngine.formatClock(
                        env.timeOfDayHour,
                        settings.use24HourClock
                    )
                    val clockText = if (clockSuffix.isEmpty()) clockDigits else "$clockDigits $clockSuffix"
                    SettingsSectionCard(title = s.settingsTimeSectionTitle) {
                        SettingSwitchRow(
                            title = s.settingsAutoTimeTitle,
                            subtitle = s.settingsAutoTimeSub(clockText, s.phaseLabel(env.phase)),
                            checked = settings.autoTimeOfDay,
                            onCheckedChange = { checked ->
                                if (checked) onSelectTimeAuto()
                                else onSetManualHour(env.timeOfDayHour)
                            },
                            tag = "settings_auto_time_switch"
                        )
                        if (!settings.autoTimeOfDay) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TimeOfDayPreset.entries.forEach { preset ->
                                    val targetHour = SeasonAndTimeEngine.resolvePresetHour(
                                        preset,
                                        env.weather.sunriseHour,
                                        env.weather.sunsetHour
                                    )
                                    val sel = kotlin.math.abs(settings.manualHour - targetHour) < 0.75f
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onSelectTimePreset(preset) },
                                        label = { Text(s.presetLabel(preset)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = s.settingsSelectedHour(clockText, s.phaseLabel(env.phase)),
                                style = MaterialTheme.typography.labelLarge,
                                color = SnowText
                            )
                            Slider(
                                value = env.timeOfDayHour,
                                onValueChange = onSetManualHour,
                                valueRange = 0f..23.9f,
                                colors = SliderDefaults.colors(
                                    thumbColor = HearthAmber,
                                    activeTrackColor = HearthAmber,
                                    inactiveTrackColor = GlassLight
                                ),
                                modifier = Modifier.testTag("settings_time_slider")
                            )
                        }
                    }
                }

                // 2. Seasons
                item {
                    SettingsSectionCard(title = s.settingsSeasonSectionTitle) {
                        SettingSwitchRow(
                            title = s.settingsAutoSeasonTitle,
                            subtitle = s.settingsAutoSeasonSub,
                            checked = settings.autoSeason,
                            onCheckedChange = { checked -> onUpdateSettings { it.copy(autoSeason = checked) } },
                            tag = "settings_auto_season_switch"
                        )
                        if (!settings.autoSeason) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Season.entries.forEach { season ->
                                    val sel = settings.manualSeason == season
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(manualSeason = season) } },
                                        label = { Text(s.seasonLabel(season)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.settingsHemisphere, style = MaterialTheme.typography.bodyMedium, color = SnowText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Hemisphere.entries.forEach { h ->
                                    val sel = settings.hemisphere == h
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(hemisphere = h) } },
                                        label = { Text(s.hemisphereLabel(h)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.settingsCalendar, style = MaterialTheme.typography.bodyMedium, color = SnowText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalendarModel.entries.forEach { m ->
                                    val sel = settings.calendarModel == m
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(calendarModel = m) } },
                                        label = { Text(s.calendarLabel(m)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Visual Effects
                item {
                    SettingsSectionCard(title = s.settingsEffectsTitle) {
                        SettingSwitchRow(s.settingsSnowTitle, s.settingsSnowSub, settings.enableSnow,
                            { v -> onUpdateSettings { it.copy(enableSnow = v) } }, "settings_snow_switch")
                        SettingSwitchRow(s.settingsRainTitle, s.settingsRainSub, settings.enableRain,
                            { v -> onUpdateSettings { it.copy(enableRain = v) } }, "settings_rain_switch")
                        SettingSwitchRow(s.settingsFogTitle, s.settingsFogSub, settings.enableFog,
                            { v -> onUpdateSettings { it.copy(enableFog = v) } }, "settings_fog_switch")
                        SettingSwitchRow(s.settingsReflectionsTitle, s.settingsReflectionsSub, settings.enableReflections,
                            { v -> onUpdateSettings { it.copy(enableReflections = v) } }, "settings_reflections_switch")
                        SettingSwitchRow(s.settingsShadowsTitle, s.settingsShadowsSub, settings.enableShadows,
                            { v -> onUpdateSettings { it.copy(enableShadows = v) } }, "settings_shadows_switch")
                        SettingSwitchRow(s.settingsDepthTitle, s.settingsDepthSub, settings.enableDepthBlur,
                            { v -> onUpdateSettings { it.copy(enableDepthBlur = v) } }, "settings_depth_switch")
                        SettingSwitchRow(s.settingsParallaxTitle, s.settingsParallaxSub, settings.enableParallax,
                            { v -> onUpdateSettings { it.copy(enableParallax = v) } }, "settings_parallax_switch")
                        SettingSwitchRow(s.settingsTouchFxTitle, s.settingsTouchFxSub, settings.enableTouchEffects,
                            { v -> onUpdateSettings { it.copy(enableTouchEffects = v) } }, "settings_touch_fx_switch")
                        SettingSwitchRow(s.settingsHolidayTitle, s.settingsHolidaySub, settings.enableHolidayEvents,
                            { v -> onUpdateSettings { it.copy(enableHolidayEvents = v) } }, "settings_holiday_switch")
                        if (settings.enableHolidayEvents) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = settings.autoHoliday,
                                    onClick = { onSelectHoliday(null) },
                                    label = { Text(s.settingsHolidayAutoChip) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HearthAmber,
                                        selectedLabelColor = AlpineInk,
                                        containerColor = GlassLight,
                                        labelColor = SnowText
                                    ),
                                    modifier = Modifier.testTag("settings_holiday_auto_chip")
                                )
                                HolidayEvent.entries.forEach { holiday ->
                                    val sel = !settings.autoHoliday && settings.manualHoliday == holiday
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onSelectHoliday(holiday) },
                                        label = { Text(s.holidayShortLabel(holiday)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HearthAmber,
                                            selectedLabelColor = AlpineInk,
                                            containerColor = GlassLight,
                                            labelColor = SnowText
                                        ),
                                        modifier = Modifier.testTag("settings_holiday_${holiday.name.lowercase()}_chip")
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onLaunchFireworks,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HearthAmber.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_launch_fireworks_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Celebration,
                                    contentDescription = null,
                                    tint = HearthAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(s.settingsLaunchFireworks, color = SnowText)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = s.settingsParticleDensity((settings.particleDensity * 100).roundToInt()),
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowText
                        )
                        Slider(
                            value = settings.particleDensity,
                            onValueChange = { d -> onUpdateSettings { it.copy(particleDensity = d) } },
                            valueRange = 0.25f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = HearthAmber,
                                activeTrackColor = HearthAmber,
                                inactiveTrackColor = GlassLight
                            )
                        )
                    }
                }

                // 3.5. Ambient Sound & New Year Sleigh Bells
                item {
                    SettingsSectionCard(title = s.settingsSoundSectionTitle) {
                        SettingSwitchRow(
                            title = s.settingsAmbientSoundTitle,
                            subtitle = s.settingsAmbientSoundSub,
                            checked = settings.enableAmbientSound,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableAmbientSound = v) } },
                            tag = "settings_sound_switch"
                        )
                        SettingSwitchRow(
                            title = s.settingsSleighBellsTitle,
                            subtitle = s.settingsSleighBellsSub,
                            checked = settings.enableSleighBells,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableSleighBells = v) } },
                            tag = "settings_bells_switch"
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = s.settingsMasterVolume((settings.soundVolume * 100).roundToInt()),
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowText
                        )
                        Slider(
                            value = settings.soundVolume,
                            onValueChange = { v -> onUpdateSettings { it.copy(soundVolume = v) } },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = HearthAmber,
                                activeTrackColor = HearthAmber,
                                inactiveTrackColor = GlassLight
                            ),
                            modifier = Modifier.testTag("settings_sound_volume_slider")
                        )
                        Text(
                            text = s.settingsBellsVolume((settings.bellsVolume * 100).roundToInt()),
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowText
                        )
                        Slider(
                            value = settings.bellsVolume,
                            onValueChange = { v -> onUpdateSettings { it.copy(bellsVolume = v) } },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = HearthAmber,
                                activeTrackColor = HearthAmber,
                                inactiveTrackColor = GlassLight
                            ),
                            modifier = Modifier.testTag("settings_bells_volume_slider")
                        )
                    }
                }

                // 4. Performance & Diagnostics
                item {
                    val diag = state.diagnostics
                    SettingsSectionCard(title = s.settingsPerformanceTitle) {
                        QualityProfile.entries.forEach { profile ->
                            val selected = settings.qualityProfile == profile
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable { onUpdateSettings { it.copy(qualityProfile = profile) } }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = s.qualityLabel(profile),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) HearthAmber else SnowText
                                    )
                                    Text(
                                        text = s.qualitySubtitle(profile),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MistText
                                    )
                                }
                                if (selected) {
                                    Text(s.actionActive, style = MaterialTheme.typography.labelSmall, color = HearthAmber)
                                }
                            }
                        }
                        HorizontalDivider(color = FrostedBorder, modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DiagnosticCell(s.settingsDiagFps, "${diag.fps}")
                            DiagnosticCell(s.settingsDiagCharacters, "${diag.activeCharacters}")
                            DiagnosticCell(s.settingsDiagParticles, "${diag.activeParticles}")
                            DiagnosticCell(s.settingsDiagRam, "${diag.memoryMb} ${s.settingsMbUnit}")
                        }
                    }
                }

                // 5. Preview Clock & Info overlay options
                item {
                    SettingsSectionCard(title = s.settingsClockSectionTitle) {
                        SettingSwitchRow(s.settings24hTitle, s.settings24hSub, settings.use24HourClock,
                            { v -> onUpdateSettings { it.copy(use24HourClock = v) } }, "settings_24h_switch")
                        SettingSwitchRow(s.settingsDateTitle, s.settingsDateSub, settings.showDate,
                            { v -> onUpdateSettings { it.copy(showDate = v) } }, "settings_date_switch")
                        SettingSwitchRow(s.settingsCityTitle, s.settingsCitySub, settings.showCity,
                            { v -> onUpdateSettings { it.copy(showCity = v) } }, "settings_city_switch")
                        SettingSwitchRow(s.settingsExtraTitle, s.settingsExtraSub, settings.showExtraMetrics,
                            { v -> onUpdateSettings { it.copy(showExtraMetrics = v) } }, "settings_extra_switch")
                        SettingSwitchRow(s.settingsClockLightTitle, s.settingsClockLightSub, settings.clockTextLight,
                            { v -> onUpdateSettings { it.copy(clockTextLight = v) } }, "settings_clock_light_switch")
                    }
                }

                // 6. Privacy & About
                item {
                    SettingsSectionCard(title = s.settingsPrivacyTitle) {
                        Text(
                            text = s.settingsVersionLine,
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowText
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = s.settingsPrivacyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistText
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_delete_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = s.settingsDeleteDataButton,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showLocationRationale) {
        AlertDialog(
            onDismissRequest = { showLocationRationale = false },
            containerColor = GlassDarkHeavy,
            title = { Text(s.locationRationaleTitle, color = SnowText) },
            text = { Text(s.locationRationaleBody, color = MistText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLocationRationale = false
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                ) {
                    Text(s.actionAllow, color = HearthAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationRationale = false }) {
                    Text(s.actionManual, color = MistText)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = GlassDarkHeavy,
            title = { Text(s.settingsDeleteDialogTitle, color = SnowText) },
            text = {
                Text(
                    s.settingsDeleteDialogBody,
                    color = MistText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteUserData()
                    }
                ) {
                    Text(s.actionDelete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(s.actionCancel, color = MistText)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = GlassDarkHeavy,
        border = BorderStroke(1.dp, FrostedBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = HearthAmber
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = SnowText)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MistText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AlpineInk,
                checkedTrackColor = HearthAmber,
                uncheckedThumbColor = SnowText,
                uncheckedTrackColor = GlassLight
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun DiagnosticCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = SnowText)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MistText)
    }
}
