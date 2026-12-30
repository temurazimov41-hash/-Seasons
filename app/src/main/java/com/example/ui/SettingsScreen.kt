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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LocationHelper
import com.example.data.SeasonAndTimeEngine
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
            onLocationError("Доступ к геолокации отклонён — выберите город вручную")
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
                        contentDescription = stringResource(R.string.action_back),
                        tint = SnowText
                    )
                }
                Text(
                    text = stringResource(R.string.action_settings),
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
                        contentDescription = stringResource(R.string.action_refresh),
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
                // 1. Weather & City
                item {
                    SettingsSectionCard(title = "Погода и город") {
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
                                        text = settings.city.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SnowText
                                    )
                                    Text(
                                        text = "${settings.city.region} · ${formatWeatherSyncLabel(state.weather.updatedAtMillis, state.weather.isCachedOffline)}",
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
                                Text(if (state.isLocating) "Поиск..." else "Рядом", color = SnowText)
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
                                Text("Поиск города (например, Казань)", color = MistText.copy(alpha = 0.7f))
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
                                    label = { Text(city.name, style = MaterialTheme.typography.labelMedium) },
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
                            Text("Единицы температуры", style = MaterialTheme.typography.bodyMedium, color = SnowText)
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
                            title = "Автоматическая погода",
                            subtitle = "Использовать реальный прогноз для выбранного города",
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
                                        label = { Text(cond.labelRu) },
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
                    SettingsSectionCard(title = "Время суток и атмосфера") {
                        SettingSwitchRow(
                            title = "Автоматическое время",
                            subtitle = "По часовому поясу выбранного города ($clockText · ${env.phase.labelRu})",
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
                                        label = { Text(preset.labelRu) },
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
                                text = "Выбранный час: $clockText (${env.phase.labelRu})",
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
                    SettingsSectionCard(title = "Сезонная система") {
                        SettingSwitchRow(
                            title = "Автоматический сезон",
                            subtitle = "Определяется календарём и полушарием",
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
                                        label = { Text(season.labelRu) },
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
                            Text("Полушарие", style = MaterialTheme.typography.bodyMedium, color = SnowText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Hemisphere.entries.forEach { h ->
                                    val sel = settings.hemisphere == h
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(hemisphere = h) } },
                                        label = { Text(h.labelRu) },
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
                            Text("Календарь", style = MaterialTheme.typography.bodyMedium, color = SnowText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalendarModel.entries.forEach { m ->
                                    val sel = settings.calendarModel == m
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onUpdateSettings { it.copy(calendarModel = m) } },
                                        label = { Text(if (m == CalendarModel.METEOROLOGICAL) "Метео" else "Астро") },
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
                    SettingsSectionCard(title = "Эффекты сцены") {
                        SettingSwitchRow("Снег", "Падающий снег по погодным данным", settings.enableSnow,
                            { v -> onUpdateSettings { it.copy(enableSnow = v) } }, "settings_snow_switch")
                        SettingSwitchRow("Дождь и лужи", "Капли, рябь и зонтики у жителей", settings.enableRain,
                            { v -> onUpdateSettings { it.copy(enableRain = v) } }, "settings_rain_switch")
                        SettingSwitchRow("Туман", "Мягкое рассеивание дальнего леса", settings.enableFog,
                            { v -> onUpdateSettings { it.copy(enableFog = v) } }, "settings_fog_switch")
                        SettingSwitchRow("Блики и рябь воды", "Солнечное и лунное отражение в озере", settings.enableReflections,
                            { v -> onUpdateSettings { it.copy(enableReflections = v) } }, "settings_reflections_switch")
                        SettingSwitchRow("Мягкие тени", "Направленные тени персонажей", settings.enableShadows,
                            { v -> onUpdateSettings { it.copy(enableShadows = v) } }, "settings_shadows_switch")
                        SettingSwitchRow("Глубина резкости", "Мягкая рамка миниатюры", settings.enableDepthBlur,
                            { v -> onUpdateSettings { it.copy(enableDepthBlur = v) } }, "settings_depth_switch")
                        SettingSwitchRow("Параллакс 3D-макета", "Плавный сдвиг сцены при наклоне и свайпе", settings.enableParallax,
                            { v -> onUpdateSettings { it.copy(enableParallax = v) } }, "settings_parallax_switch")
                        SettingSwitchRow("Реакция на касания", "Искры, круги на воде, птицы и снежки", settings.enableTouchEffects,
                            { v -> onUpdateSettings { it.copy(enableTouchEffects = v) } }, "settings_touch_fx_switch")
                        SettingSwitchRow("Праздничные события", "Салюты, гирлянды, хоровод и подарки", settings.enableHolidayEvents,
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
                                    label = { Text("Авто (по дате)") },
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
                                        label = { Text(holiday.shortLabelRu) },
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
                                Text("Запустить салют", color = SnowText)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Плотность частиц: ${(settings.particleDensity * 100).roundToInt()}%",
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
                    SettingsSectionCard(title = "Звук и новогодние бубенцы") {
                        SettingSwitchRow(
                            title = "Звук погоды и снега",
                            subtitle = "Шорох снега, дождь, ветер, гром и природа",
                            checked = settings.enableAmbientSound,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableAmbientSound = v) } },
                            tag = "settings_sound_switch"
                        )
                        SettingSwitchRow(
                            title = "Слабый голос бубенцов",
                            subtitle = "Тихий перезвон новогодних бубенцов зимой и в снег",
                            checked = settings.enableSleighBells,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(enableSleighBells = v) } },
                            tag = "settings_bells_switch"
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Общая громкость: ${(settings.soundVolume * 100).roundToInt()}%",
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
                            text = "Громкость бубенцов: ${(settings.bellsVolume * 100).roundToInt()}%",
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
                    SettingsSectionCard(title = "Производительность и диагностика") {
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
                                        text = profile.labelRu,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) HearthAmber else SnowText
                                    )
                                    Text(
                                        text = profile.subtitleRu,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MistText
                                    )
                                }
                                if (selected) {
                                    Text("Активен", style = MaterialTheme.typography.labelSmall, color = HearthAmber)
                                }
                            }
                        }
                        HorizontalDivider(color = FrostedBorder, modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DiagnosticCell("FPS", "${diag.fps}")
                            DiagnosticCell("Персонажи", "${diag.activeCharacters}")
                            DiagnosticCell("Частицы", "${diag.activeParticles}")
                            DiagnosticCell("RAM", "${diag.memoryMb} МБ")
                        }
                    }
                }

                // 5. Preview Clock & Info overlay options
                item {
                    SettingsSectionCard(title = "Блок часов в предпросмотре") {
                        SettingSwitchRow("Формат 24 часа", "Выключите для 12-часового формата", settings.use24HourClock,
                            { v -> onUpdateSettings { it.copy(use24HourClock = v) } }, "settings_24h_switch")
                        SettingSwitchRow("Показывать дату", "День недели и число", settings.showDate,
                            { v -> onUpdateSettings { it.copy(showDate = v) } }, "settings_date_switch")
                        SettingSwitchRow("Показывать город", "Название выбранной локации", settings.showCity,
                            { v -> onUpdateSettings { it.copy(showCity = v) } }, "settings_city_switch")
                        SettingSwitchRow("Ветер и влажность", "Дополнительные погодные показатели", settings.showExtraMetrics,
                            { v -> onUpdateSettings { it.copy(showExtraMetrics = v) } }, "settings_extra_switch")
                        SettingSwitchRow("Светлый текст часов", "Высокий контраст на тёмном фоне", settings.clockTextLight,
                            { v -> onUpdateSettings { it.copy(clockTextLight = v) } }, "settings_clock_light_switch")
                    }
                }

                // 6. Privacy & About
                item {
                    SettingsSectionCard(title = "О приложении и приватность") {
                        Text(
                            text = "Живые сезоны · версия 1.0",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowText
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Данные погоды загружаются напрямую по HTTPS из Open-Meteo без передачи персональных данных. Приложение не перехватывает PIN, пароль, биометрию или уведомления.",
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
                                text = "Удалить сохранённый город и данные",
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
            title = { Text(stringResource(R.string.location_rationale_title), color = SnowText) },
            text = { Text(stringResource(R.string.location_rationale_body), color = MistText) },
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
                    Text("Разрешить", color = HearthAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationRationale = false }) {
                    Text("Вручную", color = MistText)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = GlassDarkHeavy,
            title = { Text("Очистить данные?", color = SnowText) },
            text = {
                Text(
                    "Сохранённый город, кэш погоды и все настройки будут сброшены к значениям по умолчанию.",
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
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Отмена", color = MistText)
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
