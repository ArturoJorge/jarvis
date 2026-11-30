# Mails urgentes en el aviso de la mañana — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** El aviso de la mañana agrega los mails urgentes (opcional, interruptor en Ajustes) y guarda el resumen del día para que la pestaña Mails lo reutilice.

**Architecture:** Un `DailySummaryStore` guarda el resumen como JSON en un DataStore de Preferences nuevo. Una función compartida `generateDailySummary` (Gmail → `MailSummarizer` → guardar) la usan `MorningWorker` y `MailsViewModel`. El texto del aviso se arma con funciones puras en `MorningSchedule.kt`.

**Tech Stack:** Kotlin, Jetpack Compose, DataStore Preferences, kotlinx.serialization, JUnit 4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-11-30-morning-mails-design.md`

## Global Constraints

- Tests: `./gradlew testDebugUnitTest` desde la raíz del repo. Build: `./gradlew assembleDebug`.
- Textos exactos: interruptor "Mails urgentes en el aviso de la mañana"; línea de urgente `Urgente: <remitente> · <resumen>`; máximo 3 y luego `y N más`; error "No pude resumir tus mails"; pestaña "Resumen de las HH:MM".
- Interruptor encendido por defecto. Apagado o sin clave guardada: el aviso no llama a Gmail ni a Claude.
- Una falla de Gmail o Claude nunca impide que salga la agenda. Relanzar `CancellationException` (usar `rethrowFatal()` como el resto de la app).
- Sin logs del contenido de los mails. Sin Co-Authored-By en commits; **no commitear sin el OK del usuario** (CLAUDE.md).
- Tests de DataStore con `inMemoryDataStore()` (`app/src/test/.../settings/TestDataStore.kt`).

## Review Focus

1. Claude devuelve un id que no está entre los mails guardados → se ignora (no rompe ni se muestra). Test en Task 4.
2. JSON guardado corrupto o de un formato viejo → se trata como "sin resumen", sin cerrar la app. Test en Task 2.
3. Resumen guardado ayer → la pestaña genera uno nuevo al abrirse. Test en Task 3.
4. Remitente sin nombre (`a@b.com`) o con comillas (`"Banco X" <n@b.com>`) → se muestra limpio. Test en Task 4.
5. Exactamente 3 urgentes → sin "y N más"; 4 → "y 1 más". Test en Task 4.

---

### Task 1: Interruptor en Ajustes

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsStore.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsScreen.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/settings/SettingsStoreTest.kt` (nuevo)

**Interfaces:**
- Produces: `Settings.morningMails: Boolean = true` (último campo del data class).

- [ ] **Step 1: Test que falla**

```kotlin
@Test fun morning_mails_defaults_on_and_persists_off() = runTest {
    val store = SettingsStore(inMemoryDataStore())
    assertTrue(store.settings.first().morningMails)
    store.update { it.copy(morningMails = false) }
    assertFalse(store.settings.first().morningMails)
}
```

- [ ] **Step 2: Correr y ver que falla** — `./gradlew testDebugUnitTest --tests "*SettingsStoreTest*"` → no compila (`morningMails`).
- [ ] **Step 3: Implementar.** `booleanPreferencesKey("morning_mails")` leída y escrita en `settings` y en `update`. Aprovechar para que `update` use los defaults de `Settings()` en vez de repetir los literales. En `SettingsScreen`, debajo de los dos `TimeRow`, una fila con `Text("Mails urgentes en el aviso de la mañana", Modifier.weight(1f))` y un `Switch(checked = s.morningMails)` que llama a `vm.settings.update { it.copy(morningMails = v) }`.
- [ ] **Step 4: Correr los tests** → PASS.

