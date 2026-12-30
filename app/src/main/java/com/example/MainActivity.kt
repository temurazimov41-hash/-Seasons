package com.example

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.WeatherSyncJobService
import com.example.ui.AppRoute
import com.example.ui.DioramaViewport
import com.example.ui.HomeScreen
import com.example.ui.MainViewModel
import com.example.ui.PreviewScreen
import com.example.ui.SettingsScreen
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LivingSeasonsTheme
import com.example.wallpaper.LivingSeasonsWallpaperService

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WeatherSyncJobService.schedule(this)

        setContent {
            LivingSeasonsTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val strings = AppStrings.forLanguage(state.settings.language)

                CompositionLocalProvider(LocalAppStrings provides strings) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Shared live miniature diorama runs seamlessly behind Home, Preview, and Settings
                        DioramaViewport(
                            environmentState = state.environment,
                            fireworkTriggerSeq = state.fireworkTriggerSeq,
                            onDiagnosticsUpdated = viewModel::updateDiagnostics,
                            modifier = Modifier.fillMaxSize()
                        )

                        AnimatedContent(
                            targetState = state.route,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "route_transition"
                        ) { route ->
                            when (route) {
                                AppRoute.HOME -> HomeScreen(
                                    state = state,
                                    onInstallWallpaper = { launchLiveWallpaperPicker(strings.wallpaperPickerUnavailable) },
                                    onOpenPreview = { viewModel.navigateTo(AppRoute.PREVIEW) },
                                    onOpenSettings = { viewModel.navigateTo(AppRoute.SETTINGS) },
                                    onRefreshWeather = { viewModel.refreshWeather() },
                                    onRequestLocation = { viewModel.locateAndApplyWeather(this@MainActivity) },
                                    onLocationError = viewModel::reportLocationError,
                                    onSelectSeason = viewModel::selectSeasonMode,
                                    onSelectWeather = viewModel::selectWeatherMode,
                                    onSelectTimeAuto = viewModel::selectTimeOfDayAuto,
                                    onSelectTimePreset = viewModel::selectTimeOfDayPreset,
                                    onSelectHoliday = viewModel::selectHolidayMode,
                                    onLaunchFireworks = viewModel::triggerFireworkSalvo,
                                    onToggleSound = viewModel::toggleAmbientSound,
                                    onToggleLanguage = viewModel::toggleLanguage
                                )
                                AppRoute.PREVIEW -> PreviewScreen(
                                    state = state,
                                    onBack = { viewModel.navigateTo(AppRoute.HOME) },
                                    onInstallWallpaper = { launchLiveWallpaperPicker(strings.wallpaperPickerUnavailable) },
                                    onSelectSeason = viewModel::setPreviewSeason,
                                    onChangeHour = viewModel::setPreviewHour,
                                    onSelectTimePreset = viewModel::selectTimeOfDayPreset,
                                    onSelectWeather = viewModel::setPreviewWeather,
                                    onToggleClock = viewModel::setShowPreviewClock,
                                    onToggleSound = viewModel::toggleAmbientSound
                                )
                                AppRoute.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onBack = { viewModel.navigateTo(AppRoute.HOME) },
                                    onUpdateSettings = viewModel::updateSettings,
                                    onSelectLanguage = viewModel::selectLanguage,
                                    onSelectCity = viewModel::selectCity,
                                    onSearchCities = viewModel::updateCitySearch,
                                    onRequestLocation = { viewModel.locateAndApplyWeather(this@MainActivity) },
                                    onLocationError = viewModel::reportLocationError,
                                    onSelectTimeAuto = viewModel::selectTimeOfDayAuto,
                                    onSelectTimePreset = viewModel::selectTimeOfDayPreset,
                                    onSetManualHour = { viewModel.setManualHour(it) },
                                    onSelectHoliday = viewModel::selectHolidayMode,
                                    onLaunchFireworks = viewModel::triggerFireworkSalvo,
                                    onRefreshWeather = { viewModel.refreshWeather() },
                                    onDeleteUserData = viewModel::deleteUserData
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun launchLiveWallpaperPicker(unavailableMessage: String) {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@MainActivity, LivingSeasonsWallpaperService::class.java)
            )
        }
        val opened = runCatching { startActivity(intent) }.isSuccess
        if (!opened) {
            val fallback = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
            val fallbackOpened = runCatching { startActivity(fallback) }.isSuccess
            if (!fallbackOpened) {
                Toast.makeText(
                    this,
                    unavailableMessage,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
