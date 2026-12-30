package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LocationHelper
import com.example.data.SeasonAndTimeEngine
import com.example.domain.HolidayEvent
import com.example.domain.Season
import com.example.domain.TimeOfDayPreset
import com.example.domain.WeatherCondition
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AlpineInk
import com.example.ui.theme.FrostedBorder
import com.example.ui.theme.GlassDark
import com.example.ui.theme.GlassDarkHeavy
import com.example.ui.theme.GlassLight
import com.example.ui.theme.HearthAmber
import com.example.ui.theme.MistText
import com.example.ui.theme.SnowText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: MainUiState,
    onInstallWallpaper: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRequestLocation: () -> Unit,
    onLocationError: (String) -> Unit,
    onSelectSeason: (Season?) -> Unit,
    onSelectWeather: (WeatherCondition?) -> Unit,
    onSelectTimeAuto: () -> Unit,
    onSelectTimePreset: (TimeOfDayPreset) -> Unit,
    onSelectHoliday: (HolidayEvent?) -> Unit,
    onLaunchFireworks: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var showCompatibilityDialog by remember { mutableStateOf(false) }
    var showLocationRationale by remember { mutableStateOf(false) }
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

    val env = state.environment
    val weather = env.weather
    val settings = state.settings
    val (clockDigits, clockSuffix) = SeasonAndTimeEngine.formatClock(
        env.timeOfDayHour,
        settings.use24HourClock
    )
    val clockLabel = if (clockSuffix.isEmpty()) clockDigits else "$clockDigits $clockSuffix"
    val tempLabel = if (state.weather.hasData) {
        settings.temperatureUnit.format(state.weather.temperatureC)
    } else "—"
    val seasonAccent = Color(env.primarySeason.accentHex)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top frosted status pill + Sound toggle + Compatibility button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = GlassDark,
                    border = BorderStroke(1.dp, FrostedBorder),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(seasonAccent)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = s.seasonLabel(env.primarySeason),
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowText,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(7.dp))
                        Icon(
                            imageVector = weatherConditionIcon(weather.condition),
                            contentDescription = s.weatherLabel(weather.condition),
                            tint = HearthAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "$tempLabel · ${s.cityName(settings.city)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MistText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = onRefreshWeather,
                            modifier = Modifier.testTag("home_refresh_weather_button")
                        ) {
                            if (state.isRefreshingWeather) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = HearthAmber
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.weather.isCachedOffline && state.weather.updatedAtMillis == 0L) {
                                        Icons.Outlined.CloudOff
                                    } else Icons.Outlined.Refresh,
                                    contentDescription = s.actionRefresh,
                                    tint = SnowText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = GlassDark,
                        border = BorderStroke(1.dp, if (state.isLocating) HearthAmber else FrostedBorder)
                    ) {
                        IconButton(
                            onClick = {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    onRequestLocation()
                                } else {
                                    showLocationRationale = true
                                }
                            },
                            modifier = Modifier.testTag("home_location_button")
                        ) {
                            if (state.isLocating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = HearthAmber
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = s.homeLocationDesc,
                                    tint = HearthAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = GlassDark,
                        border = BorderStroke(1.dp, if (settings.enableAmbientSound) HearthAmber.copy(alpha = 0.55f) else FrostedBorder)
                    ) {
                        IconButton(
                            onClick = onToggleSound,
                            modifier = Modifier.testTag("home_sound_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (settings.enableAmbientSound) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = if (settings.enableAmbientSound) s.homeSoundOnDesc else s.homeSoundOffDesc,
                                tint = if (settings.enableAmbientSound) HearthAmber else MistText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = GlassDark,
                        border = BorderStroke(1.dp, FrostedBorder)
                    ) {
                        IconButton(
                            onClick = { showCompatibilityDialog = true },
                            modifier = Modifier.testTag("home_compatibility_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = s.actionCompatibility,
                                tint = SnowText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Transient status toast pill
            AnimatedVisibility(
                visible = state.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = GlassDarkHeavy,
                    border = BorderStroke(1.dp, FrostedBorder)
                ) {
                    Text(
                        text = state.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = SnowText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Bottom floating control deck with quick auto/manual Season & Weather selectors
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = GlassDarkHeavy,
                border = BorderStroke(1.dp, FrostedBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.appName,
                                style = MaterialTheme.typography.displayMedium,
                                color = SnowText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val syncInfo = if (settings.autoWeather) {
                                formatWeatherSyncLabel(
                                    state.weather.updatedAtMillis,
                                    state.weather.isCachedOffline,
                                    settings.use24HourClock,
                                    s
                                )
                            } else s.homeManualSync
                            Text(
                                text = "$clockLabel · ${s.phaseLabel(env.phase)} · ${s.weatherLabel(weather.condition)} · $syncInfo",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = GlassLight,
                                border = BorderStroke(1.dp, HearthAmber.copy(alpha = 0.55f))
                            ) {
                                IconButton(
                                    onClick = onToggleLanguage,
                                    modifier = Modifier.testTag("home_language_toggle_button")
                                ) {
                                    Text(
                                        text = settings.language.shortCode,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = HearthAmber,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = GlassLight,
                                border = BorderStroke(
                                    1.dp,
                                    if (env.activeHoliday != HolidayEvent.NONE) {
                                        Color(env.activeHoliday.accentColor).copy(alpha = 0.7f)
                                    } else FrostedBorder
                                )
                            ) {
                                IconButton(
                                    onClick = onLaunchFireworks,
                                    modifier = Modifier.testTag("home_fireworks_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Celebration,
                                        contentDescription = s.homeLaunchFireworksDesc,
                                        tint = if (env.activeHoliday != HolidayEvent.NONE) {
                                            Color(env.activeHoliday.accentColor)
                                        } else HearthAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (env.activeHoliday != HolidayEvent.NONE) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(env.activeHoliday.accentColor).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(env.activeHoliday.accentColor).copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "${s.holidayShortLabel(env.activeHoliday)} · ${s.holidaySubtitle(env.activeHoliday)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else if (settings.enableAmbientSound && (env.primarySeason == Season.WINTER || weather.condition == WeatherCondition.SNOW) && settings.enableSleighBells) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GlassLight
                        ) {
                            Text(
                                text = s.homeSnowBellsBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = HearthAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Quick Auto / Manual Season selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeQuickChip(
                            label = s.homeSeasonAuto,
                            selected = settings.autoSeason,
                            onClick = { onSelectSeason(null) },
                            tag = "home_season_auto"
                        )
                        Season.entries.forEach { season ->
                            HomeQuickChip(
                                label = s.seasonLabel(season),
                                selected = !settings.autoSeason && settings.manualSeason == season,
                                onClick = { onSelectSeason(season) },
                                tag = "home_season_${season.name.lowercase()}"
                            )
                        }
                    }

                    // Quick Auto / Manual Weather selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeQuickChip(
                            label = s.homeWeatherAuto,
                            selected = settings.autoWeather,
                            onClick = { onSelectWeather(null) },
                            tag = "home_weather_auto"
                        )
                        listOf(
                            WeatherCondition.SNOW,
                            WeatherCondition.RAIN,
                            WeatherCondition.STORM,
                            WeatherCondition.CLEAR,
                            WeatherCondition.OVERCAST,
                            WeatherCondition.FOG
                        ).forEach { cond ->
                            HomeQuickChip(
                                label = s.weatherLabel(cond),
                                selected = !settings.autoWeather && settings.manualWeather == cond,
                                onClick = { onSelectWeather(cond) },
                                tag = "home_weather_${cond.name.lowercase()}"
                            )
                        }
                    }

                    // Quick Auto / Manual Time of Day selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeQuickChip(
                            label = s.homeTimeAuto,
                            selected = settings.autoTimeOfDay,
                            onClick = onSelectTimeAuto,
                            tag = "home_time_auto"
                        )
                        TimeOfDayPreset.entries.forEach { preset ->
                            val targetHour = SeasonAndTimeEngine.resolvePresetHour(
                                preset,
                                weather.sunriseHour,
                                weather.sunsetHour
                            )
                            val isSelected = !settings.autoTimeOfDay &&
                                kotlin.math.abs(settings.manualHour - targetHour) < 0.75f
                            HomeQuickChip(
                                label = s.presetLabel(preset),
                                selected = isSelected,
                                onClick = { onSelectTimePreset(preset) },
                                tag = "home_time_${preset.name.lowercase()}"
                            )
                        }
                    }

                    // Quick Auto / Manual Holiday celebration selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeQuickChip(
                            label = s.homeHolidayAuto,
                            selected = settings.enableHolidayEvents && settings.autoHoliday,
                            onClick = { onSelectHoliday(null) },
                            tag = "home_holiday_auto"
                        )
                        HolidayEvent.entries.forEach { holiday ->
                            val isSelected = !settings.autoHoliday && settings.manualHoliday == holiday
                            HomeQuickChip(
                                label = s.holidayShortLabel(holiday),
                                selected = isSelected,
                                onClick = { onSelectHoliday(holiday) },
                                tag = "home_holiday_${holiday.name.lowercase()}"
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = onInstallWallpaper,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HearthAmber,
                            contentColor = AlpineInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("home_install_wallpaper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.actionInstallWallpaper,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPreview,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = GlassLight,
                                contentColor = SnowText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_preview_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = s.actionPreview,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        FilledTonalButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = GlassLight,
                                contentColor = SnowText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = s.actionSettings,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCompatibilityDialog) {
        AlertDialog(
            onDismissRequest = { showCompatibilityDialog = false },
            containerColor = GlassDarkHeavy,
            title = {
                Text(
                    text = s.lockscreenNoteTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SnowText
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.lockscreenNoteBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistText
                    )
                    Text(
                        text = s.compatibilityProfilesNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowText.copy(alpha = 0.88f)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showCompatibilityDialog = false },
                    modifier = Modifier.testTag("compatibility_close_button")
                ) {
                    Text(s.actionClose, color = HearthAmber)
                }
            }
        )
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
                    Text(s.actionLater, color = MistText)
                }
            }
        )
    }
}

@Composable
private fun HomeQuickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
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
        modifier = Modifier.testTag(tag)
    )
}

fun weatherConditionIcon(condition: WeatherCondition): ImageVector = when (condition) {
    WeatherCondition.CLEAR -> Icons.Outlined.WbSunny
    WeatherCondition.PARTLY_CLOUDY -> Icons.Outlined.Cloud
    WeatherCondition.OVERCAST -> Icons.Outlined.Cloud
    WeatherCondition.FOG -> Icons.Outlined.Grain
    WeatherCondition.DRIZZLE -> Icons.Rounded.WaterDrop
    WeatherCondition.RAIN -> Icons.Rounded.WaterDrop
    WeatherCondition.SNOW -> Icons.Rounded.AcUnit
    WeatherCondition.STORM -> Icons.Outlined.Thunderstorm
}

fun formatWeatherSyncLabel(
    updatedMillis: Long,
    isOffline: Boolean,
    use24Hour: Boolean = true,
    strings: AppStrings = AppStrings.RU
): String {
    if (updatedMillis <= 0L) return strings.weatherNoData
    val pattern = if (use24Hour) "HH:mm" else "h:mm a"
    val fmt = SimpleDateFormat(pattern, Locale.US)
    val timeStr = fmt.format(Date(updatedMillis))
    return if (isOffline) "${strings.weatherCachePrefix} $timeStr" else "${strings.weatherUpdatedPrefix} $timeStr"
}
