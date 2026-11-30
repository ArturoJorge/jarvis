# Jarvis Android v1 — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** App Android personal que lee Google Calendar y Gmail, sugiere la alarma de mañana, avisa a las 20:00, crea eventos desde un chat con Claude, resume mails urgentes y grafica la carga de la semana.

**Architecture:** Un solo módulo `app`, organizado en paquetes por funcionalidad. La lógica de dominio son funciones Kotlin puras con tests unitarios (alarma, ventana de "mañana", horas por día, validación de propuestas, despacho de herramientas). Encima van repositorios que hablan con las APIs REST de Google (OkHttp + kotlinx.serialization) y el SDK de Java de Anthropic, y arriba la UI en Compose con un ViewModel por pantalla. Las dependencias se inyectan a mano con un `AppContainer` (sin Hilt). No hay servidor.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3, Navigation Compose), WorkManager, DataStore Preferences, Android Keystore, Google Identity Services (`play-services-auth`, `AuthorizationClient`), OkHttp, kotlinx.serialization, `com.anthropic:anthropic-java:3.3.0` (o la última 3.x), Vico para gráficos, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-jarvis-android-design.md`

## Global Constraints

- Android solamente. Kotlin + Jetpack Compose. `minSdk 26`, `targetSdk`/`compileSdk` = el último estable. Paquete `com.arturojorge.jarvis`.
- Sin backend. Todo corre en el teléfono.
- Permisos OAuth: exactamente `https://www.googleapis.com/auth/calendar.events` y `https://www.googleapis.com/auth/gmail.readonly`.
- Gmail es solo lectura. Nunca se crea un evento sin que el usuario toque **Confirmar**.
- En v1 solo eventos sueltos, con hora o de día completo. Nada de repetidos ni Google Tasks (eso es v2), pero `Proposal` es una `sealed interface` para poder sumar tipos después.
- Duración por defecto de un evento con hora: 1 h.
- "Mañana" empieza a la hora de inicio del día, configurable (por defecto 06:00; ver Task 2). Para la alarma se ignoran los eventos de día completo.
- Valores por defecto (todos configurables en Ajustes): preparación 60 min, aviso 20:00, inicio del día 06:00, modelo `claude-haiku-5-5`.
- Claude: SDK oficial `anthropic-java`. No enviar `thinking` (Haiku 5.5 lo usa adaptativo por defecto). Fijar el effort explícitamente: `MEDIUM` en el chat y en el resumen de mails (decidido por el usuario). No usar `tool_choice` forzado ni prefill. Se llama a Claude solo desde el chat y desde el resumen de mails.
- La clave de Claude se guarda cifrada con Android Keystore (AES-GCM). Nunca va en texto plano, en logs ni en el repo.
- Textos de la UI en español neutro tuteando, como en el spec (por ejemplo "Reconecta Google"). Los textos fijos que da este plan se copian tal cual.
- **Reglas del repo (CLAUDE.md):** `.gitignore` y `README.md` desde el primer commit. **Cada paso "Commit" significa: mostrar el diff y el mensaje propuesto al usuario y commitear solo con su OK explícito.** Sin `Co-Authored-By` ni otra atribución a Claude. Push solo si el usuario lo pide.
- Usar la skill **graphify** para mapear el código: el grafo inicial se genera en la Task 1 y se actualiza al cierre de las Tasks 6, 8 y 11. Consultar `graphify-out/` antes de explorar archivos a mano.

## Review Focus

1. **Cambio de horario (DST) o zona distinta a la del evento.** La alarma se calcula en la zona del teléfono y un evento a las 09:00 locales da alarma a las 08:00 aunque ese día cambie la hora. Test en la Task 2.
2. **Permiso de Google vencido (~7 días en modo Testing) mientras corre el aviso.** El worker no se rompe: publica "Reconecta Google". Test en la Task 7.
3. **Clave de Claude faltante o inválida, sin red o con rechazo del modelo.** El chat y la pantalla Mails muestran un mensaje legible y no se cierran. Test en la Task 8.
4. **Claude propone un evento inválido** (fin antes del inicio, sin hora y sin marcar día completo, fecha imposible). No aparece la tarjeta y se le devuelve el error a Claude como `tool_result` con error. Test en la Task 8.
5. **Bandeja vacía o con muchísimos mails.** Si está vacía, se muestra "No hay mails nuevos" sin llamar a Claude. Si hay muchos, se mandan como máximo los 50 más recientes. Test en la Task 9.

---