### Task 2: Resumen del día guardado y generación compartida

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/mail/DailySummary.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/AppContainer.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/mail/DailySummaryTest.kt` (nuevo)

**Interfaces:**
- Produces:
  - `@Serializable data class SavedMail(val id: String, val threadId: String, val from: String, val subject: String)`
  - `@Serializable data class DailySummary(val summary: MailSummary, val mails: List<SavedMail>, val generatedAt: String)` — `generatedAt` en ISO (`ZonedDateTime.toString()`), con `val at: ZonedDateTime get() = ZonedDateTime.parse(generatedAt)`.
  - `class DailySummaryStore(dataStore: DataStore<Preferences>)` con `suspend fun load(): DailySummary?` (null si no hay o si el JSON no se puede leer) y `suspend fun save(d: DailySummary)`.
  - `suspend fun generateDailySummary(fetch: suspend (ZonedDateTime) -> List<MailItem>, summarizer: MailSummarizer, rules: List<String>, store: DailySummaryStore, now: ZonedDateTime): DailySummary?` — pide las últimas 24 h, `prepareBatch`, devuelve null sin llamar a Claude si está vacía; si no, resume, guarda y devuelve.
  - `AppContainer.dailySummaryStore`, con su propio `preferencesDataStore("mail_summary", corruptionHandler = …)` como los otros dos.

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun store_round_trip() = runTest {
    val store = DailySummaryStore(inMemoryDataStore())
    assertNull(store.load())
    store.save(daily)                       // daily: 1 mail, generatedAt = "2026-12-03T06:00-03:00"
    assertEquals(daily, store.load())
}
@Test fun corrupt_json_loads_as_null() = runTest {
    val ds = inMemoryDataStore()
    ds.edit { it[stringPreferencesKey("daily")] = "{no es json" }
    assertNull(DailySummaryStore(ds).load())
}
@Test fun empty_inbox_returns_null_without_claude() = runTest {
    val summarizer = MailSummarizer({ error("no se debe llamar a Claude") }, SettingsStore(inMemoryDataStore()))
    val store = DailySummaryStore(inMemoryDataStore())
    assertNull(generateDailySummary({ emptyList() }, summarizer, emptyList(), store, now))
    assertNull(store.load())
}
```

- [ ] **Step 2: Correr y ver que falla** — `--tests "*DailySummaryTest*"` → no compila.
- [ ] **Step 3: Implementar** según Interfaces. Clave `stringPreferencesKey("daily")`. `load` usa `runCatching` sobre el decode (SerializationException/IllegalArgumentException → null), con un `Json { ignoreUnknownKeys = true }`.
- [ ] **Step 4: Correr los tests** → PASS.

