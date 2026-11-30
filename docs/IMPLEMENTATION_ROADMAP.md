# UniFlow — Implementation Roadmap

**Versión:** 0.1  
**Objetivo:** construir una base sólida y funcional por incrementos verificables.

## Reglas de ejecución

- Implementar una fase a la vez.
- Antes de editar, inspeccionar el repositorio y describir su estado.
- No rehacer el proyecto si ya existe una estructura aprovechable.
- No introducir backend, autenticación cloud ni servicios de pago.
- No crear todas las pantallas con datos ficticios como sustituto de funcionalidad.
- Cada fase debe terminar con código coherente, persistencia real cuando corresponda y criterios de aceptación comprobables.
- No avanzar ocultando errores o dejando TODO críticos sin documentar.

## Correspondencia con los milestones de GitHub

Las fases de este documento describen entregables; el orden de ejecución en GitHub sigue los milestones M1–M9 de `GITHUB_WORKFLOW.md` §3, que aplican la priorización del final de este documento y las fases de `PROJECT_DEFINITION.md` §12. En particular, la importación documental (Fase 3) se ejecuta en M7, después de estabilizar el modelo curricular y el historial (decisión del 2026-11-24).

| Milestone | Fases del roadmap |
|---|---|
| M1 — Base del proyecto | Fase 0 y parte técnica de la Fase 1 (proyecto, navegación, Design System, Room, DataStore) |
| M2 — Perfil y programas académicos | Fase 1 (perfil, onboarding, programa activo) y gestión de programas de la Fase 2 |
| M3 — Currículos y catálogo | Fase 2 y catálogo inicial |
| M4 — Historial y progreso académico | Fase 4 y evaluación de prerrequisitos de la Fase 5 |
| M5 — Planificación y horarios | Resto de la Fase 5 y Fase 6 |
| M6 — Actividades académicas | Fase 7 |
| M7 — Importación de documentos | Fase 3 |
| M8 — Catálogo y respaldo | Fases 8 y 9 (el respaldo básico puede adelantarse a M7) |
| M9 — Estabilización y entrega | Fase 10 |

## Fase 0 — Descubrimiento y definición técnica

Entregables:
- Inventario del repositorio y herramientas.
- Propuesta de estructura Gradle/paquetes.
- Versiones compatibles de Kotlin, AGP, Compose, Room y SDK.
- Decisión documentada sobre minSdk.
- Modelo lógico inicial convertido en entidades/relaciones concretas.
- Lista de riesgos y decisiones pendientes.

Aceptación:
- No se ha sobrescrito trabajo existente.
- Las dependencias son compatibles.
- Las decisiones pendientes están identificadas.

## Fase 1 — Fundación Android

Implementar:
- Proyecto Android Kotlin.
- Jetpack Compose y Material 3.
- Navegación base.
- Design System inicial.
- Hilt.
- Room y DataStore.
- Repositorios y casos de uso iniciales.
- Perfil local.
- Configuración/onboarding sin registro.
- Selección y persistencia del programa activo.

Aceptación:
- La app inicia y navega.
- Se crea un perfil local sin internet.
- Los datos sobreviven al reinicio.
- La arquitectura mantiene separación entre UI, dominio y datos.

## Fase 2 — Programas y estructura curricular

Implementar:
- Crear/editar/archivar programas.
- Catálogo inicial y programa personalizado.
- Pensum y versiones.
- Períodos curriculares flexibles.
- Materias y ubicación en el pensum.
- Prerrequisitos básicos con estructura extensible.
- Relaciones e índices Room.

Aceptación:
- Se puede crear una carrera sin catálogo.
- Se pueden crear períodos no semestrales.
- Una materia conserva su período curricular original.
- Cambiar de programa no mezcla sus datos.

## Fase 3 — Importación local de pensums

Implementar:
- Selector de archivos SAF.
- Lectura PDF con texto.
- DOCX cuando el parser esté validado.
- OCR para PDF escaneado e imágenes.
- Modelo de extracción común.
- Confianza/procedencia por campo cuando sea posible.
- Detección de duplicados e inconsistencias.
- Pantalla de revisión y confirmación transaccional.

Aceptación:
- El documento no se guarda como pensum definitivo automáticamente.
- El usuario puede corregir campos.
- Los datos inciertos se muestran como inciertos.
- Cancelar la revisión no modifica el pensum activo.

