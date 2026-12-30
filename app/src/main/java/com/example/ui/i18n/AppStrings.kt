package com.example.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.AppLanguage
import com.example.domain.CalendarModel
import com.example.domain.CityOption
import com.example.domain.Hemisphere
import com.example.domain.HolidayEvent
import com.example.domain.QualityProfile
import com.example.domain.Season
import com.example.domain.TimeOfDayPhase
import com.example.domain.TimeOfDayPreset
import com.example.domain.WeatherCondition

/**
 * Centralized, zero-restart localization catalog for instant RU / EN interface switching.
 */
data class AppStrings(
    val language: AppLanguage,
    val appName: String,
    val actionInstallWallpaper: String,
    val actionPreview: String,
    val actionSettings: String,
    val actionCompatibility: String,
    val actionRefresh: String,
    val actionBack: String,
    val actionClose: String,
    val actionAllow: String,
    val actionLater: String,
    val actionManual: String,
    val actionDelete: String,
    val actionCancel: String,
    val actionActive: String,
    val actionAuto: String,
    val actionManualLabel: String,

    // HomeScreen
    val homeSeasonAuto: String,
    val homeWeatherAuto: String,
    val homeTimeAuto: String,
    val homeHolidayAuto: String,
    val homeSnowBellsBadge: String,
    val homeLaunchFireworksDesc: String,
    val homeSoundOnDesc: String,
    val homeSoundOffDesc: String,
    val homeLocationDesc: String,
    val homeLangToggleDesc: String,
    val homeManualSync: String,
    val weatherNoData: String,
    val weatherCachePrefix: String,
    val weatherUpdatedPrefix: String,
    val lockscreenNoteTitle: String,
    val lockscreenNoteBody: String,
    val compatibilityProfilesNote: String,
    val locationRationaleTitle: String,
    val locationRationaleBody: String,
    val wallpaperPickerUnavailable: String,

    // PreviewScreen
    val previewTopPill: String,
    val previewToggleClockDesc: String,
    val previewPanelToggleDesc: String,
    val previewScenePrefix: String,
    val previewPanelSubtitle: String,
    val previewTimeAutoLabel: (String) -> String,
    val previewTimeManualLabel: (String) -> String,
    val previewWeatherApiChip: String,
    val previewWindDesc: String,
    val previewHumidityDesc: String,

    // SettingsScreen
    val settingsLanguageTitle: String,
    val settingsLanguageSubtitle: String,
    val settingsWeatherCityTitle: String,
    val settingsSearching: String,
    val settingsNearby: String,
    val settingsCitySearchPlaceholder: String,
    val settingsTempUnits: String,
    val settingsAutoWeatherTitle: String,
    val settingsAutoWeatherSub: String,
    val settingsTimeSectionTitle: String,
    val settingsAutoTimeTitle: String,
    val settingsAutoTimeSub: (String, String) -> String,
    val settingsSelectedHour: (String, String) -> String,
    val settingsSeasonSectionTitle: String,
    val settingsAutoSeasonTitle: String,
    val settingsAutoSeasonSub: String,
    val settingsHemisphere: String,
    val settingsCalendar: String,
    val settingsCalendarMeteo: String,
    val settingsCalendarAstro: String,
    val settingsEffectsTitle: String,
    val settingsSnowTitle: String,
    val settingsSnowSub: String,
    val settingsRainTitle: String,
    val settingsRainSub: String,
    val settingsFogTitle: String,
    val settingsFogSub: String,
    val settingsReflectionsTitle: String,
    val settingsReflectionsSub: String,
    val settingsShadowsTitle: String,
    val settingsShadowsSub: String,
    val settingsDepthTitle: String,
    val settingsDepthSub: String,
    val settingsParallaxTitle: String,
    val settingsParallaxSub: String,
    val settingsTouchFxTitle: String,
    val settingsTouchFxSub: String,
    val settingsHolidayTitle: String,
    val settingsHolidaySub: String,
    val settingsHolidayAutoChip: String,
    val settingsLaunchFireworks: String,
    val settingsParticleDensity: (Int) -> String,
    val settingsSoundSectionTitle: String,
    val settingsAmbientSoundTitle: String,
    val settingsAmbientSoundSub: String,
    val settingsSleighBellsTitle: String,
    val settingsSleighBellsSub: String,
    val settingsMasterVolume: (Int) -> String,
    val settingsBellsVolume: (Int) -> String,
    val settingsPerformanceTitle: String,
    val settingsDiagFps: String,
    val settingsDiagCharacters: String,
    val settingsDiagParticles: String,
    val settingsDiagRam: String,
    val settingsMbUnit: String,
    val settingsClockSectionTitle: String,
    val settings24hTitle: String,
    val settings24hSub: String,
    val settingsDateTitle: String,
    val settingsDateSub: String,
    val settingsCityTitle: String,
    val settingsCitySub: String,
    val settingsExtraTitle: String,
    val settingsExtraSub: String,
    val settingsClockLightTitle: String,
    val settingsClockLightSub: String,
    val settingsPrivacyTitle: String,
    val settingsVersionLine: String,
    val settingsPrivacyBody: String,
    val settingsDeleteDataButton: String,
    val settingsDeleteDialogTitle: String,
    val settingsDeleteDialogBody: String,

    // ViewModel / status messages
    val statusWeatherUpdated: (String) -> String,
    val statusOfflineCached: String,
    val statusOfflineNoData: String,
    val statusLocating: String,
    val statusGeolocationFound: (String) -> String,
    val statusLocationDenied: String,
    val statusLocationDisabled: String,
    val statusLocationUnavailable: String,
    val statusHolidayAuto: String,
    val statusHolidayOff: String,
    val statusDataCleared: String,
    val regionByGeolocation: String
) {
    fun seasonLabel(season: Season): String = when (language) {
        AppLanguage.RU -> season.labelRu
        AppLanguage.EN -> when (season) {
            Season.WINTER -> "Winter"
            Season.SPRING -> "Spring"
            Season.SUMMER -> "Summer"
            Season.AUTUMN -> "Autumn"
        }
    }

    fun weatherLabel(condition: WeatherCondition): String = when (language) {
        AppLanguage.RU -> condition.labelRu
        AppLanguage.EN -> when (condition) {
            WeatherCondition.CLEAR -> "Clear"
            WeatherCondition.PARTLY_CLOUDY -> "Partly cloudy"
            WeatherCondition.OVERCAST -> "Overcast"
            WeatherCondition.FOG -> "Fog"
            WeatherCondition.DRIZZLE -> "Drizzle"
            WeatherCondition.RAIN -> "Rain"
            WeatherCondition.SNOW -> "Snow"
            WeatherCondition.STORM -> "Storm"
        }
    }

    fun phaseLabel(phase: TimeOfDayPhase): String = when (language) {
        AppLanguage.RU -> phase.labelRu
        AppLanguage.EN -> when (phase) {
            TimeOfDayPhase.DAWN -> "Dawn"
            TimeOfDayPhase.MORNING -> "Morning"
            TimeOfDayPhase.DAY -> "Day"
            TimeOfDayPhase.GOLDEN_HOUR -> "Golden hour"
            TimeOfDayPhase.SUNSET -> "Sunset"
            TimeOfDayPhase.DUSK -> "Dusk"
            TimeOfDayPhase.NIGHT -> "Night"
        }
    }

    fun presetLabel(preset: TimeOfDayPreset): String = when (language) {
        AppLanguage.RU -> preset.labelRu
        AppLanguage.EN -> when (preset) {
            TimeOfDayPreset.DAWN -> "Dawn"
            TimeOfDayPreset.MORNING -> "Morning"
            TimeOfDayPreset.DAY -> "Day"
            TimeOfDayPreset.SUNSET -> "Sunset"
            TimeOfDayPreset.DUSK -> "Dusk"
            TimeOfDayPreset.NIGHT -> "Night"
        }
    }

    fun hemisphereLabel(h: Hemisphere): String = when (language) {
        AppLanguage.RU -> h.labelRu
        AppLanguage.EN -> when (h) {
            Hemisphere.NORTHERN -> "Northern"
            Hemisphere.SOUTHERN -> "Southern"
        }
    }

    fun calendarLabel(m: CalendarModel): String = when (language) {
        AppLanguage.RU -> if (m == CalendarModel.METEOROLOGICAL) settingsCalendarMeteo else settingsCalendarAstro
        AppLanguage.EN -> if (m == CalendarModel.METEOROLOGICAL) settingsCalendarMeteo else settingsCalendarAstro
    }

    fun qualityLabel(p: QualityProfile): String = when (language) {
        AppLanguage.RU -> p.labelRu
        AppLanguage.EN -> when (p) {
            QualityProfile.AUTO -> "Auto"
            QualityProfile.ECO -> "Eco"
            QualityProfile.STANDARD -> "Standard"
            QualityProfile.HIGH -> "High"
        }
    }

    fun qualitySubtitle(p: QualityProfile): String = when (language) {
        AppLanguage.RU -> p.subtitleRu
        AppLanguage.EN -> when (p) {
            QualityProfile.AUTO -> "Adapts to battery saver"
            QualityProfile.ECO -> "15 FPS · minimum power"
            QualityProfile.STANDARD -> "24 FPS · balanced quality"
            QualityProfile.HIGH -> "30 FPS · maximum detail"
        }
    }

    fun holidayLabel(h: HolidayEvent): String = when (language) {
        AppLanguage.RU -> h.labelRu
        AppLanguage.EN -> when (h) {
            HolidayEvent.NONE -> "None"
            HolidayEvent.NEW_YEAR -> "New Year"
            HolidayEvent.CHRISTMAS -> "Christmas"
            HolidayEvent.VALENTINES -> "Valentine's Day"
            HolidayEvent.WOMENS_DAY -> "Women's Day"
            HolidayEvent.NAVRUZ -> "Nowruz"
            HolidayEvent.EASTER -> "Easter"
            HolidayEvent.VICTORY_DAY -> "Victory Day"
            HolidayEvent.SUMMER_SOLSTICE -> "Summer Solstice"
            HolidayEvent.HALLOWEEN -> "Halloween"
            HolidayEvent.DIWALI -> "Diwali"
            HolidayEvent.EID -> "Eid"
            HolidayEvent.FESTIVAL -> "City Festival"
        }
    }

    fun holidayShortLabel(h: HolidayEvent): String = when (language) {
        AppLanguage.RU -> h.shortLabelRu
        AppLanguage.EN -> when (h) {
            HolidayEvent.NONE -> "None"
            HolidayEvent.NEW_YEAR -> "New Year"
            HolidayEvent.CHRISTMAS -> "Christmas"
            HolidayEvent.VALENTINES -> "Valentine"
            HolidayEvent.WOMENS_DAY -> "Mar 8"
            HolidayEvent.NAVRUZ -> "Nowruz"
            HolidayEvent.EASTER -> "Easter"
            HolidayEvent.VICTORY_DAY -> "May 9"
            HolidayEvent.SUMMER_SOLSTICE -> "Solstice"
            HolidayEvent.HALLOWEEN -> "Halloween"
            HolidayEvent.DIWALI -> "Diwali"
            HolidayEvent.EID -> "Eid"
            HolidayEvent.FESTIVAL -> "Festival"
        }
    }

    fun holidaySubtitle(h: HolidayEvent): String = when (language) {
        AppLanguage.RU -> h.subtitleRu
        AppLanguage.EN -> when (h) {
            HolidayEvent.NONE -> "A calm regular day"
            HolidayEvent.NEW_YEAR -> "Fireworks, garlands, gifts & circle dance"
            HolidayEvent.CHRISTMAS -> "Star on the tree, candles, gifts & warm lights"
            HolidayEvent.VALENTINES -> "Floating hearts, pink garlands & sparkles"
            HolidayEvent.WOMENS_DAY -> "Mimosa bouquets, petals & spring fireworks"
            HolidayEvent.NAVRUZ -> "Spring circle dance, confetti & emerald fireworks"
            HolidayEvent.EASTER -> "Pastel garlands, painted eggs & spring sparks"
            HolidayEvent.VICTORY_DAY -> "Festive fireworks, lights & joyful square"
            HolidayEvent.SUMMER_SOLSTICE -> "Bonfire, floating lights & warm lanterns"
            HolidayEvent.HALLOWEEN -> "Glowing pumpkins, witch hats & mystic lights"
            HolidayEvent.DIWALI -> "Festival of lights, diyas & sky lanterns"
            HolidayEvent.EID -> "Emerald & gold lanterns, fireworks & joy"
            HolidayEvent.FESTIVAL -> "Grand fireworks, balloons, confetti & dancing"
        }
    }

    fun cityName(city: CityOption): String = if (language == AppLanguage.RU) {
        city.name
    } else {
        PRESET_CITY_EN[city.name] ?: city.name
    }

    fun cityRegion(city: CityOption): String = if (language == AppLanguage.RU) {
        city.region
    } else {
        if (city.region == "По геолокации") regionByGeolocation
        else PRESET_REGION_EN[city.region] ?: city.region
    }

    companion object {
        private val PRESET_CITY_EN = mapOf(
            "Москва" to "Moscow",
            "Санкт-Петербург" to "Saint Petersburg",
            "Казань" to "Kazan",
            "Екатеринбург" to "Yekaterinburg",
            "Новосибирск" to "Novosibirsk",
            "Сочи" to "Sochi",
            "Калининград" to "Kaliningrad",
            "Минск" to "Minsk",
            "Алматы" to "Almaty",
            "Ташкент" to "Tashkent",
            "Рейкьявик" to "Reykjavik",
            "Цюрих" to "Zurich"
        )

        private val PRESET_REGION_EN = mapOf(
            "Россия" to "Russia",
            "Беларусь" to "Belarus",
            "Казахстан" to "Kazakhstan",
            "Узбекистан" to "Uzbekistan",
            "Исландия" to "Iceland",
            "Швейцария" to "Switzerland"
        )

        val RU = AppStrings(
            language = AppLanguage.RU,
            appName = "Живые сезоны",
            actionInstallWallpaper = "Установить обои",
            actionPreview = "Предпросмотр",
            actionSettings = "Настройки",
            actionCompatibility = "Справка",
            actionRefresh = "Обновить",
            actionBack = "Назад",
            actionClose = "Закрыть",
            actionAllow = "Разрешить",
            actionLater = "Позже",
            actionManual = "Вручную",
            actionDelete = "Удалить",
            actionCancel = "Отмена",
            actionActive = "Активен",
            actionAuto = "Авто",
            actionManualLabel = "Вручную",
            homeSeasonAuto = "Сезон: Авто",
            homeWeatherAuto = "Погода: Авто",
            homeTimeAuto = "Время: Авто",
            homeHolidayAuto = "Праздник: Авто",
            homeSnowBellsBadge = "Снег · бубенцы",
            homeLaunchFireworksDesc = "Запустить салют",
            homeSoundOnDesc = "Выключить звук",
            homeSoundOffDesc = "Включить звук",
            homeLocationDesc = "Погода по геолокации",
            homeLangToggleDesc = "Переключить язык интерфейса RU / EN",
            homeManualSync = "вручную",
            weatherNoData = "нет данных",
            weatherCachePrefix = "кэш",
            weatherUpdatedPrefix = "обн.",
            lockscreenNoteTitle = "Ограничение экрана блокировки Android",
            lockscreenNoteBody = "Живые обои устанавливаются через штатный механизм Android. Возможность выбора экрана блокировки зависит от версии ОС и производителя устройства (Pixel, Samsung, Xiaomi и др.). Системные часы, уведомления и PIN/пароль всегда контролируются Android. Блок часов в режиме предпросмотра демонстрирует композицию сцены.",
            compatibilityProfilesNote = "Проверенные профили: Google Pixel, Samsung Galaxy, Xiaomi/Redmi/POCO, OnePlus. При выключении экрана рендеринг полностью останавливается.",
            locationRationaleTitle = "Определение города",
            locationRationaleBody = "Местоположение используется только по вашему запросу, чтобы определить город и загрузить точную погоду по HTTPS из Open-Meteo. Подойдёт как точная, так и приблизительная геолокация — город всегда можно выбрать вручную. Часы и звук работают без разрешений.",
            wallpaperPickerUnavailable = "На этом устройстве выбор живых обоев недоступен из приложения",
            previewTopPill = "Предпросмотр · часы системы Android",
            previewToggleClockDesc = "Показать или скрыть часы предпросмотра",
            previewPanelToggleDesc = "Свернуть или развернуть панель",
            previewScenePrefix = "Сцена",
            previewPanelSubtitle = "Изменения сразу применяются к сцене и живым обоям",
            previewTimeAutoLabel = { t -> "Время суток: $t (Авто)" },
            previewTimeManualLabel = { t -> "Время суток: $t (Вручную)" },
            previewWeatherApiChip = "Погода API",
            previewWindDesc = "Ветер",
            previewHumidityDesc = "Влажность",
            settingsLanguageTitle = "Язык интерфейса",
            settingsLanguageSubtitle = "Мгновенное переключение без перезапуска приложения",
            settingsWeatherCityTitle = "Погода и город",
            settingsSearching = "Поиск...",
            settingsNearby = "Рядом",
            settingsCitySearchPlaceholder = "Поиск города (например, Казань)",
            settingsTempUnits = "Единицы температуры",
            settingsAutoWeatherTitle = "Автоматическая погода",
            settingsAutoWeatherSub = "Использовать реальный прогноз для выбранного города",
            settingsTimeSectionTitle = "Время суток и атмосфера",
            settingsAutoTimeTitle = "Автоматическое время",
            settingsAutoTimeSub = { clock, phase -> "По часовому поясу выбранного города ($clock · $phase)" },
            settingsSelectedHour = { clock, phase -> "Выбранный час: $clock ($phase)" },
            settingsSeasonSectionTitle = "Сезонная система",
            settingsAutoSeasonTitle = "Автоматический сезон",
            settingsAutoSeasonSub = "Определяется календарём и полушарием",
            settingsHemisphere = "Полушарие",
            settingsCalendar = "Календарь",
            settingsCalendarMeteo = "Метео",
            settingsCalendarAstro = "Астро",
            settingsEffectsTitle = "Эффекты сцены",
            settingsSnowTitle = "Снег",
            settingsSnowSub = "Падающий снег по погодным данным",
            settingsRainTitle = "Дождь и лужи",
            settingsRainSub = "Капли, рябь и зонтики у жителей",
            settingsFogTitle = "Туман",
            settingsFogSub = "Мягкое рассеивание дальнего леса",
            settingsReflectionsTitle = "Блики и рябь воды",
            settingsReflectionsSub = "Солнечное и лунное отражение в озере",
            settingsShadowsTitle = "Мягкие тени",
            settingsShadowsSub = "Направленные тени персонажей",
            settingsDepthTitle = "Глубина резкости",
            settingsDepthSub = "Мягкая рамка миниатюры",
            settingsParallaxTitle = "Параллакс 3D-макета",
            settingsParallaxSub = "Плавный сдвиг сцены при наклоне и свайпе",
            settingsTouchFxTitle = "Реакция на касания",
            settingsTouchFxSub = "Искры, круги на воде, птицы и снежки",
            settingsHolidayTitle = "Праздничные события",
            settingsHolidaySub = "Включаются автоматически только в день самого праздника",
            settingsHolidayAutoChip = "Авто (по дате)",
            settingsLaunchFireworks = "Запустить салют",
            settingsParticleDensity = { pct -> "Плотность частиц: $pct%" },
            settingsSoundSectionTitle = "Звук и новогодние бубенцы",
            settingsAmbientSoundTitle = "Звук погоды и снега",
            settingsAmbientSoundSub = "Шорох снега, дождь, ветер, гром и природа",
            settingsSleighBellsTitle = "Слабый голос бубенцов",
            settingsSleighBellsSub = "Тихий перезвон новогодних бубенцов зимой и в снег",
            settingsMasterVolume = { pct -> "Общая громкость: $pct%" },
            settingsBellsVolume = { pct -> "Громкость бубенцов: $pct%" },
            settingsPerformanceTitle = "Производительность и диагностика",
            settingsDiagFps = "FPS",
            settingsDiagCharacters = "Персонажи",
            settingsDiagParticles = "Частицы",
            settingsDiagRam = "RAM",
            settingsMbUnit = "МБ",
            settingsClockSectionTitle = "Блок часов в предпросмотре",
            settings24hTitle = "Формат 24 часа",
            settings24hSub = "Выключите для 12-часового формата",
            settingsDateTitle = "Показывать дату",
            settingsDateSub = "День недели и число",
            settingsCityTitle = "Показывать город",
            settingsCitySub = "Название выбранной локации",
            settingsExtraTitle = "Ветер и влажность",
            settingsExtraSub = "Дополнительные погодные показатели",
            settingsClockLightTitle = "Светлый текст часов",
            settingsClockLightSub = "Высокий контраст на тёмном фоне",
            settingsPrivacyTitle = "О приложении и приватность",
            settingsVersionLine = "Живые сезоны · версия 1.0",
            settingsPrivacyBody = "Данные погоды загружаются напрямую по HTTPS из Open-Meteo (open-meteo.com) без рекламы, аналитики и учётных записей. Часы и звук работают без разрешений. Приложение не перехватывает PIN, пароль, биометрию или уведомления.",
            settingsDeleteDataButton = "Удалить сохранённый город и данные",
            settingsDeleteDialogTitle = "Очистить данные?",
            settingsDeleteDialogBody = "Сохранённый город, кэш погоды и все настройки будут сброшены к значениям по умолчанию.",
            statusWeatherUpdated = { city -> "Погода обновлена ($city)" },
            statusOfflineCached = "Нет сети — показаны сохранённые данные",
            statusOfflineNoData = "Нет сети — не удалось загрузить погоду",
            statusLocating = "Определяем местоположение...",
            statusGeolocationFound = { city -> "Геолокация: $city" },
            statusLocationDenied = "Доступ к геолокации отклонён — выберите город вручную",
            statusLocationDisabled = "Включите геолокацию (GPS) в настройках устройства",
            statusLocationUnavailable = "Не удалось получить координаты — выберите город вручную",
            statusHolidayAuto = "Праздник: только в день праздника (по дате)",
            statusHolidayOff = "Праздник отключён",
            statusDataCleared = "Сохранённый город и настройки удалены",
            regionByGeolocation = "По геолокации"
        )

        val EN = AppStrings(
            language = AppLanguage.EN,
            appName = "Living Seasons",
            actionInstallWallpaper = "Set Wallpaper",
            actionPreview = "Preview",
            actionSettings = "Settings",
            actionCompatibility = "Info",
            actionRefresh = "Refresh",
            actionBack = "Back",
            actionClose = "Close",
            actionAllow = "Allow",
            actionLater = "Later",
            actionManual = "Manual",
            actionDelete = "Delete",
            actionCancel = "Cancel",
            actionActive = "Active",
            actionAuto = "Auto",
            actionManualLabel = "Manual",
            homeSeasonAuto = "Season: Auto",
            homeWeatherAuto = "Weather: Auto",
            homeTimeAuto = "Time: Auto",
            homeHolidayAuto = "Holiday: Auto",
            homeSnowBellsBadge = "Snow · bells",
            homeLaunchFireworksDesc = "Launch fireworks",
            homeSoundOnDesc = "Mute sound",
            homeSoundOffDesc = "Enable sound",
            homeLocationDesc = "Weather by location",
            homeLangToggleDesc = "Switch interface language RU / EN",
            homeManualSync = "manual",
            weatherNoData = "no data",
            weatherCachePrefix = "cached",
            weatherUpdatedPrefix = "upd.",
            lockscreenNoteTitle = "Android Lock Screen Notice",
            lockscreenNoteBody = "Live wallpapers are installed through the standard Android picker. Lock screen support depends on your OS version and device manufacturer (Pixel, Samsung, Xiaomi, etc.). System clock, notifications, and PIN/password are always controlled by Android. The clock overlay in Preview only demonstrates scene composition.",
            compatibilityProfilesNote = "Verified profiles: Google Pixel, Samsung Galaxy, Xiaomi/Redmi/POCO, OnePlus. Rendering stops completely when the screen turns off.",
            locationRationaleTitle = "City Detection",
            locationRationaleBody = "Location is used only when you request it to find your city and load accurate weather over HTTPS from Open-Meteo. Either precise or approximate location works, and you can always select a city manually. Clock and audio work with zero permissions.",
            wallpaperPickerUnavailable = "Live wallpaper picker is unavailable from this app on your device",
            previewTopPill = "Preview · Android system clock",
            previewToggleClockDesc = "Show or hide preview clock",
            previewPanelToggleDesc = "Collapse or expand panel",
            previewScenePrefix = "Scene",
            previewPanelSubtitle = "Changes apply immediately to the scene and live wallpaper",
            previewTimeAutoLabel = { t -> "Time of day: $t (Auto)" },
            previewTimeManualLabel = { t -> "Time of day: $t (Manual)" },
            previewWeatherApiChip = "Weather API",
            previewWindDesc = "Wind",
            previewHumidityDesc = "Humidity",
            settingsLanguageTitle = "Interface language",
            settingsLanguageSubtitle = "Instant switch without restarting the app",
            settingsWeatherCityTitle = "Weather & city",
            settingsSearching = "Searching...",
            settingsNearby = "Nearby",
            settingsCitySearchPlaceholder = "Search city (e.g., London)",
            settingsTempUnits = "Temperature units",
            settingsAutoWeatherTitle = "Automatic weather",
            settingsAutoWeatherSub = "Use real forecast for the selected city",
            settingsTimeSectionTitle = "Time of day & atmosphere",
            settingsAutoTimeTitle = "Automatic time",
            settingsAutoTimeSub = { clock, phase -> "Follows selected city time zone ($clock · $phase)" },
            settingsSelectedHour = { clock, phase -> "Selected hour: $clock ($phase)" },
            settingsSeasonSectionTitle = "Season system",
            settingsAutoSeasonTitle = "Automatic season",
            settingsAutoSeasonSub = "Calculated by calendar and hemisphere",
            settingsHemisphere = "Hemisphere",
            settingsCalendar = "Calendar",
            settingsCalendarMeteo = "Meteo",
            settingsCalendarAstro = "Astro",
            settingsEffectsTitle = "Scene effects",
            settingsSnowTitle = "Snow",
            settingsSnowSub = "Falling snow driven by weather data",
            settingsRainTitle = "Rain & puddles",
            settingsRainSub = "Drops, ripples, and umbrellas",
            settingsFogTitle = "Fog",
            settingsFogSub = "Soft haze across the distant forest",
            settingsReflectionsTitle = "Water reflections",
            settingsReflectionsSub = "Sun and moon shimmer on the lake",
            settingsShadowsTitle = "Soft shadows",
            settingsShadowsSub = "Directional character contact shadows",
            settingsDepthTitle = "Depth of field",
            settingsDepthSub = "Subtle miniature vignette framing",
            settingsParallaxTitle = "3D parallax",
            settingsParallaxSub = "Smooth camera tilt and swipe shift",
            settingsTouchFxTitle = "Touch reactions",
            settingsTouchFxSub = "Sparks, ripples, birds, and snowballs",
            settingsHolidayTitle = "Holiday events",
            settingsHolidaySub = "Activate automatically only on the actual holiday date",
            settingsHolidayAutoChip = "Auto (by date)",
            settingsLaunchFireworks = "Launch fireworks",
            settingsParticleDensity = { pct -> "Particle density: $pct%" },
            settingsSoundSectionTitle = "Sound & sleigh bells",
            settingsAmbientSoundTitle = "Weather & snow sound",
            settingsAmbientSoundSub = "Soft snow drift, rain, wind, thunder & nature",
            settingsSleighBellsTitle = "Gentle sleigh bells",
            settingsSleighBellsSub = "Subtle New Year chime in winter and snow",
            settingsMasterVolume = { pct -> "Master volume: $pct%" },
            settingsBellsVolume = { pct -> "Sleigh bells volume: $pct%" },
            settingsPerformanceTitle = "Performance & diagnostics",
            settingsDiagFps = "FPS",
            settingsDiagCharacters = "Characters",
            settingsDiagParticles = "Particles",
            settingsDiagRam = "RAM",
            settingsMbUnit = "MB",
            settingsClockSectionTitle = "Preview clock overlay",
            settings24hTitle = "24-hour format",
            settings24hSub = "Turn off for 12-hour AM/PM clock",
            settingsDateTitle = "Show date",
            settingsDateSub = "Weekday and day of month",
            settingsCityTitle = "Show city",
            settingsCitySub = "Selected location label",
            settingsExtraTitle = "Wind & humidity",
            settingsExtraSub = "Additional weather metrics",
            settingsClockLightTitle = "Light clock text",
            settingsClockLightSub = "High contrast on dark backgrounds",
            settingsPrivacyTitle = "About & privacy",
            settingsVersionLine = "Living Seasons · version 1.0",
            settingsPrivacyBody = "Weather data is fetched directly over HTTPS from Open-Meteo (open-meteo.com) with no ads, analytics, or user accounts. Clock and audio work with zero permissions. The app never intercepts PINs, passwords, biometrics, or notifications.",
            settingsDeleteDataButton = "Delete saved city & settings",
            settingsDeleteDialogTitle = "Clear all data?",
            settingsDeleteDialogBody = "Your saved city, weather cache, and all preferences will be reset to defaults.",
            statusWeatherUpdated = { city -> "Weather updated ($city)" },
            statusOfflineCached = "Offline — showing cached data",
            statusOfflineNoData = "Offline — could not load weather",
            statusLocating = "Detecting location...",
            statusGeolocationFound = { city -> "Location: $city" },
            statusLocationDenied = "Location denied — choose a city manually",
            statusLocationDisabled = "Enable GPS location in device settings",
            statusLocationUnavailable = "Could not get coordinates — choose a city manually",
            statusHolidayAuto = "Holiday: only on the actual holiday date",
            statusHolidayOff = "Holiday disabled",
            statusDataCleared = "Saved city and settings removed",
            regionByGeolocation = "By location"
        )

        fun forLanguage(lang: AppLanguage): AppStrings = when (lang) {
            AppLanguage.RU -> RU
            AppLanguage.EN -> EN
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.RU }
