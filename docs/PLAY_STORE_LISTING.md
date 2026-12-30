# Комплект публикации в Google Play — «Живые сезоны» / Living Seasons

Этот документ содержит готовые проверенные тексты, технические параметры, ответы для **Data Safety** и **Content Rating**, а также короткий чек-лист действий, которые остаются только в вашей консоли Google Play.

---

## 1. Технические параметры сборки

| Параметр | Значение |
|---|---|
| `applicationId` (Package Name) | `com.aistudio.livingseasons.xrkmpz` |
| `versionName` / `versionCode` | `1.0` / `1` |
| `minSdk` / `targetSdk` / `compileSdk` | `24` / `37` / `37` |
| Языки интерфейса | Русский (`ru`), Английский (`en`) |
| Категория Google Play | **Персонализация** (`Personalization`) |
| Теги | Живые обои, Погода, Природа, Изометрия |
| Реклама | **Нет** |
| Встроенные покупки | **Нет** |
| Учётные записи / вход | **Нет** |
| Контактный email поддержки | `temurazimov41@gmail.com` |
| Политика конфиденциальности (файл для хостинга) | `docs/privacy.html` (также `docs/PRIVACY_POLICY.md`) |

> Все неиспользуемые шаблонные библиотеки (Firebase, Room, `logging-interceptor`) отключены в `app/build.gradle.kts`, добавлены правила R8/ProGuard в `app/proguard-rules.pro`.

---

## 2. Графика для страницы магазина (готово в `docs/play_store/`)

| Ресурс | Файл | Размер | Требование Google Play |
|---|---|---|---|
| Иконка приложения | `docs/play_store/icon_512.png` | `512 × 512 px` PNG | Без прозрачности (32-bit RGB/opaque) |
| Графика для описания (Feature Graphic) | `docs/play_store/feature_graphic_1024x500.png` | `1024 × 500 px` PNG | Соотношение ~2:1 |
| Скриншоты (концептуальные) | `docs/screenshots/home_screen.jpg`, `preview_screen.jpg`, `settings_screen.jpg`, `holiday_mode.jpg` | См. папку | Перед релизом рекомендуется добавить 4–8 реальных скриншотов со смартфона (9:16) |

---

## 3. Тексты карточки магазина (RU)

- **Название (≤ 30 символов):** `Живые сезоны: обои и погода` *(27 символов)*
- **Краткое описание (≤ 80 символов):** `Изометрическая деревня на экране: 4 сезона, реальная погода, праздники и звук.` *(78 символов)*
- **Полное описание:**

```text
«Живые сезоны» — уютные интерактивные живые обои для Android с живой изометрической деревней, которая меняется вместе с реальной погодой, временем суток и календарными сезонами.

ЧТО ВНУТРИ:
• 4 сезона года — зима, весна, лето и осень с плавной сменой листвы, снега, воды и одежды жителей.
• Реальная погода по HTTPS — снег, дождь, туман, облачность, ветер и гроза через Open-Meteo (open-meteo.com). Город можно выбрать вручную или определить по геолокации.
• Живое время суток — рассвет, утро, день, золотой час, закат, сумерки и ночь с тёплым светом в окнах и отражениями на озере.
• Праздничные события — Новый год, Рождество, 8 марта, Навруз, Пасха, День Победы, Хэллоуин, Дивали, Ид и другие праздники с салютами, гирляндами, подарками и хороводами.
• Живые жители — прогулки, катание на коньках, игры в снегу, зонтики в дождь, фонари вечером и естественная реакция на погоду.
• Атмосферный звук без разрешений — мягкий шорох снега, дождь, ветер, гром, природа и тихие новогодние бубенцы.
• Мгновенный выбор языка RU / EN — переключение прямо в приложении без перезапуска.
• Бережное отношение к батарее — профили Eco, Standard, High и Auto, полная остановка рендеринга при выключении экрана.

ПРИВАТНОСТЬ И ПРОЗРАЧНОСТЬ:
• Без рекламы, аналитики и регистрации.
• Отображение времени и воспроизведение звуков не запрашивают разрешений.
• Геолокация используется только по вашему нажатию, чтобы определить город для прогноза.
• Все данные и настройки можно удалить одной кнопкой в разделе «Настройки».

Примечание: возможность установки живых обоев на экран блокировки зависит от версии Android и оболочки производителя устройства.
```

---

## 4. Store Listing Copy (EN)

- **App title (≤ 30 chars):** `Living Seasons Live Wallpaper` *(29 chars)*
- **Short description (≤ 80 chars):** `Cozy isometric village live wallpaper with 4 seasons, weather, holidays & sound.` *(80 chars)*
- **Full description:**

