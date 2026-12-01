# v3 · Etapa 1 (ahorro) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Interruptor "Resumen de mails especializado" que apaga a Claude en todo lo de mails, contador de tokens del mes en Ajustes y prompt caching en el chat.

**Architecture:** Sin capas nuevas. Lo de mails reutiliza `DailySummary`/`mailSections` con un resumen vacío cuando Claude está apagado; el aviso suma una variante `MorningMails.Unread`. El uso se guarda como JSON en un DataStore propio (`usage`) con funciones puras para sumar, reiniciar por mes, costear y formatear; `ChatEngine` y `MailSummarizer` lo registran por cada respuesta. El chat deja el system prompt fijo (sin hora) para que la caché funcione.

**Tech Stack:** Kotlin, Compose, DataStore Preferences, kotlinx.serialization, `com.anthropic:anthropic-java` 3.14.0, JUnit 4 + `inMemoryDataStore()`.

**Spec:** `docs/superpowers/specs/2026-12-01-v3-design.md` (features 1, 2 y 3).

## Global Constraints

- Rama `v3`. **Commits solo con OK explícito del usuario**: en cada paso "Commit" se muestra el diff y el mensaje y se espera. Sin líneas `Co-Authored-By`.
- Apagado = **ningún mail pasa por Claude** (pestaña, aviso, Actualizar).
- Clave nueva de DataStore `mail_summary`, falso por defecto; la clave `morning_mails` se deja de leer.
- Sin clave de Claude con el interruptor encendido → se comporta como apagado (pestaña y aviso).
- Apagado no borra ni sobrescribe el resumen guardado del día.
- Errores: `rethrowFatal()` y `userMessageFor()` como el resto de la app. Nada de contenido de mails ni claves en logs.
- Sin dependencias nuevas.
- Precios USD por millón de tokens (entrada / salida / lectura caché / escritura caché 5 min):
  - `claude-haiku-5-5`: 0.10 / 0.50 / 0.01 / 0.125
  - `claude-sonnet-5-5`: 2.00 / 10.00 / 0.10 / 2.50
  - `claude-opus-5-5`: 4.00 / 20.00 / 0.20 / 5.00
  - `claude-fable-5-2`: 8.00 / 40.00 / 0.20 / 10.00
  - Otro modelo → sin costo (solo tokens).
- Textos exactos: interruptor "Resumen de mails especializado"; nota "Las reglas de urgencia solo se aplican con el resumen especializado."; fila "Este mes: {tokens} tokens · ≈ US$ {costo}" y "Chat: {t} · Mails: {t}"; título del aviso "· N mail(s) sin leer"; líneas "remitente · asunto"; "y N más".

## Review Focus

1. **Cambiar el interruptor a mitad del día**: de encendido a apagado la pestaña pasa a la lista simple sin tocar el resumen guardado; de apagado a encendido usa el resumen guardado si es de hoy (si no, lo genera). → test en Task 2.
2. **Mail sin asunto**: la lista simple y el aviso muestran "(sin asunto)" en vez de una línea vacía. → tests en Tasks 2 y 3.
3. **Cambio de mes**: el primer registro de un mes nuevo empieza de cero, no suma al anterior. → test en Task 4.
4. **Modelo escrito a mano en Ajustes** (no está en la tabla): suma tokens y la fila no muestra US$. → test en Task 4.
5. **JSON de uso corrupto** en el DataStore: se trata como sin uso, sin cerrar la app. → test en Task 4.

---

### Task 1: Ajuste `mailSummary` con clave nueva

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsStore.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsScreen.kt:134-137`
- Modify: todos los usos de `morningMails` (`notify/MorningWorker.kt:26`)
- Test: `app/src/test/java/com/arturojorge/jarvis/settings/SettingsStoreTest.kt`

**Interfaces:**
- Produces: `Settings.mailSummary: Boolean = false` (reemplaza a `morningMails`), guardado en `booleanPreferencesKey("mail_summary")`.

- [ ] **Step 1: Reemplazar el test `morning_mails_defaults_on_and_persists_off`**

```kotlin
@Test fun mail_summary_defaults_off_and_persists_on() = runTest {
    val store = SettingsStore(inMemoryDataStore())
    assertFalse(store.settings.first().mailSummary)
    store.update { it.copy(mailSummary = true) }
    assertTrue(store.settings.first().mailSummary)
}