### Task 1: Esqueleto del proyecto, .gitignore, README y graphify

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, wrapper de Gradle, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/arturojorge/jarvis/MainActivity.kt`, `app/src/main/java/com/arturojorge/jarvis/JarvisApp.kt`
- Create: `.gitignore`, `README.md`
- Test: `app/src/test/java/com/arturojorge/jarvis/SmokeTest.kt`

**Interfaces:**
- Produces: `class JarvisApp : Application` con `lateinit var container: AppContainer` (el `AppContainer` vacío se crea acá y se completa en las tareas siguientes, en `app/src/main/java/com/arturojorge/jarvis/AppContainer.kt`).

- [ ] **Step 1: Verificar toolchain.** Correr `java -version` (debe ser 17+) y comprobar que existe el Android SDK (`ANDROID_HOME` o `local.properties`). Si no hay Gradle ni Android Studio para generar el wrapper, pedirle al usuario que cree el proyecto en Android Studio con la plantilla *Empty Activity (Compose)*, paquete `com.arturojorge.jarvis`, minSdk 26 y Kotlin DSL, en esta carpeta.
- [ ] **Step 2: Configurar dependencias** en `libs.versions.toml`: Compose BOM, Material 3, Navigation Compose, lifecycle-viewmodel-compose, WorkManager, DataStore Preferences, play-services-auth, OkHttp, kotlinx-serialization-json (con su plugin), anthropic-java, Vico (compose-m3), JUnit4 y kotlinx-coroutines-test.
- [ ] **Step 3: `.gitignore`** con lo estándar de Android/Gradle más: `build/`, `.gradle/`, `local.properties`, `.idea/`, `*.iml`, `*.keystore`, `*.jks`, `google-services.json`, `client_secret*.json`, `.env`, `graphify-out/cache/` si graphify genera caché.
- [ ] **Step 4: `README.md`** inicial con qué es Jarvis, el stack y "Estado: en desarrollo". La guía de credenciales se escribe en la Task 11.
- [ ] **Step 5: Escribir `SmokeTest`** con `assertEquals(4, 2 + 2)`, solo para validar la configuración de tests.
- [ ] **Step 6: Verificar.** Correr `./gradlew testDebugUnitTest assembleDebug`. Esperado: `BUILD SUCCESSFUL`.
- [ ] **Step 7: Graphify.** Generar el grafo inicial del repo con la skill graphify.
- [ ] **Step 8: Commit** (con aprobación del usuario): `chore: esqueleto Android con Compose, .gitignore y README`. Incluye el spec, el plan y `CLAUDE.md`.

### Task 2: Ventana de "mañana" y cálculo de la alarma

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarEvent.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/tomorrow/Tomorrow.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/tomorrow/TomorrowTest.kt`

**Interfaces:**
- Produces:
  - `data class CalendarEvent(val id: String, val title: String, val allDay: Boolean, val date: LocalDate, val start: ZonedDateTime?, val end: ZonedDateTime?)`. Si `allDay`, `start` y `end` son null.
  - `data class DayWindow(val day: LocalDate, val from: ZonedDateTime, val to: ZonedDateTime)`
  - `fun tomorrowWindow(now: ZonedDateTime, dayStart: LocalTime): DayWindow`. Si `now.toLocalTime() < dayStart`, el día objetivo es hoy; si no, mañana. `from` = día objetivo a `dayStart` y `to` = día siguiente a `dayStart`, en la zona de `now`.
  - `sealed interface AlarmSuggestion { data class Suggested(val first: CalendarEvent, val alarmAt: ZonedDateTime) : AlarmSuggestion; data object NothingEarly : AlarmSuggestion }`
  - `fun suggestAlarm(events: List<CalendarEvent>, window: DayWindow, prep: Duration): AlarmSuggestion`. Toma el evento con hora de menor `start` tal que `from <= start < to`, y la alarma es `start - prep`.

- [ ] **Step 1: Escribir tests**
  - Todos los tests usan `dayStart = 06:00` salvo que se diga otra cosa.
  - `window_at_2100_targets_next_day`: ahora = 2026-12-02T21:00-03:00, entonces `day == 2026-12-03` y `from == 2026-12-03T06:00-03:00`.
  - `window_at_0530_targets_same_day`: ahora = 2026-12-03T05:30-03:00, entonces `day == 2026-12-03`.
  - `window_at_exactly_day_start_targets_next_day`: ahora = 2026-12-03T06:00-03:00, entonces `day == 2026-12-04`.
  - `custom_day_start_is_respected`: `dayStart = 04:00`, ahora = 2026-12-03T05:00-03:00, entonces `day == 2026-12-04`.
  - `alarm_is_first_timed_event_minus_prep`: eventos a las 14:00 y a las 09:00 y prep = 75 min, entonces `Suggested(first = el de 09:00, alarmAt = 07:45)`.
  - `all_day_events_are_ignored`: solo un evento de día completo, entonces `NothingEarly`.
  - `event_before_day_start_is_ignored`: eventos a las 00:30 y a las 05:30 del día objetivo más otro a las 10:00, entonces la alarma sale del de 10:00.
  - `event_exactly_at_day_start_counts`: evento a las 06:00 da `Suggested` con ese evento.
  - `no_events_gives_nothing_early`: lista vacía, entonces `NothingEarly`.
  - `dst_day_uses_wall_clock`: zona `Europe/Madrid`, día objetivo 2027-03-28 (cambio de hora), evento a las 09:00 locales y prep = 60 min, entonces `alarmAt.toLocalTime() == 08:00`.
- [ ] **Step 2: Correr** `./gradlew testDebugUnitTest --tests "*TomorrowTest"`. Esperado: FAIL (no compila).
- [ ] **Step 3: Implementar** `tomorrowWindow` y `suggestAlarm` en `Tomorrow.kt`, más el `data class` en `CalendarEvent.kt`.
- [ ] **Step 4: Correr de nuevo.** Esperado: PASS.
- [ ] **Step 5: Commit** (con aprobación): `feat: cálculo de alarma sugerida para mañana`.

