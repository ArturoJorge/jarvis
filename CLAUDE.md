# Jarvis — reglas del proyecto

App Android personal (Kotlin + Jetpack Compose) que conecta Google Calendar, Gmail y Claude.
Diseño: `docs/superpowers/specs/2026-11-29-jarvis-android-design.md`.

## Repositorio

- Remoto: https://github.com/ArturoJorge/jarvis.git (`origin`), rama principal `main`.
- El repo debe tener siempre un `.gitignore` (Android/Gradle: `build/`, `.gradle/`, `local.properties`, `.idea/`, `*.keystore`, `*.jks`, `google-services.json`, archivos de claves) y un `README.md` al día.
- Nunca commitear claves, tokens ni credenciales de Google o de Anthropic.

## Commits y push

- **No commitear ni pushear sin aprobación explícita del usuario.** Al terminar un cambio, mostrar el diff y el mensaje de commit propuesto, y esperar su OK. Una aprobación vale para ese commit, no para los siguientes.
- **El único autor de los commits es el usuario.** No agregar `Co-Authored-By: Claude` ni ninguna otra línea de atribución a Claude en commits ni en PRs.

## Graphify

- **Obligatorio en cualquier chat de este proyecto:** antes de responder preguntas sobre el código o de empezar cualquier cambio, revisar el grafo de graphify: leer `graphify-out/GRAPH_REPORT.md` y usar la skill **graphify** (`/graphify query`, `path`, `explain`) para ubicar lo relevante, en vez de explorar archivos a mano. Si `graphify-out/` no existe (está en `.gitignore`), generarlo primero con `/graphify`.
- Actualizar el grafo (`/graphify --update`) al terminar cualquier cambio que agregue, mueva o borre archivos, o que cambie la estructura del código o los documentos.
- El estado de lo implementado está en la sección "Estado de implementación" del documento de diseño.
