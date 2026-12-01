# Guía principal para Claude Code

Se lee al inicio de cada sesión. Mantener esta guía como índice de reglas permanentes; el detalle funcional, técnico y de producto vive en `docs/`. Los procedimientos repetibles viven en `.claude/skills/`.

Responder siempre en español, aunque el código, nombres de APIs, documentación técnica o comandos estén en inglés.

## Proyecto

UniFlow es una aplicación Android nativa para gestionar la trayectoria académica universitaria de uno o varios programas por estudiante.

Su enfoque es **local-first y offline-first**: la experiencia esencial debe funcionar sin cuenta, conexión a internet ni servicios remotos. Room sobre SQLite es la fuente de verdad de los datos del usuario en el dispositivo.

El producto contempla pensums oficiales y personalizados, importación de documentos con revisión obligatoria, seguimiento académico e historial de intentos, planificación, horarios, tareas, catálogo y respaldos locales.

## Documentación de referencia

Leer los documentos aplicables antes de modificar un área. No asumir decisiones que no estén definidas. Si hay contradicciones entre documentos o con el código existente, explicar el conflicto y preguntar antes de tomar una decisión que afecte arquitectura, datos o comportamiento.

### Documentos principales

- `docs/README.md`: índice, orden de lectura y jerarquía documental. Consultar primero para orientarse en la documentación.
- `docs/PROJECT_DEFINITION.md`: definición general del proyecto, visión, objetivos, público, propuesta de valor, alcance, módulos, fases, riesgos y decisiones pendientes.
- `docs/PRODUCT_SPEC.md`: requisitos funcionales, reglas de producto, flujos y criterios de aceptación. Leer antes de crear o cambiar funcionalidades.
- `docs/ARCHITECTURE.md`: capas, stack, dependencias y límites arquitectónicos. Leer antes de crear estructura o modificar arquitectura.
- `docs/DATABASE_SCHEMA.md`: entidades, relaciones, invariantes e índices. Es la fuente de verdad del esquema conceptual. Leer antes de crear o modificar entidades, DAO, relaciones o migraciones.
- `docs/IMPLEMENTATION_ROADMAP.md`: fases, dependencias y criterios de aceptación. Leer antes de ampliar el alcance de una fase.
- `docs/DESIGN_SYSTEM.md`: identidad visual, temas, colores semánticos, tipografía, espaciado, componentes Compose, accesibilidad y movimiento. Leer antes de crear o rediseñar UI.
- `docs/IMPORT_PIPELINE.md`: formatos, extracción, OCR, revisión y privacidad. Leer antes de trabajar en importación.
- `docs/CATALOG_AND_BACKUP.md`: catálogo offline, actualizaciones, contribuciones, backup y restauración. Leer antes de trabajar en esas áreas.
- `docs/AI_DEVELOPMENT_RULES.md`: reglas generales de trabajo para agentes de programación. Aplicar en todas las tareas.
- `docs/GITHUB_WORKFLOW.md`: flujo de trabajo GitHub, issues, ramas, commits, pull requests, etiquetas y milestones. Consultar al trabajar con GitHub o gestionar trabajo mediante issues.
- `docs/PROJECT_WORKFLOW_AND_STATUS.md`: forma de colaboración, flujo de planificación e implementación, revisión, validación y mantenimiento del contexto del proyecto. Consultar al iniciar o retomar trabajo y cuando se necesite coordinar el flujo entre herramientas/agentes.

### Jerarquía y uso de la documentación

- `PROJECT_DEFINITION.md` define el marco general y el alcance del proyecto.
- `PRODUCT_SPEC.md` define el comportamiento funcional esperado.
- `ARCHITECTURE.md` define las decisiones y límites arquitectónicos.
- `DATABASE_SCHEMA.md` define el modelo de datos conceptual y sus invariantes.
- `DESIGN_SYSTEM.md` define las reglas visuales y de experiencia.
- `IMPLEMENTATION_ROADMAP.md` organiza la ejecución por fases.
- Los demás documentos desarrollan procedimientos o áreas especializadas.

No duplicar reglas extensas en esta guía. Si una decisión cambia, actualizar el documento que sea su fuente de verdad y revisar las referencias relacionadas. Si un archivo todavía no existe en el repositorio, no asumir su contenido ni inventarlo: indicarlo y continuar solo con la información disponible.

Si una tarea afecta varias áreas, leer los documentos correspondientes a todas ellas. Consultar solo las secciones relevantes cuando sea suficiente.

## Skills del proyecto

