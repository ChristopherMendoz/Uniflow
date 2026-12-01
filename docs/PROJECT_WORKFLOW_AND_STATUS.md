# UniFlow — Contexto de trabajo y forma de trabajar

**Proyecto:** UniFlow  
**Documento:** Contexto operativo para retomar el trabajo en una sesión nueva  
**Versión:** 1.0  
**Última revisión:** 24 de noviembre de 2026

Este documento resume cómo se organiza el trabajo de UniFlow, qué decisiones de producto y arquitectura ya están establecidas y cómo debe colaborar un agente de programación. Debe actualizarse al cerrar una entrega o tomar una decisión importante.

> Este documento es una guía de continuidad, no reemplaza la documentación técnica. Si aparece una discrepancia, debe identificarse y resolverse explícitamente; no se debe sobrescribir silenciosamente una decisión documentada.

---

## 1. Forma de trabajar

### 1.1 Colaboración entre el usuario, ChatGPT y Claude Code

El flujo habitual es:

1. El usuario comparte el issue, objetivo o funcionalidad que desea trabajar.
2. ChatGPT revisa el contexto de UniFlow y prepara un **prompt de planificación** para Claude Code.
3. Claude Code inspecciona el repositorio y devuelve un plan. En esta fase no debe implementar.
4. El usuario comparte el plan en esta conversación.
5. ChatGPT revisa el plan, detecta riesgos, contradicciones y decisiones pendientes, y prepara los ajustes.
6. Con las decisiones cerradas, ChatGPT redacta el **prompt de implementación**.
7. Claude Code implementa el alcance autorizado.
8. El usuario revisa el resultado, especialmente los cambios visuales y los flujos en el dispositivo o emulador.
9. Se corrigen observaciones en la misma rama antes de preparar el pull request.
10. El usuario decide cuándo hacer merge. El agente no fusiona pull requests ni elimina ramas por iniciativa propia.

No se debe saltar directamente a implementar cuando existan decisiones relevantes sin resolver sobre datos, arquitectura, comportamiento académico o privacidad.

### 1.2 Separación entre planificación e implementación

**Prompt de planificación**
- Inspeccionar el repositorio y los documentos pertinentes.
- Revisar estado de Git y cambios locales.
- Identificar arquitectura, versiones, dependencias y patrones existentes.
- Proponer archivos, entidades, flujos y pruebas que serían afectados.
- Señalar riesgos, alternativas y decisiones pendientes.
- No editar archivos, generar código de implementación ni ejecutar cambios destructivos.
- No instalar herramientas ni dependencias.

**Prompt de implementación**
- Se entrega después de revisar y aprobar el plan.
- Define alcance incluido y excluido.
- Cierra las decisiones necesarias.
- Autoriza cambios concretos.
- Indica pruebas y validaciones esperadas.
- Exige un informe final fiel a lo que realmente se hizo.

Si el cambio es pequeño y no tiene decisiones arquitectónicas, el usuario puede autorizar expresamente un flujo directo; aun así, el agente debe inspeccionar primero el repositorio.

### 1.3 Tamaño y agrupación del trabajo

- Preferir entregas pequeñas, completas y revisables.
- Un issue debe representar un objetivo coherente y verificable.
- Dividir trabajo cuando incluya subsistemas independientes o un diff difícil de revisar.
- No dividir artificialmente cambios que necesitan permanecer juntos para que la funcionalidad sea consistente.
- Mantener correcciones y ajustes de revisión en la misma rama mientras pertenezcan al mismo issue.
- Evitar mezclar refactorizaciones no relacionadas con una funcionalidad.

### 1.4 Revisión visual y funcional

- El usuario realiza la revisión visual final en un dispositivo o emulador.
- Claude Code debe describir las pantallas y estados afectados, y aportar capturas si su entorno realmente permite obtenerlas.
- No afirmar que una interfaz fue revisada visualmente si solo se inspeccionó el código.
- Revisar como mínimo estados de carga, vacío, error, confirmación y contenido cuando sean relevantes.
- Comprobar navegación, accesibilidad básica, tamaños de pantalla y comportamiento del teclado cuando aplique.

