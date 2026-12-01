# UniFlow — Plan de trabajo en GitHub

**Proyecto:** UniFlow  
**Versión:** 1.0  
**Estado:** Propuesta inicial adaptable al repositorio

Este documento define cómo organizar el trabajo de UniFlow en GitHub: etiquetas, milestones, issues, ramas, commits, pull requests y automatización. Está pensado para el desarrollador del proyecto y para agentes de programación como Claude Code.

> Este documento adapta el plan de trabajo de referencia a UniFlow. No traslada tecnologías, comandos ni criterios propios de Laravel, Filament, Pest o Pint.

---

## 1. Repositorio y estructura

- Rama principal: `main`.
- La rama `main` debe mantenerse estable. Se recomienda integrar cambios mediante pull requests, incluso si el proyecto tiene un único desarrollador.
- No se deben subir secretos, claves privadas, archivos locales de configuración, credenciales, datos personales reales ni artefactos generados.
- Mantener `CLAUDE.md` en la raíz y la documentación técnica en `docs/`.
- El repositorio debe incluir instrucciones reproducibles para preparar el entorno y ejecutar las validaciones disponibles.
- Antes de cambiar la estructura del repositorio, revisar su estado, ramas, archivos sin seguimiento y cambios locales.

Estructura documental recomendada:

```text
UniFlow/
├── CLAUDE.md
├── docs/
│   ├── README.md
│   ├── PRODUCT_SPEC.md
│   ├── ARCHITECTURE.md
│   ├── DATABASE_SCHEMA.md
│   ├── IMPLEMENTATION_ROADMAP.md
│   ├── IMPORT_PIPELINE.md
│   ├── CATALOG_AND_BACKUP.md
│   ├── AI_DEVELOPMENT_RULES.md
│   └── GITHUB_WORKFLOW.md
└── .github/
    ├── ISSUE_TEMPLATE/
    │   ├── feature.md
    │   ├── bug_report.md
    │   └── technical_task.md
    └── pull_request_template.md
```

Los nombres y la ubicación pueden ajustarse si el repositorio ya tiene una estructura establecida.

## 2. Etiquetas

Usar etiquetas consistentes y evitar crear sinónimos para el mismo concepto.

### Tipo

- `type: feature`
- `type: bug`
- `type: improvement`
- `type: technical`
- `type: documentation`
- `type: research`

### Área

- `area: android-ui`
- `area: navigation`
- `area: architecture`
- `area: database`
- `area: profile`
- `area: programs`
- `area: curriculum`
- `area: academic-records`
- `area: planning`
- `area: schedule`
- `area: tasks-exams`
- `area: import`
- `area: catalog`
- `area: backup-restore`
- `area: notifications`
- `area: testing`
- `area: build-release`
- `area: privacy-security`

### Prioridad y estado

- `priority: critical`
- `priority: high`
- `priority: medium`
- `priority: low`
- `status: blocked`
- `status: needs-decision`

Aplicar normalmente una etiqueta de tipo, una o más de área y una de prioridad. Las etiquetas de estado se usan solo cuando corresponda.

## 3. Milestones

Los milestones representan entregas coherentes, no necesariamente versiones publicables. Deben revisarse junto con `docs/IMPLEMENTATION_ROADMAP.md` antes de crear issues definitivos.

| # | Milestone | Objetivo |
|---|---|---|
| M1 | Base del proyecto | Entorno Android, estructura inicial, navegación y sistema visual base |
| M2 | Perfil y programas académicos | Perfil local y gestión de múltiples programas de estudio |
| M3 | Currículos y catálogo | Currículos oficiales o personalizados, períodos curriculares y materias |
| M4 | Historial y progreso académico | Registros académicos, intentos de materias, estados y reglas de prerrequisitos |
| M5 | Planificación y horarios | Períodos reales, planificación de carga académica y horarios |
| M6 | Actividades académicas | Tareas, exámenes, recordatorios y panel de seguimiento |
| M7 | Importación de documentos | Flujo local de importación, extracción, revisión humana y confirmación |
| M8 | Catálogo y respaldo | Contribuciones al catálogo, exportación, respaldo y restauración local |
| M9 | Estabilización y entrega | Accesibilidad, privacidad, rendimiento, pruebas, documentación y publicación |

**Regla:** no crear issues que contradigan el alcance vigente. La sincronización en la nube, cuentas obligatorias, backend, OCR remoto y servicios de IA de pago no forman parte de la base local-first del MVP.

## 4. Plantilla de issue

Cada issue debe ser pequeño y verificable. Si contiene varias entregas independientes, dividirlo.

Estructura esperada:

1. Contexto y problema.
2. Objetivo.
3. Referencias a requisitos y documentación.
4. Alcance incluido y excluido.
5. Criterios de aceptación verificables.
6. Pruebas requeridas.
7. Dependencias, riesgos y decisiones pendientes.

