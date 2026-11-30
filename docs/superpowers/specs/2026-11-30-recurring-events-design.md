# v2 — Eventos repetidos

Parte de la v2 (ver `2026-11-29-jarvis-android-design.md`, "No objetivos"). Tamaño: cambio chico.

## Para qué

Crear desde el chat las clases de la facultad y actividades parecidas: algo que se repite cada semana, uno o varios días, hasta una fecha (el fin del cuatrimestre). Ej.: "Inglés lunes y miércoles de 18 a 19:30 hasta fin de junio".

## Qué se construye

- **Repetición semanal**, en **uno o varios días de la semana**, con **fecha de fin obligatoria**. Sirve para eventos con hora y de día completo.
- Si el usuario no dice hasta cuándo, Claude le pregunta antes de proponer.
- **Tarjeta** (misma de v1, con Confirmar / Editar / Descartar; solo Confirmar crea):

```
Inglés
Todos los lunes y miércoles
18:00–19:30
Del lun 2/3 al lun 29/6
```

  "Del …" es la primera clase real (el primer día elegido desde la fecha pedida) y "al …" la fecha de fin.
- **Editar**: el formulario actual suma un interruptor "Se repite", chips de días (L M M J V S D) y "Hasta (aaaa-mm-dd)". Mismas validaciones que las propuestas de Claude, sin llamar a Claude.
- Se crea **una sola serie** en Google Calendar con una regla de repetición (`RRULE:FREQ=WEEKLY;BYDAY=…;UNTIL=…`), así el usuario la maneja como serie en Calendar (borrar un día o toda la serie).

## Validaciones

- Días: al menos uno. Fecha de fin: obligatoria, no anterior a la primera clase.
- Repetición con días pero sin fin (o al revés): error devuelto a Claude, que corrige o pregunta.
- La fecha de inicio se corre al primer día elegido (si piden "desde el domingo 1/3, lunes y miércoles", la primera clase es el lunes 2/3), para que la serie no tenga una clase suelta fuera de los días pedidos.
- La última clase del día de fin se incluye.

## Cómo (única manera sensata)

- `RRULE` en el `recurrence` del evento de la API de Calendar. Descartado: crear cada clase como evento suelto (decenas de llamadas, sin manejo de serie).
- La lectura no cambia: `listEvents` ya usa `singleEvents=true`, así que las series se ven en Mañana, Semana y los avisos.

## No objetivos

- Repetición diaria, mensual o "cada dos semanas".
- Excepciones (feriados, semanas sin clase): se borran a mano en Calendar.
- Editar o borrar series desde Jarvis.

## Anti-objetivos

- Crear una serie sin confirmación explícita del usuario.
- Series sin fecha de fin.

## Restricciones

- Sin saldo en la API no se puede probar de punta a punta en el teléfono; la lógica (validación, primera clase, regla) se cubre con tests.

## Queda para quien implementa

- Nombres de clases y de campos de la herramienta; formato exacto de la regla para eventos de día completo y con hora.