### 1.5 Pruebas y validaciones

Las validaciones deben ser proporcionales al cambio:

- Durante el desarrollo: ejecutar pruebas específicas del componente o regla modificada cuando el usuario haya autorizado las validaciones.
- Antes del PR: ejecutar las comprobaciones pertinentes para el alcance y el riesgo.
- Cambios en Room, migraciones, historial académico, prerrequisitos, respaldos/restauración o privacidad requieren especial atención y pruebas de regresión.
- Cambios visuales acotados deben validar los estados y componentes afectados; no necesitan ejecutar comprobaciones irrelevantes.
- No ejecutar builds, pruebas extensas, descargas o validaciones externas si el usuario ha pedido expresamente que no se hagan durante esa etapa.
- Si una validación no se ejecuta, indicarlo claramente. Nunca marcarla como aprobada.
- No instalar Android Studio, emuladores, SDKs ni herramientas pesadas sin justificar su necesidad y obtener autorización.

Comandos de referencia, solo si existen las tareas correspondientes y el entorno está preparado:

```bash
./gradlew tasks
./gradlew test
./gradlew assembleDebug
./gradlew lint
./gradlew connectedAndroidTest
```

No asumir que todos están configurados. Inspeccionar el Gradle Wrapper y las tareas reales del proyecto.

### 1.6 Git y pull requests

- Rama principal recomendada: `main`.
- Ramas de trabajo descriptivas: `feature/...`, `fix/...`, `refactor/...`, `test/...`, `docs/...`, `chore/...`.
- Usar commits convencionales: `feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`.
- No incluir secretos, archivos locales, datos personales reales ni artefactos generados.
- No añadir atribuciones `Co-Authored-By` ni menciones a Claude o a una IA en commits, issues, PR o comentarios.
- Abrir un PR por issue siempre que el cambio sea coherente y revisable.
- Usar `Closes #N` cuando el PR complete el issue y `Refs #N` cuando sea parcial.
- El agente puede preparar el PR si se le autoriza, pero no debe fusionarlo.
- Antes de crear ramas o cambiar de rama, revisar `git status` y proteger cualquier trabajo local existente.
- Si se requiere rebase, explicar el efecto y preservar los cambios del usuario.

### 1.7 GitHub CLI y operaciones remotas

Antes de utilizar GitHub CLI:

```bash
gh auth status
gh repo view
```

- Verificar el repositorio, propietario, permisos y cuenta activa.
- No asumir que `gh` está instalado o autenticado.
- No crear en lote issues, etiquetas, milestones, proyectos o workflows sin autorización explícita.
- No publicar, fusionar, cerrar ni borrar recursos remotos sin autorización.
- Si un comando de `gh` falla, inspeccionar el error y consultar la ayuda/API oficial antes de proponer alternativas. No asumir que el problema tiene la misma causa que en otro proyecto.

---

## 2. Contexto vigente de UniFlow

### 2.1 Propósito

UniFlow es una aplicación Android nativa para gestionar la trayectoria académica individual de un estudiante universitario. No es un gestor genérico de tareas.

Debe permitir administrar varios programas académicos independientes, consultar currículos, registrar el avance real, conservar intentos de materias y planificar períodos futuros.

### 2.2 Decisiones de producto ya establecidas

