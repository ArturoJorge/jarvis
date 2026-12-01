# Jarvis

Asistente personal para Android que conecta **Google Calendar**, **Gmail**, **Google Tasks** y **Claude**. Escribes o dictas "el jueves a las 5 dentista", "inglés lunes y miércoles hasta fin de junio" o "pasa la reunión de mañana a las 16" y lo anota, cambia o borra en tu calendario (después de que lo confirmes), anota tus entregas, te avisa de noche a qué hora conviene despertarse, resume tus mails marcando los urgentes y muestra qué tan cargada está la semana. Los colores cambian según la hora del día.

Todo corre en el teléfono: **no hay servidor**. Es un proyecto personal y de portafolio, hecho en Kotlin + Jetpack Compose.

## Qué hace

Tres pestañas, el chat dentro de Inicio y dos avisos. Se cambia de pestaña tocando la barra o **deslizando a los lados**, e Inicio y Semana se actualizan **deslizando hacia abajo**:

| Pestaña | Qué muestra |
|---|---|
| **Inicio** | De día, **Hoy**: lo que te queda (el evento en curso marcado "ahora"). Desde las 17:00, **Mañana**: horas ocupadas, alarma sugerida (primer evento − tiempo de preparación) con "Poner alarma", que abre el reloj de Android, y los eventos. Debajo de la agenda, en una tarjeta, **la línea del día**: una línea de 6 a 24 h que sube donde tienes eventos. Abajo, **"Pregúntale a Jarvis"**: el chat con Claude se expande sobre la misma pantalla, con **el círculo de Jarvis** arriba (respira quieto, ondula mientras piensa, late con cada palabra de la respuesta, que llega en streaming, y crece con tu voz). Se puede escribir o tocar el **micrófono** y dictar: el texto se envía solo cuando terminas de hablar. Sirve para consultar el calendario ("¿estoy libre el martes a la tarde?") y crear eventos, sueltos o semanales ("inglés lunes y miércoles de 18 a 19:30 hasta fin de junio"), entregas en Google Tasks ("el jueves entrego el TP de Álgebra"), y **cambiar o borrar** eventos ("pasa la reunión a las 16", "cancela el gimnasio"; en eventos repetidos, desde hoy, sin tocar las fechas pasadas). Todo se crea **solo cuando tocas Confirmar** en la tarjeta; **Editar** abre un formulario dentro de la tarjeta. También aprende reglas de urgencia ("los mails de la facultad siempre son urgentes"). |
| **Mails** | Con el **resumen de mails especializado** activado (Ajustes, apagado por defecto): resumen de los mails de las últimas 24 h hecho por Claude. Primero los **sin leer** (los urgentes en tarjetas con el motivo), después el resumen general y abajo los **leídos** (5 y "Ver N más"); el estado de leído se consulta a Gmail al abrir la pestaña. Se reutiliza el resumen del día ("Resumen de las HH:MM"); **Actualizar** genera uno nuevo. Al tocar un mail se abre en Gmail. Con el resumen apagado (o sin clave de Claude), la misma lista con remitente y asunto, sin llamar a Claude. |
| **Semana** | Frase con el total y los días que pasan tu límite; **mapa** de cuándo estás ocupado (7 a 22 h) y **horas por día** con una línea en tu límite (Ajustes, 6 h por defecto); al tocar un día aparecen sus eventos. Debajo, **Entregas de la semana** (Google Tasks): pendientes hasta el domingo, con las atrasadas marcadas; tocar una la marca como completada. |

**Avisos** (notificaciones locales):
- **De la noche** (por defecto 20:00): primer evento de mañana y alarma sugerida.
- **De la mañana** (a la hora de inicio del día, por defecto 06:00): agenda de hoy y, con el resumen especializado activado, los mails urgentes (hasta 3); el resumen se guarda y la pestaña Mails lo reutiliza (una llamada a la API por día). Apagado: "· N mails sin leer" y hasta 3 líneas "remitente · asunto", sin Claude. Si Gmail o la API fallan, la agenda llega igual.

Si falla la autenticación, el aviso lo dice ("Reconecta Google") en vez de quedar en silencio.

**Atajo**: mantener apretado el ícono muestra **"Hablar con Jarvis"**, que abre Inicio con el chat ya escuchando (sin perder la conversación si la app estaba abierta).

**Ajustes**: límite de horas por día, tema (según la hora del día —Mañana, Mediodía, Atardecer, Noche—, uno fijo o Material You), clave de Claude, Conectar Google, tiempo de preparación, hora del aviso de la noche, inicio del día y aviso de la mañana (selectores de hora Material 3), interruptor **Resumen de mails especializado**, modelo de Claude, **uso del mes** ("Este mes: 120 mil tokens · ≈ US$ 0,40", separado en chat y mails) y reglas de urgencia guardadas (se pueden borrar).

## Capturas

> Agrega tus capturas en `docs/screenshots/` con estos nombres (aún no están incluidas).

