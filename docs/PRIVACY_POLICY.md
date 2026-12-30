# Политика конфиденциальности / Privacy Policy

**Приложение / App:** «Живые сезоны» / **Living Seasons**  
**Идентификатор пакета / Package ID:** `com.aistudio.livingseasons.xrkmpz`  
**Версия / Version:** 1.0  
**Дата вступления в силу / Effective date:** 30 декабря 2026 / December 30, 2026  
**Контакт разработчика / Developer contact:** `temurazimov41@gmail.com`

---

## Русская версия

### 1. Общие положения
Приложение «Живые сезоны» (далее — «Приложение») представляет собой интерактивные живые обои для Android. Мы уважаем вашу приватность: Приложение **не требует создания учётной записи**, **не содержит рекламы**, **не использует SDK аналитики, рекламных идентификаторов или трекеров** и **не продаёт данные третьим лицам**.

### 2. Какие данные обрабатываются и зачем
1. **Геолокация (только по вашему запросу, на переднем плане)**  
   - Разрешения: `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`.  
   - Когда вы нажимаете кнопку определения города по местоположению, Приложение однократно запрашивает текущие координаты устройства, чтобы определить ближайший населённый пункт и получить актуальный прогноз погоды.  
   - Геолокация **не отслеживается в фоновом режиме** и **не требуется** для работы Приложения: любой город можно выбрать вручную в поиске.
2. **Данные погоды (Open-Meteo API)**  
   - Координаты выбранного города (широта и долгота) передаются по защищённому протоколу **HTTPS** в открытый погодный сервис **Open-Meteo** (`https://open-meteo.com`) исключительно для получения температуры, осадков, ветра, влажности, облачности и часового пояса.  
   - Приложение **не передаёт** в Open-Meteo имя, email, идентификатор устройства или историю ваших действий.  
   - С политикой конфиденциальности Open-Meteo можно ознакомиться на сайте [open-meteo.com](https://open-meteo.com).
3. **Локальные настройки на устройстве**  
   - Выбранный город, кэш последнего прогноза, язык интерфейса (RU/EN), выбранный сезон, эффекты сцены, праздничный режим и параметры звука хранятся **только локально** на вашем устройстве через Android DataStore.
4. **Функции без разрешений**  
   - Отображение локального времени и даты работает на базе системных часов Android без специальных разрешений.  
   - Процедурная генерация звуков погоды, природы и бубенцов выполняется полностью на устройстве через `AudioTrack` без доступа к микрофону и медиатеке.
   - Приложение **не считывает и не перехватывает** PIN-коды, пароли, биометрию, уведомления, контакты или файлы пользователя.

### 3. Хранение и передача данных
- Разработчик не ведёт собственных серверов и не хранит персональные данные пользователей.
- Сетевой обмен выполняется исключительно по зашифрованному соединению HTTPS (TLS) с Open-Meteo (и системным геокодером Android при ручном запросе геолокации).

### 4. Удаление данных
Вы можете в любой момент полностью удалить сохранённый город, кэш погоды и все настройки двумя способами:
1. Внутри Приложения: **Настройки → О приложении и приватность → Удалить сохранённый город и данные**.
2. В системных настройках Android: **Приложения → Живые сезоны → Хранилище → Очистить данные** (либо удалив Приложение).

Отозвать разрешение на геолокацию можно в любой момент в системных настройках Android.

### 5. Конфиденциальность детей
Приложение подходит для широкой аудитории (возрастная категория 0+ / Everyone) и сознательно не собирает персональные данные детей.

### 6. Изменения политики и контакты
При изменении функциональности Приложения мы обновим эту страницу и дату вступления в силу. По вопросам конфиденциальности пишите на: `temurazimov41@gmail.com`.

---

## English Version

### 1. Overview
**Living Seasons** (the “App”) is an interactive live wallpaper app for Android. We respect your privacy: the App **requires no account**, **shows no ads**, **includes no analytics or advertising SDKs**, and **never sells or rents user data**.

### 2. Data We Process and Why
1. **Location (optional, foreground-only, user-initiated)**  
   - Permissions: `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`.  
   - Only when you tap the location button, the App reads your current coordinates to detect your city and fetch local weather.  
   - The App **never tracks location in the background**. Location access is entirely optional — you can always search and select a city manually.
2. **Weather Data (Open-Meteo API)**  
   - The selected city’s latitude and longitude are sent over encrypted **HTTPS** to **Open-Meteo** (`https://open-meteo.com`) strictly to retrieve temperature, precipitation, wind, humidity, cloud cover, and time zone.  
   - No name, email, advertising ID, or device identifier is sent to Open-Meteo.
3. **Local Preferences**  
   - Your selected city, cached forecast, interface language (RU/EN), season mode, visual effects, holiday setting, and sound controls are stored **strictly locally** on your device via Android DataStore.
4. **Zero-Permission Features**  
   - Time and date display use standard Android system clock APIs with no special permissions.  
   - Ambient weather audio and sleigh bells are synthesized locally on-device using `AudioTrack`, with no microphone or storage permissions.  
   - The App **never accesses or intercepts** PINs, passwords, biometrics, notifications, contacts, or personal files.

### 3. Data Storage & Third-Party Sharing
- The developer operates no backend servers and does not collect or store personal user data.
- External network requests are sent solely over HTTPS (TLS) to Open-Meteo (and the Android platform geocoder during a user-initiated city lookup).

### 4. Data Deletion
You can delete your saved city, weather cache, and all settings at any time:
1. Inside the App: **Settings → About & privacy → Delete saved city & settings**.
2. Through Android settings: **Apps → Living Seasons → Storage → Clear data** (or by uninstalling the App).

You may revoke location permission at any time in Android system settings.

### 5. Children’s Privacy
The App is suitable for all ages (Everyone) and does not knowingly collect personal information from children.

### 6. Changes & Contact
If we update how the App handles data, we will revise this document and update the effective date above. For privacy questions, contact: `temurazimov41@gmail.com`.
