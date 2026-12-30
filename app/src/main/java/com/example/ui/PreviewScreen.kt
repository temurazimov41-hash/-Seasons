package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SeasonAndTimeEngine
import com.example.domain.Season
import com.example.domain.TimeOfDayPreset
import com.example.domain.WeatherCondition
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AlpineInk
import com.example.ui.theme.FrostedBorder
import com.example.ui.theme.GlassDark
import com.example.ui.theme.GlassDarkHeavy
import com.example.ui.theme.GlassLight
import com.example.ui.theme.HearthAmber
import com.example.ui.theme.MistText
import com.example.ui.theme.SnowText
import kotlin.math.roundToInt

@Composable
fun PreviewScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onInstallWallpaper: () -> Unit,
    onSelectSeason: (Season?) -> Unit,
    onChangeHour: (Float?) -> Unit,
    onSelectTimePreset: (TimeOfDayPreset) -> Unit,
    onSelectWeather: (WeatherCondition?) -> Unit,
    onToggleClock: (Boolean) -> Unit,
    onToggleSound: () -> Unit
) {
    BackHandler(onBack = onBack)
    var panelExpanded by remember { mutableStateOf(true) }

    val s = LocalAppStrings.current
    val env = state.environment
    val settings = state.settings
    val (clockDigits, clockSuffix) = SeasonAndTimeEngine.formatClock(
        env.timeOfDayHour,
        settings.use24HourClock
    )
    val inkColor = if (settings.clockTextLight) Color.White else Color(0xFF14202C)
    val inkShadow = Shadow(
        color = if (settings.clockTextLight) Color.Black.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.55f),
        offset = Offset(0f, 3f),
        blurRadius = 12f
    )
    val dayKey = SeasonAndTimeEngine.localDayKey(env.weather.utcOffsetSeconds, state.currentTimeMillis)
    val dateLabel = remember(env.weather.utcOffsetSeconds, dayKey, settings.language) {
        SeasonAndTimeEngine.formatDate(env.weather.utcOffsetSeconds, state.currentTimeMillis, settings.language)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = GlassDark,
                    border = BorderStroke(1.dp, FrostedBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("preview_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = s.actionBack,
                            tint = SnowText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = GlassDark,
                    border = BorderStroke(1.dp, FrostedBorder)
                ) {
                    Text(
                        text = s.previewTopPill,
                        style = MaterialTheme.typography.labelSmall,
                        color = MistText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = GlassDark,
                        border = BorderStroke(1.dp, if (settings.enableAmbientSound) HearthAmber.copy(alpha = 0.55f) else FrostedBorder)
                    ) {
                        IconButton(
                            onClick = onToggleSound,
                            modifier = Modifier.testTag("preview_sound_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (settings.enableAmbientSound) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = if (settings.enableAmbientSound) s.homeSoundOnDesc else s.homeSoundOffDesc,
                                tint = if (settings.enableAmbientSound) HearthAmber else MistText
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = GlassDark,
                        border = BorderStroke(1.dp, FrostedBorder)
                    ) {
                        IconButton(
                            onClick = { onToggleClock(!state.showPreviewClockOverlay) },
                            modifier = Modifier.testTag("preview_toggle_clock_button")
                        ) {
                            Icon(
                                imageVector = if (state.showPreviewClockOverlay) {
                                    Icons.Outlined.VisibilityOff
                                } else Icons.Outlined.Visibility,
                                contentDescription = s.previewToggleClockDesc,
                                tint = SnowText
                            )
                        }
                    }
                }
            }

            // Lock-screen preview clock overlay placed in calm upper area
            AnimatedVisibility(
                visible = state.showPreviewClockOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (settings.showDate) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.titleMedium.copy(shadow = inkShadow),
                            color = inkColor.copy(alpha = 0.92f)
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = clockDigits,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 72.sp,
                                lineHeight = 74.sp,
                                shadow = inkShadow
                            ),
                            color = inkColor
                        )
                        if (clockSuffix.isNotEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = clockSuffix,
                                style = MaterialTheme.typography.titleMedium.copy(shadow = inkShadow),
                                color = inkColor.copy(alpha = 0.9f),
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = weatherConditionIcon(env.weather.condition),
                            contentDescription = s.weatherLabel(env.weather.condition),
                            tint = inkColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = buildString {
                                append(
                                    if (state.weather.hasData) {
                                        settings.temperatureUnit.format(env.weather.temperatureC)
                                    } else "—"
                                )
                                append(" · ")
                                append(s.weatherLabel(env.weather.condition))
                                if (settings.showCity) {
                                    append(" · ")
                                    append(s.cityName(settings.city))
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(shadow = inkShadow),
                            color = inkColor.copy(alpha = 0.92f)
                        )
                    }

                    if (settings.showExtraMetrics && (state.weather.hasData || !settings.autoWeather)) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Air,
                                    contentDescription = s.previewWindDesc,
                                    tint = inkColor.copy(alpha = 0.86f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${env.weather.windSpeedKmh.roundToInt()} ${if (settings.language == com.example.domain.AppLanguage.EN) "km/h" else "км/ч"}",
                                    style = MaterialTheme.typography.labelMedium.copy(shadow = inkShadow),
                                    color = inkColor.copy(alpha = 0.86f)
                                )
                            }
                            if (state.weather.hasData) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.WaterDrop,
                                        contentDescription = s.previewHumidityDesc,
                                        tint = inkColor.copy(alpha = 0.86f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${env.weather.humidityPercent}%",
                                        style = MaterialTheme.typography.labelMedium.copy(shadow = inkShadow),
                                        color = inkColor.copy(alpha = 0.86f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible Studio Controls panel
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = GlassDarkHeavy,
                border = BorderStroke(1.dp, FrostedBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable { panelExpanded = !panelExpanded }
                            .testTag("preview_panel_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${s.previewScenePrefix}: ${s.seasonLabel(env.primarySeason)} · ${s.phaseLabel(env.phase)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowText
                            )
                            Text(
                                text = s.previewPanelSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MistText
                            )
                        }
                        Icon(
                            imageVector = if (panelExpanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                            contentDescription = s.previewPanelToggleDesc,
                            tint = SnowText
                        )
                    }

                    AnimatedVisibility(
                        visible = panelExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Season row with smooth cross-fade
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SeasonChip(
                                    label = s.actionAuto,
                                    selected = settings.autoSeason,
                                    onClick = { onSelectSeason(null) },
                                    tag = "preview_season_auto"
                                )
                                Season.entries.forEach { season ->
                                    SeasonChip(
                                        label = s.seasonLabel(season),
                                        selected = !settings.autoSeason && settings.manualSeason == season,
                                        onClick = { onSelectSeason(season) },
                                        tag = "preview_season_${season.name.lowercase()}"
                                    )
                                }
                            }

                            // Time of day scrubber
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = HearthAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (settings.autoTimeOfDay) {
                                                s.previewTimeAutoLabel(clockDigits)
                                            } else {
                                                s.previewTimeManualLabel(clockDigits)
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SnowText
                                        )
                                    }
                                    if (!settings.autoTimeOfDay) {
                                        Text(
                                            text = s.actionAuto,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = HearthAmber,
                                            modifier = Modifier
                                                .clickable { onChangeHour(null) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .testTag("preview_reset_hour")
                                        )
                                    }
                                }
                                Slider(
                                    value = env.timeOfDayHour,
                                    onValueChange = { onChangeHour(it) },
                                    valueRange = 0f..23.9f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = HearthAmber,
                                        activeTrackColor = HearthAmber,
                                        inactiveTrackColor = GlassLight
                                    ),
                                    modifier = Modifier.testTag("preview_time_slider")
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SeasonChip(
                                        label = s.actionAuto,
                                        selected = settings.autoTimeOfDay,
                                        onClick = { onChangeHour(null) },
                                        tag = "preview_time_auto"
                                    )
                                    TimeOfDayPreset.entries.forEach { preset ->
                                        val targetHour = SeasonAndTimeEngine.resolvePresetHour(
                                            preset,
                                            env.weather.sunriseHour,
                                            env.weather.sunsetHour
                                        )
                                        val selected = !settings.autoTimeOfDay &&
                                            kotlin.math.abs(settings.manualHour - targetHour) < 0.75f
                                        SeasonChip(
                                            label = s.presetLabel(preset),
                                            selected = selected,
                                            onClick = { onSelectTimePreset(preset) },
                                            tag = "preview_time_${preset.name.lowercase()}"
                                        )
                                    }
                                }
                            }

                            // Weather effects showcase
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SeasonChip(
                                    label = s.previewWeatherApiChip,
                                    selected = settings.autoWeather,
                                    onClick = { onSelectWeather(null) },
                                    tag = "preview_weather_auto"
                                )
                                listOf(
                                    WeatherCondition.CLEAR,
                                    WeatherCondition.OVERCAST,
                                    WeatherCondition.RAIN,
                                    WeatherCondition.SNOW,
                                    WeatherCondition.FOG,
                                    WeatherCondition.STORM
                                ).forEach { cond ->
                                    SeasonChip(
                                        label = s.weatherLabel(cond),
                                        selected = !settings.autoWeather && settings.manualWeather == cond,
                                        onClick = { onSelectWeather(cond) },
                                        tag = "preview_weather_${cond.name.lowercase()}"
                                    )
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            Button(
                                onClick = onInstallWallpaper,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HearthAmber,
                                    contentColor = AlpineInk
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("preview_install_wallpaper_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wallpaper,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = s.actionInstallWallpaper,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonChip(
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
