# Eventos repetidos — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Desde el chat se pueden proponer y crear clases semanales (uno o varios días, con fecha de fin) como una sola serie de Google Calendar.

**Architecture:** `EventProposal` suma un `repeat: Repeat?` opcional. La validación, la primera clase, la regla `RRULE` y el texto "Todos los …" son funciones puras en `chat/Proposal.kt`. El cuerpo JSON del evento se arma en una función pura testeable y `createEvent` solo lo envía. La tarjeta y el formulario de edición muestran y editan la repetición.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization JSON, OkHttp, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-30-recurring-events-design.md`

## Global Constraints

- Tests: `./gradlew testDebugUnitTest` desde la raíz. Build: `./gradlew assembleDebug`.
- Solo semanal; días de la semana; fecha de fin obligatoria; la primera clase es el primer día elegido ≥ `fecha`; la última clase del día de fin se incluye.
- Nombres de la herramienta en español: campos `dias` (array de `"lunes"`, `"martes"`, `"miercoles"`, `"jueves"`, `"viernes"`, `"sabado"`, `"domingo"`) y `hasta` (`yyyy-MM-dd`).
- Solo Confirmar crea el evento (sin cambios en ese flujo).
- Sin Co-Authored-By; **no commitear sin el OK del usuario** (CLAUDE.md).

## Review Focus

1. `fecha` cae en un día no elegido (domingo 1/3 con lunes y miércoles) → la serie empieza el lunes 2/3. Test en Task 1.
2. `hasta` anterior a la primera clase (aunque sea ≥ `fecha`) → error. Test en Task 1.
3. `UNTIL` de eventos con hora en UTC incluye la clase del último día en zona −03 (cruza a UTC del día siguiente). Test en Task 1.
4. Claude manda `dias` sin `hasta`, o un día mal escrito ("Lunes", "miércoles" con tilde) → error claro o se acepta sin distinguir mayúsculas/tildes. Test en Task 1.
5. Una propuesta sin repetición sigue funcionando exactamente igual que en v1 (tests existentes de `ProposalTest` y `CalendarJsonTest` sin cambios). Task 1 y 2.

---

### Task 1: Modelo, validación y regla de repetición

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/Proposal.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ProposalTest.kt`

**Interfaces:**
- Produces:
  - `data class Repeat(val days: Set<DayOfWeek>, val until: LocalDate)`
  - `EventProposal(..., val description: String?, val repeat: Repeat? = null)` (último campo, default null: los usos existentes compilan).
  - `parseEventProposal(input)` lee `dias` (JsonArray de strings) y `hasta`. Con repetición, `date` pasa a ser la primera clase.
  - `fun firstOccurrence(from: LocalDate, days: Set<DayOfWeek>): LocalDate`
  - `fun recurrenceRule(r: Repeat, allDay: Boolean, zone: ZoneId): String`
  - `fun repeatLabel(days: Set<DayOfWeek>): String`

- [ ] **Step 1: Tests que fallan** (el helper `input` acepta además `List<String>` → `JsonArray`)