Los criterios deben describir el comportamiento observable, no imponer una implementación sin justificación. Por ejemplo, “los programas se conservan al cerrar y volver a abrir la aplicación” es preferible a “crear exactamente tres clases DAO”.

### Criterios de aceptación recomendados

Según el tipo de issue, considerar:

- [ ] El comportamiento solicitado funciona en el flujo indicado.
- [ ] Los datos se conservan correctamente en Room cuando corresponda.
- [ ] Se respetan las relaciones y reglas definidas en `DATABASE_SCHEMA.md`.
- [ ] Se contemplan estados vacíos, errores y casos límite relevantes.
- [ ] Se agregaron o actualizaron pruebas pertinentes.
- [ ] No se introdujeron dependencias o servicios externos innecesarios.
- [ ] Se actualizó la documentación afectada.
- [ ] Las validaciones ejecutadas finalizaron correctamente, o se documentó por qué no pudieron ejecutarse.

No exigir una prueba de UI, instrumentada o de integración si no corresponde al cambio. No afirmar que una validación pasó si no se ejecutó.

## 5. Flujo de ramas y commits

### Ramas

Crear ramas descriptivas desde `main`:

```text
feature/25-multiple-programs
fix/41-curriculum-period-order
chore/8-gradle-configuration
docs/12-import-pipeline
test/33-academic-record-rules
```

Si una tarea no tiene issue:

```text
chore/<short-description>
```

No reutilizar una rama para tareas independientes. Antes de crearla, comprobar el estado de Git y no sobrescribir cambios del usuario.

### Commits

Usar Conventional Commits:

```text
feat: add multiple academic programs
fix: preserve failed course attempts
refactor: separate curriculum and academic periods
test: cover prerequisite evaluation
docs: clarify local backup workflow
chore: update android build configuration
```

Los commits deben ser pequeños, describir el cambio real y no incluir archivos temporales, secretos o datos personales.

## 6. Pull requests

Cada pull request debe:

- Explicar el problema y la solución.
- Referenciar el issue (`Closes #N` cuando lo complete; `Refs #N` si es parcial).
- Indicar los cambios relevantes en datos, arquitectura, dependencias o navegación.
- Enumerar las pruebas y comandos ejecutados, con sus resultados reales.
- Declarar riesgos, limitaciones y tareas pendientes.
- Incluir capturas o grabaciones cuando el cambio visual lo amerite.
- No fusionarse automáticamente por un agente.

Si un issue requiere varios PR, usar `Refs #N` en los intermedios y `Closes #N` únicamente en el que complete el trabajo.

Los PR deben salir de `main`; evitar PR apilados salvo que exista una razón técnica documentada. Se recomienda squash merge para mantener un historial legible.

## 7. Tablero de GitHub Projects

Columnas sugeridas:

1. Backlog
2. Ready
3. In progress
4. In review
5. Done

Un issue solo pasa a `Ready` cuando tiene objetivo, alcance y criterios de aceptación suficientemente claros. Los bloqueos y decisiones pendientes deben quedar explícitos.

## 8. Validación técnica

Las validaciones deben ajustarse a las herramientas y tareas realmente presentes en el repositorio. Como referencia:

- Compilación: `./gradlew assembleDebug` (si existe el wrapper y la variante).
- Pruebas unitarias: `./gradlew test`.
- Pruebas instrumentadas: `./gradlew connectedAndroidTest` solo si hay dispositivo o emulador disponible.
- Lint: ejecutar la tarea configurada por el proyecto, por ejemplo `./gradlew lint`.

No asumir que todas las tareas existen ni instalar herramientas pesadas para resolver una validación menor. Revisar `./gradlew tasks` cuando sea necesario. Registrar versión de JDK, Gradle, Android Gradle Plugin y SDK si afectan el resultado.

GitHub Actions puede ejecutar comprobaciones reproducibles en cada pull request. Configurarlo después de confirmar que el proyecto compila en un entorno limpio y que las tareas seleccionadas son compatibles con CI. No añadir workflows que reporten éxito sin ejecutar validaciones reales.

### 8.1 Releases: siempre con el catálogo

Cada release debe incluir **obligatoriamente** el catálogo de pensums. Esos datos no están en el repositorio: viven en `catalog-local/`, en la raíz del proyecto, ignorada por git, y Gradle los incluye en el APK al compilar (CATALOG_AND_BACKUP §1). Un APK compilado sin esa carpeta (por ejemplo, por la CI o desde un clon del repositorio) sale con el catálogo vacío y **no se publica**.

Procedimiento:

1. Subir `versionCode` y `versionName` en `app/build.gradle.kts` con un PR y fusionarlo.
2. Comprobar que existe `catalog-local/assets/catalog/catalog_manifest.json`. Si falta, restaurarla desde la copia del mantenedor, guardada fuera del repositorio.
3. Comprobar que la llave de firma está configurada (ver «Firma» más abajo).
4. Compilar desde `main`, en la máquina que tiene `catalog-local/` y la llave, el APK **release** firmado y reducido con R8: `./gradlew assembleRelease`. El resultado queda en `app/build/outputs/apk/release/app-release.apk`. **No se publica el APK `debug`**: es más lento, ocupa más y expone actividades de herramientas (ARCHITECTURE §11.1 y §12.1).
5. Verificar el APK antes de publicarlo:
   - que contiene `assets/catalog/` con los archivos del manifiesto local (`unzip -l`);
   - que no contiene nada más de `catalog-local/`;
   - que la versión es la nueva (`aapt2 dump badging`);
   - que está firmado con la llave de UniFlow: `apksigner verify --print-certs` muestra `CN=ChristopherMendoz, O=UniFlow` y la huella SHA-256 `a76f18db…f066`;
   - instalarlo en un teléfono y recorrer las pantallas principales.
6. Copiarlo con el nombre **`UniFlow.apk`** (sin versión en el nombre; la versión va en el tag y en el título de la release). Crear el tag anotado `vX.Y.Z[-pre]` sobre ese commit y la release «UniFlow X.Y.Z» con el APK y su SHA-256 en las notas. Las versiones estables (sin `-pre`) no se marcan como pre-release.
7. Si cambió el catálogo, subir su `catalogVersion` y actualizar la copia del mantenedor.

**Firma (#62).** La llave y sus contraseñas nunca van en el repositorio:
- **La llave:** `uniflow-release.jks` (PKCS12, alias `uniflow`) vive en la máquina del mantenedor, con una copia de seguridad fuera de ella.
- **Las contraseñas:** van en `~/.gradle/gradle.properties`, el de Gradle del usuario, no el del proyecto:

  ```properties
  uniflow.release.storeFile=/ruta/a/uniflow-release.jks
  uniflow.release.storePassword=…
  uniflow.release.keyAlias=uniflow
  uniflow.release.keyPassword=…
  ```

- **Sin esas propiedades** (en la CI o en un clon), `assembleRelease` genera un APK **sin firmar**, que no se publica.
- **Si se pierde la llave,** no se pueden publicar actualizaciones de la misma app.

**Cambio de firma desde las alfa.** Hasta `0.1.0-alpha.2` se publicaron APK `debug`, firmados con una llave de depuración. Android no actualiza una app firmada con otra llave. En las notas de la primera release firmada hay que indicar los pasos:
1. Exportar un respaldo en Ajustes.
2. Desinstalar la versión anterior.
3. Instalar la nueva.
4. Restaurar el respaldo.

Canal de publicación: **solo GitHub Releases** (decisión de #62). El `applicationId` definitivo es `com.uniflow.app`.

## 9. Instrucciones para Claude Code

Cuando se solicite trabajar en un issue:

1. Leer `CLAUDE.md` y los documentos técnicos pertinentes.
2. Consultar el issue completo, comentarios, etiquetas, milestone y dependencias.
3. Inspeccionar `git status`, rama actual, cambios locales y estructura del proyecto.
4. Confirmar que el issue coincide con el alcance y las decisiones vigentes.
5. Proponer un plan breve y señalar ambigüedades antes de editar.
6. Crear una rama solo después de verificar que hacerlo no pone en riesgo trabajo existente.
7. Implementar el alcance mínimo completo, sin introducir funcionalidades ajenas al issue.
8. Ejecutar únicamente validaciones disponibles y relevantes.
9. Actualizar documentación y pruebas cuando corresponda.
10. Preparar un resumen o pull request, pero no fusionar ni borrar ramas sin autorización explícita.

### Uso de GitHub CLI

Antes de operar:

```bash
gh auth status
gh repo view
```

No asumir propietario, nombre del repositorio, permisos ni disponibilidad de GitHub Projects. Verificar el repositorio activo y solicitar autorización antes de crear en lote issues, milestones, etiquetas, proyectos o workflows. No publicar cambios remotos sin una petición explícita.

### Comando de trabajo

El usuario puede solicitar:

> Trabaja el issue #N de UniFlow.

El agente debe seguir el flujo anterior. Si el issue contradice los documentos del proyecto, detenerse y explicar el conflicto en lugar de elegir silenciosamente una interpretación.

## 10. Reglas de mantenimiento

- `CLAUDE.md` contiene instrucciones operativas concisas; este documento contiene el flujo de GitHub.
- Los requisitos del producto pertenecen a `PRODUCT_SPEC.md`.
- Las decisiones de arquitectura pertenecen a `ARCHITECTURE.md`.
- El modelo de persistencia pertenece a `DATABASE_SCHEMA.md`.
- La secuencia de entregas pertenece a `IMPLEMENTATION_ROADMAP.md`.
- Si cambia una decisión, actualizar primero el documento dueño de esa decisión y después los issues afectados.
- No duplicar especificaciones completas dentro de issues: enlazar el documento y sección correspondiente.
