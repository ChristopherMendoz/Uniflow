---
name: migracion-y-modelo
description: Usar al crear o modificar entidades Room, tablas SQLite, columnas, claves foráneas, índices, restricciones, relaciones, TypeConverters, DAO o migraciones de base de datos. También al cambiar el esquema existente o las reglas de persistencia de UniFlow.
---

# Migración y modelo de datos

`docs/DATABASE_SCHEMA.md` es la fuente de verdad del modelo de datos previsto para UniFlow. Antes de diseñar o modificar persistencia, consultar las secciones pertinentes de ese documento y contrastarlas con el esquema Room que existe realmente en el repositorio.

Documentación complementaria:
- `docs/ARCHITECTURE.md`: capas, responsabilidades y flujo de datos.
- `docs/PRODUCT_SPEC.md` y `docs/PROJECT_DEFINITION.md`: reglas funcionales y alcance del producto.
- `docs/IMPORT_PIPELINE.md`: persistencia y revisión de documentos importados.
- `docs/CATALOG_AND_BACKUP.md`: catálogo, exportación, respaldo y restauración.
- `docs/PROJECT_WORKFLOW_AND_STATUS.md`: decisiones y estado del proyecto, si está presente.

Si una entidad, relación o regla necesaria no está definida en la documentación ni en el código vigente, no inventarla silenciosamente. Identificar la decisión pendiente y pedir confirmación cuando afecte el comportamiento del producto o la integridad de los datos.

## 1. Antes de escribir

1. Leer `CLAUDE.md` y las secciones pertinentes de `docs/DATABASE_SCHEMA.md`.
2. Inspeccionar las entidades, DAO, relaciones, TypeConverters, `RoomDatabase`, versión del esquema y migraciones existentes.
3. Revisar el historial Git y el estado local. No sobrescribir cambios del usuario.
4. Buscar todos los usos de las entidades y campos que se modificarán: DAOs, repositorios, casos de uso, ViewModels, importación, exportación y pruebas.
5. Confirmar la versión real de Room y las convenciones del proyecto en Gradle. No asumir APIs o anotaciones de una versión distinta.
6. Identificar si la migración afecta datos personales existentes, historial académico, respaldos o compatibilidad con versiones anteriores.

**Nunca modificar una migración que ya haya sido aplicada, distribuida o incluida en una versión compartida.** Crear una migración nueva desde la versión anterior hacia la siguiente.

Si el proyecto todavía no tiene una base de datos desplegada ni migraciones aplicadas, documentar esa situación antes de simplificar el esquema. No asumir que una migración es descartable solo porque el desarrollo está en una etapa temprana.

## 2. Diseño relacional en Room y SQLite

- Mantener nombres de tablas y columnas explícitos y consistentes; preferir `snake_case` para nombres SQL y seguir el estilo Kotlin del proyecto para clases y propiedades.
- Declarar `tableName` explícito en `@Entity` cuando esa sea la convención del proyecto.
- Definir claves primarias estables y seguir el tipo de identificador ya adoptado en `DATABASE_SCHEMA.md` y el código. No cambiar entre `Long`, UUID u otro formato sin una decisión justificada.
- Declarar claves foráneas mediante `@ForeignKey` cuando corresponda, con una política explícita de borrado (`CASCADE`, `RESTRICT` o `SET_NULL`) según el significado de la relación.
- Añadir índices con `@Index` para claves foráneas y consultas frecuentes cuando corresponda. Usar índices únicos para reglas de unicidad que deban garantizarse también ante escrituras concurrentes.
- No confiar únicamente en validaciones de interfaz para mantener integridad.
- Definir nulabilidad y valores por defecto de forma coherente con el dominio. Evitar columnas opcionales que oculten estados ambiguos.
- Usar tablas de relación para relaciones muchos-a-muchos y definir sus claves e índices.
- Evitar duplicar datos derivados si pueden calcularse de forma segura; si se almacena una instantánea histórica, documentar por qué debe conservarse.
- Tener en cuenta las capacidades y limitaciones de SQLite y de la versión de Room utilizada. No trasladar directamente tipos, restricciones o sintaxis exclusivos de PostgreSQL.
- Las restricciones `CHECK`, `UNIQUE` y `FOREIGN KEY` deben declararse en Room cuando la API lo permita o implementarse mediante una migración compatible y verificable.
- No introducir relaciones polimórficas genéricas como sustituto de relaciones tipadas cuando el dominio permita definirlas explícitamente.