## Fase 4 — Seguimiento académico

Implementar:
- Estados académicos.
- Historial de intentos con su resultado (sin calificaciones).
- Retiros, reprobaciones y convalidaciones.
- ~~Historial de cambios relevante.~~ Descartado (#31, 2026-11-30): el historial de intentos es el historial; las correcciones de un intento o una convalidación no se registran aparte.

Aceptación:
- Un segundo intento no elimina el primero.
- El historial puede explicar cómo se obtuvo el estado actual.
- El progreso se calcula con asignaturas aprobadas, sin notas, créditos ni promedio.

## Fase 5 — Motor académico y planificación

Implementar:
- Evaluación de prerrequisitos AND/OR.
- Materias disponibles y pendientes.
- Planificación por período real.
- Simulación de carga.
- Estimación de graduación con supuestos visibles.

Aceptación:
- El motor explica por qué una materia está o no disponible.
- La planificación no modifica el historial real.
- Una asignatura solo se planifica si sus requisitos se cumplen o están planificados antes; no hay excepciones.
- La estimación de graduación muestra sus supuestos y no estima sin datos suficientes.

## Fase 6 — Horarios

Implementar:
- Horarios por programa/período.
- Bloques de horario.
- Detección de solapamientos.
- Vistas diaria y semanal.
- Edición y asignación a materias.
- Exportación/importación según formatos priorizados.

Aceptación:
- Se detectan conflictos de intervalos.
- Horarios de programas diferentes no se mezclan.
- Se puede distinguir horario provisional de confirmado.

Estado: modelo, solapamientos, vistas semanal y diaria y edición de bloques implementados (#37, #38, esquema v16). Arrastrar y soltar y la importación/exportación de horarios quedan pendientes.

## Fase 7 — Organización personal

Implementar:
- Tareas.
- Exámenes.
- Recordatorios.
- Notificaciones locales.
- Dashboard y estadísticas.

Aceptación:
- Los eventos se asocian al programa correcto.
- Las notificaciones respetan permisos y configuración Android.
- Las estadísticas usan datos reales.

Estado: tareas y exámenes (#39, #40, esquema v17) y recordatorios locales con WorkManager (#41, esquema v18) y panel principal en Inicio (#42) implementados. Estadísticas adicionales (alertas, resumen del período) quedan para más adelante.

## Fase 8 — Catálogo y actualizaciones

Implementar:
- Manifiesto versionado.
- Descarga opcional y selectiva.
- Verificación de hash y compatibilidad.
- Aplicación segura de actualizaciones.
- Exportación de contribuciones.

Aceptación:
- La app funciona si el catálogo remoto no está disponible.
- Una actualización no sobrescribe modificaciones personales.
- Las contribuciones no se publican como verificadas automáticamente.

## Fase 9 — Backup y restauración

Implementar:
- Exportación ZIP mediante SAF.
- Manifiesto de respaldo.
- Integridad y validación.
- Restauración segura.
- Manejo de versiones y compatibilidad.
- Cifrado portable opcional.

Aceptación:
- Backup restaurado conserva programas, historial y datos asociados.
- Un archivo corrupto se rechaza sin destruir datos actuales.
- El usuario entiende si la restauración reemplaza o combina información.

Estado: exportación, manifiesto, validación, restauración segura y compatibilidad de versiones implementados (#51–#53); falta el cifrado opcional (#54).

## Fase 10 — Calidad y preparación de lanzamiento

- Accesibilidad y consistencia visual.
- Rendimiento y consumo de memoria.
- Pruebas de migración y restauración.
- Manejo de errores y estados vacíos.
- Pruebas offline.
- Documentación de usuario y desarrollador.
- Revisión de privacidad y permisos.
- Preparación de publicación, si se decide.

## Priorización para UniFlow 0.1

La primera versión implementable no debe intentar completar todas las fases. Prioridad recomendada:
1. Fundación y perfil local.
2. Programas múltiples.
3. Pensum personalizado y estructura flexible.
4. Materias y seguimiento básico con historial.
5. Backup/restauración básico.
6. Importación documental como siguiente incremento, una vez estabilizado el modelo curricular.

El número de versión debe reflejar un incremento funcional real, no solo una pantalla visual.