```kotlin
@Test fun weekly_moves_start_to_first_chosen_day() {
    val p = parseEventProposal(input("titulo" to "Inglés", "todo_el_dia" to false, "fecha" to "2026-03-01", "inicio" to "18:00", "fin" to "19:30",
        "dias" to listOf("lunes", "miercoles"), "hasta" to "2026-06-29")).getOrThrow()
    assertEquals(LocalDate.of(2026, 3, 2), p.date)
    assertEquals(Repeat(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), LocalDate.of(2026, 6, 29)), p.repeat)
}
@Test fun day_names_ignore_case_and_accents() =
    assertEquals(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY),
        parseEventProposal(base("dias" to listOf("Miércoles", "SÁBADO"), "hasta" to "2026-06-29")).getOrThrow().repeat!!.days)
@Test fun days_without_until_is_error() = assertTrue(parseEventProposal(base("dias" to listOf("lunes"))).isFailure)
@Test fun until_without_days_is_error() = assertTrue(parseEventProposal(base("hasta" to "2026-06-29")).isFailure)
@Test fun empty_days_is_error() = assertTrue(parseEventProposal(base("dias" to emptyList<String>(), "hasta" to "2026-06-29")).isFailure)
@Test fun unknown_day_is_error() = assertTrue(parseEventProposal(base("dias" to listOf("lunez"), "hasta" to "2026-06-29")).isFailure)
@Test fun until_before_first_class_is_error() =   // fecha domingo 1/3, primera clase lunes 2/3, hasta 1/3
    assertTrue(parseEventProposal(base("fecha" to "2026-03-01", "dias" to listOf("lunes"), "hasta" to "2026-03-01")).isFailure)
@Test fun no_repeat_keeps_v1_shape() = assertNull(parseEventProposal(base()).getOrThrow().repeat)
@Test fun rule_timed_until_end_of_day_in_utc() = assertEquals(
    "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z",
    recurrenceRule(Repeat(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY), LocalDate.of(2026, 6, 29)), false, ZoneOffset.ofHours(-3)))
@Test fun rule_all_day_uses_date() = assertEquals(
    "RRULE:FREQ=WEEKLY;BYDAY=FR;UNTIL=20260629",
    recurrenceRule(Repeat(setOf(DayOfWeek.FRIDAY), LocalDate.of(2026, 6, 29)), true, ZoneOffset.ofHours(-3)))
@Test fun labels() {
    assertEquals("Todos los martes", repeatLabel(setOf(DayOfWeek.TUESDAY)))
    assertEquals("Todos los lunes y miércoles", repeatLabel(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)))
    assertEquals("Todos los lunes, miércoles y viernes", repeatLabel(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
    assertEquals("Todos los sábados y domingos", repeatLabel(setOf(DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)))
}
```

(`base(...)` = evento con hora válido `fecha 2026-03-02, inicio 18:00` más los pares dados.)

- [ ] **Step 2: Correr y ver que falla** — `./gradlew testDebugUnitTest --tests "*ProposalTest*"` → no compila.
- [ ] **Step 3: Implementar.** Días ordenados de lunes a domingo en la regla y en el texto. Nombres para el texto: lunes, martes, miércoles, jueves, viernes, sábados, domingos. Los nombres de entrada se normalizan (minúsculas, sin tildes con `java.text.Normalizer`). Mensajes de error (los lee Claude): `"una repetición necesita dias y hasta"`, `"dias no puede estar vacío"`, `"dia inválido: <x>"`, `"hasta inválido; usa yyyy-MM-dd"`, `"hasta debe ser igual o posterior a la primera clase"`. Con hora, `UNTIL` = `hasta` a las 23:59:59 en `zone`, pasado a UTC, formato `yyyyMMdd'T'HHmmss'Z'`.
- [ ] **Step 4: Correr los tests** → PASS (incluidos los existentes de `ProposalTest`).