## 3. Invariantes del dominio académico

El modelo debe preservar las distinciones esenciales de UniFlow:

- `Curriculum` representa la definición del plan de estudios.
- `CurriculumPeriod` representa la ubicación original de una asignatura dentro del plan.
- `StudentProgram` representa la instancia del programa académico del estudiante.
- `StudentCurriculum` representa el plan adoptado por esa instancia.
- `AcademicPeriod` representa el período real en que el estudiante cursa asignaturas.
- `AcademicRecord` representa el estado académico consolidado de una asignatura dentro del programa del estudiante.
- `CourseAttempt` conserva cada intento realizado, incluidos reprobados, aprobados, retirados u otros estados definidos por el producto.
- `PlannedCourse` representa una asignatura futura planificada, no una matrícula ni un intento cursado.

Estas responsabilidades no deben fusionarse para reducir tablas o simplificar consultas.

Reglas:
- Una asignatura puede conservar su período original en el currículo aunque el estudiante la curse en otro período real.
- Los intentos anteriores no se sobrescriben al registrar un nuevo intento.
- El estado consolidado no sustituye el historial detallado de intentos.
- Una asignatura planificada no debe generar automáticamente un intento académico.
- Los prerrequisitos y correquisitos deben conservar la lógica AND/OR definida por el dominio; no reducirlos a una lista plana de códigos o textos.
- Los programas académicos del mismo estudiante deben mantener sus datos y progreso independientes.
- Los cambios personales a un currículo no deben modificar el catálogo global.
- No eliminar registros históricos por una cascada accidental. Revisar especialmente intentos, calificaciones, períodos y evidencias antes de elegir una regla de borrado.

Si el documento de esquema cambia o el código implementado se aparta de estas reglas, detenerse y explicar la discrepancia antes de introducir una modificación que altere su significado.

## 4. Relaciones, borrado y conservación histórica

- Elegir la política de borrado según el ciclo de vida real de cada entidad, no por conveniencia.
- Usar `CASCADE` solo cuando el registro dependiente carezca de significado independiente y su eliminación sea segura.
- Usar `RESTRICT` cuando borrar el padre pueda destruir historial o dejar referencias académicas inválidas.
- Usar `SET_NULL` únicamente cuando la relación sea opcional y el dato pueda conservar sentido sin el padre.
- No aplicar borrado lógico (`is_deleted`, `deleted_at`) a todas las tablas por defecto. Incorporarlo solo si existe un requisito de restauración, archivo o auditoría.
- No usar borrado físico para ocultar o corregir errores de estado cuando el dominio exige conservar el historial.
- Si se requiere archivar, definir qué consultas excluyen registros archivados y cómo se muestran o restauran.
- Revisar el comportamiento de las relaciones Room y las consultas `@Relation`: no asumir que Room aplica automáticamente reglas de borrado fuera de las restricciones reales de SQLite.

## 5. Enums, estados y TypeConverters

- Guardar valores estables y explícitos, no depender del ordinal de un enum Kotlin.
- Usar `TypeConverter` para convertir enums u otros tipos cuando sea necesario, siguiendo la convención existente.
- Definir una representación persistida estable, por ejemplo mediante una propiedad `dbValue`, si el proyecto adopta ese patrón.
- No renombrar ni reutilizar valores persistidos sin migración y estrategia de compatibilidad.
- Los estados deben corresponder al dominio documentado. No agregar estados solo para resolver una condición visual.
- Para valores desconocidos durante una importación o restauración, aplicar una política explícita de validación o compatibilidad; no convertirlos silenciosamente a un estado válido distinto.
- Mantener separadas las etiquetas de presentación y las claves persistidas. Las traducciones no deben alterar el valor almacenado.