Las skills especializadas se encuentran en `.claude/skills/`. Antes de realizar una tarea que coincida con su descripción, leer y seguir la skill correspondiente. Las skills complementan esta guía y los documentos de `docs/`; no los sustituyen ni pueden contradecir las decisiones de arquitectura o producto.

Skills disponibles y cuándo utilizarlas:

- `.claude/skills/trabajar-issue/SKILL.md` — **Trabajar un issue de principio a fin.** Usar al tomar un issue de GitHub, analizar sus comentarios y criterios, planificar, implementar, validar y preparar el cierre o PR. Coordinarla con `docs/GITHUB_WORKFLOW.md`.
- `.claude/skills/database-design/SKILL.md` — **Diseño y revisión del modelo de datos.** Usar al diseñar entidades, relaciones, claves, restricciones, índices, consultas DAO o evaluar la integridad del modelo. `docs/DATABASE_SCHEMA.md` sigue siendo la fuente de verdad del esquema concreto.
- `.claude/skills/migracion-y-modelo/SKILL.md` — **Cambios del esquema Room/SQLite y modelos de persistencia.** Usar al crear o modificar entidades Room, tablas, columnas, claves foráneas, índices, TypeConverters, DAO relacionados con el esquema o migraciones. Aplicar también `database-design` cuando el cambio afecte el diseño o las invariantes del modelo.

### Reglas para combinar skills

- Una tarea puede requerir más de una skill. Leer todas las que correspondan, sin limitarse a la primera coincidencia.
- Para cambios de base de datos, consultar `DATABASE_SCHEMA.md` y aplicar `database-design`; si se modifica el esquema o una entidad Room, aplicar también `migracion-y-modelo`.
- Para un issue que incluya cambios de base de datos, aplicar `trabajar-issue` junto con las skills de datos correspondientes.
- No inventar rutas ni asumir que una skill está instalada. Si la ruta indicada no existe, informar la ausencia y seguir las reglas generales y la documentación disponible.
- No copiar el contenido completo de las skills a esta guía; mantener aquí solo el índice y los criterios de activación.

## Stack y decisiones técnicas

- Kotlin y Android nativo.
- Jetpack Compose y Material 3 para UI.
- Room + SQLite como persistencia principal.
- DataStore para preferencias simples.
- Coroutines y Flow para asincronía y observación de datos.
- ViewModel y Unidirectional Data Flow para estado de presentación.
- Hilt para inyección de dependencias, si la configuración del proyecto lo confirma.
- Navigation Compose para navegación.
- WorkManager para trabajo diferido que realmente lo requiera.
- Storage Access Framework para importar y exportar archivos.
- OCR y parsers locales mediante adaptadores desacoplados.
- Pruebas unitarias, de persistencia, migraciones y UI según el alcance.

Las versiones concretas deben verificarse en los archivos Gradle y en la documentación oficial correspondiente antes de usar APIs específicas. No asumir que una API está disponible solo porque existe en una versión más reciente.

## Reglas arquitectónicas y de datos

- Room/SQLite es la fuente de verdad local. No introducir una base de datos remota como requisito.
- La app debe mantener sus funciones esenciales sin internet y sin registro.
- Separar Presentation, Domain y Data. La UI no consulta DAOs directamente ni contiene reglas académicas complejas.
- El dominio no debe depender de Compose, Room ni proveedores externos.
- Mantener las reglas académicas en casos de uso o componentes de dominio testeables.
- Un perfil puede tener múltiples programas académicos independientes.
- No confundir el período curricular de una asignatura con el período académico real en que se cursa.
- No sobrescribir intentos académicos históricos al actualizar el estado consolidado de una asignatura.
- No mezclar datos globales del catálogo con datos personales o modificaciones locales.
- No activar una importación como pensum definitivo sin revisión y confirmación explícita.
- Utilizar IDs estables y claves foráneas deliberadas. Evaluar índices y políticas de borrado.
- Toda modificación del esquema Room debe incluir una migración explícita y pruebas apropiadas.
- Nunca usar `fallbackToDestructiveMigration()` para eliminar datos de usuario.
- No ejecutar operaciones de base de datos en el hilo principal.
- Usar transacciones para operaciones que actualicen varias tablas relacionadas.
- No copiar una base SQLite activa sin garantizar consistencia, incluyendo WAL cuando aplique.

## Reglas de privacidad y servicios externos