### Task 2: Herramienta, system prompt y creación en Calendar

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatTools.kt` (esquema de `propose_event`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt` (`systemPrompt`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarRepository.kt` (`createEvent`)
- Modify: `app/src/main/java/com/arturojorge/jarvis/calendar/CalendarJson.kt` (nueva función pura)
- Test: `app/src/test/java/com/arturojorge/jarvis/calendar/CalendarJsonTest.kt`

**Interfaces:**
- Consumes: `Repeat`, `EventProposal.repeat`, `recurrenceRule` (Task 1).
- Produces: `fun eventRequestBody(p: EventProposal, zone: ZoneId): String` en `CalendarJson.kt`; `createEvent` la usa con `ZoneId.systemDefault()` y no cambia nada más.

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun body_without_repeat_has_no_recurrence() {
    val o = Json.parseToJsonElement(eventRequestBody(timedProposal, ZoneOffset.ofHours(-3))).jsonObject
    assertNull(o["recurrence"])
    assertEquals("2026-03-02T18:00:00-03:00", o["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
}
@Test fun body_with_repeat_has_rule() {
    val o = Json.parseToJsonElement(eventRequestBody(timedProposal.copy(repeat = Repeat(setOf(DayOfWeek.MONDAY), LocalDate.of(2026, 6, 29))), ZoneOffset.ofHours(-3))).jsonObject
    assertEquals(listOf("RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20260630T025959Z"), o["recurrence"]!!.jsonArray.map { it.jsonPrimitive.content })
}
```

(Con zona fija `ZoneOffset`, `timeZone` sale `"-03:00"`; está bien para el test. En producción se usa `ZoneId.systemDefault()`, como hoy.)

- [ ] **Step 2: Correr y ver que falla.**
- [ ] **Step 3: Implementar.**
  - Mover el armado del JSON de `createEvent` a `eventRequestBody` sin cambiar su salida para eventos sueltos. Si hay `repeat`, agregar `"recurrence": [recurrenceRule(...)]`.
  - En `propose_event`: descripción "Propone un evento suelto o una serie semanal. NO lo crea: …"; propiedades nuevas `dias` (`{"type":"array","items":{"type":"string","enum":[…7 días sin tildes…]},"description":"Días de la semana en que se repite (solo para series semanales)"}`) y `hasta` (`str("Último día de la serie, yyyy-MM-dd (obligatorio si hay dias)")`). No son `required`.
  - En `systemPrompt`, reemplazar la oración de "solo eventos sueltos" por: "Puedes crear eventos sueltos o series semanales (uno o varios días por semana, con fecha de fin, usando dias y hasta en propose_event). Si piden una serie y no dicen hasta cuándo, pregunta antes de proponerla. Repeticiones diarias, mensuales, cada dos semanas o con excepciones no están soportadas: explícalo. Si piden tareas, explica que eso llegará en una versión futura."
- [ ] **Step 4: Correr todos los tests** → PASS.

### Task 3: Tarjeta y formulario de edición

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatScreen.kt`

**Interfaces:**
- Consumes: `EventProposal.repeat`, `Repeat`, `repeatLabel`, `parseEventProposal` (Task 1).

- [ ] **Step 1: Tarjeta.** Con `repeat`: líneas `repeatLabel(days)`, horario (o "Todo el día") y `"Del ${p.date.format(short)} al ${until.format(short)}"` con `short = DateTimeFormatter.ofPattern("EEE d/M", Locale.forLanguageTag("es"))`; luego el título como hoy. Sin `repeat`: igual que v1.
- [ ] **Step 2: Formulario.** Sumar un `Switch` "Se repite" (inicia en `p.repeat != null`). Encendido: siete `FilterChip` con etiquetas `L M M J V S D` (estado por `DayOfWeek`, inicial = días de `p.repeat`; si no había, el día de `p.date`) y `OutlinedTextField` "Hasta (aaaa-mm-dd)". Al guardar, si "Se repite", agregar al `buildJsonObject` `dias` (JsonArray con los nombres que acepta el parser) y `hasta`; el resto sigue pasando por `parseEventProposal`, que muestra el error en el formulario.
- [ ] **Step 3: Build** — `./gradlew assembleDebug` → BUILD SUCCESSFUL; `./gradlew testDebugUnitTest` → PASS.

### Task 4: Documentación, grafo y cierre

- [ ] **Step 1:** Documento de diseño (sección "Estado de implementación (v2)": fila "Eventos repetidos"; en "No objetivos" marcar como implementado) y README (Chat y hoja de ruta).
- [ ] **Step 2:** `graphify update .`.
- [ ] **Step 3:** Mostrar el diff y el mensaje propuesto (`feat: eventos repetidos semanales desde el chat`) y **esperar el OK del usuario** antes de commitear. La verificación en el teléfono queda pendiente hasta que la API tenga saldo; con saldo: pedir "Inglés lunes y miércoles de 18 a 19:30 hasta el 29/6", confirmar y ver la serie en Calendar y en Semana.
