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

- Usar la skill **graphify** durante el desarrollo para entender el código: si existe `graphify-out/`, consultarlo antes de explorar archivos a mano, y actualizar el grafo después de cambios grandes de estructura.
