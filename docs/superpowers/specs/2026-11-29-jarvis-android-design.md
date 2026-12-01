# Jarvis — asistente personal Android con Claude

Fecha: 2026-11-29 · Estado: borrador para aprobación

## Intención y por qué

App Android personal que conecta Google Calendar, Gmail y Claude para:

- anotar cosas en el calendario hablando en un chat, porque al usuario a veces se le olvida anotarlas;
- preguntar "¿tengo algo el sábado?" y que responda mirando el calendario;
- resumir los mails y marcar los urgentes;
- avisar a las 20 hs qué es lo primero que hay mañana, para saber a qué hora despertarse;
- mostrar gráficos de qué tan ocupada está la semana.

Es también un **proyecto de portafolio** y una forma de **aprender Kotlin**. El código, la arquitectura y el README importan tanto como que funcione.

## Usuarios

- Un solo usuario real: el autor, en su propio teléfono Android.
- Quien quiera probarla usa **sus propias credenciales**: un cliente OAuth en su propio proyecto de Google Cloud y su propia clave de la API de Claude. No hay cuentas, servidor ni costos compartidos.

## Objetivos

1. **Chat → calendario**: frases en lenguaje natural ("el jueves a las 5 dentista", "el viernes es feriado") se convierten en un evento de Google Calendar. En v1 se crean **solo eventos sueltos, con hora o de día completo**, uno por propuesta. Si el usuario pide algo repetido, Claude le responde que eso llega en v2 y no lo crea. **Antes de crearlo se muestra una tarjeta de confirmación** (fecha, hora de inicio y fin, título) con los botones Confirmar y Editar.
2. **Chat → consultas**: preguntas sobre la agenda ("¿qué tengo el sábado?", "¿estoy libre el martes a la tarde?") se responden leyendo el calendario.
3. **Pantalla "Mañana"**: primer evento de mañana, hora de alarma sugerida, el resto de los eventos del día y un botón "Poner alarma a las HH:MM" que abre la app de reloj de Android con la hora cargada (`AlarmClock.ACTION_SET_ALARM`).
4. **Aviso diario a las 20:00** (hora configurable): una notificación local con el primer evento de mañana y la alarma sugerida. Al tocarla se abre la pantalla "Mañana".
4b. **Aviso de la mañana** (decidido por el usuario): a la **hora de inicio del día** (la misma de Ajustes, por defecto 06:00) llega una notificación local con la **agenda de hoy**: cantidad de eventos y la lista con hora y título (los de día completo como "Todo el día"). No usa Claude. Mismos casos de error que el aviso nocturno ("Reconecta Google…" / "No pude revisar tu agenda…"). Al tocarla se abre la app.
5. **Pantalla "Mails"**: resumen de los mails recientes hecho por Claude, con los urgentes marcados y una línea de por qué lo son. La urgencia la decide **el criterio de Claude más las preferencias que el usuario va enseñando** (ver abajo). *(Decisión del diseño)* Al tocar un mail se abre en la app de Gmail.
5b. **Preferencias de urgencia que aprenden con el uso**: si el usuario dice en el chat algo como "los mails de la facultad siempre son urgentes" o "los del banco no me importan", la app lo guarda como una regla en texto y la incluye en cada resumen siguiente. *(Decisión del diseño)* Se guarda al momento con un mensaje "Guardé: …" y un botón Deshacer. Todas las reglas se pueden ver y borrar en Ajustes.
6. **Pantalla "Semana"**: gráfico de horas ocupadas por día de la semana actual, calculado con los datos del calendario. **Al tocar la barra de un día, debajo del gráfico aparecen los eventos de ese día** (decidido por el usuario): primero los de día completo ("Todo el día · Título") y después los demás por hora ("09:00–10:00 Título"); si no hay, "No tienes eventos este día". Al abrir la pantalla queda elegido el día de hoy.
7. **Ajustes**: clave de Claude, conexión con Google, tiempo de preparación (por defecto 60 min), hora del aviso (por defecto 20:00), hora de inicio del día (por defecto 06:00). Las horas se eligen con el **selector de hora de Android** (estilo reloj, como el de la alarma), no escribiéndolas.
8. **README de portafolio**: qué hace, capturas o video, arquitectura, y una guía paso a paso para crear las credenciales propias de Google Cloud y Anthropic.

