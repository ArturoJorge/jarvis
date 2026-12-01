# v3 · Etapa 2 (círculo, logo y streaming) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Jarvis tiene una cara: un círculo animado arriba del chat que respira quieto, ondula mientras piensa y late con cada fragmento de la respuesta (que ahora llega en streaming), y el mismo círculo es el ícono de la app.

**Architecture:** La forma del círculo es una función pura (`orbRadius`) que usan tanto el `Canvas` del círculo como la generación del vector del ícono (un test mantiene ambos iguales). `ChatEngine` pasa a `createStreaming` + `MessageAccumulator` y avisa cada delta de texto por un callback; `ChatViewModel` expone el texto en curso y un contador de pulsos que el círculo consume.

**Tech Stack:** Kotlin, Jetpack Compose `Canvas`, `com.anthropic:anthropic-java` 3.14.0 (`createStreaming`, `com.anthropic.helpers.MessageAccumulator`), Android adaptive icons (minSdk 26), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-v3-design.md` (features 4 y 5).

## Global Constraints

- Rama `v3`. **Commits solo con OK explícito del usuario**; sin `Co-Authored-By`.
- Sin dependencias nuevas.
- Con las animaciones del sistema desactivadas (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`) el círculo no se mueve (mismo criterio que `DayLine`).
- TalkBack: "Jarvis", "Jarvis está pensando", "Jarvis está respondiendo", "Jarvis está escuchando".
- Colores del círculo en la app: `MaterialTheme.colorScheme.primary` (sigue el tema según la hora).
- Colores de marca del ícono: fondo `#12182A`, círculo `#8FA8FF` (paleta Noche).
- Se mantienen las reglas actuales del chat: respuesta final vacía no va al historial; `tool_use` sin resultado no va al historial; ante error vuelve al historial anterior conservando los ítems mostrados; el uso se registra por vuelta.
- La `DayLine` sigue en la tarjeta de Inicio con su `active` actual; solo deja de mostrarse arriba del chat expandido.

## Review Focus

1. **Error a mitad del streaming**: el texto parcial queda visible como mensaje de Jarvis y debajo la nota de error. → test en Task 2.
2. **Respuesta con varias vueltas de herramientas**: el texto en curso acumula lo de todas las vueltas y al terminar se reemplaza por los ítems finales sin duplicar texto. → test en Task 3.
3. **Enviar de nuevo mientras responde**: sigue bloqueado como hoy (`busy`). → test existente, que debe seguir pasando.
4. **Animaciones desactivadas**: el círculo queda quieto en todos los estados. → revisión en Task 4.
5. **Ícono temático (Android 13+)**: la capa monocroma existe y tiene la misma forma. → test en Task 5.

---

