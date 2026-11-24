---
name: uniflow-database-design
description: Diseñar, revisar y evolucionar el modelo de datos local de UniFlow con Room y SQLite, preservando integridad académica, historial, migraciones y privacidad. Usar cuando se creen o modifiquen entidades, relaciones, DAO, índices, consultas o migraciones.
---

# UniFlow — Skill de diseño de base de datos

## Propósito

Esta skill guía el diseño y la evolución de la persistencia local de UniFlow. Adapta principios útiles de un documento de modelado relacional de otro proyecto, pero no reutiliza su esquema, entidades, motor PostgreSQL ni convenciones específicas de Laravel.

La fuente de verdad personal de UniFlow es Room sobre SQLite en el dispositivo. No diseñar el modelo como si existiera un backend multiusuario.

## 1. Fuentes de decisión

Antes de diseñar o modificar datos:

1. Leer `CLAUDE.md`.
2. Leer `docs/DATABASE_SCHEMA.md`.
3. Consultar `docs/ARCHITECTURE.md` y `docs/PRODUCT_SPEC.md` cuando afecten la decisión.
4. Consultar `docs/IMPLEMENTATION_ROADMAP.md` para no adelantar funcionalidades fuera de alcance.
5. Inspeccionar las entidades, DAOs, base Room, migraciones y pruebas existentes.

Si esta skill contradice los documentos del producto, no elegir silenciosamente. Identificar el conflicto y solicitar o proponer una decisión explícita.

`docs/DATABASE_SCHEMA.md` es el documento dueño del modelo concreto. Esta skill define cómo diseñarlo y revisarlo; no sustituye el esquema.

## 2. Principios de modelado

- Preferir un modelo relacional normalizado y explícito.
- Cada tabla debe representar una entidad o relación con responsabilidad clara.
- Evitar duplicar información derivable salvo que exista una razón de rendimiento documentada.
- Usar claves primarias estables. Para entidades locales, UUID/String puede ser apropiado; elegir una convención consistente con el esquema existente.
- No usar nombres, códigos visibles o posiciones de lista como claves primarias.
- Definir restricciones `NOT NULL`, `UNIQUE`, `CHECK` e índices cuando el motor y Room lo permitan.
- Declarar las claves foráneas explícitamente en `@Entity(foreignKeys = ...)`.
- Indexar claves foráneas y columnas utilizadas con frecuencia en filtros, ordenamientos o búsquedas.
- No crear índices especulativos: justificar cada índice por una consulta o restricción real.
- Modelar estados mediante enums de Kotlin y una representación persistida estable. No depender del ordinal de un enum; usar conversión explícita o `TypeConverter` estable.
- Guardar fechas con una representación uniforme y documentada, preferiblemente epoch millis UTC o ISO-8601 normalizado. La zona horaria de presentación no debe alterar el instante almacenado.
- Evitar tipos o características exclusivos de PostgreSQL que SQLite no soporte.
- No introducir relaciones polimórficas genéricas si relaciones tipadas y claves foráneas explícitas resuelven el caso.

## 3. Reglas académicas que el esquema debe preservar

Estas separaciones son invariantes del dominio:

- `Curriculum` representa la definición del plan de estudios.
- `CurriculumPeriod` representa la ubicación original dentro del currículo.
- `CurriculumSubject` vincula una materia con su ubicación curricular.
- `StudentProgram` representa el programa académico que cursa una persona.
- `StudentCurriculum` representa el currículo adoptado por ese programa.
- `AcademicPeriod` representa el período real en el que estudia.
- `AcademicRecord` representa el estado académico consolidado de una materia en el programa.
- `CourseAttempt` representa cada intento individual.
- `PlannedCourse` representa una intención futura, no una matrícula ni un intento real.

No fusionar estas entidades por comodidad.

### Historial de intentos

- Cada intento debe ser independiente y conservarse.
- Una aprobación posterior no debe sobrescribir ni borrar un intento reprobado anterior.
- El estado consolidado no reemplaza el historial.
- Las materias repetidas deben poder vincularse a la misma materia del currículo sin perder sus intentos.
- Definir explícitamente cómo se calcula el estado consolidado y qué ocurre con retiros, equivalencias, convalidaciones y excepciones.
- No inferir reglas académicas no confirmadas por los documentos del proyecto.