## 6. Reglas de negocio y transacciones

- Las restricciones críticas deben protegerse en la base de datos siempre que sea posible y validarse también en la capa de dominio.
- Las validaciones de dominio deben estar fuera de los composables y no depender de mensajes o estados de interfaz.
- Reutilizar casos de uso o validadores existentes en lugar de duplicar reglas en ViewModels, repositorios y DAO.
- Los DAO deben encargarse de operaciones de persistencia; no convertirlos en el lugar único de las reglas académicas.
- Las operaciones que modifican varias entidades relacionadas deben ejecutarse en una transacción (`@Transaction` o `withTransaction`, según la arquitectura y versión de Room).
- Definir el comportamiento ante conflictos (`ABORT`, `IGNORE`, `REPLACE`, etc.) de forma consciente. Evitar `REPLACE` si puede borrar y recrear una fila, activar cascadas o perder datos relacionados.
- No ocultar errores de integridad capturándolos y devolviendo éxito aparente.
- Mantener consistencia entre Room, repositorios y modelos de dominio; evitar exponer entidades Room directamente a toda la interfaz si la arquitectura define modelos separados.

## 7. DAO y consultas

- Nombrar métodos según su intención (`observe...`, `get...`, `insert...`, `update...`, `delete...`) y seguir las convenciones existentes.
- Usar `Flow` para observación reactiva y funciones `suspend` para operaciones puntuales, según corresponda.
- Seleccionar solo los campos necesarios cuando una consulta no requiera la entidad completa.
- Añadir índices para filtros, ordenamientos y uniones frecuentes después de revisar los patrones reales de consulta.
- Evitar consultas N+1 y lecturas repetidas que puedan resolverse con una consulta o transacción.
- Usar paginación cuando los conjuntos de datos puedan crecer de forma importante.
- Revisar consultas que combinan programas académicos para garantizar que los resultados estén siempre delimitados por el `StudentProgram` correcto.
- No introducir SQL específico de otra base de datos sin comprobar su compatibilidad con SQLite.

## 8. Migraciones Room

- Incrementar la versión de `RoomDatabase` cuando cambie el esquema.
- Crear una migración explícita `Migration(X, Y)` para cada transición soportada.
- Mantener el historial de migraciones y la compatibilidad desde las versiones que el producto declara soportar.
- No editar migraciones publicadas ni cambiar su comportamiento retroactivamente.
- No usar `fallbackToDestructiveMigration()` ni mecanismos equivalentes para resolver errores de migración en datos personales.
- No borrar y recrear tablas con datos sin una estrategia de copia, transformación y verificación.
- Cuando se renombre una columna o tabla, copiar los datos de forma segura y revisar índices, claves foráneas, restricciones y vistas afectadas.
- Cuando se divida o combine una entidad, definir cómo se transforman todos los registros existentes y qué ocurre con los datos que no puedan mapearse.
- Mantener las migraciones pequeñas, deterministas y repetibles.
- Si Room genera esquemas exportados, mantenerlos versionados y actualizados según la configuración real del proyecto.
- No modificar manualmente los JSON de esquema exportado para simular una migración correcta; deben corresponder al esquema generado por Room.
- Probar cada ruta de migración soportada, no solo la creación de una base nueva.

## 9. Pruebas

Crear o actualizar pruebas para cubrir, según el cambio:

