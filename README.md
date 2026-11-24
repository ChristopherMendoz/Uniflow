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
./gradlew testDebugUnitTest    # pruebas unitarias
./gradlew lintDebug            # análisis estático
./gradlew installDebug         # instala en un dispositivo/emulador conectado (adb)
```

## Flujo de trabajo

El trabajo se organiza con issues y milestones de GitHub según [`docs/GITHUB_WORKFLOW.md`](docs/GITHUB_WORKFLOW.md).