### Task 3: La pestaña Mails usa el resumen guardado

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/MailsViewModel.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/MailsScreen.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/ui/JarvisNav.kt:93`
- Test: `app/src/test/java/com/arturojorge/jarvis/mail/MailsViewModelTest.kt`

**Interfaces:**
- Consumes: `DailySummary`, `SavedMail`, `DailySummaryStore`, `generateDailySummary` (Task 2).
- Produces: `MailsViewModel(fetch, summarizer, rules, store: DailySummaryStore, clock)`; `MailsUiState.Ready(val daily: DailySummary)` (reemplaza `summary/items/generatedAt`).

- [ ] **Step 1: Tests que fallan** (el test existente se adapta al constructor nuevo)

```kotlin
@Test fun saved_today_is_shown_without_fetching() {
    store.save(daily /* generatedAt hoy 06:00 */)
    val vm = MailsViewModel({ error("no se debe pedir a Gmail") }, noClaude, rules, store) { today10am }
    vm.onOpen()
    assertEquals(MailsUiState.Ready(daily), vm.state.value)
}
@Test fun saved_yesterday_is_regenerated() {
    store.save(daily /* generatedAt ayer 06:00 */)
    var fetched = false
    val vm = MailsViewModel({ fetched = true; emptyList() }, noClaude, rules, store) { today10am }
    vm.onOpen()
    assertTrue(fetched)
}
```

(`store.save` dentro de `runBlocking`.)

- [ ] **Step 2: Correr y ver que falla.**
- [ ] **Step 3: Implementar.** Se borra `last` y la regla de 30 min. `onOpen`: si hay job activo, nada; si `store.load()` es de hoy (`at.toLocalDate() == clock().toLocalDate()`), `Ready(it)`; si no, `refresh()`. `refresh`: `generateDailySummary(...)` → `Ready` o `Empty`; mismos `catch` que hoy. En `MailsScreen`: `MailRow` recibe `SavedMail`; el mapa de items sale de `s.daily.mails.associateBy { it.id }`; arriba del resumen general, `Text("Resumen de las ${s.daily.at.format(HH:mm)}")`. `JarvisNav` pasa `c.dailySummaryStore`.
- [ ] **Step 4: Correr los tests** → PASS.

### Task 4: Mails urgentes en el aviso de la mañana

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/notify/MorningSchedule.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/notify/Notifications.kt` (`postMorning`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/notify/MorningWorker.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/notify/MorningScheduleTest.kt`

**Interfaces:**
- Consumes: `Settings.morningMails` (Task 1); `DailySummary`, `generateDailySummary`, `AppContainer.dailySummaryStore` (Task 2).
- Produces (en `MorningSchedule.kt`):
  - `sealed interface MorningMails { data object None; data object Failed; data class Urgent(val lines: List<Pair<String, String>>) }` — par = (remitente, resumen).
  - `fun morningMails(daily: DailySummary?): MorningMails` — null → `None`; urgentes cuyo id está en `daily.mails`, en el orden de Claude; ninguno → `None`.
  - `fun senderName(from: String): String` — `"Banco X" <n@b.com>` → `Banco X`; `a@b.com` → `a@b.com`.
  - `fun morningContent(msg: MorningMessage, mails: MorningMails): Pair<String, String?>` — título y cuerpo; `postMorning(context, msg, mails)` solo lo muestra.

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun agenda_with_two_urgent() {
    val (t, b) = morningContent(MorningMessage.Agenda(listOf(ev("a", false, 9))), MorningMails.Urgent(listOf("Facultad" to "Entrega del TP", "Banco" to "Movimiento")))
    assertEquals("Hoy: 1 evento · 2 mails urgentes", t)
    assertEquals("09:00 a\nUrgente: Facultad · Entrega del TP\nUrgente: Banco · Movimiento", b)
}
@Test fun one_urgent_is_singular() =
    assertEquals("Hoy: 1 evento · 1 mail urgente", morningContent(agenda1, MorningMails.Urgent(listOf("X" to "y"))).first)
@Test fun more_than_three_adds_count() {
    val b = morningContent(agenda1, MorningMails.Urgent((1..4).map { "R$it" to "r$it" })).second!!
    assertTrue(b.endsWith("Urgente: R3 · r3\ny 1 más"))
}
@Test fun exactly_three_has_no_count() =
    assertFalse(morningContent(agenda1, MorningMails.Urgent((1..3).map { "R$it" to "r$it" })).second!!.contains("más"))
@Test fun failed_adds_line_and_keeps_agenda() =
    assertEquals("09:00 a\nNo pude resumir tus mails", morningContent(agenda1, MorningMails.Failed).second)
@Test fun empty_day_with_urgent() =
    assertEquals("Hoy no tienes eventos · 1 mail urgente", morningContent(MorningMessage.Empty, MorningMails.Urgent(listOf("X" to "y"))).first)
@Test fun none_keeps_v1_text() = assertEquals("Hoy: 1 evento" to "09:00 a", morningContent(agenda1, MorningMails.None))
@Test fun calendar_errors_ignore_mails() =
    assertEquals("Reconecta Google para ver tu agenda" to null, morningContent(MorningMessage.ReconnectGoogle, MorningMails.Failed))
@Test fun unknown_ids_are_ignored() =
    assertEquals(MorningMails.None, morningMails(dailyWith(verdict("zz", urgente = true), mails = listOf(saved("a")))))
@Test fun sender_name_cleanup() {
    assertEquals("Banco X", senderName("\"Banco X\" <n@b.com>"))
    assertEquals("a@b.com", senderName("a@b.com"))
}
```

- [ ] **Step 2: Correr y ver que falla.**
- [ ] **Step 3: Implementar.** Mover a `morningContent` el armado de textos de `postMorning` (y las constantes `RECONNECT`/`FAILED` y `hhmm` que necesite); `ReconnectGoogle`/`Failed` del calendario ignoran los mails. En `MorningWorker`, antes de postear:

```kotlin
val mails = if (!s.morningMails || c.apiKeyStore.load() == null) MorningMails.None else try {
    morningMails(generateDailySummary(c.gmailRepository::recentInbox, c.mailSummarizer, c.urgencyRulesStore.rules.first(), c.dailySummaryStore, now))
} catch (e: Throwable) { e.rethrowFatal(); MorningMails.Failed }
```

  Usar un solo `now = ZonedDateTime.now()` para la ventana y el resumen, y leer `s` como hoy.
- [ ] **Step 4: Correr todos los tests** — `./gradlew testDebugUnitTest` → PASS; `./gradlew assembleDebug` → BUILD SUCCESSFUL.

### Task 5: Documentación, grafo y verificación

**Files:**
- Modify: `docs/superpowers/specs/2026-11-29-jarvis-android-design.md` (estado de implementación: 4b, 5 y 7; sacar el ítem de "Planeado")
- Modify: `README.md` (qué hace / hoja de ruta)

- [ ] **Step 1:** Actualizar ambos documentos con lo construido.
- [ ] **Step 2:** `/graphify --update`.
- [ ] **Step 3: Verificar en el teléfono** con el interruptor apagado (aviso igual a v1, sin línea de mails) y encendido sin saldo (agenda + "No pude resumir tus mails"). Para disparar el aviso sin esperar, poner la hora de inicio del día un minuto adelante en Ajustes.
- [ ] **Step 4:** Mostrar el diff y el mensaje propuesto (`feat: mails urgentes en el aviso de la mañana`) y **esperar el OK del usuario** antes de commitear.