### Task 1: Forma del círculo (lógica pura)

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/ui/Orb.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/ui/OrbTest.kt`

**Interfaces:**
- Produces:
  - `enum class OrbState { IDLE, THINKING, ANSWERING, LISTENING }`
  - `fun orbRadius(angle: Float, time: Float, energy: Float): Float` — multiplicador del radio: `1 + energy * 0.08 * (0.6 * sin(3·angle + 1.3·time) + 0.4 * sin(5·angle − 0.9·time))`; `energy` se recorta a 0..1.
  - `fun breathScale(time: Float): Float` — `1 + 0.03 * sin(2π · time / 4)` (ciclo de 4 s).
  - `const val IDLE_ENERGY = 0.3f`, `THINKING_ENERGY = 0.6f`, `ANSWERING_ENERGY = 0.45f`, `PULSE_ENERGY = 1f`.
  - `fun orbDescription(state: OrbState): String` — textos de Global Constraints (IDLE → "Jarvis").
  - `fun orbPathData(cx: Float, cy: Float, r: Float, energy: Float, points: Int = 48): String` — `pathData` de vector Android (M … L … Z) con `orbRadius(angle, time = 0f, energy)`, coordenadas con 2 decimales y punto decimal (`Locale.US`).

- [ ] **Step 1: Tests que fallan**

```kotlin
@Test fun no_energy_is_a_circle() = (0 until 36).forEach { assertEquals(1f, orbRadius(it * 0.17f, 3f, 0f), 1e-6f) }
@Test fun deformation_is_bounded() = (0 until 360).forEach { assertTrue(abs(orbRadius(it * 0.0175f, 7.3f, 1f) - 1f) <= 0.08f + 1e-6f) }
@Test fun energy_is_clamped() = assertEquals(orbRadius(1f, 2f, 1f), orbRadius(1f, 2f, 5f), 1e-6f)
@Test fun shape_closes() = assertEquals(orbRadius(0f, 1f, 1f), orbRadius((2 * PI).toFloat(), 1f, 1f), 1e-4f)
@Test fun breath_stays_within_3_percent() = (0 until 80).forEach { assertTrue(abs(breathScale(it * 0.1f) - 1f) <= 0.03f + 1e-6f) }
@Test fun descriptions() = assertEquals("Jarvis está respondiendo", orbDescription(OrbState.ANSWERING))
@Test fun path_data_shape() {
    val d = orbPathData(54f, 54f, 24f, 0f, points = 4)
    assertEquals("M78.00,54.00 L54.00,78.00 L30.00,54.00 L54.00,30.00 Z", d)
}
```

- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*OrbTest*'` → FAIL (no compila).
- [ ] **Step 3: Implementar** `Orb.kt` (solo `kotlin.math`, sin Compose).
- [ ] **Step 4: Correr** → PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: forma del círculo de Jarvis`

### Task 2: Streaming en `ChatEngine`

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatEngine.kt`
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ChatStreamTest.kt`

**Interfaces:**
- Consumes: `buildChatParams`, `recorder`, `tokensOf` (etapa 1).
- Produces:
  - `internal fun collectRound(events: Iterable<RawMessageStreamEvent>, onText: (String) -> Unit): Message` — acumula con `MessageAccumulator.create()`, llama `onText(delta)` por cada `content_block_delta` de texto y devuelve `accumulator.message()`.
  - `open suspend fun send(history: List<MessageParam>, userText: String, onText: (String) -> Unit = {}): ChatTurn` — cada vuelta usa `client.messages().createStreaming(params)` (dentro de `use {}` en `Dispatchers.IO`) y `collectRound(Iterable { stream.stream().iterator() }, …)`: así los deltas llegan a `onText` a medida que llegan, sin juntar la lista antes (`Iterable` en la firma es para poder testear con una lista).
  - Si falla a mitad de una vuelta, el texto parcial de **esa** vuelta (lo recibido por `onText` en ella) se agrega como `ChatItem.Assistant` antes del `ErrorNote`, salvo que esté en blanco.

- [ ] **Step 1: Tests que fallan** — construir eventos con los builders del SDK (`RawMessageStartEvent`, `RawContentBlockStartEvent`, `RawContentBlockDeltaEvent` con `TextDelta`, `RawContentBlockStopEvent`, `RawMessageDeltaEvent` con `stop_reason end_turn` y `usage`, `RawMessageStopEvent`; ajustar nombres con el compilador).

```kotlin
@Test fun deltas_reach_callback_in_order_and_message_is_accumulated() {
    val seen = mutableListOf<String>()
    val m = collectRound(textEvents("Ho", "la"), seen::add)
    assertEquals(listOf("Ho", "la"), seen)
    assertEquals("Hola", m.content().single().text().get().text())
    assertEquals(StopReason.END_TURN, m.stopReason().get())
}
```

y `partial_text_survives_error`: un `ChatEngine` con `clientFactory` que devuelve un cliente cuyo stream emite "Hola" y luego lanza `IOException` → `ChatTurn.items == [Assistant("Hola"), ErrorNote(userMessageFor(e))]` y `history` igual al de entrada. Si armar ese cliente falso exige demasiado andamiaje, extraer la lógica de "parcial + error" a una función pura `internal fun itemsOnError(shown: List<ChatItem>, partial: String, e: Throwable): List<ChatItem>` y testear esa.

- [ ] **Step 2: Correr** — `./gradlew testDebugUnitTest --tests '*ChatStreamTest*'` → FAIL.
- [ ] **Step 3: Implementar** — reemplazar `create(params)` por el streaming; el resto del bucle (tool use, refusal, `withAssistant`, registro de uso con `response.usage()`, `close()` fuera del hilo principal) queda igual operando sobre el `Message` acumulado.
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS (los tests existentes del chat siguen verdes).
- [ ] **Step 5: Commit (con OK)** — `feat: respuestas del chat en streaming`

### Task 3: Texto en curso y pulsos en `ChatViewModel`

**Files:**
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatViewModel.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/chat/ChatScreen.kt` (`ChatConversation`)
- Test: `app/src/test/java/com/arturojorge/jarvis/chat/ChatViewModelTest.kt`

**Interfaces:**
- Consumes: `ChatEngine.send(history, text, onText)` (Task 2).
- Produces:
  - `val live: StateFlow<String?>` — texto recibido en el turno en curso (todas las vueltas), `null` si no hay turno o aún no llegó texto.
  - `val pulses: StateFlow<Long>` — se incrementa en 1 por cada delta; nunca se reinicia.
  - Al terminar el turno (bien o con error): `live = null` y se agregan los ítems finales del turno.

- [ ] **Step 1: Tests que fallan** — con un `ChatEngine` falso (como los existentes) cuyo `send` llama `onText("Ho")`, `onText("la")`, suspende en un `CompletableDeferred`, y luego devuelve `ChatTurn(history, listOf(Assistant("Hola")))`:
  - mientras está suspendido: `live.value == "Hola"`, `pulses.value == 2L`, `busy.value == true`;
  - al completar: `live.value == null`, `items` termina en `[User("hey"), Assistant("Hola")]` (sin "Hola" duplicado).
  - Varias vueltas: `onText("A")`, (herramienta), `onText("B")` → `live == "AB"` antes de terminar.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** VM; en `ChatConversation`, si `live != null` mostrar un último ítem `Text(live)` con el mismo estilo que `ChatItem.Assistant`, hacer scroll a él cuando crece, y quitar el `LinearProgressIndicator` (el círculo indica que está pensando).
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit (con OK)** — `feat: el chat muestra la respuesta mientras llega`

