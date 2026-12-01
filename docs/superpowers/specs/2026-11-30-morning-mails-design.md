# v2 — Mails urgentes en el aviso de la mañana

Parte de la v2 (ver `2026-11-29-jarvis-android-design.md`, "No objetivos"). Tamaño: cambio chico.

## Para qué

Al despertarse, el usuario ve en un solo aviso la agenda del día y los mails que no pueden esperar. Hay una sola llamada a la API por día, y la app sigue sirviendo para la agenda y la alarma aunque la cuenta de la API se quede sin saldo.

## Qué se construye

**Aviso de la mañana** (misma notificación, decidido por el usuario):

```
Hoy: 3 eventos · 2 mails urgentes
09:00 Clase de Álgebra
14:00 Dentista
Urgente: Facultad · Entrega del TP mañana
Urgente: Banco · Movimiento sospechoso
```

- Cada urgente se muestra como `Urgente: <remitente> · <resumen de una línea de Claude>`. Se muestran como máximo 3 y, si hay más, se agrega "y N más".
- Sin mails urgentes: no se agrega nada (ni al título ni a la lista).
- Falla de la API (sin saldo, clave inválida, Claude saturado, rechazo, JSON inválido, sin conexión) o error de Gmail: la agenda sale igual con la línea "No pude resumir tus mails".
- Sin clave guardada: igual que con el interruptor apagado, sin línea de error.
- Si Google pide reconectar, se mantiene el aviso "Reconecta Google…" de hoy.
- Bandeja vacía en las últimas 24 h: no se llama a Claude; no se agrega nada.

**Interruptor en Ajustes**: "Mails urgentes en el aviso de la mañana", **encendido por defecto**. Apagado, el aviso no llama ni a Gmail ni a Claude.

**Resumen guardado y reutilizado**:

- El resumen que genera el aviso se guarda en el teléfono junto con la hora en que se generó y los datos de los mails (remitente, asunto, enlace) que necesita la pestaña.
- La pestaña Mails, si hay un resumen guardado **de hoy**, lo muestra con "Resumen de las HH:MM" y no llama a la API. Los mails que lleguen durante el día no entran hasta tocar **Actualizar**.
- **Actualizar** genera un resumen nuevo y lo guarda (reemplaza al del aviso).
- Si no hay resumen guardado de hoy (por ejemplo, interruptor apagado), la pestaña funciona como en v1: lo genera al abrirla y lo guarda.
- Se reemplaza la caché de 30 min en memoria de v1 por el resumen guardado.

## Cómo (única manera sensata)

- El resumen se guarda como JSON (kotlinx.serialization, como `MailSummary`) en el DataStore de Preferences que ya usa la app. No hace falta una base de datos para un único resumen. Alternativas descartadas: archivo propio (duplica el manejo de corrupción que el DataStore ya tiene) y Room (excesivo para un registro).
- `MorningWorker` reutiliza `GmailRepository.recentInbox`, `prepareBatch` y `MailSummarizer`, igual que `MailsViewModel`.
- La elección de los urgentes y el texto del aviso son funciones puras con tests, como `morningMessage`.

## No objetivos

- Resumir mails en el aviso de la noche.
- Abrir la pestaña Mails desde la notificación (sigue abriendo la app).
- Notificaciones separadas para los mails.

## Anti-objetivos

- Que una falla de Gmail o de Claude impida que llegue la agenda de la mañana.
- Llamar a la API con el interruptor apagado.
- Enviar el contenido de los mails a cualquier destino que no sea la API de Claude.

## Queda para quien implementa

- Nombres de claves y clases, y la forma exacta de guardar los `MailItem` junto al resumen.
- Cómo se comporta el tiempo de espera del worker si Claude tarda (Android puede cortar el trabajo expedito): en ese caso, mejor esfuerzo, como el resto de los avisos.
