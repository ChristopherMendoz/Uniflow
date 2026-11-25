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
- `id`, `academicProgramId?`, `name`, `description?`, `isCustom`, `sourceStatus`

`CurriculumVersion`
- `id`, `curriculumId`, `versionLabel`, `effectiveFrom?`, `effectiveTo?`, `status`, `sourceRevision?`

`CurriculumPeriod`
- `id`, `curriculumVersionId`, `name`, `sequence`, `periodType`, `expectedDuration?`

`Subject`
- `id`, `code?`, `name`, `description?`, `defaultCredits?`, `defaultHours?`

`CurriculumSubject`
- `id`, `curriculumVersionId`, `subjectId`, `curriculumPeriodId?`, `displayOrder`, `creditsOverride?`, `notes?`

Una misma asignatura puede aparecer en distintos pensums. Los atributos específicos del pensum pertenecen a `CurriculumSubject`, no necesariamente a `Subject`.

### 3.3 Reglas curriculares
`CurriculumRequirement`
- `id`
- `curriculumVersionId`
- `targetCurriculumSubjectId`
- `requirementType` — prerequisite, corequisite, equivalent u otro tipo soportado
- `groupId`
- `operator` — AND/OR según modelo elegido
- `requiredCurriculumSubjectId?`
- `requiredSubjectId?`
- `minimumGrade?`
- `notes?`

El diseño definitivo debe permitir expresar grupos de requisitos AND/OR y equivalencias sin almacenar reglas como texto libre imposible de validar. Si se necesita una tabla de grupos (`RequirementGroup`), incorporarla. Evitar referencias ambiguas y verificar que las relaciones no creen ciclos inválidos.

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
- `curriculumVersionId?`
- `customCurriculumId?`
- `versionLabel`
- `adoptedAt`
- `isActive`

Regla: un programa debe tener una asociación curricular activa coherente. El pensum puede ser personalizado y no estar en el catálogo.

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

### 3.6 Seguimiento e historial
`AcademicRecord`
- `id`
- `studentProgramId`
- `subjectId?`
- `curriculumSubjectId?`
- `currentStatus`
- `finalGrade?`
- `creditsEarned?`
- `notes?`
- `updatedAt`

`CourseAttempt`
- `id`
- `academicRecordId`
- `academicPeriodId?`
- `attemptNumber`
- `status`
- `finalGrade?`
- `creditsAttempted?`
- `creditsEarned?`
- `startedAt?`
- `completedAt?`
- `withdrawalReason?`
- `notes?`
- `createdAt`

Cada intento es independiente. No sobrescribir un intento reprobado con el resultado de un intento posterior.

`CreditTransfer`
- `id`
- `studentProgramId`
- `targetSubjectId?`
- `sourceInstitution?`
- `sourceSubjectName?`
- `recognizedCredits?`
- `recognizedGrade?`
- `resolutionDate?`
- `notes?`

### 3.7 Planificación
`PlannedCourse`
- `id`
- `studentProgramId`
- `academicPeriodId?`
- `curriculumSubjectId?`
- `subjectId?`
- `status`
- `priority?`
- `notes?`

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
- `academicPeriodId?`
- `name`
- `isActive`
- `createdAt`
- `updatedAt`

`ScheduleBlock`
- `id`
- `scheduleId`
- `subjectId?`
- `plannedCourseId?`
- `dayOfWeek`
- `startMinute`
- `endMinute`
- `location?`
- `instructor?`
- `groupLabel?`

Validar `startMinute < endMinute` y detectar solapamientos. Permitir bloques sin materia para actividades generales si el producto lo requiere.

### 3.9 Organización
`Task`
- `id`
- `studentProgramId`
- `subjectId?`
- `title`
- `description?`
- `dueAt?`
- `priority`
- `status`
- `createdAt`
- `updatedAt`

`Exam`
- `id`
- `studentProgramId`
- `subjectId?`
- `title`
- `startsAt?`
- `location?`
- `notes?`

`Reminder`
- `id`
- `studentProgramId`
- `taskId?`
- `examId?`
- `scheduledAt`
- `status`
- `notificationKey?`

`GradeComponent`
- `id`
- `courseAttemptId`
- `name`
- `weight`
- `score?`
- `maxScore?`

La suma de pesos y la escala de calificación dependen de reglas institucionales; validar según configuración y no asumir siempre porcentajes sobre 100.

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
- `Task.studentProgramId` y `Task.dueAt`.

Restricciones:
- Unicidad de `attemptNumber` dentro de un `AcademicRecord`.
- Unicidad de secuencia dentro de una versión de pensum cuando corresponda.
- Evitar duplicar la misma asignatura en el mismo período curricular, salvo que el plan lo permita explícitamente.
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

## 7. Decisiones pendientes antes de cerrar entidades Room

El agente debe convertir este modelo lógico en entidades Room definitivas, revisando:
- Si las reglas AND/OR requieren tablas `RequirementGroup` y `RequirementCondition`.
- Si el pensum personalizado utiliza las mismas tablas de catálogo con `isCustom` o tablas separadas.
- Cómo modelar escala de notas, nota mínima y reglas de créditos por institución/programa.
- Si se necesita una tabla de historial de cambios para modificaciones manuales.
- Cómo versionar y validar el JSON temporal de importación.

No implementar todas las tablas futuras en la primera iteración si todavía no hay casos de uso. Mantener el modelo coherente y crear tablas por fases.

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

- **Archivar en lugar de borrar.** El DAO no ofrece borrado; archivar cambia `status` y conserva el programa y sus datos. `RESTRICT` impide que borrar el perfil elimine programas en cascada.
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

