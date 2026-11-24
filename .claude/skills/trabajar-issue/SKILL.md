---
name: trabajar-issue
description: Usar al planear, implementar o retomar un issue de GitHub de UniFlow (por ejemplo, "trabaja el issue #N", "planea el #N" o "prepara el PR del #N"). Cubre lectura del issue, revisión de documentación y skills del área, planificación, rama, implementación, pruebas, commits y apertura del PR sin fusionarlo.
---

# Trabajar un issue de UniFlow

Procedimiento para trabajar issues del repositorio de UniFlow. La fuente de verdad del flujo de contribución es `docs/GITHUB_WORKFLOW.md`; el alcance y las reglas del producto se encuentran en `docs/PROJECT_DEFINITION.md`, `docs/PRODUCT_SPEC.md` y los documentos especializados. Esta skill organiza el proceso y establece cómo aplicarlo al proyecto Android local-first.

## 1. Entender el issue

1. Leer el issue completo y todos sus comentarios: `gh issue view N --comments`. Los comentarios pueden modificar el alcance o registrar decisiones posteriores.
2. Revisar los PR relacionados, incluidos los fusionados y abiertos: `gh pr list --state all --search "N"`. Comprobar qué parte del trabajo ya se implementó y si existe un PR abierto del mismo issue.
3. Leer solo las secciones documentales pertinentes. Usar `grep -n "^#"` para localizar encabezados antes de abrir documentos extensos:
   - definición, alcance o reglas funcionales: `docs/PROJECT_DEFINITION.md` y `docs/PRODUCT_SPEC.md`;
   - arquitectura, capas o dependencias: `docs/ARCHITECTURE.md`;
   - entidades, relaciones, consultas o migraciones: `docs/DATABASE_SCHEMA.md` y la skill `database-design`, si está instalada;
   - importación de documentos: `docs/IMPORT_PIPELINE.md`;
   - catálogo, contribuciones, exportación o restauración: `docs/CATALOG_AND_BACKUP.md`;
   - interfaz, tema, componentes o accesibilidad: `docs/DESIGN_SYSTEM.md`;
   - fases y dependencias de implementación: `docs/IMPLEMENTATION_ROADMAP.md`;
   - proceso GitHub: `docs/GITHUB_WORKFLOW.md`;
   - continuidad, decisiones y estado de trabajo: `docs/PROJECT_WORKFLOW_AND_STATUS.md`.
4. Leer `CLAUDE.md` y las reglas del área que correspondan. Comprobar si existen reglas adicionales en `.claude/rules/`, `.claude/skills/` u otra ubicación documentada por el repositorio; no asumir que existen.
5. Cargar las skills especializadas pertinentes si están disponibles. No inventar nombres, rutas ni capacidades de skills inexistentes.
6. Inspeccionar el estado real del repositorio: `git status --short --branch`, rama actual, cambios sin commit, configuración Gradle y estructura afectada. No sobrescribir trabajo local del usuario.

## 2. Planificar antes de implementar

Cuando el usuario pida planificación, o el issue tenga decisiones relevantes, presentar un plan breve (idealmente no más de 15 líneas).

El plan debe incluir:
- objetivo y alcance exacto del issue;
- archivos o áreas que probablemente se modificarán;
- decisiones técnicas no documentadas, marcadas explícitamente;
- riesgos para datos existentes, migraciones, privacidad o compatibilidad;
- pruebas necesarias;
- división en PR, solo si el tamaño o la independencia de los cambios lo justifica.

No repetir documentación existente. Si hay una contradicción entre issue y documentación, señalarla y pedir resolución. No inventar reglas académicas ni cambiar el alcance para completar el trabajo.

**Aprobación:** si el usuario solicita únicamente un plan, no escribir código. Si pide implementar, puede ejecutarse el trabajo después de inspeccionar y presentar un plan breve, salvo que exista una decisión crítica, ambigüedad de producto o riesgo de pérdida de datos que requiera confirmación.