- No añadir Firebase, Supabase, VPS, backend propio ni servicios de pago como requisito de UniFlow 0.1.
- No incluir claves privadas de API ni secretos en el APK o en el repositorio.
- El procesamiento local es la opción predeterminada.
- Cualquier envío de documentos o datos a un proveedor externo requiere consentimiento explícito y explicación de qué se enviará.
- Solicitar permisos Android mínimos y utilizar Storage Access Framework cuando corresponda.
- No registrar en logs contenido académico o documental que pueda ser privado.
- Los respaldos portables no deben depender exclusivamente de Android Keystore para su recuperación en otro dispositivo.

## Reglas de UI y experiencia

- Seguir `docs/DESIGN_SYSTEM.md` y el tema Material 3 existente.
- Mantener consistencia visual, jerarquía clara, accesibilidad y adaptación a distintos tamaños.
- Implementar estados de carga, vacío, error y contenido.
- No sustituir funcionalidades reales por pantallas de demostración o datos ficticios.
- Mantener la lógica de negocio fuera de los composables.
- No modificar funcionalidad cuando la tarea solicitada sea exclusivamente visual.
- No introducir navegación o pantallas fuera del alcance acordado.

## Convenciones de código

- Seguir las convenciones existentes del repositorio antes de introducir otras.
- Utilizar nombres descriptivos y consistentes.
- Preferir Kotlin idiomático, funciones pequeñas y responsabilidades claras.
- Evitar abstracciones prematuras, duplicación y módulos Gradle innecesarios.
- Reutilizar componentes, extensiones y utilidades existentes.
- Manejar errores explícitamente; no ocultarlos con `catch` vacíos ni valores por defecto engañosos.
- Mantener las cadenas visibles para usuario centralizadas cuando la estructura del proyecto lo permita.
- Documentar decisiones no obvias, no comentar línea por línea código autoexplicativo.

## Entorno y comandos

**Releases:** todo APK que se publique debe llevar el catálogo de pensums de `catalog-local/` (fuera de git). Nunca publicar un APK compilado sin esa carpeta. Procedimiento en `docs/GITHUB_WORKFLOW.md` §8.1.

Inspeccionar primero el entorno real del repositorio:
- archivos `settings.gradle(.kts)` y `build.gradle(.kts)`;
- `gradle/libs.versions.toml`, si existe;
- configuración del SDK y toolchain;
- estructura de módulos y paquetes;
- instrucciones de construcción existentes.

No asumir Android Studio, rutas del SDK, emuladores ni herramientas instaladas. No instalar herramientas pesadas ni descargar dependencias innecesarias sin autorización.

Ejecutar Gradle mediante el wrapper del proyecto (`./gradlew`) cuando esté disponible. No reemplazarlo por una instalación global de Gradle sin una razón justificada.

## Forma de trabajar

1. Identificar el objetivo concreto y los documentos y skills aplicables.
2. Inspeccionar el estado actual del repositorio antes de editar.
3. Comprobar las convenciones de archivos vecinos y las dependencias instaladas.
4. Para tareas grandes, presentar un plan breve y esperar confirmación cuando el usuario no haya autorizado ya la implementación.
5. Trabajar en incrementos pequeños y coherentes.
6. No modificar archivos ajenos al alcance.
7. Añadir o actualizar pruebas para las reglas y flujos modificados.
8. Actualizar la documentación cuando cambie una decisión o contrato del proyecto.
9. Informar claramente qué se implementó, qué se validó y qué quedó pendiente.

Si el usuario pide expresamente no ejecutar builds, pruebas o validaciones, respetarlo y dejar constancia de que no se ejecutaron. No afirmar que algo compila o funciona si no se verificó.

## Protección de datos y operaciones destructivas

- No borrar bases de datos, archivos del usuario, datos de prueba persistentes ni configuraciones locales sin autorización explícita.
- No ejecutar tareas Gradle, scripts o comandos que limpien datos o regeneren archivos importantes sin entender su efecto.
- No reemplazar archivos de configuración completos si basta un cambio puntual.
- No modificar migraciones ya publicadas como sustituto de una nueva migración.
- Antes de una restauración o reemplazo de base de datos, implementar y verificar una estrategia de recuperación.

## Reporte final

Al terminar, informar brevemente:
- Qué se implementó.
- Archivos creados o modificados.
- Decisiones técnicas relevantes.
- Pruebas, builds y validaciones realmente ejecutadas.
- Validaciones que no se ejecutaron.
- Riesgos, limitaciones y próximos pasos.

No incluir menciones promocionales a Claude en el código, commits o documentación del producto.
