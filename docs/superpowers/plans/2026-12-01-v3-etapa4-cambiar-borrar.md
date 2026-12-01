# v3 · Etapa 4 (cambiar y borrar eventos) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pedirle a Jarvis "pasa la reunión de mañana a las 16" o "cancela el gimnasio del jueves" y que proponga el cambio o el borrado en una tarjeta que solo se aplica al tocar **Confirmar**; en eventos repetidos, el cambio vale **desde hoy** y las fechas pasadas no se tocan.

**Architecture:** Claude ve los ids en `list_events` y usa dos herramientas nuevas, `propose_event_change` y `propose_event_delete`; `ChatTools` busca el evento real (y su serie) en Calendar, valida y arma la propuesta. Aplicarla es una función de orquestación sobre una interfaz chica `EventsApi` (get/patch/delete/create) para poder testear el flujo "desde hoy" (acortar la serie, crear la nueva, deshacer si falla) con un fake. La lógica de RRULE es pura.

**Tech Stack:** Kotlin, Google Calendar REST (OkHttp, helper `GoogleAuth.call`), kotlinx.serialization JSON, Compose, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-v3-design.md` (feature 8).

## Global Constraints

- Rama `v3`. **Commits solo con OK explícito del usuario**; sin `Co-Authored-By`.
- Nada cambia en Calendar sin tocar **Confirmar** (estado `SAVING` contra el doble toque, como hoy).
- Series (decidido por el usuario): **las fechas pasadas nunca se tocan**. Si la serie empezó hoy o después: se cambia o borra la serie entera. Si empezó antes: borrar = acortar la serie para que termine **ayer**; cambiar = acortar a ayer + crear una serie nueva desde la primera fecha de hoy en adelante con los valores nuevos, los mismos días y el mismo fin; si crear la nueva falla, se restaura la regla original y se muestra el error.
- En una serie solo se cambian **título, hora de inicio y duración**; fecha, días, fin y "todo el día" no (la herramienta lo rechaza con explicación y el formulario Editar oculta esos campos). Solo se pueden cambiar series **semanales** (`FREQ=WEEKLY` con `BYDAY`); otras se pueden borrar pero no cambiar.
- Serie que ya terminó (su `UNTIL` es anterior a hoy): no se ofrece tarjeta; la herramienta devuelve "Esa serie ya terminó."
- `UNTIL` en UTC `yyyyMMdd'T'HHmmss'Z'` para series con hora y `yyyyMMdd` para las de día completo, igual que `recurrenceRule` hoy.
- Textos exactos:
  - Tarjetas: "Cambiar: {título} · {cuándo} → {cuándo nuevo}", "Borrar: {título} · {cuándo}"; en series, prefijo "Desde hoy: " y la línea "Las fechas pasadas no cambian."
  - Errores al confirmar: 404/410 → "Ese evento ya no existe."; otros → "No se pudo cambiar el evento. Revisa tu conexión." / "No se pudo borrar el evento. Revisa tu conexión."; sin permiso de Google → "Reconecta Google en Ajustes."
  - Herramientas: "No encontré ese evento.", "Esa serie ya terminó.", "En una serie solo puedo cambiar el título, la hora y la duración.", "Solo puedo cambiar series semanales."
- System prompt: crea, cambia y borra **solo** con tarjetas y nunca afirma haberlo hecho; para cambiar o borrar, primero `list_events` para obtener el id.

## Review Focus

1. **Instancia de una serie vs. la serie**: Claude pasa el id de una instancia (lo que devuelve `list_events` con `singleEvents=true`); la app actúa sobre la serie (`recurringEventId`). → tests en Tasks 2 y 3.
2. **Serie que empezó antes de hoy y se borra**: solo se acorta, nunca `DELETE` de la serie. → test en Task 3.
3. **Falla a mitad del "cambiar desde hoy"**: la serie vieja vuelve a su regla original. → test en Task 3.
4. **Doble toque en Confirmar / tarjeta vieja**: igual que hoy con `replaceIfPending`. → test en Task 4.
5. **Evento borrado por fuera entre la propuesta y Confirmar**: 404/410 → "Ese evento ya no existe." → test en Task 3/4.

---

### Task 1: Datos de Calendar y reglas de repetición (puro)

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarEvent.kt` (+ `seriesId: String? = null`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarJson.kt` (leer `recurringEventId`)
- Create: `app/src/main/java/com/arturojorge/jarvis/calendar/Series.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/calendar/CalendarJsonTest.kt`, `app/src/test/java/com/arturojorge/jarvis/calendar/SeriesTest.kt`

**Interfaces:**
- Produces:
  - `CalendarEvent.seriesId` (id de la serie si es una instancia de un evento repetido).
  - `fun parseEvent(json: String, zone: ZoneId): CalendarEvent?` — un solo evento (respuesta de `GET events/{id}`), misma lógica que `parseEvents`.
  - `data class SeriesInfo(val rule: String, val firstDate: LocalDate, val allDay: Boolean, val start: LocalTime?, val end: LocalTime?, val title: String)` y `fun parseSeries(json: String, zone: ZoneId): SeriesInfo?` (la serie maestra: `recurrence[0]` que empieza con `RRULE:`, `start`, `end`, `summary`).
  - `fun ruleUntil(rule: String, zone: ZoneId): LocalDate?` — fecha local del `UNTIL` (o `null` si no tiene).
  - `fun ruleWeekdays(rule: String): Set<DayOfWeek>?` — días de `BYDAY` si `FREQ=WEEKLY`; si no, `null`.
  - `fun truncatedRule(rule: String, lastDay: LocalDate, allDay: Boolean, zone: ZoneId): String` — reemplaza (o agrega) `UNTIL` por el fin de `lastDay` (día completo: `yyyyMMdd`; con hora: fin de ese día local en UTC) y quita `COUNT`; conserva el prefijo `RRULE:` y el resto de partes en orden.

- [ ] **Step 1: Tests que fallan** — `SeriesTest`:

```kotlin
private val zone = ZoneId.of("America/Argentina/Buenos_Aires")
@Test fun until_with_time() = assertEquals(LocalDate.of(2026, 6, 29), ruleUntil("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z", zone))
@Test fun weekdays() = assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), ruleWeekdays("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z"))
@Test fun not_weekly() = assertNull(ruleWeekdays("RRULE:FREQ=DAILY;COUNT=5"))
@Test fun truncate_timed() = assertEquals("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z", truncatedRule("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z", LocalDate.of(2026, 11, 30), false, zone))
@Test fun truncate_drops_count_and_adds_until() = assertEquals("RRULE:FREQ=WEEKLY;BYDAY=TU;UNTIL=20261130", truncatedRule("RRULE:FREQ=WEEKLY;COUNT=10;BYDAY=TU", LocalDate.of(2026, 11, 30), true, zone))
```

  y en `CalendarJsonTest`: una instancia con `"recurringEventId": "abc"` queda con `seriesId == "abc"`; un evento suelto con `seriesId == null`; `parseSeries` de un maestro con `recurrence` y `start.dateTime` devuelve regla, fecha, horas y título.
- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*SeriesTest*' --tests '*CalendarJsonTest*'` → FAIL.
- [ ] **Step 3: Implementar.** (El fin del día local en UTC: `lastDay.plusDays(1).atStartOfDay(zone).minusSeconds(1)` en UTC — así `2026-11-30` en Buenos Aires da `20261201T025959Z`.)
- [ ] **Step 4: Correr** → PASS (y `./gradlew testDebugUnitTest` completo).
- [ ] **Step 5: Commit (con OK)** — `feat: datos de series del calendario`

