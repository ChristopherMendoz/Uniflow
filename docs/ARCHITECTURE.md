# UniFlow — Architecture

**Versión:** 0.1  
**Arquitectura:** Android nativo, local-first, modular por responsabilidad

## 1. Decisión arquitectónica

La aplicación será una aplicación Android nativa desarrollada con Kotlin. Room sobre SQLite será la fuente de verdad persistente del dispositivo. La interfaz y los casos de uso no dependerán directamente de servicios remotos.

La arquitectura debe permitir incorporar en el futuro sincronización o proveedores externos, pero no se debe construir ni desplegar un backend para UniFlow 0.1.

## 2. Stack tecnológico propuesto

| Área | Tecnología |
|---|---|
| Lenguaje | Kotlin |
| UI | Jetpack Compose |
| Componentes | Material 3 |
| Persistencia | Room + SQLite |
| Preferencias | DataStore |
| Asincronía | Coroutines + Flow |
| Inyección | Hilt |
| Navegación | Navigation Compose |
| Trabajo diferido | WorkManager |
| Imágenes | Coil |
| OCR | ML Kit Text Recognition v2 con modelo incluido, sin permisos de red (#43, IMPORT_PIPELINE §4) |
| PDF | PdfiumAndroidKt 2.0.3 (PDFium) para texto y renderizado (#43, #46; IMPORT_PIPELINE §3) |
| DOCX | Parser propio con `java.util.zip` y `XmlPullParser`, sin dependencias (#43) |
| Pruebas | JUnit, herramientas AndroidX y pruebas Compose |
| Control de versiones | Git |

Las versiones concretas deben seleccionarse en la implementación según compatibilidad entre sí, SDK y requisitos Android vigentes. No inventar versiones ni actualizar dependencias indiscriminadamente.

### 2.1 Decisiones de la fundación técnica (2026-11-24)

Versiones verificadas como estables en Google Maven, Maven Central y services.gradle.org, y compiladas correctamente (`assembleDebug`, `testDebugUnitTest`, `lintDebug`). La fuente ejecutable es `gradle/libs.versions.toml`.

| Elemento | Valor | Motivo |
|---|---|---|
| Gradle Wrapper | 9.9.2 (checksum verificado) | AGP 9.5 exige Gradle ≥ 9.6 |
| Android Gradle Plugin | 9.5.2 | Versión estable vigente |
| Kotlin | 2.4.21 | Kotlin integrado en AGP 9: no se aplica `org.jetbrains.kotlin.android` |
| KSP | 2.3.14 | Procesamiento de anotaciones (Hilt y, más adelante, Room). No usar kapt |
| JDK | 17 | Mínimo de AGP 9.5. El daemon se selecciona mediante `gradle/gradle-daemon-jvm.properties` |
| `minSdk` | 26 (Android 8.0) | `java.time` nativo sin desugaring, iconos adaptativos y canales de notificación; cubre la gran mayoría de dispositivos activos. Resuelve la decisión pendiente 1 de PROJECT_DEFINITION §15 |
| `compileSdk` | 37.2 | Exigido por AndroidX actual (core 1.19, Compose 1.13). Solo afecta a la compilación |
| `targetSdk` | 36 | Comportamiento en ejecución elegido para la fundación; subir a 37 requiere revisar los cambios de comportamiento de la plataforma |
| Compose BOM | 2026.11.01 | Material 3 incluido en el BOM |
| Hilt | 2.60.1 | Inyección de dependencias (ver §2) |

Room 2.8.5 (con KSP y el plugin `androidx.room`) y Coroutines 1.11.0 se aplican desde la issue #5; el esquema implementado se documenta en `DATABASE_SCHEMA.md` §8. Navigation Compose 2.10.2 se aplica desde la issue #2 con rutas tipadas, que requieren el plugin `org.jetbrains.kotlin.plugin.serialization` (misma versión que Kotlin); la convención está en §7.1. DataStore Preferences 1.3.0 se aplica desde la issue #6 (ver §6.1). `kotlinx-serialization-json` 1.13.0 se aplica desde la issue #21 para leer y validar el catálogo offline (CATALOG_AND_BACKUP §1.1).

**Pruebas de persistencia:** se ejecutan en la JVM local con Robolectric 4.18.1, sin dispositivo ni emulador, para que también corran en CI. Robolectric simula la API 34 (`app/src/test/resources/robolectric.properties`) porque los SDK 35+ exigen Java 21 para ejecutar las pruebas y el proyecto usa JDK 17. `MigrationTestHelper` lee los esquemas desde los assets de la instrumentación, y con Robolectric esos son los de la variante `debug`; por eso `app/schemas/` se añade solo a los assets de `debug`, que son JSON de estructura sin datos personales y no se incluyen en `release`.

Estructura implementada: un único módulo Gradle `app` (namespace y `applicationId` `com.uniflow.app`, revisable antes de una publicación), con paquetes por responsabilidad que siguen §5 (`core/designsystem/theme`, `feature/<nombre>`). Los paquetes `domain` y `data` se crean con el primer caso de uso real. Se separarán módulos Gradle solo cuando exista una razón concreta.

El manifiesto no declara `INTERNET` ni permisos de almacenamiento. El backup automático de Android está desactivado (`allowBackup="false"`, `data_extraction_rules.xml` para Android 12+ y `backup_rules.xml` para versiones anteriores) porque el respaldo se hará con el flujo propio de `CATALOG_AND_BACKUP.md`.

## 3. Capas y responsabilidades

### Presentation
- Pantallas Compose.
- Componentes reutilizables.
- ViewModels.
- Estado observable mediante StateFlow.
- Eventos de usuario y navegación.
- No contiene SQL ni reglas académicas complejas.

### Domain
- Modelos de dominio independientes de Room y Compose.
- Interfaces de repositorio.
- Casos de uso.
- Motor académico y validadores.
- Reglas de negocio puras y testeables.

### Data
- Implementaciones de repositorios.
- Entidades Room, DAO y mappers.
- Fuentes de datos locales.
- Seed del catálogo.
- Adaptadores para importación y archivos.
- Futuras fuentes remotas aisladas y desactivadas en el MVP.

### Core
- Diseño visual compartido.
- Base de datos.
- Preferencias.
- Navegación compartida.
- Gestión de archivos.
- Seguridad y utilidades.
- Infraestructura de pruebas.

### Import Engine
- Lectura de formatos.
- OCR.
- Extracción de texto/tablas.
- Interpretación.
- Validación.
- Modelo de resultado común.
- Proveedores de IA opcionales.

## 4. Flujo de dependencias

La dirección debe ser hacia el dominio:

`Presentation → Domain ← Data`

- Presentation invoca casos de uso.
- Domain define contratos.
- Data implementa contratos.
- Domain no importa Android UI, Room ni SDK de proveedores.
- Los detalles de OCR y parsing no deben filtrarse a pantallas.
- Los ViewModels no deben ejecutar consultas SQL directamente.

## 5. Estructura inicial sugerida

No es obligatorio convertir cada carpeta en un módulo Gradle independiente desde el primer día. Comenzar con una estructura sencilla y separar módulos cuando exista una razón concreta.

```text
UniFlow/
├── app/
│   └── src/main/
├── core/
│   ├── common/
│   ├── designsystem/
│   ├── database/
│   ├── datastore/
│   ├── navigation/
│   ├── filemanager/
│   └── testing/
├── domain/
│   ├── model/
│   ├── repository/
│   ├── usecase/
│   └── academicengine/     # EligibilityEngine: requisitos AND/OR (#29)
├── data/
│   ├── local/
│   ├── repository/
│   ├── backup/             # respaldo ZIP y restauración segura (#51–#53)
│   ├── reminder/           # recordatorios con WorkManager y notificaciones locales (#41)
│   └── mapper/
├── feature/
│   ├── onboarding/
│   ├── home/               # inicio y panel del programa actual (#42)
│   ├── more/               # pestaña «Más» de la barra inferior (#4)
│   ├── programs/
│   ├── catalog/
│   ├── curriculum/
│   ├── periods/            # períodos académicos reales (#24)
│   ├── records/            # intentos y estados académicos (#26)
│   ├── eligibility/        # «¿Qué puedo cursar?» con el motor de requisitos (#32)
│   ├── import/
│   ├── planning/           # planificación en períodos futuros (#33) y estimación de graduación (#36)
│   ├── schedule/           # horario por período: vistas semanal y diaria y bloques (#37, #38)
│   ├── organization/       # tareas, entregas y exámenes (#39, #40)
│   └── settings/           # Ajustes: respaldo y restauración (#52, #53)
└── importengine/
    ├── documentreader/
    ├── ocr/
    ├── extraction/
    ├── interpretation/
    ├── validation/
    └── aiprov​​ider/
```

Los nombres pueden adaptarse a convenciones Kotlin, pero las responsabilidades deben mantenerse.

## 6. Persistencia local

- Room es la fuente de verdad.
- DataStore almacena preferencias simples, no relaciones académicas.
- Archivos privados solo para temporales o adjuntos que el usuario decida conservar, y para el estado del respaldo (`files/backup/`, `files/restore/`, `CATALOG_AND_BACKUP.md` §6).
- Una restauración confirmada se aplica en `UniFlowApplication.onCreate`, **antes** de `super.onCreate()`: así ningún componente de Hilt abre Room mientras se sustituye el archivo.
- Utilizar UUID como identificadores estables.
- Consultas y escrituras en dispatcher apropiado.
- Transacciones para operaciones que afectan múltiples tablas. Dentro de un DAO se usa `@Transaction`; para operaciones de dominio que abarcan varios repositorios, `TransactionRunner` (`domain/common`, implementado con `RoomDatabase.withTransaction`). Las llamadas a los repositorios dentro del bloque participan en la misma transacción aunque cambien de dispatcher.
- Índices para claves foráneas y campos consultados frecuentemente.
- Migraciones explícitas y probadas.
- Prohibido `fallbackToDestructiveMigration()` en datos reales.
- No copiar una base SQLite activa sin coordinar WAL/checkpoint y consistencia.

### 6.1 Preferencias (DataStore)

Implementado en la issue #6:

- **Contrato e implementación:** `domain/repository/UserPreferencesRepository` expone `Flow<UserPreferences>`; la implementación es `data/repository/DataStoreUserPreferencesRepository`.
- **Fábrica:** `core/datastore/DataStoreModule` crea una única instancia por proceso, en el archivo privado `uniflow_preferences.preferences_pb`.
- **Claves actuales:**

  | Clave | Tipo | Valor por defecto |
  |---|---|---|
  | `onboarding_completed` | Boolean | `false` |
  | `active_program_id` | String | sin valor (`null`) |
  | `reminders_enabled` | Boolean | `true` (#41; ajuste del dispositivo, no viaja en el respaldo) |

  Son claves persistidas: no deben renombrarse sin migrar el valor.
- **`active_program_id` es solo una referencia guardada.** Puede apuntar a un programa archivado o eliminado; nunca se usa directamente, sino a través de `ObserveActiveProgramUseCase` (§7.2). DataStore nunca es fuente de verdad de datos académicos.
- **Errores:**
  - Si una lectura falla con `IOException`, se emiten los valores por defecto. Otros errores se propagan.
  - Un fallo de escritura se propaga al llamador y el cambio no se aplica.
  - Un archivo corrupto se sustituye por uno vacío (`ReplaceFileCorruptionHandler`). Es aceptable porque solo contiene preferencias simples; la alternativa es que la app no pueda arrancar.
- **Nuevas preferencias:** solo valores simples sin relaciones (tema, opciones de visualización…). Cualquier dato que deba consultarse o relacionarse va en Room.
- **Copias:** el archivo queda excluido del backup automático de Android, igual que la base (§2.1).

### 6.2 Recordatorios locales (#41)

- **Mecanismo:** WorkManager (decisión del usuario). No pide el permiso de alarmas exactas y conserva los trabajos tras reiniciar el dispositivo. Android puede retrasarlos unos minutos en modo de ahorro, y la app no promete precisión exacta (PROJECT_DEFINITION §7.9).
- **Capas:**
  - el dominio define el puerto `domain/common/ReminderScheduler` y la lógica: `ReminderRule` calcula el momento del aviso y `ReminderSync` decide qué programar o cancelar;
  - `data/reminder` lo implementa con `WorkManagerReminderScheduler`, que crea un trabajo único por tarea o examen (`ExistingWorkPolicy.REPLACE`, etiqueta `uniflow-reminder`);
  - `ReminderWorker` obtiene sus dependencias con un `EntryPoint` de Hilt, sin fábrica propia, y comprueba con la base que el aviso siga correspondiendo;
  - `ReminderNotifier` muestra la notificación en el canal «Recordatorios».
- **Sincronización:**
  - guardar, completar, reabrir o borrar actualiza el aviso del elemento;
  - al arrancar, `ReminderSync.syncAll()` rehace todos los avisos, lo que cubre una base restaurada y un cambio de zona horaria;
  - un fallo al programar no impide guardar.
- **Permiso `POST_NOTIFICATIONS`** (Android 13+): se pide al elegir un recordatorio o al activar el ajuste. Si se niega, la app sigue funcionando, avisa en el formulario y en Ajustes, y ofrece abrir los ajustes de notificaciones.

## 7. Estado y UI

- Unidirectional Data Flow.
- Cada pantalla tiene un estado de UI explícito.
- Eventos de UI se procesan en ViewModel.
- Estados típicos: Loading, Content, Empty, Error, con modelos específicos cuando sea útil.
- Evitar lógica de negocio dentro de composables.
- No crear ViewModels globales para datos que pertenecen a un programa concreto.
- El contexto de programa activo debe ser explícito y validado.

### 7.2 Programa activo

Implementado en la issue #11. En la interfaz se llama "programa actual", para no confundirlo con la pestaña "Activos" (programas no archivados).

- **Fuente única:** `ObserveActiveProgramUseCase` emite `ActiveProgramState`, ya validado contra Room. Las pantallas no leen `active_program_id` directamente.
  - `Selected(program)`: el programa existe, pertenece al perfil y no está archivado.
  - `NeedsSelection(reason)`: hay programas activos, pero ninguno elegido válido. El motivo es `NONE_SELECTED`, `ARCHIVED` o `MISSING`.
  - `NoActivePrograms`: no hay ningún programa que elegir.
- **Sin elección automática:**
  - Si el programa elegido se archiva o desaparece, el inicio explica el motivo y pide elegir otro.
  - La preferencia nunca se cambia sola. Si el programa se restaura, vuelve a ser el actual.
- **Elegir:** `SelectActiveProgramUseCase` solo acepta programas existentes, del perfil y no archivados. Se elige desde el inicio ("Cambiar programa"), en la pantalla "Elegir programa".
- **Primer programa:** `CreateStudentProgramUseCase` marca el nuevo programa como actual solo si no hay ninguna elección guardada. Un fallo al guardar esa preferencia no anula la creación (un reintento duplicaría el programa); el inicio pedirá elegirlo.
- **Datos por programa:**
  - Las pantallas que dependan del programa actual deben observar `ActiveProgramState` y consultar sus datos con el ID del programa seleccionado.
  - No se crean ViewModels globales con datos de un programa. Al cambiar de programa, el flujo emite el nuevo y las consultas dependientes se reinician (`flatMapLatest`).
  - **Primer caso implementado (issue #18):** `ObserveCurriculumPlanUseCase` (plan curricular). Encadena programa actual → pensum activo (`student_curriculum`) → períodos, asignaturas y requisitos. `GetCurriculumSubjectDetailUseCase` solo devuelve asignaturas del pensum activo del programa actual. Una prueba con la vista abierta comprueba que, al cambiar de programa, el plan cambia sin mezclar datos.

### 7.1 Navegación

Implementada con Navigation Compose y rutas tipadas (issue #2).

- **Grafo raíz:** `core/navigation/UniFlowNavHost.kt`. Compone los registros de cada feature y conecta las transiciones entre ellas; no conoce ViewModels.
- **Arranque condicionado (issue #8):**
  - `UniFlowApp` muestra `LoadingState` mientras `UniFlowAppViewModel` decide el destino inicial **una sola vez**: `HomeRoute` si existe el perfil local en Room, `OnboardingRoute` si no.
  - Si la base no puede leerse, muestra `ErrorState` con reintento. No asume que no hay perfil, para no crear un segundo.
  - La preferencia `onboarding_completed` se guarda, pero no decide el arranque, porque Room es la fuente de verdad.
  - Al terminar el onboarding se navega al inicio y `OnboardingRoute` sale de la pila (`popUpTo` inclusivo).
- **Destinos por feature:** cada feature declara en `feature/<nombre>/navigation/<Nombre>Navigation.kt`:
  - la ruta como `@Serializable data object <Nombre>Route` (sin argumentos) o `@Serializable data class <Nombre>Route(val id: String)` (con argumentos, que serán IDs estables y nunca objetos completos ni datos personales);
  - `fun NavGraphBuilder.<nombre>Screen(...)`, que registra el destino con `composable<<Nombre>Route>` y recibe como lambdas las acciones de navegación hacia otras features;
  - `fun NavController.navigateTo<Nombre>(...)`, para que otras partes naveguen sin conocer la ruta interna.
- **Desacoplamiento:** una feature no importa la navegación de otra; las transiciones entre features se conectan en `UniFlowNavHost` mediante esas lambdas. Los argumentos se leen en el ViewModel con `SavedStateHandle.toRoute<...>()`.
- **Atrás y estado:** el botón atrás del sistema lo gestiona `NavHost`; la pila y el estado guardado de cada destino (`rememberSaveable`, `SavedStateHandle`) sobreviven a rotaciones y a la recreación de la actividad. Los destinos con cambios sin guardar deben interceptar atrás y confirmar antes de descartarlos (DESIGN_SYSTEM §10).
- **Navegación inferior:** no se añade hasta que existan destinos reales de nivel superior (DESIGN_SYSTEM §7).
- **ViewModels en destinos:** se obtienen con `hiltViewModel()` (`androidx.hilt:hilt-lifecycle-viewmodel-compose`), con ámbito en la entrada de la pila de navegación.
- **Pruebas:**
  - `UniFlowNavHostTest` verifica la convención (argumentos tipados, gesto atrás, restauración de estado) con destinos de prueba.
  - `OnboardingFlowTest` (`@HiltAndroidTest` con Robolectric y `HiltTestApplication`) recorre la app real con su grafo de Hilt, Room y DataStore.
  - Las pantallas nuevas deben separar un composable con estado (que obtiene su ViewModel) de uno sin estado (`<Nombre>Content`) que se prueba sin Hilt.

## 8. Catálogo y datos personales

Separar:
- Datos de referencia del catálogo.
- Copia/selección del pensum utilizada por un estudiante.
- Datos personales y progreso.
- Datos importados aún no confirmados.

Un cambio en el catálogo no debe alterar automáticamente el historial del estudiante. La actualización de una versión debe ofrecer una operación explícita de revisión/adopción.

## 9. Importación

El import engine produce un resultado estructurado común. No debe guardar directamente en las tablas definitivas. El usuario revisa el resultado y confirma; la confirmación se ejecuta mediante un caso de uso transaccional.

## 10. Red y servicios externos

- No se requiere red para la experiencia principal.
- El catálogo puede actualizarse opcionalmente desde archivos públicos versionados.
- IA remota solo con consentimiento y envío mínimo de datos.
- No incluir claves privadas de API en el APK.
- Un proveedor remoto debe estar detrás de una interfaz y poder desactivarse.
- No añadir Firebase, Supabase, VPS ni backend como requisito.

## 11. Seguridad y privacidad

- Almacenamiento interno privado de Android.
- SAF para selección de archivos y exportación.
- Solicitar permisos mínimos.
- No registrar contenido sensible de documentos en logs.
- Validar archivos y tamaños antes de procesarlos.
- Considerar cifrado opcional de backups portables.
- Explicar claramente qué datos salen del dispositivo cuando se habilite un servicio externo.

### 11.1 Revisión de privacidad (#60, 2026-11-30)

Revisión del APK `release` y del `debug` publicado, del código y del repositorio antes de hacerlo público.

**Permisos del manifiesto fusionado (release):**

| Permiso | Origen | Decisión |
|---|---|---|
| `POST_NOTIFICATIONS` | UniFlow (#41) | Se mantiene: recordatorios locales. Se pide al activar uno; negarlo no rompe la app. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` | WorkManager | Se mantienen: ejecutan y reprograman los recordatorios tras reiniciar el teléfono. |
| `FOREGROUND_SERVICE` | WorkManager | **Se quita** (`tools:node="remove"`): UniFlow no usa trabajos en primer plano. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | ML Kit | Ya se quitaban: el OCR es local y la app no tiene red. |
| `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX Core | Se mantiene: permiso de firma propio de la app, no da acceso a nada. |

No se piden permisos de almacenamiento, cámara, ubicación, contactos ni red. Los archivos se abren y guardan con SAF.

**Componentes exportados (release):**
- `MainActivity`, el lanzador.
- El `SystemJobService` de WorkManager, protegido por `BIND_JOB_SERVICE`.
- Dos receptores de diagnóstico de AndroidX, protegidos por `DUMP`, que solo el sistema o adb pueden usar.

**Servicios externos y SDK:**
- No hay Firebase, analítica, publicidad, informes de fallos ni clientes HTTP.
- ML Kit incluye su módulo de métricas (`datatransport`), pero sin el permiso `INTERNET` no puede enviar nada.
- No hay código de red: no se usan `URL`, sockets ni `WebView`. Los enlaces de «Acerca de» (GitHub y textos de licencias) se abren en el navegador del sistema, y solo cuando la persona los toca.

**Logs:** solo hay cuatro `Log.w` en `UniFlowApplication`: restauración, catálogo y recordatorios. Registran el tipo de error o un contador, nunca contenido académico, documental ni nombres. No hay `println` ni `printStackTrace`.

**Almacenamiento y salidas de datos:**
- La base y las preferencias están en el almacenamiento interno privado.
- El backup automático de Android y la transferencia entre dispositivos están desactivados (`allowBackup="false"` y reglas de exclusión).
- Los temporales del respaldo (`cacheDir/backup-*`) se borran siempre en `finally`.
- No se comparte contenido por intents ni por el portapapeles.
- La única salida de datos es el respaldo que el usuario exporta, opcionalmente cifrado (#54).

**Notificaciones:**
- Son privadas: en la pantalla bloqueada se ve «Tienes un recordatorio de UniFlow», sin el título de la tarea o del examen.
- Si el usuario permite ver todo el contenido en la pantalla bloqueada, Android muestra la notificación completa.

**Repositorio:**
- Los pensums reales viven en `catalog-local/`, fuera de git.
- Los IDs de ejemplo de la documentación y del código se cambiaron por ejemplos neutros (`xx-univ-prog-2020`).
- Del texto de un issue se quitó el nombre de una carrera.

**Publicación (#62):**
- Las releases alfa se publicaron como APK `debug`, que incluye actividades de herramientas exportadas.
- Desde #62 se publican solo APK `release`, firmados y reducidos con R8 (GITHUB_WORKFLOW §8.1). La llave de firma no está en el repositorio.

## 12. Calidad y pruebas

- Pruebas unitarias para motor académico.
- Pruebas de DAO y relaciones Room.
- Pruebas de migración entre versiones.
- Pruebas de casos de uso.
- Pruebas de UI para flujos críticos.
- Pruebas manuales offline.
- Compilar y ejecutar en dispositivo/emulador cuando se autorice en la tarea concreta.
- No afirmar que una prueba fue ejecutada si no se ejecutó.

### 12.2 Regresión de datos y funcionamiento offline (#58, 2026-12-01)

**Suite automática** (corre en la JVM con Robolectric: `./gradlew testDebugUnitTest`):
- `DatabaseMigrationTest`: una prueba por cada `Migration(N, N + 1)` con datos representativos y, además, `cadaVersionAnterior_migraHastaLaActualConservandoElPerfil`, que parte de **cada** versión publicada (1 a la anterior a la actual) y aplica la cadena completa con la validación de esquema de Room. Si se añade una versión sin su migración, falla `migracionesSonConsecutivasHastaLaVersionActual`.
- `LocalBackupRepositoryTest`: restauración con vuelta atrás, archivos dañados, ajenos o cifrados, y `respaldosDeCadaVersionAnterior_seRestauranYSeMigran`, que empaqueta un respaldo de cada versión anterior y lo restaura.
- `OfflinePermissionsTest`: la app no declara `INTERNET`, `ACCESS_NETWORK_STATE` ni `ACCESS_WIFI_STATE`. Sin permiso de red, ninguna función puede depender de la conexión.

**Checklist manual offline** (antes de cada release; teléfono en modo avión y con Wi-Fi apagado):
1. Abrir la app en frío: carga el inicio sin avisos de conexión.
2. Elegir un pensum del catálogo incluido (o abrir el que ya está) y revisar el plan.
3. Registrar un intento de una asignatura y ver cambiar el avance.
4. Abrir «¿Qué puedo cursar?» y Planificación.
5. Crear un período, un bloque de horario, una tarea y un examen con recordatorio.
6. Importar un documento (PDF, DOCX o imagen) y llegar a la pantalla de revisión; cancelar.
7. Exportar un respaldo (con y sin contraseña) y restaurarlo.
8. Cambiar el tema y abrir Acerca de (los enlaces externos solo abren el navegador cuando hay conexión).

### 12.1 Rendimiento y memoria (#59, 2026-11-30)

Mediciones en un teléfono de gama media-baja (3,5 GB de RAM, Android 16, arm64), con un programa de 56 asignaturas, historial y el catálogo instalado.

**Método:**
- Arranque en frío: `adb shell am force-stop` y luego `adb shell am start -W`, cinco veces; se toma `TotalTime`.
- Memoria: `dumpsys meminfo` en la pantalla de inicio.
- Se mide reproducible por línea de comandos, sin herramientas nuevas.

| Variante | Arranque en frío (ms) | Mediana | PSS total |
|---|---|---|---|
| `debug` (como las alfa publicadas) | 3378 · 3039 · 2704 · 2528 · 3615 | ~3040 | 123 MB |
| `release` (sin R8) | 2249 · 2174 · 2258 · 1819 · 1868 | ~2170 | 84 MB |
| `release` con perfiles compilados (`cmd package compile -m speed-profile`) | 1809 · 1210 · 1149 · 1107 · 908 | ~1150 | — |

**Tamaño del APK:**
- Antes: 83,5 MB (`debug`).
- Ahora: **49,5 MB** (`debug`) y 43,3 MB (`release`).
- Las librerías nativas (OCR de ML Kit y PDFium) se incluyen solo para `arm64-v8a` y `armeabi-v7a`. Las de x86 y x86_64 ocupaban ~33 MB y solo sirven en emuladores de PC. Para uno de ellos: `./gradlew assembleDebug -Puniflow.allAbis`.

**Revisado:**
- **Nada de base de datos en el hilo principal.** Room no tiene `allowMainThreadQueries`, así que un acceso así fallaría de inmediato. El arranque solo hace en segundo plano la instalación del catálogo y la sincronización de recordatorios.
- **El catálogo no se vuelve a procesar en cada arranque.** Con la versión ya instalada, solo se lee el manifiesto (123 bytes).
- **Índices.** Todas las columnas que filtran las consultas de los DAO tienen índice o son la primera de uno compuesto, salvo `curriculum_version.version_label`, que va junto a `curriculum_id` (indexado) en una tabla pequeña. No hacen falta índices ni migraciones.

**Conclusiones y siguientes pasos (#62):**
- **Publicar `release` firmadas.** La mayor mejora es dejar de publicar el APK `debug`: arranca un 30 % más rápido y usa un tercio menos de memoria.
- **Baseline Profiles.** Las librerías (Compose, etc.) ya traen sus perfiles, y `profileinstaller`, ya incluido, hace que Android los aplique en segundo plano. Compilados, el arranque baja a ~1,15 s. Un perfil propio de la app exige un módulo de macrobenchmark; se deja para cuando la CI (#7) pueda generarlo.
- **R8 (#62).** Activado en `release` con `isMinifyEnabled` e `isShrinkResources`. El APK firmado pasa de 43,3 a **31,9 MB**. Las librerías (Room, Hilt, kotlinx.serialization, PDFium, ML Kit) traen sus reglas y no hicieron falta reglas propias.
  - Probado en el teléfono: inicio, Horario, Tareas, ¿Qué puedo cursar?, Períodos, Pensum, detalle de asignatura (ruta con argumentos), Planificación, Mis programas, Ajustes y Acerca de.
  - También se exportó un respaldo completo, que escribe y vuelve a validar su manifiesto JSON.
  - No hubo errores.