### Cálculo de la alarma (lo comparten la pantalla "Mañana" y el aviso)

`alarma = inicio del primer evento de mañana con hora − tiempo de preparación`

- Se ignoran los eventos de día completo.
- Si mañana no hay eventos con hora, se muestra "Mañana no tienes nada temprano" y no se sugiere alarma.
- Es un cálculo determinista en Kotlin, **sin Claude**: no tiene costo y es fácil de testear.
- **Qué es "mañana"**: el día empieza a la **hora de inicio del día**, configurable en Ajustes (por defecto **06:00**, decidido por el usuario). Si se abre la app antes de esa hora, "Mañana" muestra el día que está empezando y no el siguiente. Para la alarma solo cuentan los eventos que empiezan desde esa hora; uno a las 00:30 se considera parte de "esta noche" y no genera alarma.

## No objetivos (v1)

- iOS o multiplataforma.
- Backend o servidor de cualquier tipo.
- Varios usuarios, cuentas propias de la app o publicación en Play Store.
- Enviar, responder o borrar mails (Gmail es solo lectura).
- **Planeado para v2**: eventos repetidos (**implementado en la rama `v2`**: semanales con fecha de fin), y **Google Tasks** (**implementado en la rama `v2`**: entregas de la semana; crear tareas con fecha de entrega para trabajos y marcarlas como completadas). El diseño de v1 no debe impedirlo: la herramienta de propuesta y la tarjeta de confirmación tienen que poder recibir más tipos después.
- **Implementado en v2 (rama `v2`): mails urgentes en el aviso de la mañana** (decidido por el usuario). El aviso de la mañana genera el resumen de mails con Claude para incluir los urgentes. **Ese resumen se guarda y es el del día**: la pestaña Mails lo muestra sin volver a llamar a la API. Solo se genera uno nuevo si el usuario lo pide (botón **Actualizar**). Así hay **una sola llamada a la API por día** salvo pedido explícito. Esto implica guardar el resumen de forma persistente (no solo en memoria, porque el aviso corre con la app cerrada) junto con la fecha y hora en que se generó, y mostrar esa hora en la pestaña Mails ("Resumen de las 06:00"). **Es opcional** (decidido por el usuario): un interruptor en Ajustes permite apagarlo; apagado, el aviso de la mañana sale solo con la agenda y no llama a la API, así la app sigue sirviendo para la agenda y la alarma aunque la cuenta de la API se quede sin saldo.
- Estimar el tiempo de traslado según la ubicación del evento (posible v2).
- Entrada por voz (posible v2).
- Editar o borrar eventos existentes desde el chat (posible v2).

## Anti-objetivos (fallaría aunque "funcione")

- Crear o cambiar eventos sin confirmación explícita del usuario.
- Claves o tokens en el repositorio o guardados en texto plano en el teléfono.
- Enviar el contenido de los mails a cualquier destino que no sea la API de Claude.
- Que el aviso nocturno deje de funcionar sin avisar. Si falla la autenticación, debe llegar una notificación del tipo "Reconecta Google" en vez de silencio.
- Código de "demo" desordenado. Es portafolio, así que la estructura tiene que ser legible.

## Restricciones

- **Plataforma**: Android, Kotlin, Jetpack Compose. Sin servidor: todo corre en el teléfono.
- **Google OAuth**: el proyecto de Google Cloud queda en modo "Testing" con el usuario agregado como usuario de prueba. Así se evita la verificación de Google, que para Gmail exige una auditoría de seguridad paga. Permisos: `calendar.events` (leer y escribir eventos) y `gmail.readonly`.
  - **Riesgo conocido**: en modo Testing, Google vence los permisos concedidos a los ~7 días. Es probable que el usuario tenga que volver a autorizar más o menos cada semana. La app tiene que detectarlo y pedirlo con claridad, también desde el aviso de las 20 hs (ver anti-objetivos). El builder debe confirmar cómo se comporta esto con la API de autorización de Android.