@Test fun old_morning_mails_key_is_ignored() = runTest {
    val ds = inMemoryDataStore()
    ds.edit { it[booleanPreferencesKey("morning_mails")] = true }
    assertFalse(SettingsStore(ds).settings.first().mailSummary)
}
```

- [ ] **Step 2: Correr y ver que falla** — `./gradlew testDebugUnitTest --tests '*SettingsStoreTest*'` → no compila (`mailSummary` no existe).
- [ ] **Step 3: Renombrar el campo y la clave** en `SettingsStore`; en `SettingsScreen` el texto del interruptor pasa a "Resumen de mails especializado" y, si está apagado, debajo la nota en `bodySmall`/`onSurfaceVariant`: "Las reglas de urgencia solo se aplican con el resumen especializado."; actualizar `MorningWorker` al nuevo nombre (su lógica cambia en Task 3).
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: interruptor "Resumen de mails especializado" apagado por defecto`

### Task 2: Pestaña Mails sin Claude

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/DailySummary.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/MailsViewModel.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/MailsScreen.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/ui/JarvisNav.kt` (construcción del VM)
- Modify: `app/src/main/java/com/arturojorge/jarvis/AppContainer.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/mail/MailsViewModelTest.kt`, `DailySummaryTest.kt`

**Interfaces:**
- Consumes: `Settings.mailSummary` (Task 1).
- Produces:
  - `fun simpleDaily(mails: List<MailItem>, now: ZonedDateTime): DailySummary?` — `null` si no hay mails; si no, `prepareBatch(mails)` con `MailSummary("", emptyList())` y `SavedMail` con el `unread` de cada mail. No guarda.
  - `fun subjectOrPlaceholder(subject: String): String` — `"(sin asunto)"` si está en blanco (en `MailSections.kt`, lo usa también Task 3).
  - `AppContainer.useClaudeForMails: suspend () -> Boolean` = `settingsStore.settings.first().mailSummary && apiKeyStore.load() != null`.
  - `MailsViewModel(..., useClaude: suspend () -> Boolean = { true }, clock)` (parámetro nuevo antes de `clock`).
  - `MailsUiState.Ready(daily, unread, specialized: Boolean = true)`.

- [ ] **Step 1: Tests que fallan** (en `MailsViewModelTest`, con `noClaude` que lanza si se llama)

```kotlin
@Test fun off_lists_mails_without_claude_and_without_saving() {
    val vm = MailsViewModel({ listOf(item("1", unread = true)) }, noClaude, rules, store, useClaude = { false }) { ZonedDateTime.now() }
    vm.onOpen()
    val s = vm.state.value as MailsUiState.Ready
    assertFalse(s.specialized)
    assertEquals(setOf("1"), s.unread)
    assertNull(runBlocking { store.load() })
}

@Test fun off_ignores_saved_summary_and_on_uses_it_again() {
    val daily = dailyAt(today10am.withHour(6)); runBlocking { store.save(daily) }
    val off = MailsViewModel({ listOf(item("9")) }, noClaude, rules, store, useClaude = { false }) { today10am }
    off.onOpen()
    assertEquals(listOf("9"), (off.state.value as MailsUiState.Ready).daily.mails.map { it.id })
    val on = MailsViewModel({ error("no") }, noClaude, rules, store, useClaude = { true }) { today10am }
    on.onOpen()
    assertEquals(daily, (on.state.value as MailsUiState.Ready).daily)
}

@Test fun off_with_empty_inbox_is_empty() { /* fetch vacío, useClaude=false → MailsUiState.Empty */ }

@Test fun off_refresh_refetches_without_claude() { /* refresh() con useClaude=false → Ready(specialized=false) con la lista nueva */ }
```

y en `DailySummaryTest`: `simpleDaily(emptyList(), now) == null`; `simpleDaily` ordena del más nuevo y corta en 50; `subjectOrPlaceholder("  ") == "(sin asunto)"`.

- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*MailsViewModelTest*' --tests '*DailySummaryTest*'` → FAIL (no compila).
- [ ] **Step 3: Implementar** — en `onOpen()` y `refresh()`, si `!useClaude()`: `fetch(now.minusHours(24))` → `simpleDaily` → `Ready(it, unread = ids con unread, specialized = false)` o `Empty`; mismo manejo de `AuthRequiredException` y errores que `generate()`. Si `useClaude()`, el flujo actual sin cambios.
- [ ] **Step 4: Pantalla** — con `!s.specialized`: encabezado "Mails de las HH:MM" en vez de "Resumen de las HH:MM", sin bloque "Resumen general"; filas con `subjectOrPlaceholder`. `JarvisNav` pasa `c.useClaudeForMails`.
- [ ] **Step 5: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 6: Commit (con OK)** — `feat: pestaña Mails sin Claude cuando el resumen especializado está apagado`

