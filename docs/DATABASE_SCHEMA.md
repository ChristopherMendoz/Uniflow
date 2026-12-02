# UniFlow — Database Schema

**Versión:** 0.1  
**Motor:** SQLite mediante Room  
**Fuente de verdad:** Base de datos privada de cada instalación

## 1. Principios de modelado

1. Una instalación mantiene su propia base local.
2. El modelo admite un perfil local sin identidad remota.
3. Un perfil puede tener múltiples programas académicos.
4. El pensum define la estructura curricular; el período real define cuándo cursó el estudiante.
5. El historial de intentos es inmutable en su significado histórico.
6. Las tablas de catálogo se separan de los datos personales.
7. Los datos desconocidos se representan como `NULL`, no mediante valores inventados.
8. UUID en formato String para IDs estables y portables.
9. Fechas persistidas como epoch millis UTC, salvo que una fecha académica sin hora requiera un tipo/convención separado documentado.
10. Campos de estado y tipo deben utilizar enums de dominio y conversión estable para persistencia.

## 2. Convenciones comunes

Campos recomendados en entidades mutables:
- `id: String` — UUID.
- `createdAt: Long`.
- `updatedAt: Long`.
- `deletedAt: Long?` — solo cuando se necesite borrado lógico.

No añadir campos comunes mecánicamente a tablas puramente inmutables o de relación. Documentar las excepciones.

## 3. Entidades y responsabilidades

### 3.1 Perfil local
`StudentProfile`
- `id`
- `displayName`
- `createdAt`
- `updatedAt`

No requiere email, contraseña ni ID de proveedor. La cuenta cloud futura sería otra entidad/contexto.

### 3.2 Catálogo institucional
`Country`
- `id`, `name`, `isoCode`

`University`
- `id`, `countryId`, `name`, `shortName`, `website?`, `sourceStatus`

`Faculty`
- `id`, `universityId`, `name`

`AcademicProgram`
- `id`, `universityId`, `facultyId?`, `name`, `degreeTitle?`, `description?`

`Curriculum`
- `id`, `origin` (catálogo o personal), `ownerProgramId?`, `academicProgramId?`, `name`, `description?`, `sourceStatus?`, `derivedFromVersionId?`

`CurriculumVersion`
- `id`, `curriculumId`, `versionLabel`, `effectiveFrom?`, `effectiveTo?`, `status`, `sourceRevision?`

`CurriculumPeriod`
- `id`, `curriculumVersionId`, `name`, `sequence`, `periodType`

`Subject`
- `id`, `origin`, `ownerProgramId?`, `code?`, `name`, `description?`

`CurriculumSubject`
- `id`, `curriculumVersionId`, `subjectId`, `curriculumPeriodId?`, `displayOrder`, `notes?`, `sourceCurriculumSubjectId?`