- **Claude**: SDK oficial de Anthropic para Java (`com.anthropic`), usado desde Kotlin. La clave se guarda cifrada con Android Keystore.
- **Aviso en segundo plano**: el usuario aceptó que, si el aviso llega tarde o no llega, lo revisa entrando a la app. Basta con un mejor esfuerzo; no hace falta precisión al minuto.
- **Costo**: cada llamada a Claude la paga el propio usuario. Solo se llama a Claude en el chat y al generar el resumen de mails, nunca para calcular la alarma ni los gráficos.

## Enfoques considerados

| Enfoque | A favor | En contra | Decisión |
|---|---|---|---|
| **Kotlin + Jetpack Compose (nativo)** | Kotlin se parece a C#; es el estándar actual de Android; acceso completo a WorkManager/AlarmManager y a los intents del reloj; existe SDK oficial de Claude para Java | Solo Android | **Elegido por el usuario** |
| Flutter (Dart) | Una sola base de código para Android e iOS; buenas librerías de gráficos | Segundo plano e intents dependen de plugins de terceros; no hay SDK oficial de Claude | Descartado: iOS no es prioridad y lo diferencial (aviso y alarma) es más fiable en nativo |
| .NET MAUI (C#) | Lenguaje ya conocido | Aprende poco nuevo; ecosistema Android más chico; segundo plano incómodo | Descartado |
| App + backend propio (para los avisos) | Push fiable | Hay que desplegar y mantener un servidor | **Descartado por el usuario**: todo en el teléfono |
| Usar solo la app de Claude con conectores | No hay que programar nada | No sirve como portafolio; avisos y gráficos no garantizados | Descartado: el objetivo incluye construir la app |

## Decisiones tomadas

**Por el usuario:**
- Kotlin + Jetpack Compose, solo Android.
- Sin servidor. El aviso nocturno es de mejor esfuerzo y la pantalla "Mañana" es la fuente de verdad.
- Uso personal; los demás usan sus propias credenciales de Google y Claude.
- Aviso a las 20 hs con lo primero de mañana, y pantalla "Mañana".

**Propuestas del diseño (el usuario puede corregirlas):**
- Tarjeta de confirmación antes de crear cualquier evento. **Editar** abre un formulario en la misma tarjeta (título, fecha, inicio, fin) y no vuelve a llamar a Claude, así que no tiene costo extra.
- Si en la propuesta no se dice cuándo termina el evento, dura 1 hora.
- Hora de alarma sugerida = primer evento − tiempo de preparación configurable, con un botón que abre el reloj de Android.
- Navegación inferior con 4 pestañas: **Mañana · Chat · Mails · Semana**, y Ajustes accesible desde la barra superior.

```
┌─────────────────────┐   ┌─────────────────────┐
│  Mañana · Mié 3/12  │   │  Chat               │
│  ⏰ Alarma: 07:45   │   │ > el jueves a las 5 │
│  Primero: Clase 9:00│   │   dentista          │
│  [Poner alarma]     │   │ Jue 4/12 17:00-18:00│
│  Después:           │   │ "Dentista"          │
│  · 14:00 Reunión    │   │ [Confirmar] [Editar]│
├─────────────────────┤   ├─────────────────────┤
│ Mañana│Chat│Mails│📊│   │ Mañana│Chat│Mails│📊│
└─────────────────────┘   └─────────────────────┘
```

### Cómo usa Claude cada función

- **Chat**: llamadas al Messages API con *tool use*. Herramientas definidas por la app:
  - `list_events(desde, hasta)`: lee el calendario.
  - `save_mail_preference(regla)`: guarda una regla de urgencia (ver 5b).
  - `propose_event(titulo, todo_el_dia, inicio, fin?, descripcion?)`: si `todo_el_dia` es verdadero, solo cuenta la fecha. **No crea el evento**. Devuelve una propuesta que la UI muestra como tarjeta, y solo al tocar Confirmar la app llama a la API de Calendar.

  El system prompt incluye la fecha y hora actual y la zona horaria del teléfono, para resolver "el jueves" o "mañana". La conversación vive solo en memoria durante la sesión.
- **Mails**: una sola llamada con *structured outputs*. Recibe remitente, asunto, fecha y fragmento de los mails de la bandeja de entrada de las últimas 24 h, más las reglas de urgencia guardadas, y devuelve un resumen general más una lista de `{id, resumen corto, urgente: bool, motivo}`.
- **Modelo**: `claude-haiku-5-5` con esfuerzo medio por defecto (decidido por el usuario). En Ajustes se puede cambiar de modelo. Sin `fallbacks` del lado del servidor: el SDK de Java solo los expone en la API beta; un rechazo se muestra como mensaje.

## Reglas de desarrollo (decididas por el usuario)

Están también en `CLAUDE.md`, en la raíz del repo.

- Repositorio: https://github.com/ArturoJorge/jarvis.git
- El repo incluye desde el primer commit un `.gitignore` de Android/Gradle (que excluya claves y credenciales) y un `README.md`.
- Ningún cambio se commitea ni se pushea sin la aprobación explícita del usuario.
- El único autor de los commits es el usuario: no se agrega a Claude como coautor.
- Durante el desarrollo se usa la skill graphify para mapear y consultar el código.

## Lo que queda a criterio del builder

- Arquitectura interna (por ejemplo MVVM + repositorios + inyección de dependencias) y estructura de módulos o paquetes, siempre que quede limpia y explicada en el README.
- Mecanismo exacto del aviso: WorkManager o AlarmManager, y qué permisos pedir (`POST_NOTIFICATIONS` y, si hace falta, alarmas exactas).
- API concreta de Google para iniciar sesión y autorizar (Credential Manager / AuthorizationClient de Google Identity Services) y cliente HTTP para Calendar y Gmail.
- Librería de gráficos para Compose.
- Si se guarda en caché el último resumen de mails (por ejemplo con Room o DataStore) para no volver a pagar cada vez que se abre la pestaña, y cuándo se refresca.
- `minSdk`, nombre del paquete e ícono.
- Estrategia de tests. Como mínimo: tests unitarios del cálculo de la alarma (sin eventos, solo eventos de día completo, evento justo después de medianoche, cambio de zona horaria) y del mapeo de la propuesta de evento.
- Qué calendarios se leen si el usuario tiene varios (por defecto, el principal).

## Estado de implementación (v1 — 2026-11-30)

> **Histórico.** Esta sección describe la v1 tal como se entregó (commit `ee9ec99`, rama `v1`). La app actual (3 pestañas en lugar de 4, temas, línea del día, etc.) está en **"Estado de implementación (v2 y UX/UI)"**, más abajo.

v1 está implementada en la rama `main` (commit `ee9ec99`, igual a `v1`) y publicada en https://github.com/ArturoJorge/jarvis. 11 commits, 86 tests unitarios JVM en verde, `assembleDebug` OK. Plan seguido: `docs/superpowers/plans/2026-11-30-jarvis-android-v1.md`.

### Qué hay implementado

| Objetivo | Implementación | Verificado en el teléfono |
|---|---|---|
| 1–2. Chat → calendario y consultas | Pestaña **Chat**. Claude con tool use manual (máx. 6 vueltas) y herramientas `list_events`, `propose_event` y `save_mail_preference` (`strict`). La tarjeta de propuesta tiene **Confirmar / Editar / Descartar**; Editar abre un formulario en la tarjeta sin llamar a Claude. **Solo Confirmar crea el evento** (estado `SAVING` contra el doble toque). Eventos sueltos con hora (1 h por defecto) o de día completo; los repetidos se rechazan con explicación. El system prompt incluye la fecha con día de la semana ("Hoy es lunes 30 de noviembre de 2026, HH:mm"), ISO y zona. La conversación se mantiene al cambiar de pestaña (solo en memoria). | **No de punta a punta**: la cuenta de la API no tenía crédito. Se verificó que el pedido llega a la API (respondió "credit balance is too low"). |
| 3. Pantalla "Mañana" | Encabezado "Mañana · Mar 1/12". Primer evento, alarma sugerida = primer evento con hora − preparación, resto del día y botón **"Poner alarma a las HH:MM"** (abre el reloj con `ACTION_SET_ALARM`). Se recalcula al cambiar Ajustes y al volver a la pantalla. | Sí |
| 4. Aviso de la noche | Notificación a la hora configurada (por defecto 20:00) con el primer evento de mañana y la alarma sugerida; "Reconecta Google…" si venció el permiso. | Sí, con la app cerrada |
| 4b. Aviso de la mañana | A la hora de inicio del día (por defecto 06:00): "Hoy: N eventos" y la lista (día completo primero). Sin Claude. | Sí, con la app cerrada |
| 5. Pantalla "Mails" | Bandeja de entrada de las últimas 24 h (máx. 50 más recientes, solo lectura). Claude devuelve un resumen general y, por mail, resumen corto, urgente y motivo. Urgentes primero; los que Claude omite van en "Sin clasificar"; tocar abre Gmail. Bandeja vacía → sin llamar a Claude. Resumen reutilizado 30 min en memoria; **Actualizar** lo fuerza. | Parcial: lee Gmail y no se cierra; el resumen requiere crédito. |
| 5b. Reglas de urgencia | Desde el chat ("los mails de X son urgentes") con "Guardé: …" y **Deshacer**; si ya existía responde "Esa regla ya existía.". Se ven y borran en Ajustes y entran al prompt del resumen. | Sí (Ajustes) |
| 6. Pantalla "Semana" | Barras de lunes a domingo dibujadas con Compose (sin librería de gráficos), total "Total: 23,5 h", día más cargado resaltado. **Tocar un día** muestra sus eventos debajo ("Todo el día · …" / "09:00–10:00 …"); hoy elegido por defecto. Áreas táctiles ≥ 48 dp. | Sí |
| 7. Ajustes | Clave de Claude (cifrada, teclado de contraseña), Conectar Google, preparación (min), **Aviso de la noche** e **Inicio del día y aviso de la mañana** con selector de hora Material 3, modelo (`claude-haiku-5-5` por defecto) y reglas de urgencia. | Sí |
| 8. README | Qué hace, arquitectura, decisiones técnicas, límites, hoja de ruta y guía de credenciales (incluye `keytool` para el SHA-1). | Faltan las capturas en `docs/screenshots/` |

### Arquitectura implementada

Un módulo `app`, paquetes por funcionalidad en `com.arturojorge.jarvis`: `calendar` (modelo, JSON y repositorio REST de Calendar), `chat` (motor de tool use, herramientas, propuesta, pantalla y ViewModel), `claude` (cliente y mapeo de errores a mensajes), `google` (autorización con `AuthorizationClient` y helper HTTP compartido), `mail` (Gmail, resumen, pantalla), `notify` (alarmas, receptores, workers y notificaciones), `settings` (DataStore, clave cifrada, reglas, pantalla), `tomorrow`, `week` y `ui` (navegación). Dependencias inyectadas a mano con `AppContainer` (sin Hilt). La lógica de dominio son funciones puras con tests.

### Decisiones técnicas tomadas durante la implementación

- **Modelo**: `claude-haiku-5-5` con esfuerzo `MEDIUM` en chat y resumen (decisión del usuario), `max_tokens` 16000 porque el razonamiento adaptativo cuenta para el límite. Sin `fallbacks` del servidor (el SDK de Java solo los expone en la API beta).
- **Resumen de mails con esquema JSON escrito a mano** (structured outputs) y parseo con kotlinx.serialization: la generación del esquema por reflexión del SDK (`outputConfig(Class)`, librería victools) **cerraba la app en Android** (`NoSuchMethodError: Method.getAnnotatedReturnType`).
- **Avisos con alarmas exactas** (`AlarmManager.setExactAndAllowWhileIdle` + `USE_EXACT_ALARM`; `SCHEDULE_EXACT_ALARM` solo hasta API 32): con WorkManager los avisos no llegaban hasta reabrir la app, porque Samsung congela el proceso. Un `AlarmReceiver` (no exportado) encola el worker como trabajo expedito y reprograma el día siguiente; un `BootReceiver` (exportado, solo acciones del sistema) reprograma al reiniciar o cambiar la hora o la zona.
- **Errores**: todos los ViewModels y el motor del chat relanzan `CancellationException` y `VirtualMachineError` y convierten cualquier otro error (incluidos los `Error` de librerías) en un mensaje. Mensajes específicos para: falta de clave, clave inválida, falta de crédito, Claude saturado, rechazo, resumen incompleto, sin conexión, error HTTP de Google y fallo de autorización de Google. Las pantallas sin Claude usan "Algo salió mal. Intenta de nuevo.".
- **Seguridad**: clave cifrada con AES-GCM del Android Keystore; DataStore con manejador de corrupción; `allowBackup=false`; `PendingIntent` inmutables; sin logs de claves ni contenido.
- **Red**: Calendar y Gmail por REST con OkHttp y un helper compartido (401 → reconectar; otros códigos → `GoogleHttpException`). La conexión con Claude se abre y cierra fuera del hilo principal.

### Pendiente o conocido

- Verificar en el teléfono el chat y el resumen de mails cuando la cuenta de la API tenga crédito.
- Agregar capturas al README.
- Menores aceptados: en "Mañana" un error de configuración de Google todavía sugiere "Revisa tu conexión"; si Android cancela un aviso mientras lee los Ajustes podría salir uno con los valores por defecto; los eventos de día completo de varios días se cuentan solo en su primer día; el enlace a Gmail usa la cuenta `/u/0/`; la metadata de Gmail se pide de a un mail por vez.
- Planeado (ver "No objetivos"): tiempo de traslado. (Mails urgentes en el aviso, eventos repetidos semanales y Google Tasks ya están en v2, ver abajo.) Los pendientes actuales están en la sección de v2 y UX/UI.

## Estado de implementación (v2 y UX/UI — 2026-12-01)

> **Histórico.** Lo que sigue describe la v2 y la etapa de UX/UI. Lo implementado en la v3 (y lo que cambió de aquí) está en **"Estado de implementación (v3)"**, más abajo.

Todo está en `main`: la v2 entró con el PR #1 y la etapa de UX/UI con el merge de `v2` (PR #2). 172 tests unitarios JVM en verde, `assembleDebug` OK. Diseños: `2026-11-30-morning-mails-design.md`, `2026-11-30-recurring-events-design.md`, `2026-11-30-google-tasks-design.md` y `2026-11-30-jarvis-ui-ux.md` (este último con las decisiones de UX/UI y sus etapas). Planes en `docs/superpowers/plans/2026-11-30-*.md`.

### v2: funciones nuevas

| Feature | Implementación | Verificado en el teléfono |
|---|---|---|
| Mails urgentes en el aviso de la mañana | Interruptor "Mails urgentes en el aviso de la mañana" en Ajustes (encendido por defecto). Con interruptor y clave, el aviso pide los mails de las últimas 24 h, los resume con Claude y agrega "· N mails urgentes" al título y hasta 3 líneas "Urgente: remitente · resumen" (+ "y N más"). Si Gmail o Claude fallan o tardan más de 60 s, la agenda sale igual con "No pude resumir tus mails". Apagado o sin clave: no llama a Gmail ni a Claude. | Sí, con el interruptor apagado y encendido sin saldo. Con saldo, pendiente. |
| Resumen del día guardado | `DailySummaryStore` guarda el resumen como JSON en un DataStore propio (`mail_summary`), con fecha y estado de leído de cada mail; un JSON corrupto o con fecha inválida cuenta como "sin resumen". La pestaña Mails muestra el de hoy con "Resumen de las HH:MM" sin llamar a la API; si no hay de hoy, lo genera. **Actualizar** genera y guarda uno nuevo. | Pendiente (requiere saldo) |
| Eventos repetidos | `propose_event` acepta `dias` y `hasta`: series semanales en uno o varios días, con fecha de fin obligatoria (Claude pregunta si falta). La serie arranca en el primer día elegido y se crea como un solo evento con `RRULE` (UNTIL en UTC que cubre el último día; los de día completo llevan `timeZone`). Tarjeta "Todos los lunes y miércoles · 18:00–19:30 · Del lun 2/3 al lun 29/6"; Editar suma "Se repite", chips de días y "Hasta". | Pendiente (requiere saldo) |
| Google Tasks | **Entregas de la semana** en Semana: pendientes de la lista `@default` con fecha hasta el domingo (atrasadas primero, marcadas); tocar la fila la completa (si falla vuelve con "No se pudo completar la tarea"); si Tasks falla, el resto de la semana se ve igual. Creación por chat con `propose_task` y la misma tarjeta (`TaskProposal`). Scope `tasks` (pide reconectar Google una vez; hay que habilitar la Tasks API en Cloud). | Sí (ver y completar). Crear por chat, pendiente. |
| Arreglo del chat | Una respuesta final vacía de Claude (frecuente tras una tarjeta) ya no queda en el historial: la API rechazaba (400) el pedido siguiente. | Pendiente con saldo |

### UX/UI (detalle en `2026-11-30-jarvis-ui-ux.md`)

| Parte | Implementación | Verificado en el teléfono |
|---|---|---|
| Temas y tipografía | 4 temas según la hora (Mañana 6–12, Mediodía 12–17, Atardecer 17–21, Noche 21–6) con 6 roles mapeados a Material 3; cambio animado (~2 s) si el periodo cambia con la app abierta. Contraste WCAG AA verificado por test (se oscurecieron 3 colores). Ajustes → Tema: según la hora, fijo o Del sistema (Material You, Android 12+). **Instrument Sans** empaquetada con cifras tabulares. | Sí |
| Estructura | Barra **Inicio · Mails · Semana** (sin pestaña Chat); Ajustes en el engranaje. Inicio muestra **Hoy** (desde el inicio del día hasta las 17:00: lo que queda, el evento en curso marcado "ahora", sin alarma) o **Mañana** (desde las 17:00: horas ocupadas, alarma sugerida con "Poner alarma", eventos). Los eventos de día completo de otra fecha no se listan. **"Pregúntale a Jarvis"** fijo abajo; al enviar, la conversación se expande sobre Inicio con "Cerrar"/Atrás y "Seguir la conversación". | Parcial (el chat requiere saldo) |
| Línea del día | Línea de 6 a 24 h en tramos de 15 min con mesetas donde hay eventos (se apilan hasta 3), marca de "ahora" en Hoy, etiquetas 6 · 12 · 18 · 24 y descripción para TalkBack. En **una tarjeta debajo de la agenda** (decidido por el usuario) y chica arriba del chat expandido. Ondula **a ritmo fijo** mientras Claude responde; sin ondas con las animaciones del sistema desactivadas. | Sí (la forma) |
| Mails | **Sin leer** primero (los urgentes en tarjetas con franja de alerta y "Es urgente: …"; el resto como filas), **Resumen general**, y **Leídos** abajo (5 y "Ver N más"; un urgente leído conserva un punto de alerta). El estado de leído se consulta a Gmail al abrir la pestaña (un pedido sin Claude). | Pendiente (requiere saldo) |
| Semana | Frase ("23,5 h · el miércoles pasa tu límite"), **mapa** de 7 a 22 h con los bloques ocupados y hoy recuadrado, **horas por día** con línea punteada en el límite (Ajustes → "Límite de horas por día", 6 h) y barras que lo pasan en color de alerta; tocar un día muestra sus eventos; entregas al final. | Instalado, sin revisar en pantalla |
| Gestos | Deslizar a los lados cambia de pestaña (`HorizontalPager` sincronizado con la barra). Deslizar hacia abajo actualiza Inicio y Semana sin tapar lo que se ve. | Instalado, sin revisar en pantalla |

### Arquitectura actual

Paquetes en `com.arturojorge.jarvis`: `calendar`, `chat` (motor de tool use, herramientas, `Proposal` con `EventProposal` y `TaskProposal`, conversación y caja de entrada), `claude`, `google`, `mail` (Gmail, resumen, resumen guardado, secciones, pantalla), `notify`, `settings`, `tasks` (modelo, JSON y repositorio REST de Google Tasks), `tomorrow` (Inicio Hoy/Mañana y la línea del día), `week` (carga, mapa, límite y entregas) y `ui` (navegación con pager, `HomeScreen` y `ui/theme` con periodos, paletas y `JarvisTheme`). Sin cambios en la inyección manual con `AppContainer` ni en el principio de lógica pura con tests.

### Pendiente o conocido

- **Con saldo en la API**: verificar el chat de punta a punta (eventos sueltos y repetidos, tareas), el resumen de mails, la pestaña Mails con datos reales y los mails urgentes en el aviso.
- **Streaming real** del chat para que la línea del día siga la velocidad de las palabras (hoy ondula a ritmo fijo).
- Revisar en pantalla Semana y los gestos; agregar capturas al README.
- Conocido: si el aviso y la pestaña Mails generan el resumen al mismo tiempo se paga una llamada de más (sin corrupción). El aviso puede mostrar remitentes y resúmenes en la pantalla bloqueada según el ajuste de contenido sensible del teléfono. Si el inicio del día se configura a las 17:00 o más tarde, Inicio nunca muestra "Hoy". El cambio de Hoy a Mañana a las 17:00 se aplica al volver a la app.
- Planeado: tiempo de traslado, voz.

## Estado de implementación (v3 — 2026-12-01)

Rama `v3` (subida a GitHub como `origin/v3`, sin merge a `main` todavía). Diseño: `2026-12-01-v3-design.md`; planes por etapa en `docs/superpowers/plans/2026-12-01-v3-etapa*.md`. Implementado por etapas con subagentes, revisión por tarea y revisión final por etapa. 278 tests unitarios JVM en verde, `assembleDebug` OK. Etapas 1 a 4 hechas; la 5 (widget) queda pendiente.

| Etapa | Implementación | Verificado en el teléfono |
|---|---|---|
| 1. Ahorro | **Resumen de mails especializado** (clave nueva `mail_summary`, apagado por defecto): apagado o sin clave de Claude, ningún mail pasa por Claude; Mails muestra la lista con remitente y asunto (Sin leer / Leídos) y el aviso de la mañana "· N mails sin leer" + hasta 3 "remitente · asunto". El resumen guardado no se borra. **Uso de tokens del mes** en Ajustes (DataStore `usage`, por chat y mails, costo estimado con una tabla de precios por modelo; modelo desconocido → solo tokens). **Caché de prompt** en el chat: system prompt fijo, fecha y hora al principio del mensaje del usuario, `cache_control` en la última herramienta y en el pedido. | Ajustes y lista de mails sí. Caché y costo, pendiente con saldo. |
| 2. Círculo, logo y streaming | **Círculo de Jarvis** (`ui/Orb.kt` puro + `JarvisOrb` con `Canvas`) arriba del chat expandido en lugar de la línea del día chica: respira, ondula pensando, late con cada fragmento. **Streaming** con `createStreaming` + `MessageAccumulator`; texto en curso visible, texto parcial conservado si se corta. **Logo**: ícono adaptativo (fondo `#12182A`, círculo `#8FA8FF`, capa monocroma) generado con la misma función que el círculo (un test los mantiene iguales). | Ícono y círculo sí. Streaming, pendiente con saldo. |
| 3. Voz y atajo | Micrófono en la caja del chat con `SpeechRecognizer` (en el teléfono en API 31+), texto parcial en la caja, envío automático al terminar, tocar para cancelar; se detiene al salir de la app y no choca con una respuesta en curso. El círculo **crece y late con la voz** (volumen y palabras reconocidas). **Atajo "Hablar con Jarvis"** (shortcut estático → `TalkActivity` intermedia → `MainActivity` con `onNewIntent`, sin perder la conversación). | Sí (dictado y círculo con la voz). |
| 4. Cambiar y borrar eventos | Herramientas `propose_event_change` / `propose_event_delete` (ids en `list_events`); tarjetas "Cambiar: … → …" y "Borrar …" que solo se aplican con **Confirmar**. Series **desde hoy** (decisión del usuario): si empezó hoy o después se edita o borra entera; si empezó antes, borrar = acortar a ayer, cambiar = acortar a ayer + serie nueva desde hoy, con deshacer si falla. Se conservan EXDATE/RDATE; nunca se extiende una serie al pasado; solo series semanales (intervalo 1, sin COUNT); renombrar un evento de varios días solo cambia el título. | Pendiente con saldo (cubierto por tests con un calendario falso). |

### Pendiente o conocido

- **Etapa 5: widget** (diseñado en `2026-12-01-v3-design.md`, sin implementar).
- **Con saldo en la API**: chat de punta a punta con streaming, caché (lectura de caché en el uso), y cambiar/borrar eventos contra el calendario real (probar primero con eventos de prueba). Pasar un evento entre "con hora" y "todo el día" usa `PATCH` con campos en `null`, no probado contra la API real.
- Conocido: si al cambiar una serie se pierde la respuesta de Google al crear la serie nueva, el deshacer puede dejar fechas futuras duplicadas. La serie nueva no copia lugar, recordatorios ni invitados. El círculo no vuelve a "pensando" entre vueltas de herramientas. Si se cierra la app mientras Claude responde, esa respuesta no se cuenta en el uso.
- Planeado: tiempo de traslado.