- Un perfil local puede administrar múltiples programas académicos.
- Cada programa puede usar un currículo oficial del catálogo o uno personalizado.
- La modalidad de estudio (diurna, sabatina, dominical, nocturna, virtual, híbrida o personalizada) es independiente de la estructura del currículo (semestre, trimestre, cuatrimestre, anual, bloques o personalizada).
- La importación de currículos puede recibir PDF, DOCX e imágenes.
- La extracción automática debe pasar por revisión humana antes de confirmar o guardar el currículo.
- Se deben conservar materias, códigos, ubicación original en el currículo, prerrequisitos, correquisitos y equivalencias cuando estén disponibles.
- La ubicación curricular original de una materia no cambia porque el estudiante la curse en otro período.
- Cada intento de una materia debe conservarse; no sobrescribir intentos reprobados con aprobaciones posteriores.
- El estado académico consolidado y el historial de intentos son conceptos separados.
- Los prerrequisitos deben poder expresar reglas AND/OR y excepciones configurables.
- La planificación debe permitir estimar carga académica y fecha de graduación, mostrando las suposiciones.
- Debe existir editor de horario con detección de conflictos.
- Las tareas, exámenes, recordatorios, panel y estadísticas forman parte del producto.
- Las contribuciones de usuarios al catálogo no se consideran verificadas automáticamente.
- El respaldo y la restauración local deben estar contemplados desde las primeras versiones.

### 2.3 Arquitectura y privacidad

- Aplicación Android nativa con Kotlin, Jetpack Compose y Material 3.
- Arquitectura organizada por responsabilidades, con separación de presentación, dominio y datos.
- MVVM/UDF, Coroutines, Flow y StateFlow.
- Room/SQLite como fuente de verdad de los datos personales.
- DataStore para preferencias sencillas.
- WorkManager para trabajo diferido que realmente lo requiera.
- Navegación Compose.
- Almacenamiento privado de la aplicación para datos personales.
- SAF para importar y exportar documentos y respaldos.
- No requiere cuenta, backend, base de datos remota ni conexión a internet para las funciones esenciales.
- El catálogo público puede distribuirse como archivos versionados; no debe tratarse como una base transaccional ni como almacenamiento de datos privados.
- La sincronización en la nube es una posibilidad futura y no una dependencia del MVP.
- No incorporar claves privadas o API secrets dentro del APK.
- Cualquier IA remota debe ser opcional, explícita y transmitir solo los datos necesarios con consentimiento.
- OCR local es preferible; cualquier modelo elegido debe evaluarse por compatibilidad, tamaño y disponibilidad sin conexión.

### 2.4 Conceptos de datos que no deben confundirse

- `Curriculum`: definición de un plan de estudios.
- `CurriculumPeriod`: ubicación o período original dentro del currículo.
- `CurriculumSubject`: relación entre una materia y su ubicación curricular.
- `StudentProgram`: instancia del programa académico del estudiante.
- `StudentCurriculum`: currículo adoptado por esa instancia del programa.
- `AcademicPeriod`: período real en el que el estudiante cursa materias.
- `AcademicRecord`: estado académico consolidado de una materia dentro del programa.
- `CourseAttempt`: cada intento individual de cursar una materia.
- `PlannedCourse`: materia prevista para un período futuro, no una matrícula real.
- `CourseOffering`: oferta concreta de una materia en un período, si el modelo lo requiere.

Los nombres anteriores expresan separaciones conceptuales importantes. Antes de cambiar nombres o relaciones, revisar `DATABASE_SCHEMA.md` y documentar la razón.

---

## 3. Estado documental y de implementación

### 3.1 Documentación técnica preparada

Se preparó una base documental inicial que incluye:

- `PRODUCT_SPEC.md`
- `ARCHITECTURE.md`
- `DATABASE_SCHEMA.md`
- `IMPLEMENTATION_ROADMAP.md`
- `IMPORT_PIPELINE.md`
- `CATALOG_AND_BACKUP.md`
- `AI_DEVELOPMENT_RULES.md`
- `CLAUDE.md`

También se preparó el flujo de trabajo GitHub en `GITHUB_WORKFLOW.md`, con plantillas de issues y pull requests.

La documentación debe estar ubicada en `docs/`, salvo `CLAUDE.md`, que permanece en la raíz. La ubicación real debe comprobarse en el repositorio antes de modificarla.

### 3.2 Estado de implementación conocido

Al crear este documento, se ha preparado la documentación y el prompt para iniciar la implementación de la base del proyecto. No se ha confirmado en este contexto que el código inicial ya esté implementado, compilado o integrado en el repositorio.

