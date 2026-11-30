# Jarvis

App Android personal que conecta Google Calendar, Gmail y Claude.

## Stack

- Kotlin + Jetpack Compose (Material 3), Navigation Compose
- WorkManager y DataStore
- Google Sign-In y APIs de Calendar y Gmail (OkHttp + kotlinx.serialization)
- Claude vía `anthropic-java`
- Gráficos con barras en Compose

Diseño: `docs/superpowers/specs/2026-11-29-jarvis-android-design.md`.

## Estado

En desarrollo.

## Notas

- **Fallbacks de Claude**: el SDK Java (3.14.0) expone `fallbacks: "default"` solo en el builder beta (`client.beta().messages()`, `fallbacksDefault()`), que usa otros tipos (`BetaMessageParam`, `BetaTool`…). El chat usa la API no beta, así que no los envía: si Claude rechaza (`stop_reason: refusal`), la app muestra "Claude no pudo responder a eso.".
