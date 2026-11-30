# Google Tasks — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (chosen: native). Steps use checkbox (`- [ ]`) syntax.

**Goal:** Entregas de la semana en la pestaña Semana (ver y completar) y creación por chat con tarjeta de confirmación.

**Architecture:** Paquete nuevo `tasks` (modelo, JSON puro y repositorio REST). `WeekViewModel` carga tareas aparte del calendario. `ChatItem.ProposalCard` lleva `Proposal` y confirma según el tipo.

**Tech Stack:** Kotlin, Compose M3, OkHttp, kotlinx.serialization, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-30-google-tasks-design.md`

## Global Constraints

- Tests `./gradlew testDebugUnitTest`; build `./gradlew assembleDebug`.
- Textos: "Entregas de la semana", "atrasada", "No tienes entregas esta semana", "No pude cargar tus entregas", "No se pudo completar la tarea", tarjeta "Entrega".
- Scope `https://www.googleapis.com/auth/tasks`; lista `@default`.
- Sin commits sin el OK del usuario; sin Co-Authored-By.

## Review Focus

1. `due` de Tasks viene como `2026-12-04T00:00:00.000Z`: la fecha es la UTC, sin convertir a la zona del teléfono (−03 la correría al día anterior). Test en Task 1.
2. Tarea sin `due` o con `status` completed en la respuesta → no se muestra. Test en Task 1.
3. Falla de Tasks (403 por API no habilitada) con calendario OK → gráfico visible y sección con error. Test en Task 2.
4. Completar falla → la tarea vuelve y aparece el aviso. Test en Task 2.
5. Confirmar una tarjeta de tarea llama a Tasks y no a Calendar (y viceversa). Test en Task 3.

---

### Task 1: Paquete `tasks`

**Files:** Create `tasks/TaskItem.kt` (modelo + JSON + filtro de semana), `tasks/TasksRepository.kt`; Modify `google/GoogleAuth.kt` (scope), `AppContainer.kt` (`tasksRepository`); Test `test/.../tasks/TasksJsonTest.kt`.

**Interfaces (Produces):**
- `data class TaskItem(val id: String, val title: String, val due: LocalDate)`
- `fun parseTasks(json: String): List<TaskItem>` — ignora sin `due`, `status == "completed"` o `deleted`; `due` = primeros 10 caracteres.
- `fun weekTasks(tasks: List<TaskItem>, today: LocalDate): List<TaskItem>` — `due <=` domingo de la semana de `today`, ordenadas por `due`.
- `fun taskRequestBody(title: String, due: LocalDate, notes: String?): String`
- `interface TasksRepository { suspend fun pending(dueBefore: LocalDate): List<TaskItem>; suspend fun create(p: TaskProposal); suspend fun complete(id: String) }` (`TaskProposal` es de Task 3; para no bloquear, Task 1 define `create(title, due, notes)` y Task 3 lo adapta).

- [ ] Tests: `parse_keeps_utc_date` (`"2026-12-04T00:00:00.000Z"` → 4/12), `parse_skips_undated_and_completed`, `week_filter_includes_overdue_and_until_sunday` (hoy jue 3/12: 28/11 y 6/12 (dom) entran, 7/12 y 8/12 no), `request_body_due_format` (`due == "2026-12-04T00:00:00.000Z"`, sin `notes` si es null). RED → implementar → GREEN.
- [ ] `GoogleTasksRepository(auth, http)`: GET/POST/PATCH según el spec (PATCH con `readBody = false`).

### Task 2: Entregas en Semana

**Files:** Modify `week/WeekViewModel.kt`, `week/WeekScreen.kt`, `ui/JarvisNav.kt`; Test `test/.../week/WeekViewModelTest.kt`.

**Interfaces:** `WeekViewModel(calendar, tasks: TasksRepository, clock)`; `WeekUiState.Ready(..., val tasks: TasksSection)` con `sealed interface TasksSection { data class Loaded(val items: List<TaskItem>); data object Failed }`; `fun complete(task: TaskItem)`; `val taskError: StateFlow<String?>`.

- [ ] Tests: `tasks_failure_keeps_week` (tasks lanza `GoogleHttpException(403)` → `Ready` con `TasksSection.Failed`), `tasks_loaded_for_week`, `complete_removes_task`, `complete_failure_restores_and_reports` (`taskError == "No se pudo completar la tarea"`). Los tests existentes se adaptan con un fake de tareas vacío. RED → GREEN.
- [ ] Pantalla: `verticalScroll`; sección con `Checkbox` por tarea (`"⚠ "` + "atrasada" si `due < hoy`), fecha `EEE d/M`, textos del spec; `taskError` debajo si no es null. Un `AuthRequiredException` de tareas se trata como `Failed` (el calendario ya pide reconectar).

### Task 3: Tareas por chat

**Files:** Modify `chat/Proposal.kt`, `chat/ChatTools.kt`, `chat/ChatEngine.kt`, `chat/ChatViewModel.kt`, `chat/ChatScreen.kt`, `ui/JarvisNav.kt`; Tests `ProposalTest`, `ChatToolsTest`, `ChatViewModelTest`.

**Interfaces:** `data class TaskProposal(val title: String, val due: LocalDate, val notes: String?) : Proposal`; `fun parseTaskProposal(input: JsonObject): Result<TaskProposal>` (errores "titulo no puede estar vacío", "fecha inválida; usa yyyy-MM-dd"); `ChatItem.ProposalCard(val proposal: Proposal, ...)`; `ChatViewModel(engine, calendar, tasks, rules)`; `edit(card, proposal: Proposal)`.

- [ ] Tests: parse válido/título vacío/fecha mala; `propose_task` devuelve tarjeta PENDING; `confirm_task_creates_task_not_event` (y el de evento existente sigue). RED → GREEN.
- [ ] Herramienta `propose_task` ("Propone una tarea (entrega) con fecha. NO la crea: …"; `titulo`, `fecha`, `notas`; requeridas `titulo`, `fecha`). Prompt: reemplazar "Si piden tareas, explica que eso llegará en una versión futura." por "Para entregas o tareas con fecha usa propose_task; el usuario las ve y completa en la pestaña Semana."
- [ ] Tarjeta: `when (p)` — evento como hoy; tarea: "Entrega", título, fecha con `dayFormat`, notas si hay. Editar de tarea: título, fecha, notas → `parseTaskProposal`. Error de confirmación de tarea: "No se pudo crear la tarea. Revisa tu conexión."

### Task 4: Cierre

- [ ] README (qué hace, hoja de ruta, guía: habilitar Google Tasks API) y documento de diseño (estado v2, No objetivos).
- [ ] `graphify update .`; revisión final de la rama; instalar en el teléfono; mostrar diff y esperar OK para commitear (`feat: entregas de Google Tasks en la semana`).