Por tanto:

- No asumir que el proyecto Android ya existe.
- No asumir versiones de Kotlin, Gradle, Android Gradle Plugin, SDK o dependencias.
- No asumir que Room, Hilt, Compose o Navigation ya están instalados.
- No inventar issues, PR, milestones, ramas ni entregas completadas.
- Inspeccionar el repositorio y contrastar su estado real antes de proponer trabajo.

### 3.2.1 Estado al 24 de noviembre de 2026

- **Integrado en `main` (PR fusionados):**
  - #1: fundación Android (versiones en `ARCHITECTURE.md` §2.1).
  - #5: Room con perfil local.
  - #9: modelo y persistencia de programas.
  - #2: navegación base.
  - #3: componentes de estados y acciones.
  - #6: preferencias con DataStore.
  - #8: onboarding y perfil local.
  - #10: pantallas de programas y esquema v3 con el horario de la modalidad diurna.
  - #11: programa activo ("programa actual") con selector e inicio que lo muestra.
  - #12: diseño aprobado del modelo curricular (`DATABASE_SCHEMA.md` §7).
  - #13: catálogo institucional (esquema v4).
  - #14: pensum, versiones y períodos (esquema v5).
  - #15: asignaturas y su ubicación en el pensum (esquema v6).
  - #16: requisitos AND/OR y equivalencias (esquema v7).
  - #17: pensum adoptado por cada programa (esquema v8).
  - #18: vista del plan curricular del programa actual y detalle de asignatura.
  - #19: editor de pensum personal (períodos y asignaturas).
  - #20: edición de requisitos y equivalencias desde la app.
  - #21: formato y cargador del catálogo offline (esquema v9).
  - #24: períodos académicos reales del programa (esquema v10).
  - #25: registro académico consolidado e historial de intentos (esquema v11).
  - #26: registro de intentos e historial de cada asignatura desde el plan, incluido el registro del mismo resultado en varias asignaturas a la vez.
  - #28: avance del programa por asignaturas en el inicio. UniFlow deja de manejar créditos; sus columnas quedan sin uso.
  - #29: motor de requisitos AND/OR (`domain/academicengine`), con equivalencias y explicación de cada bloqueo.
  - #32: pantalla «¿Qué puedo cursar?» con las asignaturas disponibles, bloqueadas (y qué falta), en curso y aprobadas.
  - #33: planificación de asignaturas en períodos futuros, con advertencias de requisitos (esquema v12).
  - #92: oferta de asignaturas según la parte del año del período (esquema v13).
  - #27: convalidaciones, que cuentan como aprobadas sin crear intentos (esquema v14).
  - #35: carga máxima por período y planificación que supone aprobado lo planificado antes; #34 (excepciones) descartado (esquema v15).
  - #36: estimación de graduación en Planificación, con supuestos visibles y sin estimar cuando faltan datos.
  - #51–#53: respaldo local en ZIP (formato 1, sin cifrar) y restauración segura que reemplaza todo, con vuelta atrás, desde la nueva pantalla de Ajustes.
  - #37, #38: horario por período (provisional o confirmado) con bloques de asignatura o actividad, aviso de solapamientos y vistas semanal y diaria (esquema v16).
  - #39, #40: tareas y entregas (pendiente o completada, prioridad, fecha y hora opcionales) y exámenes por programa (esquema v17).
  - #41: recordatorios locales con WorkManager, uno por tarea o examen, con ajuste global en Ajustes (esquema v18).
  - #42: panel principal en Inicio con clases de hoy, tareas y exámenes próximos y cuadrícula de accesos.
  - #4 (parte 1): identidad visual. Paleta clara y oscura con pruebas de contraste, Plus Jakarta Sans, logo e icono, componentes de marca, barra inferior (Inicio · Pensum · Planificación · Más), selector de tema, bienvenida e Inicio rediseñados. Parte 2: pensum como línea de tiempo con resumen de avance y Mis programas con el programa actual marcado.
  - #49: interpretación del pensum por reglas (períodos, asignaturas, requisitos AND/OR y advertencias), con resumen en la pantalla de importación.
  - #48: texto de documentos de Word (DOCX) sin dependencias, con tablas en orden y columnas por tabulador.
  - #46: texto de PDF digitales con PDFium, página por página, con detección de páginas sin texto y errores tipados. Primeras pruebas instrumentadas (`androidTest`).
  - #45: selección del documento con SAF y validación por firma, tipo, extensión y tamaño, desde el plan sin pensum.
  - Catálogo local: los pensums distribuidos con la app viven en `catalog-local/`, fuera de git, y Gradle los incluye al compilar (CATALOG_AND_BACKUP §1).
  - #54: respaldo cifrado opcional con contraseña (AES-256-GCM por bloques y PBKDF2), restaurable en otro teléfono.
  - #22: elegir el pensum del catálogo (país, universidad, facultad, carrera y versión) desde un programa sin pensum; solo se ofrece si el catálogo tiene datos.
  - #124: mallas en diagrama con texto digital (formato 2026): códigos, créditos ignorados, encabezados «IS…», recuadro alto, saltos en los cruces, doble escala y flechas de doble punta como «cursar a la vez».
  - #122: requisito «cursar a la vez» en elegibilidad, planificación y estimación (esquema v20).
  - #44: contrato de extracción versionado (JSON `uniflow-import-draft` 1) y tablas de importación aisladas del pensum (esquema v19).
  - #43 (decisión): PdfiumAndroidKt para PDF, ML Kit con modelo incluido y sin permisos de red para OCR, y parser propio para DOCX (`IMPORT_PIPELINE.md` §3.1 y §4). Falta verificar el OCR sin red en el dispositivo.
  - Validación de IDs de período únicos en todo el catálogo, para admitir varios planes de una misma carrera.