### Task 3: Aviso de la mañana sin Claude

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/notify/MorningSchedule.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/notify/MorningWorker.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/notify/MorningScheduleTest.kt`

**Interfaces:**
- Consumes: `AppContainer.useClaudeForMails`, `subjectOrPlaceholder` (Task 2).
- Produces:
  - `MorningMails.Unread(val lines: List<Pair<String, String>>)` — pares (remitente, asunto), del más nuevo al más viejo.
  - `fun unreadMorningMails(mails: List<MailItem>): MorningMails` — `None` si no hay sin leer.

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun unread_lines_use_sender_and_subject() =
    assertEquals(MorningMails.Unread(listOf("Ana" to "(sin asunto)")), unreadMorningMails(listOf(mail("Ana <a@x>", "", unread = true), mail("b@x", "Leído", unread = false))))

@Test fun no_unread_is_none() = assertEquals(MorningMails.None, unreadMorningMails(listOf(mail("b@x", "x", unread = false))))

@Test fun unread_content() {
    val (title, body) = morningContent(MorningMessage.Empty, MorningMails.Unread((1..5).map { "R$it" to "A$it" }))
    assertEquals("Hoy no tienes eventos · 5 mails sin leer", title)
    assertEquals("R1 · A1\nR2 · A2\nR3 · A3\ny 2 más", body)
}

@Test fun one_unread_title_is_singular() { /* "· 1 mail sin leer" */ }
```

- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*MorningScheduleTest*'` → FAIL.
- [ ] **Step 3: Implementar** `unreadMorningMails` (usa `senderName` y `subjectOrPlaceholder`) y la rama `Unread` de `morningContent` (mismo máximo de 3 líneas y "y N más"; título " · N mail(s) sin leer").
- [ ] **Step 4: Worker** — dentro del mismo `withTimeoutOrNull(60.seconds)`: si `useClaudeForMails()` → flujo actual; si no → `unreadMorningMails(c.gmailRepository.recentInbox(now.minusHours(24)))`, y cualquier error o timeout en esta rama → `MorningMails.None` (sin texto de error).
- [ ] **Step 5: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 6: Commit (con OK)** — `feat: aviso de la mañana con mails sin leer sin usar Claude`

### Task 4: Uso de tokens: modelo, precios y almacenamiento

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/claude/Usage.kt`
- Create: `app/src/main/java/com/arturojorge/jarvis/claude/UsageStore.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/claude/UsageTest.kt`

**Interfaces:**
- Produces:
  - `enum class UsageKind { CHAT, MAILS }`
  - `@Serializable data class Tokens(val input: Long = 0, val output: Long = 0, val cacheRead: Long = 0, val cacheWrite: Long = 0)` con `val total: Long` (suma de los cuatro) y `operator fun plus`.
  - `data class ModelPrice(val input: Double, val output: Double, val cacheRead: Double, val cacheWrite: Double)` (USD por millón); `val PRICES: Map<String, ModelPrice>` con los valores de Global Constraints; `fun ModelPrice.cost(t: Tokens): Double`.
  - `@Serializable data class MonthUsage(val month: String, val chat: Tokens = Tokens(), val mails: Tokens = Tokens(), val costUsd: Double = 0.0, val costComplete: Boolean = true)` — `month` en formato `YearMonth.toString()` ("2026-12").
  - `fun addUsage(current: MonthUsage?, kind: UsageKind, model: String, t: Tokens, month: YearMonth): MonthUsage` — mes distinto o `null` → empieza de cero; modelo fuera de `PRICES` → `costComplete = false`.
  - `fun usageLines(u: MonthUsage?, month: YearMonth): Pair<String, String>?` — `null` si no hay uso este mes; si no, ("Este mes: 120 mil tokens · ≈ US$ 0,40", "Chat: 80 mil · Mails: 40 mil"); sin "· ≈ US$ …" si `!costComplete`.
  - `fun compactTokens(n: Long): String` — `< 1000` → "850"; `< 1_000_000` → "120 mil" (redondeado); si no → "1,2 millones". Costo con 2 decimales y coma decimal (`Locale("es")`).
  - `class UsageStore(dataStore: DataStore<Preferences>)` con `val usage: Flow<MonthUsage?>` (JSON corrupto → `null`) y `suspend fun record(kind: UsageKind, model: String, t: Tokens, month: YearMonth = YearMonth.now())`.

- [ ] **Step 1: Tests que fallan** (`UsageTest`)

```kotlin
private val dec = YearMonth.of(2026, 12)