### Task 3: Horas ocupadas por día de la semana

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/week/WeekLoad.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/week/WeekLoadTest.kt`

**Interfaces:**
- Consumes: `CalendarEvent` (Task 2).
- Produces: `fun hoursPerDay(events: List<CalendarEvent>, weekStart: LocalDate, zone: ZoneId): Map<LocalDate, Double>`. Devuelve exactamente 7 claves (lunes a domingo a partir de `weekStart`). Los tramos que se superponen se unen antes de sumar, los eventos de día completo no cuentan y un evento que cruza la medianoche se reparte entre los días.

- [ ] **Step 1: Tests**
  - `seven_days_always_present`: sin eventos da 7 claves con 0.0.
  - `overlapping_events_are_merged`: 10:00–12:00 y 11:00–13:00 el mismo día dan `3.0`.
  - `all_day_not_counted`: un evento de día completo da `0.0`.
  - `crossing_midnight_is_split`: martes 23:00 a miércoles 01:00 da 1.0 al martes y 1.0 al miércoles.
- [ ] **Step 2: Correr** `--tests "*WeekLoadTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar** `hoursPerDay`.
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Commit** (con aprobación): `feat: cálculo de horas ocupadas por día`.

### Task 4: Ajustes, reglas de urgencia y clave cifrada

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsStore.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/settings/UrgencyRulesStore.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/settings/ApiKeyStore.kt`
- Modify: `AppContainer.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/settings/UrgencyRulesTest.kt`

**Interfaces:**
- Produces:
  - `data class Settings(val prepMinutes: Int = 60, val notifyAt: LocalTime = LocalTime.of(20, 0), val dayStart: LocalTime = LocalTime.of(6, 0), val model: String = "claude-haiku-5-5")`
  - `class SettingsStore(dataStore: DataStore<Preferences>)` con `val settings: Flow<Settings>`, `suspend fun update(transform: (Settings) -> Settings)`.
  - `class UrgencyRulesStore(dataStore: DataStore<Preferences>)` con `val rules: Flow<List<String>>`, `suspend fun add(rule: String)`, `suspend fun remove(rule: String)`. Las reglas se recortan con trim, no se aceptan vacías y no se duplican sin importar mayúsculas.
  - `class ApiKeyStore(context: Context)` con `suspend fun save(key: String)`, `suspend fun load(): String?`, `suspend fun clear()`. Cifra con AES-GCM usando una clave del `AndroidKeyStore` (alias `jarvis_claude_key`) y guarda IV + texto cifrado en DataStore.
  - `AppContainer` expone `settingsStore`, `urgencyRulesStore`, `apiKeyStore`.

- [ ] **Step 1: Tests** (DataStore en un archivo temporal con `PreferenceDataStoreFactory.create` y `runTest`):
  - `add_trims_and_dedupes`: `add(" Facultad urgente ")` y después `add("facultad urgente")` dejan `rules == ["Facultad urgente"]`.
  - `blank_rule_ignored`: `add("  ")` deja la lista vacía.
  - `remove_deletes_rule`.
  - `settings_defaults`: un store vacío da `Settings(60, 20:00, 06:00, "claude-haiku-5-5")`.
- [ ] **Step 2: Correr** `--tests "*UrgencyRulesTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar** los tres stores y registrarlos en `AppContainer`. `ApiKeyStore` no tiene test unitario porque el Keystore no existe en la JVM: se verifica a mano en la Task 6.
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Commit** (con aprobación): `feat: ajustes, reglas de urgencia y clave cifrada`.

### Task 5: Autorización de Google y repositorio de Calendar

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/google/GoogleAuth.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarRepository.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarJson.kt`
- Modify: `AppContainer.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/calendar/CalendarJsonTest.kt`

**Interfaces:**
- Consumes: `CalendarEvent`.
- Produces:
  - `sealed interface AuthResult { data class Token(val value: String) : AuthResult; data class NeedsConsent(val intent: PendingIntent) : AuthResult; data class Failed(val cause: Throwable) : AuthResult }`
  - `class GoogleAuth(context: Context)` con `suspend fun token(): AuthResult`. Usa `Identity.getAuthorizationClient(context).authorize(...)` con los dos scopes de Global Constraints. Si el resultado `hasResolution()`, devuelve `NeedsConsent`.
  - `class AuthRequiredException(val consent: PendingIntent) : Exception()`
  - `interface CalendarRepository { suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent>; suspend fun createEvent(p: EventProposal): CalendarEvent }`. `EventProposal` se define en la Task 8; hasta entonces `createEvent` queda fuera de la interfaz y se agrega ahí.
  - `class GoogleCalendarRepository(auth: GoogleAuth, http: OkHttpClient) : CalendarRepository`. Calendario `primary`, `GET /calendar/v3/calendars/primary/events?timeMin&timeMax&singleEvents=true&orderBy=startTime`. Si `token()` no es `Token`, lanza `AuthRequiredException`.
  - `fun parseEvents(json: String, zone: ZoneId): List<CalendarEvent>` en `CalendarJson.kt`: un evento con `start.date` es de día completo; con `start.dateTime`, se convierte a `zone`.

- [ ] **Step 1: Tests de `parseEvents`** con JSON de ejemplo de la API v3:
  - `timed_event_parsed_in_phone_zone`: `dateTime "2026-12-03T12:00:00Z"` con zona `America/Argentina/Buenos_Aires` da `start.hour == 9`.
  - `all_day_event_parsed`: `start.date "2026-12-05"` da `allDay == true` y `date == 2026-12-05`.
  - `missing_summary_becomes_sin_titulo`: un evento sin `summary` da `title == "(sin título)"`.
- [ ] **Step 2: Correr** `--tests "*CalendarJsonTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar** `parseEvents`, `GoogleAuth` y `GoogleCalendarRepository`. Agregar `calendarRepository` y `googleAuth` a `AppContainer`.
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Commit** (con aprobación): `feat: autorización de Google y lectura de Calendar`.