### Currículo y período académico

- El período original de una materia en el currículo no debe cambiar porque el estudiante la curse más tarde.
- Un período real de matrícula/estudio no debe reutilizarse como período curricular.
- La modalidad (diurna, sabatina, virtual, etc.) no debe confundirse con la estructura del currículo (semestre, trimestre, bloques, etc.).
- Los currículos personalizados no deben modificar el catálogo global.

### Prerrequisitos y correquisitos

- No almacenar reglas AND/OR como una cadena libre que luego sea imposible validar.
- Representar grupos, operadores y referencias de forma estructurada.
- Validar referencias inexistentes y ciclos cuando corresponda.
- Las excepciones deben ser explícitas, configurables y trazables.
- Probar reglas con combinaciones AND, OR, materias equivalentes, intentos fallidos y excepciones.

## 4. Relaciones y borrado

Para cada relación, documentar cardinalidad y política de borrado:

- `CASCADE`: solo cuando el hijo no tenga sentido sin el padre y su eliminación sea segura.
- `RESTRICT` / `NO ACTION`: cuando borrar el padre podría destruir historial o referencias académicas.
- `SET NULL`: cuando la referencia sea opcional y el registro hijo deba conservarse.

Room/SQLite utiliza acciones de claves foráneas compatibles con SQLite; comprobar el comportamiento real y cubrirlo con pruebas.

No aplicar `CASCADE` indiscriminadamente. En particular, revisar cuidadosamente relaciones de programas, currículos adoptados, registros académicos e intentos.

Si una entidad se archiva o deja de estar disponible en el catálogo, preservar las referencias históricas del estudiante. No eliminar datos personales o académicos por una actualización del catálogo.

## 5. Transacciones y consistencia

Usar `@Transaction` o transacciones explícitas para operaciones que deban ser atómicas, por ejemplo:

- Crear un programa y asociar su currículo.
- Registrar un intento y recalcular el estado académico consolidado.
- Confirmar un currículo importado y crear sus materias y relaciones.
- Restaurar un respaldo después de validar todos sus componentes.
- Aplicar una migración de datos que actualice varias tablas relacionadas.

Evitar estados parciales. Si una operación falla, los datos deben quedar como estaban antes de iniciarla.

No ejecutar trabajo pesado de OCR, análisis documental o cálculo complejo dentro de una transacción de base de datos.

## 6. Auditoría e historial: no confundir conceptos

UniFlow necesita conservar historial académico como parte del dominio, especialmente `CourseAttempt`. Eso no significa que deba copiar un sistema genérico de auditoría de un backend.

Antes de crear una tabla de auditoría, preguntar:

- ¿Es un requisito funcional del producto?
- ¿Qué actor o evento se necesita conservar?
- ¿Qué datos personales podrían quedar registrados?
- ¿Cuánto tiempo deben conservarse?
- ¿Puede resolverse mediante historial de dominio?

No registrar indiscriminadamente valores antiguos y nuevos de todos los campos. Evitar guardar contenido sensible de documentos, tokens, secretos o datos innecesarios en logs.

## 7. Consultas, DAO e índices

Para cada DAO:

- Definir operaciones orientadas a casos de uso, no exponer acceso arbitrario a toda la base.
- Usar `Flow` para datos observables y `suspend` para operaciones puntuales.
- Evitar consultas N+1 al recuperar programas, currículos, materias e historial.
- Usar `@Transaction` para relaciones que requieran lecturas consistentes.
- Paginación cuando las listas puedan crecer.
- Añadir índices para claves foráneas y consultas frecuentes.
- Verificar planes de consulta solo cuando exista un problema medible o una consulta crítica.

Las consultas deben respetar el `studentProgramId` y demás límites de pertenencia para evitar mezclar datos entre programas académicos del mismo perfil.

## 8. Migraciones Room y compatibilidad

La base de datos contiene información académica del usuario. Preservarla tiene prioridad sobre la comodidad de desarrollo.