**Tamaño de PR:** por defecto, un PR por issue. Dividir solo si el cambio es demasiado grande o contiene partes realmente independientes. Evitar una cadena de PR apilados: cuando un PR dependa de otro, explicar la dependencia y acordar el flujo antes de continuar.

## 3. Rama y estado de Git

1. Antes de cambiar de rama, revisar cambios locales y confirmar que no se perderá trabajo.
2. Usar la rama base definida por `docs/GITHUB_WORKFLOW.md` y comprobar que está actualizada con el remoto.
3. Crear una rama descriptiva y asociada al issue. Seguir el formato documentado por el repositorio; si no existe uno, usar:
   - `feature/N-descripcion-corta`
   - `fix/N-descripcion-corta`
   - `chore/N-descripcion-corta`
   - `docs/N-descripcion-corta`
4. Describir la rama en español, en kebab-case y sin nombres de herramientas de IA.
5. No crear ramas sobre una rama de trabajo anterior sin entender primero su relación con `main` y los PR existentes.
6. No hacer `reset --hard`, `clean -fd`, rebase destructivo ni operaciones que descarten cambios del usuario sin autorización explícita.

## 4. Implementar

- Seguir `CLAUDE.md`, la documentación vigente y las skills del área.
- Mantener la arquitectura y convenciones existentes; no introducir una nueva librería, módulo Gradle o patrón arquitectónico sin justificarlo.
- Respetar el enfoque local-first: las funciones esenciales no deben adquirir dependencias de backend, cuenta, nube o conexión a Internet por conveniencia.
- Mantener Room/SQLite como fuente de verdad de los datos personales cuando el cambio afecte persistencia.
- No usar DataStore para entidades relacionales o datos académicos que deban consultarse y relacionarse.
- Preservar la separación entre plan curricular, período académico real, historial de intentos y asignaturas planificadas.
- No sobrescribir intentos académicos anteriores ni convertir una planificación en un registro de cursado.
- Toda modificación del esquema Room debe incluir una migración compatible y pruebas. Nunca usar `fallbackToDestructiveMigration` para resolver una migración de datos de usuario.
- Ejecutar operaciones que modifiquen varias entidades relacionadas dentro de transacciones apropiadas.
- Para importaciones, conservar revisión y confirmación humana antes de persistir resultados definitivos.
- No transmitir datos personales, documentos o información académica a servicios remotos sin consentimiento explícito y sin que el alcance lo requiera.
- No incluir secretos, tokens ni claves privadas en el repositorio o APK.
- Mantener la interfaz accesible, coherente con `docs/DESIGN_SYSTEM.md` y funcional en dispositivos modestos.
- Añadir pruebas para reglas de negocio nuevas y casos límite. Priorizar integridad de datos, requisitos académicos, permisos, validaciones y errores de restauración.
- Actualizar documentación cuando el issue cambie una decisión, regla de negocio, contrato, esquema o comportamiento observable.

## 5. Validación y pruebas

1. Inspeccionar `./gradlew tasks` o la configuración del proyecto si no se conoce el conjunto de tareas disponible. No asumir nombres de variantes, módulos o tareas.
2. Ejecutar primero las pruebas más acotadas relacionadas con el cambio: pruebas unitarias, de repositorio/Room o de UI según corresponda.
3. Para cambios en persistencia, validar como mínimo:
   - creación y consulta de datos;
   - claves foráneas y restricciones relevantes;
   - transacciones;
   - migración desde el esquema anterior;
   - conservación de datos existentes.