### Task 6: Shell de la app, pantalla "Mañana" y Ajustes

**Files:**
- Modify: `MainActivity.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/ui/JarvisNav.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/tomorrow/TomorrowScreen.kt`, `TomorrowViewModel.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/tomorrow/AlarmIntent.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsScreen.kt`, `SettingsViewModel.kt`
- Modify: `AndroidManifest.xml` (`com.android.alarm.permission.SET_ALARM`, `INTERNET`)
- Test: `app/src/test/java/com/arturojorge/jarvis/tomorrow/TomorrowViewModelTest.kt`

**Interfaces:**
- Consumes: `tomorrowWindow`, `suggestAlarm`, `CalendarRepository.listEvents`, `SettingsStore`, `ApiKeyStore`, `UrgencyRulesStore`, `AuthRequiredException`.
- Produces:
  - `sealed interface TomorrowUiState { data object Loading; data class Ready(val window: DayWindow, val suggestion: AlarmSuggestion, val events: List<CalendarEvent>); data class NeedsGoogle(val consent: PendingIntent); data class Error(val message: String) }` (todas implementan `TomorrowUiState`).
  - `class TomorrowViewModel(calendar: CalendarRepository, settings: SettingsStore, clock: () -> ZonedDateTime)` con `val state: StateFlow<TomorrowUiState>` y `fun refresh()`.
  - `fun setAlarmIntent(time: LocalTime, label: String): Intent`, con `AlarmClock.ACTION_SET_ALARM`, `EXTRA_HOUR`, `EXTRA_MINUTES`, `EXTRA_MESSAGE` y `EXTRA_SKIP_UI = false`.
  - Rutas de `JarvisNav`: `"tomorrow"`, `"chat"`, `"mails"`, `"week"`, `"settings"`. Barra inferior con Mañana · Chat · Mails · Semana, y Ajustes desde un ícono en la barra superior. `"chat"`, `"mails"` y `"week"` muestran un placeholder hasta las Tasks 8, 9 y 10.
  - Textos fijos: "Mañana no tienes nada temprano" (para `NothingEarly`) y el botón "Poner alarma a las HH:MM".
  - Ajustes: campo de clave de Claude (enmascarado, con botones Guardar y Borrar), botón "Conectar Google", tiempo de preparación en minutos, hora del aviso, hora de inicio del día, modelo (texto libre, por defecto `claude-haiku-5-5`) y la lista de reglas de urgencia con un botón para borrar cada una.

- [ ] **Step 1: Tests de `TomorrowViewModel`** con un `CalendarRepository` falso y un `clock` fijo:
  - `ready_state_contains_suggestion`: evento a las 09:00 y prep 60 dan `Ready` con `Suggested(alarmAt = 08:00)`.
  - `auth_required_maps_to_needs_google`: si el repositorio lanza `AuthRequiredException`, el estado es `NeedsGoogle`.
  - `network_error_maps_to_error_message`: si lanza `IOException`, el estado es `Error("No se pudo leer el calendario. Revisa tu conexión.")`.
- [ ] **Step 2: Correr** `--tests "*TomorrowViewModelTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar** el ViewModel, las pantallas, la navegación y el intent. Para `NeedsGoogle`, lanzar el `PendingIntent` con `rememberLauncherForActivityResult(StartIntentSenderForResult())` y llamar `refresh()` al volver.
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Verificación manual en el teléfono.** Con `./gradlew installDebug`: conectar Google (el usuario tiene que tener creado su cliente OAuth de Android con el SHA-1 de debug y estar agregado como usuario de prueba), ver los eventos reales de mañana, tocar "Poner alarma" y confirmar que se abre el reloj con la hora cargada. Guardar la clave de Claude, cerrar y reabrir la app, y comprobar que sigue guardada.
- [ ] **Step 6: Graphify.** Actualizar el grafo.
- [ ] **Step 7: Commit** (con aprobación): `feat: pantalla Mañana, navegación y ajustes`.

### Task 7: Aviso nocturno

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/notify/EveningSchedule.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/notify/EveningWorker.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/notify/Notifications.kt`
- Modify: `JarvisApp.kt` (crear el canal y programar al iniciar), `SettingsViewModel.kt` (reprogramar si cambia la hora), `AndroidManifest.xml` (`POST_NOTIFICATIONS`)
- Test: `app/src/test/java/com/arturojorge/jarvis/notify/EveningScheduleTest.kt`