@Test fun haiku_cost() =
    assertEquals(0.40, PRICES.getValue("claude-haiku-5-5").cost(Tokens(input = 2_000_000, output = 400_000)), 1e-9)

@Test fun adds_by_kind() {
    val u = addUsage(addUsage(null, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 10), dec), UsageKind.MAILS, "claude-haiku-5-5", Tokens(output = 5), dec)
    assertEquals(10, u.chat.total); assertEquals(5, u.mails.total)
}

@Test fun new_month_starts_from_zero() {
    val nov = addUsage(null, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 999), YearMonth.of(2026, 11))
    assertEquals(1, addUsage(nov, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 1), dec).chat.total)
}

@Test fun unknown_model_counts_tokens_without_cost() {
    val u = addUsage(null, UsageKind.CHAT, "mi-modelo", Tokens(input = 1500), dec)
    assertFalse(u.costComplete)
    assertEquals("Este mes: 2 mil tokens" to "Chat: 2 mil · Mails: 0", usageLines(u, dec))
}

@Test fun lines_with_cost() {
    val u = MonthUsage("2026-12", chat = Tokens(input = 80_000), mails = Tokens(input = 40_000), costUsd = 0.4)
    assertEquals("Este mes: 120 mil tokens · ≈ US$ 0,40" to "Chat: 80 mil · Mails: 40 mil", usageLines(u, dec))
}

@Test fun previous_month_shows_nothing() = assertNull(usageLines(MonthUsage("2026-11", chat = Tokens(input = 5)), dec))

@Test fun compact() { assertEquals("850", compactTokens(850)); assertEquals("1,2 millones", compactTokens(1_200_000)) }

@Test fun corrupt_json_is_no_usage() = runTest {
    val ds = inMemoryDataStore(); ds.edit { it[stringPreferencesKey("month")] = "{roto" }
    assertNull(UsageStore(ds).usage.first())
}

@Test fun store_round_trip() = runTest { /* record dos veces y leer el total */ }
```

- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*UsageTest*'` → FAIL.
- [ ] **Step 3: Implementar** `Usage.kt` (puro) y `UsageStore.kt` (clave `stringPreferencesKey("month")`, `ignoreUnknownKeys`, `runCatching` al decodificar, `record` dentro de `dataStore.edit` para que dos registros simultáneos no se pisen). Haiku 5.5 cobra distinto por encima de 100K tokens de prompt: `// shortcut: precio de prompts ≤100K, los de Jarvis son mucho menores; revisar si eso cambia`.
- [ ] **Step 4: Correr** — PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: acumulado mensual de tokens y costo estimado`

### Task 5: Registrar el uso y mostrarlo en Ajustes

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/claude/Usage.kt` (conversión desde el SDK)
- Modify: `app/src/main/java/com/arturojorge/jarvis/mail/MailSummarizer.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/AppContainer.kt` (DataStore `usage` con `ReplaceFileCorruptionHandler`, `usageStore`, pasarlo a ambos)
- Modify: `app/src/main/java/com/arturojorge/jarvis/settings/SettingsScreen.kt` y `SettingsViewModel.kt`
- Modify: los tests que construyen `MailSummarizer`/`ChatEngine` (parámetro con valor por defecto, no deberían cambiar)
- Test: `app/src/test/java/com/arturojorge/jarvis/claude/UsageTest.kt`

