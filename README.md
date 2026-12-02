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

## Pantallas de la app

La barra inferior tiene cuatro pestañas: **Inicio**, **Pensum**, **Planificación** y **Más**. El resto de las pantallas se abre desde ellas. Todo funciona sin cuenta y sin internet. Para el paso a paso, ver la [guía de usuario](docs/USER_GUIDE.md).

### Pestañas principales

| Pantalla | Qué se puede hacer |
|---|---|
| **Inicio** | Ver el programa actual y su avance (asignaturas aprobadas sobre el total del plan), cambiar de programa y entrar rápido a las demás pantallas. Sin programas, ofrece crear el primero. |
| **Pensum** | Ver el plan de estudios por períodos y el estado de cada asignatura. Abrir el detalle de una asignatura. Entrar al modo de selección para registrar el mismo resultado en varias asignaturas a la vez. Si el programa no tiene pensum: elegirlo del catálogo, importarlo de un documento o crearlo a mano. |
| **Planificación** | Elegir qué asignaturas llevarás en cada período futuro (solo las que cumplen sus requisitos), fijar una carga máxima por período con aviso al superarla, y ver una estimación de cuándo terminarías la carrera. |
| **Más** | Menú con el resto de las pantallas, agrupadas en «Tu programa» y «General». |

### Desde Más → Tu programa

| Pantalla | Qué se puede hacer |
|---|---|
| **Horario** | Registrar las clases y actividades de cada período (día, hora, aula, docente y grupo). Verlas por día o por semana. Detectar bloques que se solapan. En el período en curso se marca la clase actual y la próxima. |
| **Tareas y exámenes** | Anotar entregas (con fecha, prioridad y asignatura) y exámenes (fecha, hora y lugar), con pestañas para cada tipo, totales y el próximo examen. Pedir un recordatorio (a la hora, una hora antes, un día antes o una semana antes) y marcar lo hecho. |
| **¿Qué puedo cursar?** | Ver todas las asignaturas del plan clasificadas en Disponibles, Bloqueadas, En curso y Aprobadas. En las bloqueadas se indica qué requisito falta. |
| **Períodos académicos** | Crear los períodos reales en que cursas (por ejemplo «2027 – I Semestre»), con fechas y estado (Planificado, En curso o Cerrado). Ver cuánto avanzó el período actual y el historial. |
| **Mis programas** | Ver todos tus programas con su avance, añadir otro, editarlo (modalidad y turno), archivarlo y elegir cuál es el actual. |

### Desde Más → General

| Pantalla | Qué se puede hacer |
|---|---|
| **Ajustes y respaldo** | Elegir el tema (claro, oscuro o el del sistema), configurar los recordatorios, exportar un respaldo completo (con contraseña opcional) y restaurarlo con la posibilidad de volver atrás. |
| **Acerca de** | Ver la versión instalada, el creador, el repositorio, las tecnologías y las licencias, y abrir un enlace para reportar un problema. |

### Pantallas que se abren desde otras

| Pantalla | Desde dónde | Qué se puede hacer |
|---|---|---|
| **Primeros pasos** | Primer arranque | Escribir tu nombre para crear el perfil local. No se crea ninguna cuenta. |
| **Detalle de asignatura** | Pensum, ¿Qué puedo cursar?, Planificación | Ver sus requisitos y el historial de intentos. Registrar un intento (Aprobada, Reprobada, Retirada, Exonerada o En curso), editarlo o registrar una convalidación. |
| **Registrar intento** | Detalle de asignatura | Indicar el período y el resultado. Los intentos anteriores nunca se borran. |
| **Convalidación** | Detalle de asignatura | Registrar una asignatura aprobada en otra institución, que cuenta como aprobada sin crear un intento. |
| **Elegir del catálogo** | Pensum | Buscar por país, universidad, facultad, carrera y versión del plan. Cada versión se puede **revisar** (períodos, asignaturas y requisitos, solo lectura, sin guardar nada) o **usar** tras confirmar. |
| **Editor de pensum** | Pensum de un pensum personal | Añadir períodos y asignaturas, y editar sus requisitos: aprobada, cursada, a la vez, con alternativas (OR) y grupos (AND). |
| **Importar un documento** | Pensum | Elegir un PDF, un Word (DOCX) o una imagen. La app lee el texto en el teléfono (con OCR si hace falta) y muestra lo que entendió. |
| **Revisión de la importación** | Importar un documento | Corregir nombres, códigos, períodos y requisitos, y confirmar. Nada se activa sin tu confirmación. |
| **Formularios** | Horario, Tareas y exámenes, Períodos, Mis programas | Crear o editar un bloque de horario, una tarea o examen, un período o un programa. |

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