**Interfaces:**
- Consumes: `tomorrowWindow`, `suggestAlarm`, `CalendarRepository`, `SettingsStore`, `AuthRequiredException`.
- Produces:
  - `fun delayUntilNext(now: ZonedDateTime, at: LocalTime): Duration`. Si `now` ya pasó `at` hoy, la cuenta es hasta `at` de mañana, y nunca devuelve cero ni un valor negativo.
  - `sealed interface EveningMessage { data class Alarm(val title: String, val alarmAt: LocalTime); data object Free; data object ReconnectGoogle; data object Failed }`
  - `fun eveningMessage(result: Result<List<CalendarEvent>>, window: DayWindow, prep: Duration): EveningMessage`. Un `AuthRequiredException` da `ReconnectGoogle` y cualquier otro error da `Failed`.
  - `fun scheduleEvening(context: Context, at: LocalTime)`. Encola un `OneTimeWorkRequest<EveningWorker>` único (nombre `"evening"`, `ExistingWorkPolicy.REPLACE`) con `delayUntilNext`. El worker, al terminar, vuelve a programarse.
  - Textos de la notificación:
    - `Alarm`: "Mañana: {title} a las {HH:MM}" / "Pon la alarma a las {alarmAt}".
    - `Free`: "Mañana no tienes nada temprano".
    - `ReconnectGoogle`: "Reconecta Google para ver tu agenda".
    - `Failed`: "No pude revisar tu agenda. Ábrela en Jarvis".

    Tocar la notificación abre la ruta `"tomorrow"`.

- [ ] **Step 1: Tests**
  - `delay_same_day`: a las 18:00 con `at` 20:00 da 2 h.
  - `delay_next_day_when_passed`: a las 20:30 da 23 h 30 min.
  - `delay_exactly_at_time_is_next_day`: a las 20:00:00 da 24 h.
  - `auth_failure_gives_reconnect`: `Result.failure(AuthRequiredException(...))` da `ReconnectGoogle`. Para el `PendingIntent`, usar un mock o mover el chequeo a `cause is AuthRequiredException`; lo decide quien implementa.
  - `io_failure_gives_failed`.
  - `events_give_alarm_message`.
- [ ] **Step 2: Correr** `--tests "*EveningScheduleTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar.** Pedir `POST_NOTIFICATIONS` en tiempo de ejecución (Android 13+) la primera vez que se abre "Mañana".
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Verificación manual.** Poner la hora del aviso 2 minutos en el futuro en Ajustes, cerrar la app y confirmar que llega la notificación y que al tocarla se abre "Mañana".
- [ ] **Step 6: Commit** (con aprobación): `feat: aviso nocturno con la alarma de mañana`.

### Task 7b: Aviso de la mañana y selector de hora (cambio pedido por el usuario)

Se hace dentro de la Task 7, en el mismo commit.

**Files:**
- Modify: `notify/EveningSchedule.kt` (o crear `notify/MorningSchedule.kt`), `notify/Notifications.kt`, `JarvisApp.kt`, `settings/SettingsScreen.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/notify/MorningWorker.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/notify/MorningScheduleTest.kt`

**Interfaces:**
- Consumes: `delayUntilNext`, `CalendarRepository.listEvents`, `SettingsStore` (`dayStart`), `AuthRequiredException`, el patrón de `EveningWorker` (reprogramar siempre en `finally`, relanzar `CancellationException`).
- Produces:
  - `fun todayWindow(now: ZonedDateTime, dayStart: LocalTime): DayWindow`: el día de hoy, de `dayStart` de hoy a `dayStart` de mañana. Si `now` es antes de `dayStart`, el día es hoy igual, porque el aviso se dispara a `dayStart`.
  - `sealed interface MorningMessage { data class Agenda(val events: List<CalendarEvent>); data object Empty; data object ReconnectGoogle; data object Failed }`
  - `fun morningMessage(result: Result<List<CalendarEvent>>): MorningMessage`. Los eventos van ordenados: primero los de día completo y después por hora de inicio.
  - `fun scheduleMorning(context: Context, at: LocalTime, policy: ExistingWorkPolicy)`. Es un trabajo único `"morning"`: `KEEP` al iniciar la app y `REPLACE` desde Ajustes y desde el worker.
  - Textos de la notificación (canal `"morning"`, nombre "Resumen de la mañana"):
    - `Agenda`: título "Hoy: {n} evento(s)" (singular si n == 1), cuerpo con una línea por evento, "HH:mm Título" o "Todo el día · Título". Usar `BigTextStyle`.
    - `Empty`: "Hoy no tienes eventos".
    - `ReconnectGoogle` y `Failed`: los mismos textos que el aviso nocturno.

    Tocarla abre la app.
  - **Selector de hora:** en Ajustes, "Hora del aviso" pasa a llamarse **"Aviso de la noche"** y "Hora de inicio del día" pasa a llamarse **"Inicio del día y aviso de la mañana"**. Ninguno de los dos es un campo de texto: los dos se muestran como una fila con la hora actual que, al tocarla, abre un diálogo con el `TimePicker` de Material 3 (formato 24 h según el sistema, botones Aceptar y Cancelar). Al aceptar se guarda y se reprograma el aviso correspondiente con `REPLACE`.

- [ ] **Step 1: Tests**
  - `today_window_from_day_start`: ahora = 2026-12-03T06:00-03:00, `dayStart` 06:00, da `from == 2026-12-03T06:00-03:00` y `to == 2026-12-04T06:00-03:00`.
  - `morning_sorts_all_day_first_then_time`.
  - `morning_empty_when_no_events`.
  - `morning_auth_failure_gives_reconnect`: `AuthRequiredException(null)` da `ReconnectGoogle`.
  - `morning_io_failure_gives_failed`.
- [ ] **Step 2: Correr** `--tests "*MorningScheduleTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar** el worker, el scheduling, la notificación y el selector de hora.
- [ ] **Step 4: Correr** el suite completo y `assembleDebug`. Esperado: PASS.
- [ ] **Step 5: Verificación manual** (con el usuario): con el selector, poner el aviso de la mañana 2 minutos más tarde, cerrar la app y comprobar que llega. Repetir con el aviso de la noche. Al final, volver a 06:00 y 20:00.

