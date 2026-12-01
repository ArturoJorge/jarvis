# Jarvis — diseño de UI/UX

Fecha: 2026-11-30 · Estado: en implementación por etapas (ver al final)

Documento aparte del diseño funcional (`2026-11-29-jarvis-android-design.md`). Lo que se propone acá **todavía no cambia** ese spec: cuando algo se apruebe, se pasa allá.

## Idea central: la línea del día

Una línea horizontal de 6:00 a 24:00. Donde hay eventos, la línea sube y forma mesetas. Es a la vez el gráfico del día y el visualizador del chat.

- **En reposo**: muestra la forma de mañana. Se ve de un vistazo dónde está lo pesado.
- **Mientras Claude responde**: la línea ondula, con más fuerza cuanto más rápido llegan las palabras. Si hay pausas, se calma.
- **Al terminar**: vuelve despacio a la forma del día.
- **Hora actual**: una rayita vertical en el color de alerta.
- **Animaciones desactivadas en el sistema**: la línea no ondula, solo se muestra la forma del día.

Es el único elemento llamativo de la app. Todo lo demás es sobrio.

Se descartó a propósito el HUD de Iron Man (círculos cian sobre negro, arcos), porque es el cliché obvio para "Jarvis", y las barras de audio típicas de un visualizador.

**Requisito técnico**: para que la línea siga la velocidad de las palabras, el chat tiene que recibir la respuesta de Claude por streaming. Sin streaming, solo puede ondular a ritmo fijo mientras espera.

Implementación prevista: `Canvas` + `Animatable` de Compose, sin librerías.

## Temas según la hora del día

El tema sale de la hora. Los 4 temas usan los mismos 6 roles, así un color siempre significa lo mismo.

| Periodo | Horas | Carácter | Fondo | Superficie | Texto | Secundario | Ocupado (acento) | Alerta |
|---|---|---|---|---|---|---|---|---|
| **Mañana** | 6–12 | claro, frío, luz de ventana | `#EEF3F6` | `#FFFFFF` | `#1D2B36` | `#5F6E7A` | `#3A7BD5` | `#D9480F` |
| **Mediodía** | 12–17 | claro, neutro, máximo contraste | `#F4F5F0` | `#FFFFFF` | `#1A1F1C` | `#5A615C` | `#1F8A5B` | `#C8341C` |
| **Atardecer** | 17–21 | oscuro cálido, ciruela | `#2A1E2B` | `#3A2A3A` | `#F3E7EC` | `#B39BA8` | `#F0A66B` | `#FF6B6B` |
| **Noche** | 21–6 | azul marino profundo, calmado | `#12182A` | `#1C2438` | `#E3E8F4` | `#8A94AB` | `#8FA8FF` | `#FF9E7A` |

- Claro de día, oscuro desde la tarde, que es cuando más se usa la app (después del aviso de las 20:00).
- Para la mañana se evitó el crema con melocotón, el "amanecer" típico.
- **Cambio de tema**: al abrir la app se aplica el del periodo actual, sin animación. Si la app está abierta cuando cambia el periodo, los colores pasan de uno a otro en unos 2 s. No hay degradado continuo: los tonos intermedios pueden perder contraste.
- **Ajustes → Tema**: *Según la hora* (por defecto) · *Fijo* (uno de los 4) · *Del sistema* (Material You, Android 12+).
- Horas de cambio fijas. Usar el amanecer y la puesta de sol reales pediría permiso de ubicación: queda para después.

Implementación prevista: `enum` de periodos + función pura `LocalTime → periodo` con test unitario; se recalcula en `ON_RESUME` y con un temporizador hasta el próximo cambio; colores con `animateColorAsState`.

**Contraste (hecho)**: texto, secundario, acento y alerta pasan WCAG AA (≥ 4,5) sobre fondo y superficie en los 4 temas. Para lograrlo se oscurecieron el acento de Mañana (`#3A7BD5` → `#2F6ABA`), la alerta de Mañana (`#D9480F` → `#C43E0B`) y el acento de Mediodía (`#1F8A5B` → `#1B7A50`). Un test (`PeriodTest`) lo verifica.

## Tipografía

- Una sola familia: **Instrument Sans** (*decidido*: empaquetada en `res/font` como fuente variable, licencia OFL en `third_party/instrument-sans/`).
- Cifras tabulares (`tnum`) para que las horas queden alineadas en listas y gráficos.
- Sin monoespaciada para los datos.

## Organización de la app

*(Decidido por el usuario)* 3 pestañas en la barra inferior: **Mañana · Mails · Semana**, y Ajustes en el engranaje de arriba. No hay pestaña Chat: el chat vive dentro de Mañana, porque casi todo lo que se pregunta se pregunta mirando la agenda y porque en v2 se le hablará por voz desde ahí. Esto reemplaza las 4 pestañas del spec funcional cuando se pase allá.