1. Creación del esquema y restricciones.
2. Inserción, actualización y consulta de las entidades afectadas.
3. Relaciones y reglas de borrado.
4. Unicidad, nulabilidad y valores inválidos.
5. Transacciones y rollback ante errores.
6. Conversión estable de enums y TypeConverters.
7. Consultas con múltiples programas del mismo estudiante.
8. Conservación del período original del currículo.
9. Conservación de todos los intentos académicos.
10. Separación entre asignaturas planificadas y cursadas.
11. Migración desde cada versión anterior soportada, comprobando que los datos se conservan.
12. Casos límite y registros históricos incompletos o antiguos.

Preferir pruebas de DAO/Room con una base de datos de prueba en memoria cuando sea apropiado. Para migraciones, usar las herramientas de testing de Room disponibles en la versión del proyecto (por ejemplo, `MigrationTestHelper` si está configurado).

No limitarse a comprobar que la migración no lanza una excepción: verificar valores, relaciones, índices y restricciones después de migrar.

## 10. Respaldo, restauración e importación

Cuando el cambio afecte exportación, restauración o importación:

- Consultar `docs/CATALOG_AND_BACKUP.md` y `docs/IMPORT_PIPELINE.md`.
- Mantener compatibilidad con la versión del formato de respaldo.
- Validar manifiesto, versión, hashes, archivos y referencias antes de reemplazar datos.
- Una restauración inválida o incompleta no debe dejar la base de datos actual parcialmente modificada.
- Tener en cuenta transacciones, WAL y consistencia al generar copias de SQLite.
- No asumir que un archivo importado es confiable ni que sus identificadores son únicos.
- No persistir automáticamente resultados ambiguos del OCR o de la extracción documental sin la revisión humana requerida.
- Probar restauración y recuperación ante errores, no solo el camino exitoso.

## 11. Seguridad y privacidad

- La base personal de UniFlow es local y privada por defecto.
- No agregar sincronización, telemetría, backend ni transmisión remota como efecto secundario de un cambio de esquema.
- No almacenar contraseñas, tokens ni secretos en tablas de la aplicación.
- Evitar registrar en logs documentos, datos personales o información académica sensible.
- Aplicar las protecciones de almacenamiento y exportación documentadas por el proyecto.
- Si una funcionalidad necesita acceso a archivos, usar los mecanismos Android autorizados y limitar el acceso a lo necesario.

## 12. Flujo de trabajo recomendado

1. Inspeccionar documentación, código, versión de Room, esquema y migraciones.
2. Explicar brevemente el cambio de modelo y su impacto en datos existentes.
3. Identificar decisiones pendientes y pedir confirmación si afectan reglas del producto.
4. Diseñar entidades, claves, relaciones, índices y migración antes de editar.
5. Implementar el cambio en la capa de persistencia y actualizar las capas dependientes.
6. Añadir pruebas de esquema, reglas y migración.
7. Ejecutar primero pruebas específicas y luego la validación final proporcional al riesgo.
8. Actualizar `docs/DATABASE_SCHEMA.md` y documentación relacionada en el mismo cambio.
9. Revisar el diff para detectar cambios destructivos, datos descartados o dependencias innecesarias.
10. Reportar archivos modificados, migraciones creadas, pruebas ejecutadas y limitaciones.

## 13. Lista de aceptación

Antes de considerar terminado un cambio, comprobar:

- [ ] El esquema sigue la documentación o la decisión nueva quedó aprobada y documentada.
- [ ] Las entidades y relaciones representan correctamente el dominio.
- [ ] Las claves foráneas, índices y restricciones están definidos.
- [ ] Las políticas de borrado no destruyen historial necesario.
- [ ] Los enums usan valores persistidos estables.
- [ ] Las reglas de negocio están protegidas fuera de la interfaz.
- [ ] Las operaciones relacionadas usan transacciones cuando corresponde.
- [ ] Existe migración no destructiva para cada versión soportada.
- [ ] Las pruebas verifican tanto el esquema como la conservación de datos.
- [ ] Se actualizó `docs/DATABASE_SCHEMA.md`.
- [ ] No se añadió una dependencia de backend, nube o cuenta obligatoria.
- [ ] El reporte distingue validaciones ejecutadas de las pendientes.