### Task 8: Chat con Claude y creación de eventos

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/claude/ClaudeFactory.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/claude/ClaudeErrors.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/chat/Proposal.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/chat/ChatTools.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/chat/ChatScreen.kt`, `ChatViewModel.kt`
- Modify: `CalendarRepository.kt` (agregar `createEvent`), `AppContainer.kt`, `JarvisNav.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ProposalTest.kt`, `ChatToolsTest.kt`, `app/src/test/java/com/arturojorge/jarvis/claude/ClaudeErrorsTest.kt`

**Interfaces:**
- Consumes: `CalendarRepository`, `UrgencyRulesStore.add`, `ApiKeyStore.load`, `SettingsStore` (modelo).
- Produces:
  - `sealed interface Proposal` y `data class EventProposal(val title: String, val allDay: Boolean, val date: LocalDate, val start: LocalTime?, val end: LocalTime?, val description: String?) : Proposal`
  - `fun parseEventProposal(input: JsonObject): Result<EventProposal>`. Campos: `titulo` (no vacío), `todo_el_dia` (bool), `fecha` (ISO `yyyy-MM-dd`), `inicio`/`fin` (`HH:mm`, opcionales) y `descripcion` (opcional). Si `todo_el_dia` es falso, se exige `inicio`. Si falta `fin`, vale `inicio + 1h`. Si `fin <= inicio`, devuelve un error con el mensaje "fin debe ser posterior a inicio".
  - `sealed interface ChatItem { data class User(val text: String); data class Assistant(val text: String); data class ProposalCard(val proposal: EventProposal, val status: CardStatus); data class RuleSaved(val rule: String); data class ErrorNote(val text: String) }` y `enum class CardStatus { PENDING, CONFIRMED, DISCARDED }`
  - `class ChatTools(calendar: CalendarRepository, rules: UrgencyRulesStore, zone: ZoneId)` con `val definitions: List<Tool>` (las tres herramientas del spec, con `strict(true)` y `additionalProperties: false`) y `suspend fun dispatch(name: String, input: JsonObject): ToolOutcome`.
  - `data class ToolOutcome(val resultText: String, val isError: Boolean, val item: ChatItem?)`
    - `list_events(desde, hasta)` (fechas ISO): devuelve una línea de texto por evento y `item = null`.
    - `propose_event(...)`: si es válido, devuelve `resultText = "Propuesta mostrada al usuario; esperando su confirmación."` e `item = ProposalCard(PENDING)`. Si no, `isError = true` con el mensaje de error.
    - `save_mail_preference(regla)`: llama a `rules.add`, devuelve `"Regla guardada."` e `item = RuleSaved`.
    - Si el nombre de la herramienta es desconocido, devuelve `isError = true`.
  - `class ChatEngine(clientFactory: suspend () -> AnthropicClient?, tools: ChatTools, settings: SettingsStore, clock: () -> ZonedDateTime)` con `suspend fun send(history: List<MessageParam>, userText: String): ChatTurn`. Hace el bucle manual de tool use (máximo 6 vueltas), effort `MEDIUM` y `maxTokens 4096`.
  - `data class ChatTurn(val history: List<MessageParam>, val items: List<ChatItem>)`
  - System prompt: "Eres Jarvis, asistente de agenda de un solo usuario. Ahora es {now ISO} ({zone}). Para crear eventos usa siempre propose_event; nunca digas que un evento quedó creado: el usuario lo confirma en la tarjeta. Solo puedes crear eventos sueltos, con hora o de día completo; si te piden eventos repetidos o tareas, explica que eso llegará en una versión futura. Si el usuario te pide que ciertos mails se consideren (o no) urgentes, usa save_mail_preference. Responde en español, breve."
  - `fun userMessageFor(e: Throwable): String` en `ClaudeErrors.kt`:
    - clave faltante: "Falta tu clave de Claude. Agrégala en Ajustes."
    - 401: "Tu clave de Claude no es válida. Revísala en Ajustes."
    - 429/529: "Claude está saturado. Intenta en un momento."
    - `IOException`: "Sin conexión. Revisa tu internet."
    - cualquier otro: "Algo salió mal hablando con Claude."
  - Si `stopReason` es `refusal`, se agrega `ErrorNote("Claude no pudo responder a eso.")`.
  - `ClaudeFactory`: `suspend fun create(keyStore: ApiKeyStore): AnthropicClient?` con `AnthropicOkHttpClient.builder().apiKey(key).build()`, o null si no hay clave.
  - Fallbacks: antes de escribir `ChatEngine`, revisar en `examples/` del repo `anthropic-sdk-java` cómo se envía `fallbacks: "default"` con la beta `server-side-fallback-2026-07-01`. Si el SDK lo expone, usarlo en las dos llamadas a Claude (chat y mails). Si no, dejar solo el manejo de `refusal` de arriba y anotarlo en el README.
  - UI de la tarjeta: muestra fecha, horario (o "Todo el día") y título, con los botones **Confirmar**, **Editar** y **Descartar**. Editar abre un formulario dentro de la misma tarjeta (título, fecha, inicio, fin y el interruptor de día completo), revalida con las mismas reglas de `parseEventProposal` y no llama a Claude. Confirmar llama a `calendar.createEvent` y pasa la tarjeta a `CONFIRMED` con el texto "Agregado a tu calendario ✓". `RuleSaved` muestra "Guardé: {regla}" con un botón **Deshacer** que llama a `rules.remove`.
  - `GoogleCalendarRepository.createEvent`: `POST /calendar/v3/calendars/primary/events`. Un evento de día completo usa `start.date` = fecha y `end.date` = fecha + 1 día. Uno con hora usa `dateTime` con offset y `timeZone` = la zona del teléfono.

- [ ] **Step 1: Tests de `ProposalTest`**
  - `timed_without_end_defaults_one_hour`: inicio 17:00 da fin 18:00.
  - `all_day_ignores_times`: `todo_el_dia=true` sin horas es válido.
  - `timed_without_start_is_error`.
  - `end_before_start_is_error` con el mensaje "fin debe ser posterior a inicio".
  - `bad_date_is_error`: `fecha "2026-02-30"` falla.
  - `blank_title_is_error`.
- [ ] **Step 2: Tests de `ChatToolsTest`** con un calendario falso y un `UrgencyRulesStore` sobre DataStore temporal:
  - `propose_valid_returns_pending_card`.
  - `propose_invalid_returns_error_and_no_item`.
  - `save_preference_adds_rule`: después de `dispatch`, `rules.first()` contiene la regla.
  - `list_events_formats_lines`: dos eventos dan dos líneas que contienen los títulos.
  - `unknown_tool_is_error`.
- [ ] **Step 3: Tests de `ClaudeErrorsTest`**: `IOException` da "Sin conexión. Revisa tu internet." y la clave faltante da "Falta tu clave de Claude. Agrégala en Ajustes."
- [ ] **Step 4: Correr** `--tests "*ProposalTest" --tests "*ChatToolsTest" --tests "*ClaudeErrorsTest"`. Esperado: FAIL.
- [ ] **Step 5: Implementar** `Proposal`, `ChatTools`, `ClaudeErrors` y `ClaudeFactory`, `ChatEngine` (bucle manual: mandar `messages` con las `definitions`; si `stopReason == TOOL_USE`, ejecutar cada `tool_use` con `dispatch` y devolver todos los `tool_result` en un único mensaje de usuario; repetir hasta `END_TURN`, `REFUSAL` o 6 vueltas), y además `createEvent`, `ChatViewModel` y `ChatScreen`. Consultar `tool-use.md` de la skill claude-api para Java (`Tool.builder()`, `ToolResultBlockParam`); si un nombre de tipo no está documentado, escribir el código y corregirlo con los errores del compilador.
- [ ] **Step 6: Correr.** Esperado: PASS.
- [ ] **Step 7: Verificación manual.**
  - "el jueves a las 5 dentista" muestra una tarjeta con el jueves próximo de 17:00 a 18:00; al confirmar aparece en Google Calendar.
  - "el viernes es feriado" crea un evento de día completo.
  - "todos los martes gimnasio" no muestra tarjeta y Claude explica que es para v2.
  - "¿qué tengo mañana?" responde con los eventos reales.
  - "los mails de la facultad son urgentes" muestra "Guardé: …", la regla aparece en Ajustes y Deshacer la borra.
  - Sin clave muestra el mensaje de Ajustes.
- [ ] **Step 8: Graphify.** Actualizar el grafo.
- [ ] **Step 9: Commit** (con aprobación): `feat: chat con Claude para consultar y crear eventos`.

### Task 9: Resumen de mails

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/mail/MailItem.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/mail/GmailRepository.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/mail/MailSummarizer.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/mail/MailsScreen.kt`, `MailsViewModel.kt`
- Modify: `AppContainer.kt`, `JarvisNav.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/mail/MailSummarizerTest.kt`