UniFlow no maneja créditos (#28). Las columnas `subject.default_credits` y `curriculum_subject.credits` existen en el esquema desde la versión 6, pero quedan **sin uso**: la app siempre las escribe como `NULL` y no las lee. Se conservan para no migrar tablas con datos del estudiante (§8).

Una misma asignatura puede aparecer en distintos pensums. Los atributos específicos del pensum pertenecen a `CurriculumSubject`, no necesariamente a `Subject`.

Los pensums del catálogo y los personales comparten estas tablas; `origin` los distingue. El diseño concreto, con claves, índices y políticas de borrado, está en §7.

### 3.3 Reglas curriculares
`RequirementGroup`
- `id`, `targetCurriculumSubjectId`, `displayOrder`

`RequirementCondition`
- `id`, `groupId`, `kind` (prerrequisito o correquisito), `requiredCurriculumSubjectId`

`CurriculumSubjectEquivalence`
- `id`, `curriculumSubjectId`, `equivalentCurriculumSubjectId`, `notes?`

Los requisitos se expresan como **grupos alternativos**. Una asignatura puede cursarse si cumple al menos uno de sus grupos (OR), y un grupo se cumple si se cumplen todas sus condiciones (AND). Sin grupos, la asignatura no tiene requisitos. El diseño concreto y las reglas de validación están en §7.

### 3.4 Programas del estudiante
`StudentProgram`
- `id`
- `studentId`
- `universityId?`
- `facultyId?`
- `academicProgramId?`
- `customProgramName?`
- `studyMode`
- `status`
- `startDate?`
- `expectedEndDate?`
- `createdAt`
- `updatedAt`

`StudentCurriculum`
- `id`
- `studentProgramId`
- `curriculumVersionId`
- `adoptedAt`
- `endedAt?`
- `activeFlag?`

Regla: un programa tiene como máximo una asociación curricular activa. El pensum puede ser personal y no estar en el catálogo; en ambos casos se referencia una `CurriculumVersion`, porque comparten tablas (§7).

### 3.5 Calendario académico real
`AcademicPeriod`
- `id`
- `studentProgramId`
- `name`
- `periodType`
- `startDate?`
- `endDate?`
- `status`

No confundir con `CurriculumPeriod`, que es la ubicación prevista en el pensum.

`termOfYear?` (v13, #92): parte del año que ocupa el período (1.º/2.º semestre…); `NULL` = no aplica o sin indicar, sin restricción de oferta.

Estados: `planned` (futuro), `in_progress` y `closed`; un período cerrado se puede reabrir. Varios períodos del mismo programa pueden estar en curso a la vez (p. ej. semestre regular y curso de verano). Implementado en la versión 10 (§8).

### 3.6 Seguimiento e historial
`AcademicRecord`
- `id`
- `studentProgramId`
- `subjectId`
- `currentStatus`
- `createdAt`
- `updatedAt`

`CourseAttempt`
- `id`
- `academicRecordId`
- `academicPeriodId?`
- `attemptNumber`
- `status`
- `notes?`
- `createdAt`
- `updatedAt`

El registro se vincula a la **asignatura** (`subjectId`), no a su ubicación en una versión del pensum, para que el historial se conserve al cambiar de versión. Fechas y motivo de retiro no se guardan en el intento: las fechas salen del período real y el motivo cabe en `notes` (#25). UniFlow no maneja créditos (#28).

Cada intento es independiente. No sobrescribir un intento reprobado con el resultado de un intento posterior.

No se modelan calificaciones: ni nota final por intento, ni escalas, ni nota mínima, ni promedio (`PRODUCT_SPEC.md` §5.3). El resultado de cada intento es su `status`, que marca el estudiante.

`CreditTransfer` (convalidación; implementada en la versión 14)
- `id`
- `studentProgramId`
- `subjectId`
- `sourceInstitution`
- `sourceSubjectName?`
- `resolutionDate?`
- `notes?`
- `createdAt`, `updatedAt`

### 3.7 Planificación
`PlannedCourse`
- `id`
- `studentProgramId`
- `academicPeriodId`
- `subjectId`
- `createdAt`

Implementado en la versión 12 (§8), simplificado: sin estado, prioridad ni notas hasta que se necesiten. Va ligado a la **asignatura**, como el historial.

La planificación no representa una inscripción oficial. No convertirla automáticamente en intento cursado.

`CourseOffering`
- `id`
- `academicPeriodId`
- `subjectId`
- `sectionCode?`
- `instructor?`
- `capacity?`
- `notes?`

`CourseOffering` representa una oferta/sección concreta si la app decide gestionar esa información; no es requisito para el primer incremento funcional.

### 3.8 Horarios
`Schedule`
- `id`
- `studentProgramId`
- `academicPeriodId` (obligatorio: un horario por período)
- `status` (`provisional` o `confirmed`)
- `createdAt`
- `updatedAt`

`ScheduleBlock`
- `id`
- `scheduleId`
- `subjectId?` (asignatura del programa; `NULL` = actividad)
- `title?` (nombre de la actividad; obligatorio si no hay asignatura)
- `dayOfWeek`
- `startMinute`
- `endMinute`
- `location?`
- `instructor?`
- `groupLabel?`
- `createdAt`
- `updatedAt`

Validar `startMinute < endMinute` y detectar solapamientos. Se admiten bloques sin asignatura para actividades generales (decisión del usuario). Implementado en la versión 16 (§8), con estos cambios respecto al borrador: un único horario por período con estado provisional/confirmado en lugar de `name` e `isActive`, y sin `plannedCourseId` (el bloque apunta a la asignatura, como la planificación).

### 3.9 Organización
`Task`
- `id`
- `studentProgramId`
- `subjectId?`
- `title`
- `description?`
- `dueDate?` (día) y `dueMinute?` (hora, solo con fecha)
- `priority` (`low`, `medium`, `high`)
- `status` (`pending`, `done`)
- `completedAt?`
- `createdAt`
- `updatedAt`

`Exam`
- `id`
- `studentProgramId`
- `subjectId?`
- `title`
- `date?` y `startMinute?` (hora, solo con fecha)
- `location?`
- `notes?`
- `createdAt`
- `updatedAt`

`Task` y `Exam` están implementados en la versión 17 (§8). `dueAt` y `startsAt` se dividieron en fecha y hora locales: ambas son opcionales y la hora solo existe con fecha (decisión del usuario).

`Reminder`
- `id`
- `studentProgramId`
- `taskId?`
- `examId?`
- `scheduledAt`
- `status`
- `notificationKey?`

No se implementó como tabla. Con un recordatorio por elemento (decisión del usuario, #41), basta la columna `reminder_minutes` en `task` y `exam` (v18). El momento del aviso se calcula, y los trabajos programados viven en WorkManager, no en la base.

### 3.10 Importación
`ImportedDocument`
- `id`
- `studentProgramId?`
- `displayName`
- `mimeType`
- `sizeBytes`
- `sourceUri?`
- `retainedLocally`
- `createdAt`

No conservar el documento original permanentemente por defecto. La URI puede dejar de estar disponible; gestionar permisos persistentes cuando Android lo permita.

`ImportJob`
- `id`
- `importedDocumentId`
- `status`
- `startedAt`
- `finishedAt?`
- `errorCode?`
- `errorMessage?`

`ImportReview`
- `id`
- `importJobId`
- `status`
- `reviewedAt?`
- `confirmedAt?`

Los datos extraídos pueden mantenerse en tablas temporales o JSON versionado validado; deben quedar aislados de las tablas definitivas hasta la confirmación.

Implementado en la versión 19 (§8) con **JSON versionado** (`import_review.draft_json`, formato `uniflow-import-draft` 1). `ImportedDocument.studentProgramId` es obligatorio, porque una importación siempre crea el pensum de un programa, y `ImportJob.errorMessage` se omite: el mensaje lo compone la app a partir de `errorCode`, sin guardar texto del documento.

### 3.11 Catálogo colaborativo y procedencia
`CatalogSource`
- `id`
- `name`
- `sourceType`
- `reference?`
- `retrievedAt?`

`CatalogRevision`
- `id`
- `catalogVersion`
- `publishedAt`
- `manifestHash`

`CurriculumSubmission`
- `id`
- `studentProgramId?`
- `payloadVersion`
- `status`
- `createdAt`
- `exportedAt?`

`VerificationReview`
- `id`
- `submissionId`
- `status`
- `reviewNotes?`
- `reviewedAt?`

La revisión central del catálogo puede residir en el repositorio de contribuciones y no necesariamente en la base local de cada estudiante.

## 4. Relaciones principales

```text
StudentProfile 1 ── N StudentProgram
StudentProgram 1 ── N StudentCurriculum
StudentProgram 1 ── N AcademicPeriod
StudentProgram 1 ── N AcademicRecord
AcademicRecord 1 ── N CourseAttempt
StudentProgram 1 ── N PlannedCourse
StudentProgram 1 ── N Schedule
Schedule 1 ── N ScheduleBlock
StudentProgram 1 ── N Task / Exam / Reminder

University 1 ── N Faculty
University 1 ── N AcademicProgram
AcademicProgram 1 ── N Curriculum
Curriculum 1 ── N CurriculumVersion
CurriculumVersion 1 ── N CurriculumPeriod
CurriculumVersion N ── N Subject (through CurriculumSubject)
CurriculumSubject 1 ── N RequirementGroup (como asignatura objetivo)
RequirementGroup 1 ── N RequirementCondition ── 1 CurriculumSubject (requerida)
CurriculumSubject N ── N CurriculumSubject (through CurriculumSubjectEquivalence)
StudentProgram 1 ── N Curriculum / Subject personales (origin = custom)
```

## 5. Índices y restricciones

Índices mínimos a evaluar:
- Todas las FK utilizadas en joins frecuentes.
- `StudentProgram.studentId`.
- `AcademicPeriod.studentProgramId`.
- `AcademicRecord.studentProgramId`.
- `CourseAttempt.academicRecordId`.
- `CurriculumVersion.curriculumId`.
- `CurriculumSubject.curriculumVersionId`.
- `CurriculumSubject.subjectId`.
- `ScheduleBlock.scheduleId`.
- `Task.studentProgramId` y `Task.dueDate` (índice compuesto en la v17; también `Exam`).

Restricciones:
- Unicidad de `attemptNumber` dentro de un `AcademicRecord`.
- Unicidad de secuencia dentro de una versión de pensum (§7).
- Una asignatura aparece una sola vez por versión de pensum (§7).
- Claves foráneas con políticas `onDelete` deliberadas.
- Evitar borrados en cascada que destruyan historial académico.
- Validar reglas adicionales en dominio cuando SQLite no pueda expresarlas.

## 6. Invariantes críticas

- `AcademicRecord` y `CourseAttempt` siempre pertenecen al programa correcto.
- Un `AcademicPeriod` pertenece a un único `StudentProgram`.
- `CurriculumPeriod` pertenece a una versión concreta de pensum.
- La materia puede tener ubicación curricular original y cursarse en otro período real.
- Un intento histórico no se elimina al cambiar de estado consolidado.
- Los datos importados no confirmados no se consultan como pensum activo.
- Los registros de catálogo no se modifican mediante operaciones de progreso del estudiante.
- Una modificación de pensum se registra como nueva versión o copia personal, no como mutación silenciosa.

## 7. Modelo curricular aprobado (issue #12)

Diseño concreto de las tablas curriculares de M3 (issues #13–#22), aprobado por el usuario el 24 de noviembre de 2026. Se implementa por fases; cada issue añade sus tablas con una migración explícita. Sigue las convenciones de §8 (IDs `TEXT`, fechas de calendario como día de época, enums como claves `TEXT` estables).

### 7.1 Decisiones

| Tema | Decisión | Motivo |
|---|---|---|
| Requisitos AND/OR | **Grupos alternativos.** Basta cumplir un grupo (OR); dentro de un grupo, todas sus condiciones (AND) | Cubre los pensums reales ("A y B, o C"). Son dos tablas simples, fáciles de editar, validar, importar y explicar. Un árbol lógico anidado no lo requiere ningún caso documentado |
| Tipos de condición | **Por condición**, no por grupo, para poder mezclarlos en un mismo grupo ("haber aprobado A **y** haber cursado B"): <br>• `passed` (**prerrequisito**): la asignatura requerida debe estar **aprobada**. <br>• `taken` (**correquisito**): la asignatura requerida debe haberse **cursado en un período anterior**, aprobada o no. Cursarla en el mismo período no basta. Lo cumple **cualquier intento anterior**, también uno reprobado, y repetir después la asignatura requerida (aunque sea en el mismo período que la objetivo) no lo invalida <br>• `concurrent` (**cursar a la vez**, #122): la requerida se lleva en el **mismo período** que la objetivo o ya se cursó antes (como `taken`) | Definición del usuario. El correquisito no exige aprobar, pero sí haber cursado antes, aunque la asignatura objetivo esté uno o dos períodos después. Cursar a la vez (v20) es el correquisito de las mallas que obligan a inscribir juntas dos asignaturas del mismo semestre |
| Requisitos por créditos | **Fuera de alcance.** Solo hay condiciones por asignatura | Decisión del usuario. Si se necesitan, se añadirá un nuevo `kind` con migración |
| Pensum personalizado | **Mismas tablas que el catálogo**, con `origin` = `catalog` o `custom` | Un solo código para la vista, los requisitos y el historial, sin relaciones polimórficas. El aislamiento se garantiza con reglas, no con tablas espejo |
| Cambios de pensum | **Los pensums del catálogo nunca se editan.** "Personalizar" crea una **copia personal** (`custom`) vinculada a su origen. Los pensums personales se editan directamente, pero no se puede borrar nada con historial. Las actualizaciones del catálogo añaden versiones nuevas; cambiar de versión es una acción explícita | Cumple la invariante de §6 ("nueva versión o copia personal, no mutación silenciosa") sin multiplicar versiones en cada edición personal |
| Equivalencias | Tabla `curriculum_subject_equivalence`: cursar o aprobar la asignatura equivalente cuenta como la asignatura original. Las alternativas dentro de un mismo pensum se expresan con grupos OR | Necesaria para cambiar de versión de pensum (#17) sin perder el progreso. Sin texto libre |
| Programa activo de un pensum | Una sola asociación activa por programa, **garantizada por la base** (§7.3) | Evita estados ambiguos ante errores o concurrencia |

**Pertenencia.** Las filas `custom` de `curriculum` y `subject` tienen `owner_program_id`: pertenecen a un programa del estudiante y no se comparten con otros programas, para no mezclar progreso. Las filas `catalog` tienen `owner_program_id = NULL`. Las operaciones del estudiante nunca modifican ni borran filas `catalog`; lo comprueban los casos de uso y está cubierto por pruebas.

**Copia personal (transacción única).** Copia la versión, sus períodos, asignaturas (como `subject` `custom` nuevas), requisitos y equivalencias internas. Además:
- Rellena `curriculum.derived_from_version_id` y `curriculum_subject.source_curriculum_subject_id`, para conservar la procedencia y poder trasladar el historial del programa a la copia (#17).
- No toca las filas del catálogo.

### 7.2 Tablas

Las tablas del catálogo institucional (`country`, `university`, `faculty`, `academic_program`) siguen las mismas reglas y están implementadas desde el esquema v4 (§8):
- IDs estables del catálogo.
- Sin borrado físico de filas referenciadas; se marcan como retiradas.
- FK `RESTRICT`.

`curriculum`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK. En el catálogo, ID estable del JSON del catálogo (carga idempotente, #21); en los personales, UUID |
| `origin` | TEXT | No | `catalog` o `custom` |
| `owner_program_id` | TEXT | Sí | FK → `student_program.id`, `RESTRICT`. Obligatorio si `origin = custom` y `NULL` si `catalog` (regla de dominio) |
| `academic_program_id` | TEXT | Sí | FK → `academic_program.id`, `RESTRICT` (#13) |
| `name` | TEXT | No | |
| `description` | TEXT | Sí | |
| `source_status` | TEXT | Sí | Verificación del catálogo (`verified`, `unverified`…); `NULL` en los personales |
| `derived_from_version_id` | TEXT | Sí | FK → `curriculum_version.id`, `SET NULL`. Procedencia de una copia personal |
| `created_at`, `updated_at` | INTEGER | No | Epoch millis UTC |

`curriculum_version`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `curriculum_id` | TEXT | No | FK → `curriculum.id`, `CASCADE` (composición; ver §7.3) |
| `version_label` | TEXT | No | `UNIQUE(curriculum_id, version_label)` |
| `effective_from`, `effective_to` | INTEGER | Sí | Día de época |
| `status` | TEXT | No | `active` o `withdrawn` (retirada del catálogo: deja de ofrecerse, pero los programas que la usan la conservan) |
| `source_revision` | TEXT | Sí | Revisión del catálogo de la que procede |
| `created_at`, `updated_at` | INTEGER | No | |

`curriculum_period`: ubicación original dentro del pensum. No es el período real cursado (`AcademicPeriod`).

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `curriculum_version_id` | TEXT | No | FK, `CASCADE`. `UNIQUE(curriculum_version_id, sequence)` |
| `name` | TEXT | No | "Primer semestre", "Año 1"… |
| `sequence` | INTEGER | No | ≥ 1; define el orden |
| `period_type` | TEXT | No | `semester`, `trimester`, `quadrimester`, `year`, `block` u `other`. Independiente de la modalidad de estudio |

`subject`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `origin` | TEXT | No | `catalog` o `custom` |
| `owner_program_id` | TEXT | Sí | FK → `student_program.id`, `RESTRICT`. Igual regla que en `curriculum` |
| `code` | TEXT | Sí | Código institucional; no es clave |
| `name` | TEXT | No | |
| `description` | TEXT | Sí | |
| `default_credits` | INTEGER | Sí | **Sin uso** desde #28: siempre `NULL` |
| `elective_options` | TEXT | Sí | Asignaturas de elegir, como las optativas (v21, #155): las opciones, una por línea (mínimo dos, sin repetir). `NULL` en las normales. Es dato de la asignatura, no del intento |

`curriculum_subject`: la asignatura dentro de una versión.

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `curriculum_version_id` | TEXT | No | FK, `CASCADE`. `UNIQUE(curriculum_version_id, subject_id)` |
| `subject_id` | TEXT | No | FK → `subject.id`, `RESTRICT`. Debe tener el mismo `origin` y propietario que el pensum |
| `curriculum_period_id` | TEXT | Sí | FK → `curriculum_period.id`, `NO ACTION` (para borrar un período primero hay que mover sus asignaturas; ver §8, versión 6). `NULL` = sin período fijo, p. ej. electivas. Debe pertenecer a la misma versión (dominio) |
| `display_order` | INTEGER | No | Orden dentro del período |
| `credits` | INTEGER | Sí | **Sin uso** desde #28: siempre `NULL` |
| `notes` | TEXT | Sí | |
| `source_curriculum_subject_id` | TEXT | Sí | FK → `curriculum_subject.id`, `SET NULL`. Origen en una copia personal |

`requirement_group`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `target_curriculum_subject_id` | TEXT | No | FK → `curriculum_subject.id`, `CASCADE` |
| `display_order` | INTEGER | No | Orden de las alternativas al mostrarlas |
| `elective_option` | TEXT | Sí | Asignaturas de elegir (v22, #156): la opción de `subject.elective_options` a la que pertenece esta alternativa. `NULL` = vale para toda la asignatura. La asignatura sigue habilitándose cumpliendo **alguna** alternativa; la opción solo sirve para **avisar** (sin bloquear) al elegirla si no se cumple su requisito |

`requirement_condition`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `group_id` | TEXT | No | FK → `requirement_group.id`, `CASCADE`. `UNIQUE(group_id, required_curriculum_subject_id)` |
| `kind` | TEXT | No | `passed` (prerrequisito), `taken` (correquisito) o `concurrent` (cursar a la vez, v20) |
| `required_curriculum_subject_id` | TEXT | No | FK → `curriculum_subject.id`, `NO ACTION`: no se puede borrar una asignatura que es requisito de otra sin quitar antes el requisito (ver §8, versión 7) |

`curriculum_subject_equivalence`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `curriculum_subject_id` | TEXT | No | FK, `CASCADE`. Asignatura que se da por satisfecha |
| `equivalent_curriculum_subject_id` | TEXT | No | FK, `CASCADE`. Asignatura que la satisface; puede ser de otra versión. `UNIQUE(curriculum_subject_id, equivalent_curriculum_subject_id)` |
| `notes` | TEXT | Sí | |

`student_curriculum`: pensum adoptado por un programa.

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK |
| `student_program_id` | TEXT | No | FK → `student_program.id`, `RESTRICT` |
| `curriculum_version_id` | TEXT | No | FK → `curriculum_version.id`, `RESTRICT`: una versión en uso no puede borrarse |
| `adopted_at` | INTEGER | No | Epoch millis UTC |
| `ended_at` | INTEGER | Sí | Cuándo dejó de ser la asociación activa |
| `active_flag` | INTEGER | Sí | `1` si es la activa y `NULL` si no. `UNIQUE(student_program_id, active_flag)` |

Todas las columnas FK llevan índice (los `UNIQUE` compuestos cubren su primera columna).

### 7.3 Borrado, unicidad e integridad

- **Composición con `CASCADE`, datos del estudiante con `RESTRICT`.**
  - La estructura interna de un pensum (versión → períodos, asignaturas del pensum, grupos y condiciones, equivalencias) se borra en cascada.
  - Todo lo que referencia datos del estudiante usa `RESTRICT`: `student_curriculum` y, en M4, los registros académicos que apunten a `curriculum_subject`.
  - Así, intentar borrar un pensum, versión o asignatura con historial **falla en la base de datos** aunque el código tenga un error, y el editor (#19) muestra el bloqueo en lugar de borrar.
- **Una sola asociación activa por programa:**
  - `UNIQUE(student_program_id, active_flag)`, con `active_flag` igual a `1` o `NULL`. SQLite considera distintos los `NULL` en un índice único, así que admite varias asociaciones históricas y como mucho una activa.
  - Se usa este patrón porque Room no permite declarar índices parciales (`WHERE`) en las entidades.
  - El cambio de pensum (#17) desactiva la anterior y activa la nueva en una sola transacción.
- **Validaciones de dominio** (SQLite no las expresa; se cubren con pruebas):
  - El período y las asignaturas requeridas pertenecen a la misma versión que la asignatura objetivo.
  - Una asignatura no puede requerirse a sí misma.
  - No hay grupos vacíos: un grupo se crea o borra junto con sus condiciones en una transacción.
  - `origin` y `owner_program_id` son coherentes entre `curriculum`, `subject` y `curriculum_subject`.
  - **Sin ciclos:** las condiciones `passed` y `taken` exigen haber cursado la requerida antes que la objetivo, así que forman un grafo dirigido que debe ser acíclico dentro de la versión. `concurrent` une asignaturas del mismo período en ambos sentidos: puede ser mutuo, pero un ciclo que pase por alguna condición `passed` o `taken` es imposible (`RequirementCycles`, #122). El validador (#16) lo comprueba con un recorrido en profundidad al guardar requisitos y al importar o cargar un pensum, e indica qué asignaturas forman el ciclo.
  - Si una asignatura requerida está en un período curricular igual o posterior al de la objetivo, se muestra una **advertencia**, no un error: el pensum oficial puede tenerlo así.

### 7.4 Diferido fuera de M3 (no bloquea M3)

| Tema | Dónde se decidirá | Nota |
|---|---|---|
| Escala de notas, nota mínima de aprobación y promedio | **No se modelan** | Decidido (2026-11-25): UniFlow registra el resultado de cada intento, no su nota. Una condición `passed` se cumple con un intento aprobado |
| Si un retiro cuenta como "cursada" para un correquisito | **No cuenta** | Decidido (2026-11-25): cuenta cualquier intento terminado como aprobado, exonerado o reprobado en un período anterior; un retiro o un intento en curso no. Una repetición posterior no lo invalida (PRODUCT_SPEC §6.6) |
| Tabla genérica de historial de cambios | **No se crea** | La trazabilidad la dan las versiones, las copias personales (`derived_from_*`) y el historial de intentos. Sin auditoría genérica, que podría registrar datos personales innecesarios |
| Registro de correcciones manuales (editar o borrar un intento o una convalidación) | **No se registran** | Decidido por el usuario (2026-11-30, #31). Cada intento ya es un registro aparte y un segundo intento nunca borra el primero; una corrección es del propio estudiante y sustituye el dato equivocado. Sin tabla nueva ni cambio de esquema |
| Formato y versionado del JSON temporal de importación | M7 (`IMPORT_PIPELINE.md`) | Los datos importados no se escriben en estas tablas hasta su confirmación |

## 8. Esquema implementado

Esta sección registra el esquema Room que existe realmente en el código. Las secciones anteriores describen el modelo lógico completo; las tablas se añaden por fases.

### Convenciones de implementación

- Base de datos `uniflow.db` (`core/database/AppDatabase.kt`), en el almacenamiento privado de la app.
- Tablas y columnas en `snake_case` con `tableName` y `@ColumnInfo` explícitos; clases y propiedades Kotlin en `camelCase`.
- IDs `TEXT` con UUID generado por los casos de uso (`IdGenerator`).
- Instantes (`created_at`, `updated_at`, eventos con hora) como `INTEGER` en epoch millis UTC; en el dominio, `java.time.Instant`.
- **Fechas de calendario sin hora** (inicio de un programa, fecha prevista de fin, etc.) como `INTEGER` con el **día de época** (`LocalDate.toEpochDay()`); en el dominio, `java.time.LocalDate`. Es la convención separada que prevé §1.9: un instante UTC puede desplazar la fecha un día según la zona horaria.
- Enums como `TEXT` con claves estables en minúsculas, definidas en los mappers (`dbValue`) e independientes del ordinal y del nombre Kotlin. Un valor desconocido al leer es un error explícito, no se sustituye por otro estado. Las etiquetas visibles se traducen en la UI.
- Claves foráneas declaradas en `@Entity` con políticas `onDelete`/`onUpdate` explícitas e índice en cada columna FK. Room activa `PRAGMA foreign_keys` al abrir la base.
- Entidades y DAO en `data/local/<área>/`; el dominio no depende de Room.
- Inserciones con `OnConflictStrategy.ABORT`. No usar `REPLACE`, porque borra y recrea la fila y puede disparar cascadas.
- Cada versión exporta su esquema a `app/schemas/` (versionado en Git). Las migraciones se registran en `core/database/DatabaseMigrations.kt` y se prueban en `DatabaseMigrationTest`, que crea la base en la versión anterior a partir del JSON exportado. Está prohibido `fallbackToDestructiveMigration()`.

### Historial de versiones

| Versión | Cambio | Migración |
|---|---|---|
| 1 | Tabla `student_profile` (issue #5) | Esquema inicial; no requiere migración |
| 2 | Tabla `student_program` (issue #9) | `Migration1To2`: crea la tabla y su índice; no modifica `student_profile` |
| 3 | Columna `student_program.day_shift` (issue #10) | `Migration2To3`: `ALTER TABLE … ADD COLUMN`; los programas existentes quedan con `NULL` (sin horario indicado) |
| 4 | Catálogo institucional y referencias desde `student_program` (issue #13) | `Migration3To4`: crea las cuatro tablas vacías y añade tres columnas FK opcionales con `ALTER TABLE … ADD COLUMN … REFERENCES`; los programas existentes quedan sin referencias |
| 5 | `curriculum`, `curriculum_version` y `curriculum_period` (issue #14) | `Migration4To5`: crea las tres tablas vacías y sus índices; no modifica las existentes |
| 6 | `subject` y `curriculum_subject` (issue #15) | `Migration5To6`: crea las dos tablas vacías y sus índices; no modifica las existentes |
| 7 | `requirement_group`, `requirement_condition` y `curriculum_subject_equivalence` (issue #16) | `Migration6To7`: crea las tres tablas vacías y sus índices; no modifica las existentes |
| 8 | `student_curriculum` (issue #17) | `Migration7To8`: crea la tabla vacía; los programas existentes quedan sin pensum asociado (estado válido) |
| 9 | `catalog_revision` (issue #21) | `Migration8To9`: crea la tabla vacía; no modifica las existentes |
| 10 | `academic_period` (issue #24) | `Migration9To10`: crea la tabla vacía y su índice; no modifica las existentes |
| 11 | `academic_record` y `course_attempt` (issue #25) | `Migration10To11`: crea las dos tablas vacías y sus índices; las asignaturas quedan pendientes |
| 12 | `planned_course` (issue #33) | `Migration11To12`: crea la tabla vacía y sus índices; no modifica las existentes |
| 13 | `academic_period.term_of_year` (issue #92) | `Migration12To13`: `ALTER TABLE … ADD COLUMN`; los períodos existentes quedan con `NULL` (sin restricción) |
| 14 | `credit_transfer` (issue #27) | `Migration13To14`: crea la tabla vacía y sus índices; no modifica las existentes |
| 15 | `student_program.max_subjects_per_period` (issue #35) | `Migration14To15`: `ALTER TABLE … ADD COLUMN`; los programas existentes quedan sin límite (`NULL`) |
| 16 | `schedule` y `schedule_block` (issue #37) | `Migration15To16`: crea las dos tablas vacías y sus índices; no modifica las existentes |
| 17 | `task` y `exam` (issues #39 y #40) | `Migration16To17`: crea las dos tablas vacías y sus índices; no modifica las existentes |
| 18 | `task.reminder_minutes` y `exam.reminder_minutes` (issue #41) | `Migration17To18`: dos `ALTER TABLE … ADD COLUMN`; lo existente queda sin recordatorio (`NULL`) |
| 19 | `imported_document`, `import_job` e `import_review` (issue #44) | `Migration18To19`: crea las tres tablas vacías y sus índices; no modifica las existentes |
| 22 | Requisitos por opción de una asignatura de elegir (issue #156) | `Migration21To22`: `requirement_group.elective_option`, `TEXT` opcional; los requisitos existentes no cambian (`NULL`: valen para toda la asignatura) |
| 21 | Asignaturas de elegir (issue #155) | `Migration20To21`: `subject.elective_options` y `course_attempt.elective_choice`, ambas `TEXT` opcionales; los datos existentes no cambian. La opción elegida vive en el **intento** (cada intento puede elegir otra) y debe ser una de las `elective_options` de la asignatura (lo valida el dominio) |
| 20 | Valor `concurrent` en `requirement_condition.kind` (issue #122) | `Migration19To20`: sin cambios de tablas. Sube la versión para que una app anterior rechace un respaldo con el valor nuevo («esquema más nuevo») en vez de fallar al leerlo |

### Versión 1

`student_profile`

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK, UUID |
| `display_name` | TEXT | No | Nombre visible, guardado sin espacios al inicio ni al final; de 1 a 50 caracteres (`StudentProfileRules`, validado en `CreateStudentProfileUseCase`, #8) |
| `created_at` | INTEGER | No | Epoch millis UTC |
| `updated_at` | INTEGER | No | Epoch millis UTC |

En UniFlow 0.1 cada instalación gestiona **un único perfil local**: el DAO devuelve el perfil más antiguo con un orden determinista. La tabla no impone esa unicidad, para no cerrar la posibilidad de varios perfiles en el futuro; la aplica `CreateStudentProfileUseCase` (#8): si ya existe un perfil, no crea otro y devuelve el existente. Sin claves foráneas ni índices adicionales: es la raíz del modelo personal.

### Versión 2

`student_program`: programa académico del estudiante (§3.4).

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `id` | TEXT | No | PK, UUID |
| `student_id` | TEXT | No | FK → `student_profile.id`, `ON DELETE RESTRICT`, `ON UPDATE RESTRICT`. Índice `index_student_program_student_id` |
| `custom_program_name` | TEXT | Sí | Nullable porque, con el catálogo (M3), el nombre podrá venir de `AcademicProgram`. Mientras no exista catálogo, el caso de uso exige un nombre no vacío |
| `study_mode` | TEXT | No | `day` (diurna), `saturday`, `sunday`, `evening`, `online`, `hybrid`, `custom`. Independiente de la estructura de períodos del pensum |
| `status` | TEXT | No | `active`, `archived` |
| `start_date` | INTEGER | Sí | Día de época |
| `expected_end_date` | INTEGER | Sí | Día de época. El caso de uso exige que no sea anterior a `start_date` |
| `created_at` | INTEGER | No | Epoch millis UTC |
| `updated_at` | INTEGER | No | Epoch millis UTC |

Decisiones:

- **Archivar en lugar de borrar.** Archivar cambia `status` y conserva el programa y sus datos. `RESTRICT` impide que borrar el perfil elimine programas en cascada.
- **Borrar solo un programa vacío** (p. ej. creado por error). Se ofrece únicamente si no tiene pensum, ni adoptado (activo o histórico) ni personal propio. Si otra tabla lo referencia (períodos, tareas, exámenes…), las FK `RESTRICT` lo impiden y el repositorio lo traduce a `DeleteOutcome.BLOCKED` sin borrar nada. Solo se van con él sus importaciones (`imported_document`, `CASCADE`). Si era el programa actual, se olvida la selección.
- **`status` solo distingue activo y archivado.** Los estados académicos de un programa (graduado, en pausa...) no están definidos en `PRODUCT_SPEC.md` y no se infieren. Añadir valores nuevos no requiere migración, porque la columna es `TEXT`, pero sí actualizar el mapper y su prueba.
- **Columnas del catálogo pendientes.** `universityId`, `facultyId` y `academicProgramId` (§3.4) se añadirán con una migración cuando existan las tablas del catálogo (#13).
- **Modalidad personalizada.** `custom` no guarda una descripción libre, porque §3.4 no la contempla; la UI de #10 no la necesitó. Si se requiere, se añadirá con migración.

### Versión 3

`student_program` añade:

| Columna | Tipo | Nulo | Notas |
|---|---|---|---|
| `day_shift` | TEXT | Sí | Horario de la modalidad diurna: `morning` (matutino), `afternoon` (vespertino) o `morning_afternoon` (ambos). `NULL` = sin indicar |

Decisiones:

- **El horario es un atributo de la modalidad diurna,** no una modalidad nueva. Así `study_mode` conserva sus valores y el filtro "diurna" incluye todos los horarios.
- **Invariante:** `day_shift` solo tiene valor si `study_mode = 'day'`. La aplican los casos de uso de creación y edición (al cambiar a otra modalidad se descarta). No hay `CHECK` en SQLite porque Room no lo declara en las entidades; la regla está cubierta por pruebas.
- **Opcional:** el estudiante puede no indicarlo, y los programas creados antes de v3 quedan sin horario.

### Versión 4

Catálogo institucional (§3.2, §7). Son datos de referencia compartidos y de solo lectura para el estudiante:
- `CatalogDao` y `CatalogRepository` solo exponen consultas; una prueba impide añadir escrituras al DAO.
- La carga del contenido llega con el cargador del catálogo (#21).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `country` | `id`, `iso_code` (ISO 3166-1 alfa-2), `name` | `UNIQUE(iso_code)` |
| `university` | `id`, `country_id`, `name`, `short_name?`, `website?`, `source_status`, `status` | FK `country_id` `RESTRICT`, indexada |
| `faculty` | `id`, `university_id`, `name`, `status` | FK `university_id` `RESTRICT`, indexada |
| `academic_program` | `id`, `university_id`, `faculty_id?`, `name`, `degree_title?`, `description?`, `source_status`, `status` | FK `university_id` y `faculty_id` `RESTRICT`, indexadas |

`student_program` añade `university_id`, `faculty_id` y `academic_program_id` (TEXT, opcionales), con FK `RESTRICT` al catálogo e índice cada una. Su coherencia (que la facultad y la carrera pertenezcan a la universidad) la validará el caso de uso de selección (#22).

Decisiones:

- **IDs del catálogo:** cadenas estables definidas por el catálogo (p. ej. `xx-univ`), no UUID locales. Permiten una carga idempotente y referencias estables entre versiones del catálogo.
- **`source_status`:** `verified` (revisado contra una fuente institucional) o `unverified`. Una contribución no se marca como verificada automáticamente (CATALOG_AND_BACKUP §3).
- **`status`:** `active` o `withdrawn`. Las entradas no se borran si pueden estar referenciadas, porque `RESTRICT` lo impide; se retiran. Los listados para nuevas selecciones solo muestran las activas, y las consultas por ID devuelven también las retiradas.
- **Países:** sin `status`. Retirar un país no es un caso previsto.

### Versión 5

Pensum, versiones y períodos curriculares, según el diseño aprobado en §7.2.

| Tabla | Columnas | Restricciones |
|---|---|---|
| `curriculum` | `id`, `origin`, `owner_program_id?`, `academic_program_id?`, `name`, `description?`, `source_status?`, `derived_from_version_id?`, `created_at`, `updated_at` | FK `owner_program_id` → `student_program` `RESTRICT`; `academic_program_id` → `academic_program` `RESTRICT`; `derived_from_version_id` → `curriculum_version` `SET NULL`. Todas indexadas |
| `curriculum_version` | `id`, `curriculum_id`, `version_label`, `effective_from?`, `effective_to?` (día de época), `status`, `source_revision?`, `created_at`, `updated_at` | FK `curriculum_id` `CASCADE`; `UNIQUE(curriculum_id, version_label)` |
| `curriculum_period` | `id`, `curriculum_version_id`, `name`, `sequence`, `period_type` | FK `curriculum_version_id` `CASCADE`; `UNIQUE(curriculum_version_id, sequence)` |

Claves persistidas:
- `origin`: `catalog` o `custom`.
- `curriculum_version.status`: `active` o `withdrawn`.
- `period_type`: `semester`, `trimester`, `quadrimester`, `year`, `block` u `other`.

Implementación:

- **Transacciones:**
  - El pensum se crea siempre junto con su primera versión (`insertCurriculumWithVersion`), así que no puede quedar un pensum sin versión.
  - Los períodos se añaden al final con la siguiente secuencia, calculada dentro de la misma transacción (`appendPeriod`). El índice único impide secuencias duplicadas aunque falle la lógica.
- **Solo pensums personales:** los casos de uso (`CreateCustomCurriculumUseCase`, `CreateCurriculumVersionUseCase`, `AddCurriculumPeriodUseCase` y `UpdateCurriculumPeriodUseCase`) solo modifican pensums `custom`. Con uno del catálogo devuelven `NotEditable`.
- **Programa propietario:** un pensum personal se crea para un programa existente del perfil local.
- **Pendiente para #19:** reordenar y eliminar períodos, con el editor de pensum.

### Versión 6

Asignaturas y su ubicación en el pensum (§7.2).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `subject` | `id`, `origin`, `owner_program_id?`, `code?`, `name`, `description?`, `default_credits?`, `elective_options?` | FK `owner_program_id` → `student_program` `RESTRICT`, indexada |
| `curriculum_subject` | `id`, `curriculum_version_id`, `subject_id`, `curriculum_period_id?`, `display_order`, `credits?`, `notes?`, `source_curriculum_subject_id?` | FK `curriculum_version_id` `CASCADE`; `subject_id` `RESTRICT`; `curriculum_period_id` `NO ACTION`; `source_curriculum_subject_id` `SET NULL`. `UNIQUE(curriculum_version_id, subject_id)`; índices en `subject_id`, `curriculum_period_id` y `source_curriculum_subject_id` |

Decisiones:

- **Datos desconocidos:** el código se guarda como `NULL`; no se inventa. Las columnas de créditos quedan sin uso desde #28.
- **`curriculum_period_id` con `NO ACTION` en lugar de `RESTRICT`:**
  - Para un borrado directo funcionan igual: un período con asignaturas no se puede borrar.
  - `NO ACTION` comprueba al final de la sentencia. Así, borrar una versión completa en cascada (períodos y ubicaciones a la vez) funciona aunque SQLite procese primero los períodos. SQLite no garantiza el orden de la cascada.
  - Con el orden actual, `RESTRICT` también funciona (comprobado con una mutación), así que es una protección preventiva.
- **Duplicados:**
  - La base garantiza que una asignatura aparece una sola vez por versión.
  - Para las asignaturas que crea el estudiante, además, los casos de uso rechazan un código repetido en la versión y un nombre repetido en el mismo período, sin distinguir mayúsculas.
  - El mismo nombre en períodos distintos se permite. Las asignaturas genéricas repetidas se nombran distinto ("Electiva I", "Electiva II").
- **Período curricular original:**
  - Solo cambia con `MoveCurriculumSubjectUseCase`, una corrección explícita del plan.
  - Editar la asignatura no lo modifica, y cursarla en otro período real (M4) tampoco.
  - Mover coloca la asignatura al final del período destino.
- **Creación:** la asignatura personal se crea con el mismo `origin` y propietario que su pensum, junto con su ubicación, en una sola transacción, al final del período.
- **Editor (#19):**
  - **Reordenar períodos:** reasigna las secuencias 1..n en dos fases dentro de una transacción (primero valores negativos temporales), para no chocar con `UNIQUE(curriculum_version_id, sequence)`.
  - **Eliminar un período:** solo si no tiene asignaturas; las secuencias restantes se compactan.
  - **Eliminar una asignatura:** borra su ubicación (con sus requisitos y equivalencias en cascada) y la asignatura personal si ya no está en otro pensum.
  - **Bloqueo:** se bloquea si es requisito de otras e indica cuáles. Si una FK de la base impide el borrado (por ejemplo, el historial de M4), se informa como bloqueo y no se borra nada.
  - **Editar con cambio de período:** se guarda en una sola transacción (`SaveCurriculumSubjectEditUseCase`).
- **Pendiente:** limpiar asignaturas personales sin ubicación que queden de versiones borradas, si llegara a ser necesario.

### Versión 7

Requisitos AND/OR y equivalencias (§7.1–§7.3).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `requirement_group` | `id`, `target_curriculum_subject_id`, `display_order`, `elective_option?` | FK `target_curriculum_subject_id` `CASCADE`, indexada |
| `requirement_condition` | `id`, `group_id`, `kind` (`passed`/`taken`/`concurrent`), `required_curriculum_subject_id` | FK `group_id` `CASCADE`; `required_curriculum_subject_id` `NO ACTION`. `UNIQUE(group_id, required_curriculum_subject_id)`; índice en `required_curriculum_subject_id` |
| `curriculum_subject_equivalence` | `id`, `curriculum_subject_id`, `equivalent_curriculum_subject_id`, `notes?` | Ambas FK `CASCADE`. `UNIQUE(curriculum_subject_id, equivalent_curriculum_subject_id)`; índice en `equivalent_curriculum_subject_id` |

Implementación:

- **`NO ACTION` en `required_curriculum_subject_id`:** necesario, no solo preventivo.
  - Al borrar una versión, la cascada elimina asignaturas que son requisito de otras de la misma versión.
  - Con `RESTRICT`, el borrado falla si SQLite elimina la asignatura requerida antes que la condición. Ocurre con el orden actual, comprobado con una mutación (`FOREIGN KEY constraint failed`).
  - `NO ACTION` comprueba al final de la sentencia: la cascada completa funciona y un borrado directo de una asignatura que es requisito sigue fallando.
- **Validador de dominio:** `RequirementValidator` es una función pura con pruebas propias.
  - **Errores:** grupo vacío; autorreferencia; asignaturas inexistentes o de otra versión; asignatura repetida en el grupo; **ciclo**.
  - **Explicación del ciclo:** el error incluye el camino completo, con IDs y nombres (p. ej. "Programación I → Programación II → Programación I").
  - **Advertencia, no error:** la asignatura requerida está en un período curricular igual o posterior al de la objetivo.
  - **Cómo detecta ciclos:** las condiciones forman un solo grafo "requiere a"; `concurrent` se recorre en los dos sentidos y solo es ciclo el camino que pasa por alguna condición `passed` o `taken`. Al editar un grupo, se valida contra los demás grupos de la versión, sin el propio.
- **Transacciones:**
  - El grupo se crea con sus condiciones en una transacción, al final de las alternativas de su asignatura.
  - Editar sustituye todas las condiciones en una transacción.
  - Borrar el grupo borra sus condiciones en cascada. No puede quedar un grupo vacío.
- **Solo pensums personales:** los casos de uso (`AddRequirementGroupUseCase`, `UpdateRequirementGroupUseCase`, `DeleteRequirementGroupUseCase`, `AddSubjectEquivalenceUseCase` y `RemoveSubjectEquivalenceUseCase`) devuelven `NotEditable` con un pensum del catálogo.
- **Equivalencias:** la asignatura equivalente puede ser de otra versión, para cambiar de versión en #17. No admiten autorreferencia ni pares repetidos.
- **Orden de las condiciones:** no tienen orden propio; se leen de forma estable por la asignatura requerida.
- **Interfaz (#20):** pantalla "Requisitos" de cada asignatura (desde su formulario). Cada alternativa se edita marcando asignaturas como "Aprobada" (`passed`), "Cursada" (`taken`) o "A la vez" (`concurrent`, #122). Los errores del validador se muestran antes de guardar (el ciclo, con su camino), y los avisos de período, después de guardar.
- **Fuera de alcance (M4):** evaluar si un estudiante cumple los requisitos con su historial.

### Versión 8

Pensum adoptado por cada programa (§3.4, §7.2).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `student_curriculum` | `id`, `student_program_id`, `curriculum_version_id`, `adopted_at`, `ended_at?`, `active_flag?` | FK `student_program_id` y `curriculum_version_id` `RESTRICT`. `UNIQUE(student_program_id, active_flag)`; índice en `curriculum_version_id` |

Implementación:

- **Una sola asociación activa, garantizada por la base:** `active_flag` vale `1` en la activa y `NULL` en las históricas. El índice único admite muchas históricas y como mucho una activa por programa.
- **Adoptar o cambiar de pensum** (`AdoptCurriculumVersionUseCase`) es transaccional: cierra la activa con `ended_at` (sin borrarla) e inserta la nueva. Las asociaciones anteriores se conservan como historial y nunca se reescriben.
  - Readoptar la versión que ya está activa no cambia nada.
  - No se adoptan versiones `withdrawn`; la que ya esté en uso se conserva.
  - Un pensum personal solo puede adoptarlo su programa propietario. Así cada programa mantiene su propio pensum.
- **Pensum personal vacío:** `CreateAndAdoptEmptyCustomCurriculumUseCase` crea el pensum con su primera versión y lo adopta en una sola transacción entre varios DAO (`TransactionRunner`, ARCHITECTURE §6). Si la adopción falla, también se revierte el pensum creado (probado).
- **Programas sin pensum:** crear un programa no crea un pensum automáticamente. Los programas sin asociación son un estado válido; la UI (#18, #19, #22) ofrecerá crear uno personal o elegir uno del catálogo.
- **Trasladar el progreso** al cambiar de versión (mediante equivalencias) corresponde al motor académico (M4). Por ahora no hay historial académico que trasladar.

### Versión 9

Registro del catálogo instalado (§3.11, `CatalogRevision`).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `catalog_revision` | `catalog_version` (PK), `schema_version`, `published_at` (día de época), `content_sha256`, `installed_at` | Una fila por versión del catálogo cargada |

Implementación:

- **Escritura del catálogo:** se hace con `CatalogImportDao`, separado del `CatalogDao` de solo lectura (cuya prueba impide añadirle escrituras). Lo usa únicamente el cargador del catálogo (`data/catalog`), con `INSERT OR IGNORE`: nunca sobrescribe ni borra filas existentes. `IGNORE` no omite errores de clave foránea, que abortan la transacción.
- **IDs y filas del catálogo:** las filas cargadas tienen `origin = catalog`, `owner_program_id = NULL` y `status = active`. Las ubicaciones usan IDs `<versión>/<asignatura>`, y los grupos y condiciones, IDs derivados, para que la carga sea estable.
- **Formato y reglas:** CATALOG_AND_BACKUP §1.1.

### Versión 10

Períodos académicos reales de cada programa (§3.5).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `academic_period` | `id`, `student_program_id`, `name`, `period_type`, `start_date?`, `end_date?` (día de época), `status`, `created_at`, `updated_at` | FK `student_program_id` `RESTRICT`. `UNIQUE(student_program_id, name)`, que también sirve de índice para consultar por programa |

Implementación:

- **Pertenencia:** cada período pertenece a un único programa y todas las consultas se filtran por él. La pantalla muestra los del programa actual y un formulario rechaza abrir un período de otro programa.
- **Tipo de período:** reutiliza las claves de `curriculum_period.period_type` (`semester`, `trimester`, `quadrimester`, `year`, `block`, `other`).
- **Estado:** `planned`, `in_progress` o `closed`. No hay restricción de un solo período en curso. Cambiar el estado no borra nada.
- **Validación en el dominio** (`domain/usecase/period`): el nombre es obligatorio y no se repite dentro del programa sin distinguir mayúsculas (la base garantiza la unicidad exacta), y la fecha de fin no puede ser anterior a la de inicio. Las fechas son opcionales.
- **Orden:** por fecha de inicio (los que no tienen, al final) y después por creación. La lista los agrupa por estado: en curso, planificados y cerrados.
- **Borrado:** se permite. Los intentos académicos (#25) referenciarán esta tabla con `RESTRICT`, así que un período con intentos no se podrá borrar, solo cerrar. El repositorio traduce ese rechazo de la base a `DeleteOutcome.BLOCKED` y la app lo explica.

### Versión 11

Registro académico consolidado e historial de intentos (§3.6).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `academic_record` | `id`, `student_program_id`, `subject_id`, `current_status`, `created_at`, `updated_at` | FK a programa y asignatura `RESTRICT`. `UNIQUE(student_program_id, subject_id)`; índice en `subject_id` |
| `course_attempt` | `id`, `academic_record_id`, `academic_period_id?`, `attempt_number`, `status`, `notes?`, `created_at`, `updated_at`, `elective_choice?` | FK al registro y al período `RESTRICT`. `UNIQUE(academic_record_id, attempt_number)`, `UNIQUE(academic_record_id, academic_period_id)` (admite varios sin período); índice en `academic_period_id` |

Implementación:

- **Estados** (`status` y `current_status`): `in_progress`, `passed`, `exempted`, `failed`, `withdrawn`. `exempted` cuenta como aprobada. Las reglas del modelo `AttemptStatus` (`isApproved`, `countsAsTaken`) las usará el motor de requisitos (#29): un retiro no cuenta como cursada.
- **Sin borrados en cascada:** todas las FK son `RESTRICT`. No se puede borrar un período, una asignatura personal, un programa ni un registro con intentos. El editor de pensum ya traduce el rechazo a "tiene datos dependientes".
- **Invariante del último intento:** solo el último puede estar en curso, aprobado o exonerado. Los casos de uso (`domain/usecase/record`) la garantizan:
  - `RegisterAttemptUseCase` rechaza un intento nuevo si hay uno en curso o la asignatura ya está aprobada.
  - `UpdateAttemptUseCase` solo admite reprobado o retirado en un intento anterior.
  - `DeleteLastAttemptUseCase` solo borra el último.
- **Estado consolidado:** `current_status` guarda el estado del último intento. Se recalcula en la misma transacción (`TransactionRunner`) que crea, edita o borra un intento. Sin intentos no hay registro: la asignatura está pendiente.
- **Pertenencia:** el período debe ser del mismo programa y una asignatura personal solo admite registros de su programa. Una asignatura del catálogo tiene un registro independiente en cada programa.
- **Interfaz (#26):** el detalle de cada asignatura muestra el estado consolidado y el historial, y desde ahí se registra o corrige un intento. El plan muestra el estado de las asignaturas cursadas (`CurriculumPlan.recordStatusBySubject`, por ID de asignatura). El formulario solo ofrece las opciones válidas: reprobada o retirada en un intento anterior, y solo los períodos del programa que no use otro intento.
- **Registro de varias asignaturas a la vez:** `RegisterAttemptsInBulkUseCase` aplica `RegisterAttemptUseCase` a cada una dentro de una sola transacción y clasifica las omitidas: en curso, ya aprobadas, período ya usado y otras. Si el período no es del programa, no registra ninguna. Lo usa el modo de selección del plan.

### Versión 12

Planificación de asignaturas en períodos futuros (§3.7).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `planned_course` | `id`, `student_program_id`, `academic_period_id`, `subject_id`, `created_at` | FK programa `RESTRICT`; período y asignatura `CASCADE`. `UNIQUE(student_program_id, subject_id)`; índices en `academic_period_id` y `subject_id` |

Implementación:

- **Es una intención, no historial.** Planificar nunca crea intentos. Borrar el período o la asignatura borra su planificación (`CASCADE`, decisión del usuario), y el formulario de período avisa cuántas asignaturas planificadas se quitarán.
- **Reglas** (`domain/usecase/planning`):
  - solo se planifica en períodos con estado `planned`;
  - una asignatura se planifica una vez por programa;
  - se omiten las aprobadas y las que tienen un intento en curso.
- **Advertencias:** se pueden planificar asignaturas bloqueadas. `ObservePlanningUseCase` usa el motor de #29 para indicar qué requisito falta y si está planificado en un período anterior.

### Versión 13

Parte del año de cada período real (§3.5), para la regla de oferta (PRODUCT_SPEC §5.4).

| Tabla | Columna nueva | Notas |
|---|---|---|
| `academic_period` | `term_of_year` INTEGER, nulo | 1..partes del año según `period_type` (semestre 2, cuatrimestre 3, trimestre 4); `NULL` = no aplica o sin indicar |

Implementación:

- **Regla:** `OfferingRule` (`domain/model`, pura) calcula la parte del año de un período del plan, `((sequence − 1) mod partes) + 1`, y la compara con la del período real. No se guarda nada en las tablas del pensum.
- **Validación:** el dominio rechaza una parte del año fuera de rango para el tipo de período, y el formulario la quita al cambiar de tipo.

### Versión 14

Convalidaciones (§3.6, `CreditTransfer`).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `credit_transfer` | `id`, `student_program_id`, `subject_id`, `source_institution`, `source_subject_name?`, `resolution_date?` (día de época), `notes?`, `created_at`, `updated_at` | FK a programa y asignatura `RESTRICT`. `UNIQUE(student_program_id, subject_id)`; índice en `subject_id` |

Implementación:

- **Cuenta como aprobada sin crear un intento.** El historial de intentos no cambia: un reprobado anterior se conserva.
- **Dónde se aplica:**
  - el plan expone `transferredSubjects`;
  - el avance cuenta la convalidada como aprobada;
  - el motor de requisitos la trata como aprobada y cursada, también a través de equivalencias;
  - la planificación no la ofrece;
  - `RegisterAttemptUseCase` no admite intentos nuevos.
- **Reglas** (`domain/usecase/transfer`):
  - la institución de origen es obligatoria;
  - una convalidación por asignatura;
  - no se convalida una asignatura aprobada o con un intento en curso;
  - se puede corregir o eliminar.

### Versión 15

Carga máxima de asignaturas por período en cada programa (#35).

| Tabla | Columna nueva | Notas |
|---|---|---|
| `student_program` | `max_subjects_per_period` INTEGER, nulo | `NULL` = sin límite. Se configura desde Planificación (`SetMaxLoadUseCase`) |

Implementación:

- **Sobrecarga:** superar la carga máxima en un período planificado se permite, con aviso.
- **Escenario sobre la planificación:** no se guarda nada. `ObservePlanningUseCase` evalúa cada período con el motor de #29, suponiendo aprobadas las asignaturas planificadas en períodos anteriores (`EligibilityEngine` con `assumedApproved`). Solo ofrece y acepta (`PlanSubjectsUseCase`) lo que cumple sus requisitos con ese supuesto. No hay excepciones (#34 descartado).

### Versión 16

Horarios por período académico real (§3.8, #37 y #38).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `schedule` | `id`, `student_program_id`, `academic_period_id`, `status`, `created_at`, `updated_at` | FK programa `RESTRICT`; período `CASCADE`. `UNIQUE(academic_period_id)`; índice en `student_program_id` |
| `schedule_block` | `id`, `schedule_id`, `subject_id?`, `title?`, `day_of_week`, `start_minute`, `end_minute`, `location?`, `instructor?`, `group_label?`, `created_at`, `updated_at` | FK horario y asignatura `CASCADE`. Índices en `schedule_id` y `subject_id` |

Implementación:

- **Un horario por período** (decisión del usuario), `provisional` o `confirmed`. Se crea provisional al añadir el primer bloque, o con el estado elegido al marcarlo (`SetScheduleStatusUseCase`).
- **Bloques:** una asignatura del plan del programa o una actividad con nombre. `day_of_week` va de 1 (lunes) a 7 (domingo), según ISO-8601. Las horas son minutos desde las 00:00, con `0 ≤ inicio < fin ≤ 1440`. SQLite no lleva `CHECK`: lo valida `ScheduleBlockValidator` en el dominio.
- **Solapamientos:** `ScheduleConflicts` (`domain/model`, pura). Dos bloques chocan si son del mismo día y sus intervalos se cruzan; si solo se tocan (uno termina cuando empieza el otro), no chocan. Se permite guardar con aviso (decisión del usuario), y el aviso se muestra con texto, no solo con color.
- **Pertenencia:** el período debe ser del programa, y un bloque solo se edita desde el período de su horario. La asignatura debe estar en el plan del programa; al editar se conserva la del bloque aunque haya salido del plan.
- **Borrados:**
  - Borrar el período borra su horario y sus bloques (`CASCADE`). El formulario del período avisa cuántos bloques se quitarán.
  - Borrar una asignatura personal borra sus bloques, como su planificación.
- **Sin efectos sobre el historial:** un horario nunca crea intentos ni planificación.

### Versión 17

Tareas, entregas y exámenes por programa (§3.9, #39 y #40).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `task` | `id`, `student_program_id`, `subject_id?`, `title`, `description?`, `due_date?` (día de época), `due_minute?`, `priority`, `status`, `completed_at?`, `created_at`, `updated_at` | FK programa `RESTRICT`; asignatura `SET NULL`. Índices en `(student_program_id, due_date)` y `subject_id` |
| `exam` | `id`, `student_program_id`, `subject_id?`, `title`, `exam_date?` (día de época), `start_minute?`, `location?`, `notes?`, `created_at`, `updated_at` | FK programa `RESTRICT`; asignatura `SET NULL`. Índices en `(student_program_id, exam_date)` y `subject_id` |

Implementación:

- **Fecha y hora locales, opcionales** (decisión del usuario). La hora se guarda en minutos desde las 00:00 y solo existe si hay fecha, así que una entrega «el viernes a las 23:59» no se desplaza si cambia la zona horaria. «Hoy» se calcula con la zona del dispositivo (`ZoneId`, inyectable).
- **Tarea:**
  - está pendiente o completada, con prioridad baja, media (por defecto) o alta;
  - completar guarda `completed_at`, y reabrir lo quita;
  - corregirla no cambia su estado.
- **Vencimiento** (`Task.isOverdue`): una tarea pendiente vence si su fecha ya pasó o si es hoy y su hora ya pasó. Sin hora, vence al terminar el día.
- **Agrupación** (`buildOrganizationOverview`, pura):
  - tareas: vencidas, próximas, sin fecha y completadas;
  - exámenes: próximos (incluidos los de hoy), sin fecha y pasados.
- **Asignatura opcional:** si se indica, debe estar en el plan del programa; al editar se conserva la que ya tenía. Borrar la asignatura deja la tarea o el examen sin asignatura (`SET NULL`), porque siguen teniendo sentido sin ella.
- **Pertenencia:** todas las consultas y operaciones se limitan al programa; una tarea o un examen de otro programa se trata como inexistente.
- **Sin efectos sobre el historial académico.** Los recordatorios quedan para #41.

### Versión 18

Recordatorios de tareas y exámenes (#41).

| Tabla | Columna nueva | Notas |
|---|---|---|
| `task` | `reminder_minutes` INTEGER, nulo | Minutos de antelación: 0 (a la hora), 60, 1440 o 10080. `NULL` = sin recordatorio |
| `exam` | `reminder_minutes` INTEGER, nulo | Igual que en `task` |

Implementación:

- **Uno por elemento** (decisión del usuario) y solo con fecha: el dominio rechaza un recordatorio sin fecha.
- **Cuándo avisar:** `ReminderRule` (pura) toma la fecha y la hora del elemento y resta la antelación. Si no tiene hora, cuenta como las 8:00 de ese día. Un aviso ya pasado no se programa, aunque el recordatorio se guarda.
- **Tarea completada:** su aviso se cancela; al reabrirla, se vuelve a programar si todavía no pasó.
- **Ajuste global** `reminders_enabled` (DataStore, activado por defecto): apagarlo cancela todos los avisos y encenderlo los rehace.
- **Consultas** `getTasksWithReminder` y `getExamsWithReminder`: abarcan todos los programas, porque los avisos llegan aunque el programa no sea el actual.

### Versión 19

Importación de documentos: datos de trabajo aislados del pensum (§3.10, #44).

| Tabla | Columnas | Restricciones |
|---|---|---|
| `imported_document` | `id`, `student_program_id`, `display_name`, `mime_type`, `size_bytes`, `source_uri?`, `retained_locally`, `created_at` | FK programa `CASCADE`; índice en `student_program_id` |
| `import_job` | `id`, `imported_document_id`, `status`, `started_at`, `finished_at?`, `error_code?` | FK documento `CASCADE`; índice en `imported_document_id` |
| `import_review` | `id`, `import_job_id`, `status`, `draft_format_version`, `draft_json`, `created_at`, `updated_at`, `confirmed_at?` | FK ejecución `CASCADE`. `UNIQUE(import_job_id)` |

Implementación:

- **Aislamiento:** ninguna consulta del plan lee estas tablas. Lo extraído solo pasa al pensum al confirmar, con un caso de uso transaccional (#50).
- **`CASCADE`:** son datos temporales. Descartar una importación borra el documento con sus ejecuciones y borradores, y el pensum no cambia.
- **Estados**, con claves en minúsculas:
  - ejecución: `running`, `succeeded`, `failed` o `cancelled`; solo una en curso puede terminar;
  - revisión: `in_review`, `confirmed` o `discarded`; solo una en revisión se edita o se cierra.
- **Errores:** `error_code` toma los códigos de IMPORT_PIPELINE §9 (`file_not_accessible`, `unsupported_format`, `protected_document`, `corrupt_document`, `no_extractable_text`, `ocr_unavailable`, `out_of_memory`, `validation_error`). No se guarda texto del documento en los errores.
- **Borrador:** `ImportDraftFormat` (data) lo serializa. `ExtractionResultValidator` (dominio) rechaza:
  - claves de período o asignatura repetidas o vacías;
  - requisitos que apuntan a una asignatura inexistente o con grupo menor que 1;
  - páginas fuera de rango;
  - advertencias de elementos inexistentes;
  - más de 2.000 asignaturas.

  Un borrador incoherente marca la ejecución como fallida (`validation_error`). Uno ilegible en la base se informa sin romper la app, y se puede reemplazar por uno válido.
- **Original:** por defecto no se conserva (`retained_locally = 0`). Guardarlo es decisión del usuario (#45).

### Versión 20

Requisito «cursar a la vez» (§7, #122). Las tablas no cambian: `requirement_condition.kind` admite `concurrent`, que el mapper lee y escribe como `RequirementKind.CONCURRENT`. La versión sube solo para proteger los respaldos: una versión anterior de la app no conoce el valor y, al restaurar, rechaza el respaldo por tener un esquema más nuevo.