4. Para cambios en reglas académicas, cubrir escenarios válidos, inválidos y límites; incluir intentos repetidos, períodos distintos y requisitos AND/OR cuando correspondan.
5. Para UI, comprobar estados de carga, vacío, error y contenido; considerar escalado de texto, accesibilidad y tamaños de pantalla pertinentes.
6. Para importación y respaldo, probar archivos incompletos o malformados, resultados ambiguos y restauraciones inválidas sin pérdida de los datos actuales.
7. Ejecutar `./gradlew test` y las tareas de compilación pertinentes cuando el alcance y el entorno lo permitan. Para cambios Android, usar la variante/tarea existente, por ejemplo `./gradlew assembleDebug`, solo si está configurada.
8. No instalar Android Studio, SDKs, emuladores o dependencias pesadas sin necesidad y autorización. Si falta una herramienta, reportarlo y separar lo que sí pudo validarse.
9. No afirmar que una prueba, compilación o validación pasó si no se ejecutó realmente. Registrar comandos y resultados relevantes.
10. No ejecutar suites completas repetidamente entre cambios pequeños si una validación acotada ofrece feedback suficiente. Antes del PR, ejecutar el conjunto final proporcional al riesgo y a lo establecido en `docs/GITHUB_WORKFLOW.md`.

## 6. Commits

- Hacer commits pequeños, coherentes y revisables.
- Usar Conventional Commits con descripción en español: `feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`.
- Incluir el número del issue cuando la convención del repositorio lo establezca.
- No incluir archivos temporales, salidas de compilación, secretos, datos personales ni cambios ajenos al issue.
- No agregar `Co-Authored-By` ni atribuciones a herramientas de IA en commits, issues o PR.
- No modificar la identidad Git global del usuario. Si la identidad local del repositorio no está configurada correctamente, informar antes de cambiarla.

## 7. Pull request

1. Revisar `git diff`, `git status` y el historial de commits para confirmar que el PR contiene únicamente el alcance acordado.
2. Hacer push de la rama y abrir el PR con `gh pr create`, utilizando `.github/pull_request_template.md` si existe.
3. Relacionar el issue con `Closes #N` cuando el PR complete todo el trabajo. Si es parcial, usar `Refs #N` y explicar qué queda pendiente.
4. El cuerpo debe incluir:
   - resumen del cambio;
   - decisiones técnicas relevantes;
   - documentos actualizados;
   - pruebas realmente ejecutadas y su resultado;
   - validaciones pendientes o limitaciones del entorno;
   - pasos manuales para revisar la funcionalidad, cuando corresponda.
5. Si el PR es parcial, incluir una sección breve con el trabajo que queda pendiente.
6. Nunca fusionar el PR, cambiar reglas de protección ni modificar permisos del repositorio salvo solicitud y autorización explícitas del usuario.
7. Las correcciones posteriores a revisión deben validarse según el área afectada; no repetir automáticamente toda la suite si solo se modificó documentación, pero tampoco omitir pruebas cuando cambie código o persistencia.

## 8. Reporte final

Entregar un reporte breve con:

- qué se implementó y qué quedó fuera;
- rama y commits creados;
- enlace del PR, si se abrió;
- pruebas, compilaciones y validaciones realmente ejecutadas;
- validaciones que no pudieron ejecutarse y por qué;
- archivos de documentación actualizados;
- decisiones nuevas tomadas o pendientes de aprobación;
- riesgos o siguientes pasos concretos.

No declarar el issue terminado si quedan requisitos del alcance sin implementar. Diferenciar claramente entre implementación completada, pruebas ejecutadas y revisión pendiente.

## 9. Principios no negociables de UniFlow

- La información personal del estudiante permanece local por defecto.
- No introducir backend, cuentas o sincronización obligatoria.
- No perder ni sobrescribir el historial de intentos académicos.
- No confundir el período original del plan con el período real cursado.
- No confundir una asignatura planificada con una asignatura cursada.
- No aceptar como verificados datos extraídos automáticamente o contribuciones de catálogo sin revisión.
- No realizar migraciones destructivas ni restauraciones que puedan borrar datos sin validación.
- No inventar decisiones de producto cuando la documentación o el issue no las especifican.