```text
Living Seasons is a cozy interactive live wallpaper for Android featuring a miniature isometric village that responds to real weather, time of day, and the four seasons.

KEY FEATURES:
• Four Living Seasons — Winter, Spring, Summer, and Autumn with shifting foliage, snow cover, lake reflections, and seasonal outfits for villagers.
• Real-Time Weather — Snow, rain, fog, clouds, wind, and storms powered over HTTPS by Open-Meteo (open-meteo.com). Pick any city manually or locate yours on demand.
• Dynamic Time of Day — Dawn, morning, day, golden hour, sunset, dusk, and night with warm window lights and smooth water shimmer.
• World Holidays — New Year, Christmas, Valentine's Day, Women's Day, Nowruz, Easter, Victory Day, Summer Solstice, Halloween, Diwali, Eid, and City Festival with fireworks, garlands, and celebrations.
• Lively Villagers — Walking, skating, playing in the snow, umbrellas in rain, evening lanterns, and natural weather reactions.
• Zero-Permission Ambient Audio — Gentle snow drift, rain, wind, thunder, nature ambience, and subtle sleigh bells synthesized directly on your device.
• Instant RU / EN Switch — Change interface language right inside the app without restarting.
• Battery Friendly — Eco, Standard, High, and Auto profiles; rendering pauses completely when the screen is off.

PRIVACY & SIMPLICITY:
• No ads, no analytics SDKs, no account required.
• Clock and ambient audio require zero permissions.
• Location is requested only when you tap the locate button for local weather.
• Delete your saved city and all local settings anytime from the Settings screen.

Note: Lock screen live wallpaper support depends on your Android version and device manufacturer.
```

---

## 5. Анкета «Безопасность данных» (Data Safety)

Ответы строго соответствуют фактическому коду приложения (`AndroidManifest.xml`, `WeatherRepository.kt`, `LocationHelper.kt`, `SettingsRepository.kt`):

1. **Собирает ли или передаёт ли приложение какие-либо обязательные или необязательные типы данных?**
   - **Да** (только приблизительное/точное местоположение — передаётся в Open-Meteo API для погоды при запросе прогноза).
2. **Шифруются ли все собираемые данные при передаче?**
   - **Да** (только HTTPS / TLS).
3. **Предоставляет ли приложение способ запросить удаление данных?**
   - **Да** (кнопка «Удалить сохранённый город и данные» в разделе «Настройки» + очистка данных Android; серверной БД у разработчика нет).
4. **Тип данных → Местоположение (Location):**
   - `Approximate location` и `Precise location`:
     - **Collected?** Нет (разработчик не сохраняет данные на своих серверах — запросы идут напрямую с устройства в Open-Meteo). *Если хотите быть максимально консервативными на проверке Google Play, укажите: Collected = Yes, Ephemeral = Yes (обрабатывается кратковременно), Optional = Yes, Purpose = App functionality.*
     - **Shared?** Нет (Open-Meteo выступает поставщиком погодного API для выполнения функции приложения).
     - **Required or optional?** **Optional** (город можно выбрать вручную без разрешений).
     - **Purpose:** **App functionality**.
5. **Все остальные категории** (личные данные, финансы, фото, аудио, контакты, история, идентификаторы устройства, диагностика): **Нет**.

---

## 6. Возрастной рейтинг (Content Rating / IARC)

- Насилие, ненормативная лексика, страх, азартные игры, сексуальный контент, наркотики: **Нет** во всех пунктах.
- Общение пользователей, обмен контентом, покупки, реклама: **Нет**.
- Ожидаемый рейтинг: **PEGI 3 / Everyone (0+)**.

---

## 7. Что осталось сделать вручную в Google Play Console

Опубликовать приложение напрямую из среды сборки невозможно — для этого нужны ваш аккаунт разработчика и личный ключ подписи. Осталось 4 коротких шага:

1. **Опубликуйте Политику конфиденциальности:** разместите готовый файл `docs/privacy.html` на GitHub Pages, Netlify, Cloudflare Pages или своём домене и вставьте публичный HTTPS-URL в Play Console (*App content → Privacy policy*).
2. **Соберите подписанный `.aab` (App Bundle):** экспортируйте проект из AI Studio → откройте в Android Studio → *Build → Generate Signed Bundle / APK → Android App Bundle* (включите **Google Play App Signing**).
3. **Загрузите графику и тексты:** вставьте тексты из разделов 3–4, загрузите `docs/play_store/icon_512.png` и `docs/play_store/feature_graphic_1024x500.png`, прикрепите 4–8 реальных скриншотов со смартфона (9:16), заполните **Data Safety** и **Content Rating** по разделам 5–6.
4. **Пройдите обязательное закрытое тестирование** *(для новых личных аккаунтов Google Play, созданных после ноября 2023)*: запустите *Closed testing* минимум с **12 тестировщиками на 14 дней подряд**, затем подайте заявку на публикацию в *Production*.

---

## 8. Примечания к выпуску (Release Notes v1.0)

- **RU:** Первый релиз «Живые сезоны»: 4 сезона, реальная погода Open-Meteo, 12+ праздников с салютами, живые жители с реакцией на погоду, звук и бубенцы без разрешений, мгновенный переключатель RU/EN.
- **EN:** Initial release of Living Seasons: 4 dynamic seasons, real Open-Meteo weather, 12+ holidays with fireworks, weather-reactive villagers, zero-permission ambient sound & sleigh bells, and instant RU/EN language switching.