```
┌─────────────────────────────────┐
│ Martes 1                     ⚙  │
│ Mañana tienes 4 h ocupadas      │
│                                 │
│      ▁▁█████▁▁▁▁████▁▁▁██▁▁▁    │  ← línea del día
│  6        12   |    18      24  │
│                                 │
│ Alarma sugerida  8:00  [Poner]  │
│                                 │
│ 9:00   Clase de Álgebra         │
│ 14:00  Reunión de grupo         │
│ 17:00  Dentista                 │
│                                 │
│ [ Pregúntale algo a Jarvis    ] │
├─────────────────────────────────┤
│    Mañana     Mails    Semana   │
└─────────────────────────────────┘
```

| Pantalla | Qué muestra, por orden de importancia | Qué queda fuera |
|---|---|---|
| **Mañana** (inicio) | 1. Línea del día · 2. Alarma sugerida y "Poner alarma" · 3. Eventos de mañana · 4. Caja para preguntar | Detalle del evento (se abre en Google Calendar) |
| **Chat** (dentro de Mañana; se expande para conversaciones largas) | Línea del día pequeña arriba, haciendo de visualizador · conversación · tarjetas de confirmación de eventos | — |
| **Mails** | 1. Urgentes, cada uno en su tarjeta (ver abajo) · 2. Resumen general · 3. El resto, plegado | Leer el mail entero (se abre en Gmail) |
| **Semana** | 1. Frase resumen ("27 h, el miércoles pasa tu límite") · 2. Mapa de cuándo estás ocupado · 3. Horas por día con tu límite | Semanas anteriores (v2) |
| **Ajustes** | Tema · límite de horas por día · horas de los avisos · clave de Claude y conexión con Google · reglas de urgencia | — |

**Gestos** *(decidido por el usuario)*: deslizar a los lados cambia de pestaña (las tres viven en un `HorizontalPager` sincronizado con la barra); deslizar hacia abajo actualiza Inicio y Semana sin tapar lo que se ve (indicador de Material 3). Mails no: actualizar ahí cuesta una llamada a la API y ya tiene su botón.

## Chat en la pestaña principal

*(Decidido por el usuario)* La caja para hablar con Jarvis está **en la pestaña Mañana**, siempre visible abajo, sin cambiar de pantalla.

**Por qué**: en v2 llega el comando por voz. Tener el chat en la pantalla que se abre primero hace que hablarle a Jarvis sea un solo toque.

- **Preguntas cortas** ("¿tengo algo el sábado?"): la respuesta aparece ahí mismo, debajo de los eventos, y la línea del día hace de visualizador mientras llega.
- **Conversaciones largas o propuestas de evento**: la conversación se expande hacia arriba dentro de la misma pestaña y la línea del día queda pequeña arriba. Las tarjetas de confirmación aparecen en ese hilo.
- **Preparado para la voz (v2)**: la caja deja lugar para un botón de micrófono a la derecha, de 48 dp como mínimo, junto al de enviar. En v1 no se muestra.

## Pestaña Mails: tarjetas para los importantes

*(Decidido por el usuario)* Después del análisis, **cada mail urgente se muestra en su propia tarjeta**, para distinguirlos bien entre sí.

```
┌─────────────────────────────────┐
│ ┃ Facultad · 10:42              │
│ ┃ Cambio de fecha del parcial   │
│ ┃ Es urgente: el parcial pasa   │
│ ┃ al jueves.                    │
└─────────────────────────────────┘
┌─────────────────────────────────┐
│ ┃ Banco · ayer                  │
│ ┃ ...                           │
└─────────────────────────────────┘
Resumen general
Otros 12 mails                  ▾
```

- **Contenido de cada tarjeta**: remitente y hora, asunto, resumen corto y el motivo de la urgencia en una línea ("Es urgente: …"), que vienen del análisis de Claude.
- **Aspecto**: superficie del tema con una franja en el color de alerta a la izquierda. La alerta marca la urgencia; no se usa en el fondo entero, para que el texto se siga leyendo bien.
- **Al tocarla**: abre el mail en Gmail, como dice el spec funcional.
- **Los no urgentes** no llevan tarjeta: van como filas simples en una lista plegada, así las tarjetas solo significan "importante".

## Gráficos de la semana

1. **Mapa de la semana**: 7 columnas (L a D); en vertical, de 7:00 a 22:00; los bloques ocupados rellenos. Dice *cuándo* estás ocupado, no solo cuánto.
2. **Horas por día con umbral**: barras de horas ocupadas y una línea punteada en el límite personal (por defecto 6 h, configurable). Las barras que lo pasan van en color de alerta.
3. *Más adelante*: tramo libre más largo de cada día.