### Task 2: Propuestas y herramientas

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/Proposal.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatTools.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarRepository.kt` (interfaz: `suspend fun getEvent(id: String): CalendarEvent?` y `suspend fun getSeries(id: String): SeriesInfo?`; `null` si 404/410)
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt` (`SYSTEM_PROMPT`)
- Modify: los fakes de `CalendarRepository` en tests (`ChatToolsTest`, `ChatViewModelTest`, `ChatCacheTest`, `TomorrowViewModelTest`, `WeekViewModelTest`)
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ChatToolsTest.kt`, `ProposalTest.kt`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `data class EventRef(val eventId: String, val seriesId: String?, val title: String, val allDay: Boolean, val date: LocalDate, val start: LocalTime?, val end: LocalTime?)` — lo que el usuario ve hoy (para el texto de la tarjeta).
  - `data class EventChangeProposal(val target: EventRef, val updated: EventProposal, val fromToday: Boolean) : Proposal` — `updated.repeat` es `null` para eventos sueltos; para series lleva los días y el fin de la serie.
  - `data class EventDeleteProposal(val target: EventRef, val fromToday: Boolean) : Proposal`
  - `fromToday` = es parte de una serie.
  - Herramienta `propose_event_change`: `id` (obligatorio, el id que mostró `list_events`), `titulo`, `fecha`, `inicio`, `fin`, `todo_el_dia` (todos opcionales; lo que falta queda igual). Herramienta `propose_event_delete`: `id`.
  - `list_events` agrega al final de cada línea ` [id: …]`.
  - Validación en `ChatTools` (con `getEvent`, y `getSeries(seriesId)` si es instancia): no existe → "No encontré ese evento."; serie terminada (`ruleUntil` < hoy) → "Esa serie ya terminó."; en serie, cambiar fecha o todo el día → "En una serie solo puedo cambiar el título, la hora y la duración."; cambiar una serie no semanal → "Solo puedo cambiar series semanales."; si `fin` falta pero cambia `inicio`, se conserva la duración original. Fin ≤ inicio → error como en `propose_event`.
  - `ChatTools` recibe `today: () -> LocalDate` (en `AppContainer`: `{ LocalDate.now() }`).

- [ ] **Step 1: Tests que fallan** (fake de calendario con un evento suelto `e1` y una instancia `e2_20261203` de la serie `e2` semanal LU/MI hasta 2027-06-30, empezada en 2026-09-01; hoy = 2026-12-01):
  - `list_events` incluye `[id: e1]`.
  - `propose_event_change` `{id: e1, inicio: "16:00"}` → `EventChangeProposal` con `fromToday = false`, `updated.start = 16:00` y `updated.end` = 16:00 + duración original.
  - `{id: e2_20261203, inicio: "19:00"}` → `fromToday = true`, `updated.repeat.days == {MO, WE}`, `updated.repeat.until == 2027-06-30`.
  - `{id: e2_20261203, fecha: "2026-12-04"}` → error "En una serie solo puedo cambiar el título, la hora y la duración."
  - `{id: "nope"}` → "No encontré ese evento."
  - `propose_event_delete {id: e2_20261203}` → `EventDeleteProposal(fromToday = true)`.
  - serie con `UNTIL` 2026-11-01 → "Esa serie ya terminó."
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** (incluye `getEvent`/`getSeries` en `GoogleCalendarRepository` con `GET events/{id}`; 404/410 → `null` capturando `GoogleHttpException`), y el system prompt: agregar "Para cambiar o borrar un evento usa primero list_events para obtener su id y luego propose_event_change o propose_event_delete; en eventos repetidos el cambio o borrado vale desde hoy y las fechas pasadas no cambian. Nunca digas que un evento quedó creado, cambiado o borrado: el usuario lo confirma en la tarjeta."
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: Jarvis propone cambiar y borrar eventos`