| Inicio | Chat | Mails | Semana |
|---|---|---|---|
| ![Inicio](docs/screenshots/inicio.png) | ![Chat](docs/screenshots/chat.png) | ![Mails](docs/screenshots/mails.png) | ![Semana](docs/screenshots/semana.png) |

## Arquitectura

MVVM con repositorios, un contenedor de dependencias manual (`AppContainer`) y paquetes por función:

```
com.arturojorge.jarvis
├── calendar/   CalendarRepository (Calendar API), modelo de evento y JSON, series (RRULE) y aplicar cambios/borrados
├── mail/       GmailRepository, MailSummarizer (Claude), resumen del día guardado, secciones y pantalla Mails
├── chat/       ChatEngine (bucle de tool use), ChatTools, Proposal (evento o tarea), conversación y caja de entrada
├── claude/     ClaudeFactory (cliente del SDK), manejo de errores y uso de tokens del mes
├── google/     GoogleAuth (autorización) y GoogleHttp (OkHttp con token)
├── tasks/      TasksRepository (Google Tasks), modelo y JSON
├── voice/      Reconocedor de voz de Android, estado del dictado y el atajo "Hablar con Jarvis"
├── tomorrow/   Inicio Hoy/Mañana, cálculo de la alarma y la línea del día (puros, testeables)
├── week/       Horas por día, mapa, límite y pantalla Semana con las entregas
├── notify/     Alarmas exactas, receivers, workers y notificaciones
├── settings/   Ajustes, DataStore, clave cifrada y reglas de urgencia
└── ui/         Navegación (3 pestañas en un pager), HomeScreen, el círculo de Jarvis y theme/ (temas por hora, Instrument Sans)
```

**Por qué no hay servidor.** Cada persona usa sus propias credenciales (cliente OAuth de su proyecto de Google Cloud y su propia clave de Claude), así que no hay cuentas, costos compartidos ni nada que desplegar o mantener. El precio es que los avisos son de mejor esfuerzo (ver limitaciones).

**Stack**: Kotlin, Jetpack Compose (Material 3, `Canvas` para los gráficos, `HorizontalPager`), Navigation Compose, DataStore, WorkManager, AlarmManager, OkHttp + kotlinx.serialization para Calendar, Gmail y Tasks, y el SDK oficial `anthropic-java` para Claude. Tipografía: Instrument Sans (OFL, en `third_party/`).

## Cómo se usa Claude

- **Modelo**: `claude-haiku-5-5` con esfuerzo medio por defecto; se cambia en Ajustes. Sin *fallbacks* del lado del servidor: el SDK de Java solo los expone en la API beta, así que un rechazo (`stop_reason: refusal`) se muestra como mensaje.
- **Chat con tool use**: Claude dispone de `list_events` (lee el calendario), `propose_event` (evento suelto o serie semanal con `dias` y `hasta`), `propose_task` (entrega en Google Tasks), `propose_event_change` y `propose_event_delete` (cambiar o borrar un evento por su id) y `save_mail_preference` (guarda una regla de urgencia, con aviso "Guardé: …" y Deshacer). Las propuestas **no crean ni cambian nada**: la UI las muestra como tarjeta. Las respuestas llegan en **streaming**. La conversación vive solo en memoria.
- **Caché de prompt**: el system prompt y las herramientas son fijos (la fecha, hora y zona van al principio de cada mensaje del usuario), así que se reutilizan en caché entre vueltas y mensajes de una conversación.
- **Resumen de mails especializado**, apagado por defecto para ahorrar tokens: apagado, ningún mail pasa por Claude.
- **Un resumen de mails por día**: lo genera el aviso de la mañana (o la pestaña Mails si no hay uno de hoy) y se guarda en el teléfono; la pestaña lo reutiliza sin volver a llamar a la API hasta que tocas Actualizar.
- **Mails con structured outputs**: una sola llamada que recibe remitente, asunto, fecha y fragmento de cada mail, más tus reglas de urgencia, y devuelve un resumen general y una lista `{id, resumen, urgente, motivo}`.
- **Qué no usa Claude**: la alarma sugerida, la agenda de los avisos, la línea del día, los gráficos, las entregas y el estado de leído de los mails son cálculo determinista o llamadas a Google, sin costo.
- **Costos**: la API se factura aparte de una suscripción a claude.ai; cada llamada la paga quien use la app. Solo se llama a Claude en el chat y al generar el resumen de mails. Ajustes muestra los tokens del mes y un costo estimado con el precio del modelo elegido.
- **Voz**: el dictado lo hace el reconocedor de Android (en el teléfono cuando está disponible); no usa Claude.

## Decisiones técnicas