Descartados: donas y porcentajes, que dicen poco de una agenda.

Implementación prevista: `Canvas`, igual que la línea del día. Sin librería de gráficos. Usa el cálculo de horas ocupadas por día que ya existe.

## Principios

- **Un solo elemento llamativo** (la línea del día). El resto, quieto y ordenado.
- **El color tiene significado**: acento = ocupado, alerta = urgente o pasado de límite. Nunca de adorno.
- **Animación solo cuando algo pasa**: Claude responde, cambia el periodo, se confirma un evento. Nada de entradas animadas en cada tarjeta.
- **Textos**: verbo primero en los botones ("Poner alarma", "Confirmar"), sin "por favor" ni signos de exclamación; los errores dicen qué pasó y qué hacer ("Reconecta Google para ver tu agenda").
- **Accesibilidad**: respetar las animaciones desactivadas del sistema, zonas táctiles de 48 dp como mínimo, descripción para TalkBack en la línea del día y en los gráficos (por ejemplo, "Mañana: 3 eventos, de 9:00 a 18:00").

## Decisiones abiertas

- *(Cerrada, decidido por el usuario)* **Inicio según la hora**: la pantalla de inicio muestra *Hoy* hasta las 17:00 y *Mañana* desde el atardecer. Se implementa con la navegación nueva (parte 2).
- *(Cerrada)* **Fuente**: Instrument Sans empaquetada.
- *(Cerrada)* **Entregas (Google Tasks)**: van al final de Semana, debajo del día elegido.

## Etapas de implementación

1. **Temas por hora y tipografía** — hecho (rama `ux`): `ui/theme` (periodos, paletas, contraste), `JarvisTheme`, Ajustes → Tema (Según la hora · Mañana · Mediodía · Atardecer · Noche · Del sistema en Android 12+).
2a. **Estructura** — hecho (rama `ux`): barra **Inicio · Mails · Semana** (sin pestaña Chat). Inicio muestra *Hoy* (desde el inicio del día hasta las 17:00: "Te quedan N eventos", eventos que no terminaron, el actual marcado "ahora", sin alarma) o *Mañana* (desde las 17:00: "Mañana tienes X h ocupadas", alarma sugerida y eventos). Caja "Pregúntale a Jarvis" fija abajo; al enviar, la conversación se expande sobre Inicio con una línea de resumen del día y "Cerrar" (o Atrás); "Seguir la conversación" la reabre. Toda conversación se expande (la respuesta en línea para preguntas cortas queda para 2b).
2b. **Línea del día** — hecho (rama `ux`), *a ritmo fijo* (decidido por el usuario): de 6:00 a 24:00 en tramos de 15 min, mesetas más altas donde se superponen eventos (hasta 3), día completo aunque ya haya pasado; rayita de "ahora" en color de alerta solo en Hoy; etiquetas 6 · 12 · 18 · 24; descripción para TalkBack ("Hoy: 2 eventos, de 9:00 a 18:00"). En Inicio va en **una tarjeta debajo de la agenda** (decidido por el usuario al verla; reemplaza la posición arriba del boceto). En el chat expandido queda chica arriba. Mientras el chat espera la respuesta ondula con intensidad constante y al terminar vuelve en ~1,5 s; sin ondas si las animaciones del sistema están desactivadas. **Pendiente**: streaming real para que la onda siga la velocidad de las palabras (la línea ya recibe solo "activo/inactivo"; pasar a un nivel de actividad es un cambio chico).
3. **Mails** — hecho (rama `ux`). *(Decidido por el usuario)* Primero **Sin leer**: los urgentes en tarjeta (superficie con franja de alerta; remitente · hora o "ayer", asunto, resumen corto y "Es urgente: …") y el resto como filas. Después el **Resumen general**. Abajo **Leídos**: filas simples (un urgente ya leído conserva un punto de alerta), solo 5 y "Ver N más". Qué está leído se consulta a Gmail al abrir la pestaña (un pedido sin Claude); si falla, se usa el estado guardado con el resumen. "Resumen de las HH:MM" y Actualizar en una fila arriba.
4. **Semana** — hecho (rama `ux`). Frase resumen ("23,5 h · el miércoles pasa tu límite"); **mapa** de 7:00 a 22:00 con los bloques ocupados en acento y hoy recuadrado; **horas por día** con línea punteada en el límite (Ajustes → "Límite de horas por día", 6 h por defecto, 1 a 16) y barras que lo pasan en alerta; tocar un día en el mapa o en las barras muestra sus eventos; **Entregas de la semana** al final. TalkBack por columna y por barra.

## Referencia visual

Hay un mockup interactivo en HTML (hecho en la conversación del 2026-11-30) con los 4 temas, la línea del día animada y la pantalla Semana. No está en el repo.
