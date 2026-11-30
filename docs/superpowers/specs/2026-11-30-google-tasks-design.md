# v2 — Google Tasks: entregas de la semana

Parte de la v2 (ver `2026-11-29-jarvis-android-design.md`, "No objetivos"). Tamaño: cambio chico. Aprobado por el usuario en el chat (sección semanal en la pestaña Semana, ejecución nativa).

## Para qué

Anotar las entregas (trabajos de la facultad) con su fecha y tenerlas a la vista en la semana, marcándolas como hechas. Ver y completar funciona sin saldo en la API; crear usa el chat.

## Qué se construye

**Sección "Entregas de la semana" en la pestaña Semana**, debajo del detalle del día:

```
Entregas de la semana
⚠ Informe de Física     vie 28/11   atrasada
☐ TP de Álgebra         jue 4/12
☐ Parcial domiciliario  dom 7/12
```

- Tareas **pendientes** de la lista por defecto de Google Tasks con fecha de entrega **hasta el domingo** de esta semana, ordenadas por fecha. Las de fecha anterior a hoy salen primero y marcadas "atrasada" (así no desaparecen al cambiar la semana). Las tareas sin fecha no se muestran.
- Tocar la casilla marca la tarea como completada en Google Tasks y la saca de la lista. Si falla, vuelve a la lista con un aviso "No se pudo completar la tarea".
- Sin entregas: "No tienes entregas esta semana".
- Si falla la lectura de tareas, el gráfico de la semana se muestra igual y la sección dice "No pude cargar tus entregas".
- La pantalla Semana pasa a tener scroll vertical (el contenido ya no entra siempre).

**Crear por chat** con la misma tarjeta de confirmación (Confirmar / Editar / Descartar; solo Confirmar crea):

```
Entrega
TP de Álgebra
jueves 4 de diciembre
```

- Herramienta `propose_task` con `titulo`, `fecha` (entrega, obligatoria) y `notas` opcional. Editar abre título, fecha y notas.
- El system prompt deja de decir que las tareas llegan en una versión futura.

**Permiso de Google**: se suma el scope `https://www.googleapis.com/auth/tasks`. La primera vez, la app pide reconectar Google (todas las pantallas lo piden igual que hoy cuando vence el permiso). En Google Cloud hay que **habilitar la Google Tasks API** en el proyecto (se agrega a la guía de credenciales del README).

## Cómo

- API REST de Google Tasks con el helper `GoogleAuth.call` (OkHttp) que ya usan Calendar y Gmail; lista `@default`.
  - Leer: `GET /tasks/v1/lists/@default/tasks?showCompleted=false&dueMax=<lunes siguiente 00:00Z>&maxResults=100`.
  - Crear: `POST` con `title`, `notes`, `due` (`yyyy-MM-ddT00:00:00.000Z`; Tasks guarda solo la fecha).
  - Completar: `PATCH /tasks/{id}` con `{"status":"completed"}`.
- `ChatItem.ProposalCard` pasa a llevar `Proposal` (ya es una interfaz sellada pensada para esto): `EventProposal` o `TaskProposal`. Confirmar crea evento o tarea según el tipo.
- Alternativas descartadas: pestaña nueva (choca con las 3 pestañas del diseño de UX/UI); solo chat (sin saldo no se verían las tareas).

## No objetivos

- Varias listas de tareas, subtareas, tareas sin fecha, editar o borrar tareas desde Jarvis.
- Entregas en los avisos o en la pantalla Mañana.
- Consultar tareas desde el chat.

## Anti-objetivos

- Crear tareas sin confirmación explícita.
- Que un error de Tasks rompa la pantalla Semana.