- Incrementar `version` de Room al cambiar el esquema.
- Crear migraciones explícitas y deterministas.
- No usar `fallbackToDestructiveMigration()` como solución a errores de esquema.
- No borrar ni recrear tablas con datos reales sin una estrategia de preservación aprobada.
- Para cambios complejos, crear tablas nuevas, copiar/transformar datos, verificar conteos y relaciones, y retirar las antiguas solo cuando sea seguro.
- Mantener migraciones anteriores mientras existan instalaciones que puedan necesitarlas.
- Probar migraciones desde las versiones soportadas, no solo desde una base vacía.
- Incluir datos nulos, valores desconocidos de enums, duplicados potenciales y registros huérfanos en los casos de prueba.
- Si una migración no puede preservar los datos, detenerse y explicar el riesgo antes de implementarla.

Pruebas recomendadas:

- Migración desde la versión anterior.
- Conservación de filas y claves.
- Integridad de relaciones.
- Restricciones únicas y de nulidad.
- Consultas DAO después de migrar.
- Comportamiento de datos antiguos cuando se agregan nuevos estados o campos.

## 9. Respaldo y restauración

El respaldo es una copia portable de los datos locales, no sincronización.

- Respetar `docs/CATALOG_AND_BACKUP.md`.
- Incluir versión de esquema, manifiesto, integridad y archivos adjuntos requeridos.
- Considerar WAL/checkpoint y obtener una copia consistente de SQLite.
- Validar completamente antes de reemplazar datos actuales.
- No destruir la base existente si el archivo está corrupto, incompleto o no es compatible.
- Informar claramente qué se restaurará y qué podría reemplazarse.
- No exportar secretos ni datos que no sean necesarios.
- Probar respaldos con restauración real, no solo comprobar que el ZIP se creó.

## 10. Privacidad y seguridad local

- Guardar los datos personales en el almacenamiento privado de la aplicación.
- No asumir que el hecho de ser local elimina la necesidad de proteger datos.
- No imprimir datos académicos personales en logs.
- Evitar permisos amplios de almacenamiento; usar Storage Access Framework para archivos elegidos por el usuario.
- No enviar datos a servicios externos sin consentimiento explícito.
- No incluir claves API privadas en el APK.
- Documentar el impacto de desinstalar la aplicación: los datos privados locales pueden eliminarse si no hay respaldo.
- No usar datos reales del usuario en fixtures, pruebas, capturas o repositorios.

## 11. Flujo obligatorio para cambios de base de datos

### Antes de editar

1. Leer los documentos fuente.
2. Inspeccionar entidades, DAOs, base Room, converters, migraciones y pruebas.
3. Ejecutar `git status` y proteger cambios locales.
4. Identificar tablas y relaciones afectadas.
5. Explicar impacto sobre datos existentes y compatibilidad.
6. Definir pruebas de integridad y migración.
7. Señalar decisiones no resueltas.

### Durante la implementación

1. Cambiar el esquema con el menor alcance coherente.
2. Actualizar entidades, converters, DAOs y repositorios relacionados.
3. Añadir migración no destructiva.
4. Actualizar pruebas de base de datos y dominio.
5. Actualizar `docs/DATABASE_SCHEMA.md` si cambia el modelo.
6. No introducir backend, sincronización ni dependencias externas por conveniencia.

### Al terminar

Informar:

- Entidades y relaciones modificadas.
- Restricciones e índices añadidos o cambiados.
- Migración creada y versiones cubiertas.
- Pruebas ejecutadas y resultados reales.
- Riesgos, decisiones pendientes y revisión manual requerida.

No afirmar que la migración funciona si no se ejecutó la prueba correspondiente.

## 12. Checklist de revisión

- [ ] El diseño responde a un requisito documentado.
- [ ] No duplica conceptos del dominio.
- [ ] Se preserva la separación entre currículo, período real, registro e intento.
- [ ] Las claves foráneas y políticas de borrado están justificadas.
- [ ] Las columnas consultadas frecuentemente tienen índices apropiados.
- [ ] Los estados se almacenan de forma estable.
- [ ] Las operaciones multi-tabla son transaccionales.
- [ ] Las migraciones preservan datos existentes.
- [ ] Hay pruebas de integridad y migración pertinentes.
- [ ] No se introdujo una dependencia de backend o nube.
- [ ] No se filtran datos personales en logs ni respaldos.
- [ ] `docs/DATABASE_SCHEMA.md` refleja el esquema real.