**Interfaces:**
- Consumes: `GoogleAuth`, `AuthRequiredException`, `ClaudeFactory`, `userMessageFor`, `UrgencyRulesStore.rules`, `SettingsStore`.
- Produces:
  - `data class MailItem(val id: String, val threadId: String, val from: String, val subject: String, val date: ZonedDateTime, val snippet: String)`
  - `class GmailRepository(auth: GoogleAuth, http: OkHttpClient)` con `suspend fun recentInbox(since: ZonedDateTime): List<MailItem>`. Hace `users/me/messages?q=in:inbox after:{epochSeconds}` y luego `messages/{id}?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date`.
  - `fun prepareBatch(mails: List<MailItem>, max: Int = 50): List<MailItem>`: ordena de más nuevo a más viejo y se queda con los primeros `max`.
  - `data class MailVerdict(val id: String, val resumen: String, val urgente: Boolean, val motivo: String)` y `data class MailSummary(val resumenGeneral: String, val mails: List<MailVerdict>)`. Esta clase es la que se pasa a `outputConfig(MailSummary::class.java)` (structured outputs). Si el SDK exige clases Java/Jackson, usar las anotaciones que pida.
  - `class MailSummarizer(clientFactory, settings: SettingsStore)` con `suspend fun summarize(mails: List<MailItem>, rules: List<String>): MailSummary`. Effort `MEDIUM`. El prompt incluye las reglas como "Preferencias del usuario sobre urgencia:" seguidas de la lista, y para cada mail el id, el remitente, el asunto, la fecha y el fragmento.
  - `sealed interface MailsUiState { Loading; Empty; data class Ready(val summary: MailSummary, val items: Map<String, MailItem>, val generatedAt: ZonedDateTime); NeedsGoogle(consent); Error(message) }`
  - `MailsViewModel` guarda en memoria el último `Ready` y solo lo vuelve a generar cuando el usuario toca **Actualizar** o al abrir la pestaña si pasaron más de 30 min (lo decidí yo: así no se paga cada vez que se abre).
  - UI: el resumen general arriba; después los urgentes primero (con el motivo) y luego el resto. Tocar un mail abre `https://mail.google.com/mail/u/0/#inbox/{threadId}` con `ACTION_VIEW`, que Android ofrece abrir en la app de Gmail.
  - Texto para `Empty`: "No hay mails nuevos en las últimas 24 h".