### Task 3: Aplicar cambios y borrados

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/calendar/EventEdits.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarRepository.kt` (`suspend fun changeEvent(p: EventChangeProposal)`, `suspend fun deleteEvent(p: EventDeleteProposal)`; `GoogleCalendarRepository` implementa `EventsApi` sobre OkHttp y delega en las funciones de abajo)
- Modify: fakes de tests (métodos nuevos)
- Test: `app/src/test/java/com/arturojorge/jarvis/calendar/EventEditsTest.kt`

**Interfaces:**
- Consumes: Tasks 1–2 (`SeriesInfo`, `truncatedRule`, `EventChangeProposal`, `EventDeleteProposal`, `eventRequestBody`, `firstOccurrence`).
- Produces:
  - `interface EventsApi { suspend fun series(id: String): SeriesInfo?; suspend fun patch(id: String, body: String); suspend fun delete(id: String); suspend fun create(body: String) }`
  - `suspend fun applyChange(api: EventsApi, p: EventChangeProposal, today: LocalDate, zone: ZoneId)` y `suspend fun applyDelete(api: EventsApi, p: EventDeleteProposal, today: LocalDate, zone: ZoneId)`:
    - suelto: cambio → `patch(eventId, patchBody(p.updated, zone))` (summary, start, end); borrado → `delete(eventId)`.
    - serie que empezó hoy o después: cambio → `patch(seriesId, …)` con título y horas (mantiene la fecha de inicio de la serie); borrado → `delete(seriesId)`.
    - serie que empezó antes: borrado → `patch(seriesId, recurrenceBody(truncatedRule(rule, today - 1, …)))`; cambio → ese mismo `patch` y luego `create(eventRequestBody(nueva serie desde firstOccurrence(today, días)))`; si `create` lanza, `patch(seriesId, recurrenceBody(rule original))` y se relanza el error original.
    - `fun patchBody(p: EventProposal, zone: ZoneId): String`, `fun recurrenceBody(rule: String): String` (`{"recurrence":[rule]}`).
  - Errores: 404/410 llegan como `GoogleHttpException(code)` y se dejan pasar (el ViewModel los traduce).

- [ ] **Step 1: Tests que fallan** con un `FakeEventsApi` que registra llamadas (y puede fallar en `create`):
  - borrar instancia de serie empezada antes → una sola llamada `patch("e2", {"recurrence":["…UNTIL=20261201T025959Z"]})`, **ninguna** `delete`.
  - borrar serie que empieza mañana → `delete("e2")`.
  - cambiar instancia de serie empezada antes → `patch` de truncado y `create` con `RRULE` de los mismos días, mismo `UNTIL` y `start` el primer LU/MI ≥ hoy a la nueva hora.
  - `create` falla → tercera llamada `patch("e2", regla original)` y se relanza.
  - suelto → `patch("e1", …)` con `summary`, `start.dateTime`, `end.dateTime`; borrar suelto → `delete("e1")`.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** `EventEdits.kt` y el `EventsApi` de `GoogleCalendarRepository` (`PATCH`/`DELETE` a `events/{id}`; `DELETE` sin leer cuerpo).
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: aplicar cambios y borrados de eventos (series desde hoy)`

