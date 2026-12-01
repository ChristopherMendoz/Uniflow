# UniFlow

Aplicación Android nativa, local-first y offline-first, para gestionar la trayectoria académica universitaria de uno o varios programas.

La documentación del producto y de la arquitectura está en [`docs/`](docs/README.md). Las reglas para agentes de programación están en [`CLAUDE.md`](CLAUDE.md).

## Requisitos de desarrollo

- JDK 17 completo (con `javac`). Gradle lo selecciona automáticamente mediante `gradle/gradle-daemon-jvm.properties`, aunque el `java` del PATH sea otra versión.
- Android SDK con `platforms;android-37.2` y `build-tools;36.0.0`, más la variable `ANDROID_HOME` o un `local.properties` (no versionado) con `sdk.dir`.
- No hace falta Android Studio: basta con el SDK Command-line Tools.

```bash
sdkmanager "platforms;android-37.2" "build-tools;36.0.0"
```

Versiones y decisiones técnicas: [`docs/ARCHITECTURE.md` §2.1](docs/ARCHITECTURE.md).

## Comandos

```bash
./gradlew assembleDebug        # APK de depuración en app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # pruebas unitarias (JVM con Robolectric, sin emulador)
./gradlew lintDebug            # análisis estático
./gradlew installDebug         # instala en un dispositivo/emulador conectado (adb)
./gradlew assembleRelease      # APK release con R8; firmado solo si la llave está configurada
```

- **Emulador x86 sin traducción ARM.** El APK solo incluye librerías nativas ARM (`arm64-v8a` y `armeabi-v7a`). Para un emulador así: `./gradlew assembleDebug -Puniflow.allAbis`.
- **Catálogo de pensums.** Los pensums reales no están en el repositorio: se leen de `catalog-local/`, ignorada por git. Sin esa carpeta, la app compila con un catálogo vacío (CATALOG_AND_BACKUP §1).
- **Firma de releases.** La llave y sus contraseñas van en `~/.gradle/gradle.properties`, nunca en el repositorio. El procedimiento completo de publicación está en [`docs/GITHUB_WORKFLOW.md` §8.1](docs/GITHUB_WORKFLOW.md).

## Licencia

UniFlow se distribuye bajo la [licencia MIT](LICENSE). Las licencias de las librerías incluidas se muestran en la app, en Más → Acerca de.

## Guía de usuario

Cómo instalar, usar la app, hacer respaldos y qué pasa con tus datos: [`docs/USER_GUIDE.md`](docs/USER_GUIDE.md).

## Estructura del código

Un solo módulo Gradle (`app`) con capas separadas por paquete (`com.uniflow.app`, ARCHITECTURE §3):

| Paquete | Contenido |
|---|---|
| `feature/<área>` | Pantallas Compose y sus ViewModel, por área: `home`, `curriculum`, `records`, `eligibility`, `planning`, `schedule`, `organization`, `periods`, `programs`, `importing`, `settings`, `about`… Cada una tiene su `navigation/` con rutas tipadas. |
| `domain` | Modelos, casos de uso (`usecase/`), el motor académico (`academicengine/`) e interfaces de repositorio. No depende de Android, Compose ni Room. |
| `data` | Implementaciones: Room (`local/`), mapeadores, repositorios, respaldo, catálogo, importación (PDFium, DOCX, OCR) y recordatorios. |
| `core` | Base de datos y migraciones, DataStore, sistema de diseño (tema y componentes), navegación y notificaciones. |

Reglas que no se negocian:
- **Cada cambio del esquema Room lleva una migración explícita** y su JSON en `app/schemas/` (DATABASE_SCHEMA y la skill `migracion-y-modelo`).
- **Nada de base de datos en el hilo principal.**
- **Ningún dato personal en logs.**

## Flujo de trabajo

El trabajo se organiza con issues y milestones de GitHub según [`docs/GITHUB_WORKFLOW.md`](docs/GITHUB_WORKFLOW.md).