- **Decisión de producto (2026-11-25):** UniFlow no registra calificaciones ni calcula promedios; cada intento guarda solo su resultado. Se descartan #23 y #30.
- **Decisión de producto (2026-11-30):** las correcciones manuales de intentos y convalidaciones no se registran aparte; el historial de intentos es el historial. Se cierra #31 sin cambios de esquema.
- **Esquema Room actual:** v20 (#122: valor `concurrent` para cursar a la vez, sin cambios de tablas). Historial y migraciones en `DATABASE_SCHEMA.md` §8.
- **Validación:**
  - Cada PR se valida con `testDebugUnitTest`, `assembleDebug` y `lintDebug` desde un clon limpio y sin caché.
  - La app se instaló y abrió en un dispositivo físico (Android 16) con el onboarding de #8. La revisión manual completa en dispositivo y con TalkBack sigue pendiente.
- **GitHub:**
  - Existen los milestones M1–M9, los labels de `GITHUB_WORKFLOW.md` §2 y las issues #1–#62.
  - Las issues con `status: needs-decision` requieren una decisión del usuario.
- **Siguiente:** M7: revisión y confirmación del pensum importado (#50) y OCR (#47), este último tras verificar en el dispositivo que ML Kit funciona sin red. Cifrado del respaldo (#54) cuando se priorice. Cifrado opcional del respaldo (#54) cuando se priorice. #22 (selección de pensum del catálogo) queda pendiente hasta que el catálogo incluya planes verificados.

### 3.3 Próximo paso de referencia

El primer bloque previsto es establecer la base Android de UniFlow:

- Inspección del repositorio y del entorno.
- Estructura inicial de aplicación.
- Kotlin, Compose y Material 3 según compatibilidad real.
- Navegación y sistema visual mínimo.
- Persistencia local con Room y preferencias con DataStore.
- Perfil local.
- Creación, listado, edición y selección de múltiples programas académicos.
- Pruebas relevantes y documentación de las decisiones implementadas.

Este bloque no debe adelantarse a implementar OCR, importación documental completa, IA, sincronización, backend, catálogo remoto, horario o motor académico completo.

---

## 4. Reglas de seguridad y protección de datos

- No solicitar ni imprimir información personal real que no sea necesaria.
- No usar datos académicos reales del usuario en fixtures, capturas, logs o repositorios públicos.
- No registrar contenido sensible de documentos importados en logs.
- No borrar ni sobrescribir bases de datos existentes para resolver errores de desarrollo.
- Toda migración Room debe preservar los datos existentes y contar con pruebas cuando corresponda.
- No usar `fallbackToDestructiveMigration` como solución automática.
- La restauración de respaldos debe validar integridad, versión y contenido antes de reemplazar datos.
- Un respaldo no equivale a sincronización.
- Explicar que desinstalar la aplicación puede eliminar los datos privados locales si no existe un respaldo.
- Evitar permisos amplios de almacenamiento; preferir SAF.
- No transmitir documentos o datos académicos a servicios externos sin consentimiento explícito.
- No introducir SDKs de analítica, publicidad o seguimiento sin una decisión documentada.

---

## 5. Cómo cerrar cada issue o entrega

Al terminar una tarea, actualizar este documento cuando cambie el estado o se tome una decisión que afecte el trabajo futuro.

El informe de cierre debe incluir:

1. **Objetivo:** qué se buscaba conseguir.
2. **Resultado:** qué quedó implementado y qué no.
3. **Archivos afectados:** lista breve de archivos o componentes importantes.
4. **Decisiones:** cambios de arquitectura, modelo, UX o dependencias.
5. **Persistencia:** indicar si hubo cambios de Room, migraciones o datos.
6. **Validaciones:** comandos ejecutados y resultados reales.
7. **Revisión manual pendiente:** flujos o pantallas que el usuario debe comprobar.
8. **Riesgos y pendientes:** limitaciones conocidas.
9. **GitHub:** rama, commit, issue y PR, solo si realmente existen.

No declarar una tarea terminada únicamente porque el código fue escrito. Debe quedar claro qué se implementó, qué se verificó y qué falta revisar.

---

## 6. Jerarquía documental

Consultar el documento dueño de cada decisión:

| Tema | Documento principal |
|---|---|
| Propósito, alcance y requisitos | `PRODUCT_SPEC.md` |
| Capas, tecnologías y dependencias | `ARCHITECTURE.md` |
| Entidades, relaciones y persistencia | `DATABASE_SCHEMA.md` |
| Orden de entregas | `IMPLEMENTATION_ROADMAP.md` |
| OCR e importación | `IMPORT_PIPELINE.md` |
| Catálogo y respaldos | `CATALOG_AND_BACKUP.md` |
| Uso de agentes y límites de implementación | `AI_DEVELOPMENT_RULES.md` |
| Issues, ramas, PR y GitHub | `GITHUB_WORKFLOW.md` |
| Forma de trabajo y contexto para retomar | Este documento |
| Instrucciones breves de sesión para Claude Code | `CLAUDE.md` |

Si dos documentos parecen contradecirse:

1. Identificar la decisión concreta en conflicto.
2. Revisar cuál documento es dueño del tema.
3. No escoger una interpretación silenciosamente.
4. Presentar el conflicto y proponer una resolución.
5. Actualizar todos los documentos afectados después de aprobar la decisión.

---

## 7. Instrucción para retomar en una nueva sesión

Antes de proponer cambios:

1. Leer `CLAUDE.md`.
2. Leer este documento.
3. Consultar los documentos técnicos relacionados con la tarea.
4. Inspeccionar el repositorio, estado de Git y estructura real.
5. Confirmar qué está implementado y qué permanece pendiente.
6. Continuar desde el estado real, no desde suposiciones de una conversación anterior.

El usuario puede indicar:

> Retomemos UniFlow. Revisa el contexto y trabajemos el siguiente issue.

El agente debe responder con el siguiente paso concreto, sin pedir que el usuario repita decisiones ya documentadas.