### Task 4: El círculo en el chat

**Files:**
- Create: `app/src/main/java/com/arturojorge/jarvis/ui/JarvisOrb.kt`
- Modify: `app/src/main/java/com/arturojorge/jarvis/ui/HomeScreen.kt:56-64`
- Test: `app/src/test/java/com/arturojorge/jarvis/ui/OrbTest.kt` (estado)

**Interfaces:**
- Consumes: Task 1 (`orbRadius`, `breathScale`, energías, `orbDescription`), Task 3 (`live`, `pulses`, `busy`).
- Produces:
  - `fun orbState(busy: Boolean, live: String?): OrbState` — `!busy` → IDLE; `busy && live == null` → THINKING; si no → ANSWERING. (LISTENING lo usa la etapa 3.)
  - `@Composable fun JarvisOrb(state: OrbState, pulses: Long, modifier: Modifier = Modifier, level: Float = 0f)` — `Canvas` con un `Path` de 64 puntos usando `orbRadius(angle, time, energy) * breathScale(time) * radioBase`, relleno `primary` y un halo `primary` con alfa 0.15 a 1.25× el radio. Energía animada (`Animatable`, ~400 ms) hacia la del estado; en ANSWERING cada cambio de `pulses` la sube a `PULSE_ENERGY` y decae a `ANSWERING_ENERGY` en ~300 ms; en LISTENING la energía es `level`. Tiempo con `withFrameNanos` solo mientras haya movimiento. Animaciones del sistema desactivadas → círculo fijo (energía `IDLE_ENERGY`, sin respiración). `semantics { contentDescription = orbDescription(state) }`.

- [ ] **Step 1: Test que falla** — `orbState(false, null) == IDLE`, `orbState(true, null) == THINKING`, `orbState(true, "x") == ANSWERING`, `orbState(false, "x") == IDLE`.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Implementar** `JarvisOrb` y en `HomeScreen` reemplazar la `DayLine` chica del chat expandido por `JarvisOrb(orbState(busy, live), pulses, Modifier.fillMaxWidth().height(96.dp).padding(vertical = 8.dp))` centrado; el resumen "Hoy: …" y "Cerrar" quedan debajo, igual que hoy.
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` y `./gradlew assembleDebug` → OK.
- [ ] **Step 5: Commit (con OK)** — `feat: círculo de Jarvis arriba del chat`

### Task 5: Logo

**Files:**
- Create: `app/src/main/res/drawable/ic_launcher_background.xml` (color sólido `#12182A`)
- Create: `app/src/main/res/drawable/ic_launcher_foreground.xml` (vector 108×108 dp, viewport 108: halo `#8FA8FF` alfa 0.25 con `orbPathData(54, 54, 30, IDLE_ENERGY)` y círculo `#8FA8FF` con `orbPathData(54, 54, 24, IDLE_ENERGY)`; queda dentro de la zona segura de 66 dp)
- Create: `app/src/main/res/drawable/ic_launcher_monochrome.xml` (solo el círculo de radio 24, mismo `pathData`)
- Create: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` y `ic_launcher_round.xml` (`<adaptive-icon>` con background, foreground y monochrome)
- Modify: `app/src/main/AndroidManifest.xml` (`android:icon="@mipmap/ic_launcher"`, `android:roundIcon="@mipmap/ic_launcher_round"`)
- Test: `app/src/test/java/com/arturojorge/jarvis/ui/IconTest.kt`

**Interfaces:**
- Consumes: `orbPathData`, `IDLE_ENERGY` (Task 1).

- [ ] **Step 1: Test que falla** — lee `src/main/res/drawable/ic_launcher_foreground.xml` y `ic_launcher_monochrome.xml` (ruta relativa al módulo `app`, que es el directorio de trabajo de los tests) y comprueba que contienen exactamente `orbPathData(54f, 54f, 24f, IDLE_ENERGY)`, y el foreground también `orbPathData(54f, 54f, 30f, IDLE_ENERGY)`; y que `mipmap-anydpi-v26/ic_launcher.xml` menciona `@drawable/ic_launcher_monochrome`.
- [ ] **Step 2: Correr** → FAIL.
- [ ] **Step 3: Crear los recursos** pegando el `pathData` que imprime `orbPathData` (generarlo con un test temporal o `println` y borrarlo después).
- [ ] **Step 4: Correr** — `./gradlew testDebugUnitTest` y `./gradlew assembleDebug` → OK.
- [ ] **Step 5: Commit (con OK)** — `feat: logo de Jarvis`

### Task 6: Cierre de la etapa

- [ ] Instalar en el teléfono y revisar con el usuario: ícono en el lanzador (y con íconos temáticos si los usa), círculo quieto al abrir el chat, ondulando al enviar. Con saldo: texto apareciendo de a poco y el círculo latiendo; sin saldo queda pendiente y se dice.
- [ ] `graphify update .` y, con OK, actualizar "Estado de implementación" al cerrar la v3.