### Task 4: Tarjetas y confirmación

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatViewModel.kt` (`confirm`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatScreen.kt` (`ProposalCardView`, `EditForm`)
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ChatViewModelTest.kt`, `ProposalTest.kt` (textos)

**Interfaces:**
- Consumes: Tasks 2–3.
- Produces:
  - `fun changeSummary(p: EventChangeProposal): String` y `fun deleteSummary(p: EventDeleteProposal): String` (puros, en `Proposal.kt`) con los textos de Global Constraints; el "cuándo" usa el mismo formato que la tarjeta de eventos de hoy ("mar 1/12 · 10:00–11:00" o "Todo el día").
  - `confirm`: `EventChangeProposal` → `calendar.changeEvent`, `EventDeleteProposal` → `calendar.deleteEvent`; `GoogleHttpException` con 404/410 → "Ese evento ya no existe."; otros errores → los textos de Global Constraints; `AuthRequiredException` → "Reconecta Google en Ajustes.".
  - `EditForm(p, lockDate: Boolean = false, …)`: con `lockDate` oculta fecha, "Todo el día" y "Se repite"; la tarjeta de cambio usa Editar con `lockDate = fromToday`; la de borrado no tiene Editar.
- [ ] **Step 1: Tests que fallan** — textos: `changeSummary` de un suelto ("Cambiar: Reunión · mar 1/12 · 10:00–11:00 → mar 1/12 · 16:00–17:00") y de una serie (empieza con "Desde hoy: "); `ChatViewModel.confirm` de un cambio llama al fake y deja la tarjeta `CONFIRMED`; con `GoogleHttpException(404)` vuelve a `PENDING` y agrega "Ese evento ya no existe."; doble `confirm` solo llama una vez.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` y `./gradlew assembleDebug` → OK.
- [ ] **Step 5: Commit (con OK)** — `feat: tarjetas para cambiar y borrar eventos`

### Task 5: Cierre de la etapa

- [ ] Instalar. Sin saldo en la API no se puede probar el chat de punta a punta; queda pendiente y se dice. Lo que sí se verifica: compila, tests en verde.
- [ ] `graphify update .`