**Interfaces:**
- Consumes: `UsageStore`, `UsageKind`, `Tokens` (Task 4).
- Produces:
  - `fun tokensOf(u: com.anthropic.models.messages.Usage): Tokens` — `inputTokens`, `outputTokens`, `cacheReadInputTokens` y `cacheCreationInputTokens` (estos dos pueden venir vacíos → 0).
  - `fun interface UsageRecorder { suspend fun record(kind: UsageKind, model: String, t: Tokens) }`; `UsageStore` lo implementa.
  - `MailSummarizer(clientFactory, settings, recorder: UsageRecorder = UsageRecorder { _, _, _ -> })` y `ChatEngine(clientFactory, tools, settings, recorder = …, clock)`.

- [ ] **Step 1: Test que falla** — `tokensOf` sobre un `Usage` construido con el builder del SDK (con y sin campos de caché) da los `Tokens` esperados. Si el builder exige campos que no aplican, pasarlos en 0/vacío según el compilador.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** `tokensOf`; en `MailSummarizer` registrar `MAILS` justo después de `create(...)`, **antes** de revisar `stopReason` (esa respuesta también se pagó); en `ChatEngine` registrar `CHAT` después de cada `create(...)` de cada vuelta. Un fallo al registrar no debe romper el chat ni el resumen: envolver con `try { … } catch (e: Throwable) { e.rethrowFatal() }`.
- [ ] **Step 4: Ajustes** — fila bajo "Modelo" con las dos líneas de `usageLines(…, YearMonth.now())`; sin uso este mes: "Este mes: sin uso".
- [ ] **Step 5: Correr** — `./gradlew testDebugUnitTest` → PASS; `./gradlew assembleDebug` → OK.
- [ ] **Step 6: Commit (con OK)** — `feat: registrar el uso de Claude y mostrarlo en Ajustes`

### Task 6: Prompt caching en el chat

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ChatHistoryTest.kt` (o `ChatCacheTest.kt` nuevo)

**Interfaces:**
- Produces:
  - `internal const val SYSTEM_PROMPT: String` — el texto actual del system prompt **sin** la fecha y hora.
  - `internal fun userTurnText(now: ZonedDateTime, text: String): String` — `"[Ahora: ${now.format(HUMAN_DATE)} · ${ISO_OFFSET_DATE_TIME} (${zona})]\n$text"`.
  - `internal fun buildChatParams(model: String, messages: List<MessageParam>, tools: List<Tool>): MessageCreateParams` — system fijo, `cache_control` ephemeral (5 min) en la **última** herramienta y caché automática a nivel de pedido (`.cacheControl(...)` del builder), esfuerzo `MEDIUM`, `maxTokens(16000)`.

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun system_prompt_has_no_clock() = assertFalse(Regex("\\d{1,2}:\\d{2}").containsMatchIn(SYSTEM_PROMPT))

@Test fun user_turn_carries_date() {
    val now = ZonedDateTime.parse("2026-12-01T09:30:00-03:00[America/Argentina/Buenos_Aires]")
    assertTrue(userTurnText(now, "hola").startsWith("[Ahora: martes 1 de diciembre de 2026, 09:30"))
    assertTrue(userTurnText(now, "hola").endsWith("\nhola"))
}

@Test fun params_cache_last_tool_and_request() {
    val p = buildChatParams("claude-haiku-5-5", listOf(MessageParam.ofUser("x")), tools.definitions)
    // última herramienta con cacheControl; las demás sin; cacheControl a nivel de pedido presente
}
```

- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** — `send()` agrega `MessageParam.ofUser(userTurnText(now, userText))` al historial (lo que ve el usuario en pantalla sigue siendo su texto: lo arma `ChatViewModel`, no el historial) y usa `buildChatParams` en cada vuelta. Agregar al system prompt: "Cada mensaje del usuario empieza con la fecha y hora actuales entre corchetes."
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS; `./gradlew assembleDebug` → OK.
- [ ] **Step 5: Commit (con OK)** — `feat: caché de prompt en el chat`

### Task 7: Cierre de la etapa

- [ ] Instalar en el teléfono (`adb install -r app/build/outputs/apk/debug/app-debug.apk`) y revisar con el usuario: interruptor apagado (pestaña con lista simple y aviso), fila de uso en Ajustes. Con saldo: dos mensajes seguidos en el chat y comprobar que el uso muestra lectura de caché (si no hay saldo, queda pendiente y se dice).
- [ ] `/graphify --update`.
- [ ] Actualizar "Estado de implementación" del diseño principal con la etapa 1 (con OK para el commit).