- **Esquema JSON escrito a mano para el resumen de mails.** La generación de esquemas por reflexión del SDK (victools) falla en Android ART (`Method.getAnnotatedReturnType`), así que el esquema se define a mano y la respuesta se parsea con kotlinx.serialization.
- **Alarmas exactas en vez de solo WorkManager.** Los retrasos de WorkManager quedaban diferidos en Samsung hasta reabrir la app. Los avisos usan `AlarmManager.setExactAndAllowWhileIdle` con `USE_EXACT_ALARM`; un `BroadcastReceiver` encola trabajo expedito, y las alarmas se reprograman al reiniciar el teléfono o cambiar la hora.
- **Clave de Claude cifrada** con Android Keystore (AES-GCM); nunca va en el repositorio ni en texto plano.
- **Gráficos con `Canvas` de Compose**, sin librería de gráficos: la línea del día, el mapa de la semana y las horas por día con el límite.
- **Temas según la hora del día** (Mañana, Mediodía, Atardecer, Noche) con 6 roles de color fijos; un test verifica el contraste WCAG AA de cada combinación.
- **Series semanales como un solo evento** con regla `RRULE`, en vez de un evento por clase.
- **Confirmación obligatoria**: la app nunca crea, cambia ni borra eventos sin que toques Confirmar.
- **Series "desde hoy"**: cambiar o borrar un evento repetido nunca toca las fechas pasadas. Si la serie ya empezó, se acorta para que termine ayer (conservando sus excepciones) y, al cambiar, se crea una serie nueva desde hoy; si eso falla, la vieja vuelve a como estaba.
- **El círculo y el ícono comparten la forma**: una función pura genera tanto el dibujo animado como el vector del ícono adaptativo, y un test los mantiene iguales.
- **Atajo con una actividad intermedia** sin interfaz: los atajos del lanzador reinician la tarea, así que el atajo pasa por ella y le llega a la app abierta sin borrar la conversación.

## Limitaciones conocidas

- **Permisos de Google vencen ~cada 7 días.** El proyecto de Google Cloud queda en modo *Testing* (así se evita la verificación de Google, que para Gmail exige una auditoría paga), y en ese modo los permisos concedidos expiran. Hay que volver a conectar Google desde Ajustes.
- **Los avisos son de mejor esfuerzo.** Samsung ("aplicaciones en suspensión profunda") y otros fabricantes pueden bloquear alarmas; la pestaña Inicio es la fuente de verdad.
- **Gmail**: los metadatos de los mails se piden de forma secuencial (hasta 50).
- **Costo de la API de Claude**: se factura aparte de claude.ai.
- Las series que crea Jarvis son solo semanales, con fecha de fin. Desde el chat no se quita una sola fecha de una serie, y solo se cambian series semanales (título, hora y duración); las que terminan por cantidad de repeticiones o duran varios días se editan en Google Calendar. La serie nueva que se crea "desde hoy" no copia lugar, recordatorios ni invitados.
- El costo que muestra Ajustes es una estimación con la tabla de precios de la app.

## Hoja de ruta

- Widget en la pantalla de inicio (diseñado en la v3, pendiente).
- Tiempo de traslado según la ubicación del evento.

## Guía de credenciales

Necesitas tus propias credenciales de Google y de Anthropic. Nada de esto va en el repositorio.

### Google (Calendar, Gmail y Tasks)

1. **Crea un proyecto** en [Google Cloud Console](https://console.cloud.google.com/).
2. **Habilita las APIs**: en *APIs y servicios > Biblioteca*, activa **Google Calendar API**, **Gmail API** y **Google Tasks API**.
3. **Pantalla de consentimiento**: en *APIs y servicios > Pantalla de consentimiento de OAuth*, elige tipo externo, déjala en estado **Testing** y agrega tu cuenta de Google como **usuario de prueba**. Los permisos que usa la app son `calendar.events`, `gmail.readonly` y `tasks`.
4. **Crea un cliente OAuth de tipo Android** (*Credenciales > Crear credenciales > ID de cliente de OAuth*):
   - Nombre del paquete: `com.arturojorge.jarvis`
   - Huella SHA-1 de tu clave de depuración. Obténla con:
     ```
     ./gradlew signingReport
     ```
     y copia el `SHA1` de la variante `debug`. Alternativa con keytool:
     ```
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
5. Instala la app (`./gradlew installDebug`) y toca **Conectar Google** en Ajustes.

### Claude (Anthropic)

1. Crea una clave de API en [console.anthropic.com](https://console.anthropic.com/) y **carga crédito** (la API se factura aparte de claude.ai).
2. Abre Jarvis, ve a **Ajustes**, pega la clave en el campo de la clave de Claude y guarda. Se almacena cifrada en el teléfono.

## Desarrollo

```
./gradlew testDebugUnitTest assembleDebug
```

Diseño funcional y estado de implementación: [`docs/superpowers/specs/2026-11-29-jarvis-android-design.md`](docs/superpowers/specs/2026-11-29-jarvis-android-design.md). Diseño de UX/UI: [`docs/superpowers/specs/2026-11-30-jarvis-ui-ux.md`](docs/superpowers/specs/2026-11-30-jarvis-ui-ux.md). Diseño de la v3: [`docs/superpowers/specs/2026-12-01-v3-design.md`](docs/superpowers/specs/2026-12-01-v3-design.md).