- [ ] **Step 1: Tests**
  - `batch_caps_at_50_newest_first`: 60 mails dan 50, y el primero es el más reciente.
  - `empty_inbox_skips_claude`: con `summarize` sobre un `clientFactory` que falla si se lo llama, el ViewModel con lista vacía queda en `Empty` y no lo llama.
  - `rules_included_in_prompt`: `buildMailPrompt(mails, rules = ["facultad urgente"])` contiene `"facultad urgente"`. Extraer `fun buildMailPrompt(mails: List<MailItem>, rules: List<String>): String` como función pura para poder testearla.
- [ ] **Step 2: Correr** `--tests "*MailSummarizerTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Verificación manual.** Con mails reales: aparece el resumen y los urgentes. Guardar desde el chat una regla ("los de X son urgentes"), tocar Actualizar y comprobar que cambia la clasificación. Tocar un mail abre Gmail.
- [ ] **Step 6: Commit** (con aprobación): `feat: resumen de mails con urgentes`.

### Task 10: Pantalla "Semana"

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/week/WeekScreen.kt`, `WeekViewModel.kt`
- Modify: `JarvisNav.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/week/WeekViewModelTest.kt`

**Interfaces:**
- Consumes: `hoursPerDay`, `CalendarRepository.listEvents`, `AuthRequiredException`.
- Produces: `WeekViewModel(calendar, clock)` con `state: StateFlow<WeekUiState>`, donde `Ready(val hours: Map<LocalDate, Double>, val total: Double)`, más `NeedsGoogle` y `Error`. La semana es la actual, de lunes a domingo.
  - UI: gráfico de barras Vico con una barra por día (etiquetas Lun…Dom), el total de horas de la semana y el día más cargado resaltado.

- [ ] **Step 1: Tests**
  - `week_starts_monday`: un `clock` en jueves 2026-12-03 da como primera clave `2026-11-30`.
  - `total_is_sum_of_days`.
- [ ] **Step 2: Correr** `--tests "*WeekViewModelTest"`. Esperado: FAIL.
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Correr.** Esperado: PASS.
- [ ] **Step 5: Verificación manual.** Las barras coinciden con la agenda real de la semana.
- [ ] **Step 6: Commit** (con aprobación): `feat: gráfico de carga semanal`.

### Task 11: README de portafolio y cierre

**Files:**
- Modify: `README.md`
- Create: `docs/screenshots/` (capturas que aporta el usuario)

- [ ] **Step 1: Completar el README** con estas secciones: qué hace (las 4 pestañas y el aviso); capturas; arquitectura (diagrama de paquetes y por qué no hay servidor); cómo se usa Claude (tool use con confirmación, structured outputs, costos); limitaciones conocidas (los permisos de Google en modo Testing vencen a los ~7 días; el aviso es de mejor esfuerzo); hoja de ruta v2 (eventos repetidos y Google Tasks con completar tareas).
- [ ] **Step 2: Guía de credenciales** en el README:
  1. Crear un proyecto en Google Cloud.
  2. Habilitar Calendar API y Gmail API.
  3. Configurar la pantalla de consentimiento en modo Testing y agregarse como usuario de prueba.
  4. Crear un cliente OAuth de tipo Android con el paquete `com.arturojorge.jarvis` y el SHA-1 (comando `./gradlew signingReport`).
  5. Crear la clave en console.anthropic.com y pegarla en Ajustes.
- [ ] **Step 3: Verificar** `./gradlew testDebugUnitTest assembleDebug`. Esperado: `BUILD SUCCESSFUL` con todos los tests pasando.
- [ ] **Step 4: Graphify.** Actualizar el grafo final.
- [ ] **Step 5: Commit** (con aprobación): `docs: README de portafolio y guía de credenciales`. Hacer push solo si el usuario lo pide.
