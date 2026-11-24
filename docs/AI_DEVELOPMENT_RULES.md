# UniFlow — AI Development Rules

**Versión:** 0.1  
**Aplicación:** Claude Code, Codex y cualquier agente que modifique el repositorio.

## 1. Autoridad documental

Antes de implementar:
1. Leer `README.md`.
2. Leer `PRODUCT_SPEC.md`, `ARCHITECTURE.md` y `DATABASE_SCHEMA.md`.
3. Leer los documentos especializados relacionados con la tarea.
4. Inspeccionar el repositorio real.
5. Comparar el estado actual con lo documentado.

Los documentos son la referencia del proyecto, pero el código existente también debe inspeccionarse. No asumir que el repositorio está vacío.

## 2. Prohibiciones

- No añadir backend obligatorio.
- No añadir Firebase, Supabase, VPS, hosting de pago o base de datos remota como requisito.
- No exigir registro ni conexión para funciones principales.
- No incluir secretos o claves privadas de API en el APK.
- No usar datos ficticios para simular persistencia real en una funcionalidad terminada.
- No guardar pensums importados sin revisión explícita.
- No borrar intentos o historial académico al actualizar estados.
- No usar `fallbackToDestructiveMigration()` en una base con datos de usuario.
- No cambiar tecnologías principales sin justificarlo y actualizar documentos.
- No eliminar o reescribir funcionalidades existentes sin aprobación explícita.
- No declarar compilaciones, pruebas o validaciones que no se hayan ejecutado.

## 3. Forma de trabajo

Al recibir una tarea:
1. Resumir objetivo y documentos aplicables.
2. Inspeccionar estructura y archivos afectados.
3. Identificar dependencias y riesgos.
4. Proponer un plan breve y ordenado.
5. Implementar el alcance solicitado, sin expandirlo arbitrariamente.
6. Añadir o actualizar pruebas relevantes.
7. Revisar coherencia con arquitectura y esquema.
8. Informar archivos modificados, decisiones, pendientes y validaciones.

Si falta una decisión de producto o hay contradicción documental, preguntar antes de tomar una decisión que afecte datos, arquitectura o experiencia.

## 4. Calidad de implementación

- Kotlin idiomático y APIs Android compatibles.
- Separar UI, dominio y persistencia.
- Usar Flow/StateFlow y Coroutines apropiadamente.
- No bloquear el hilo principal.
- Manejar estados de carga, vacío, éxito y error.
- Validar entradas.
- Usar transacciones para operaciones multi-tabla.
- Mantener nombres y convenciones consistentes.
- Evitar abstracciones prematuras y módulos Gradle innecesarios.
- No duplicar lógica de negocio entre pantallas.

## 5. Base de datos

- Toda modificación del esquema debe tener migración explícita.
- Añadir índices y claves foráneas deliberadamente.
- Proteger historial académico.
- Probar relaciones y migraciones.
- No usar borrado en cascada donde pueda eliminar registros históricos.
- Actualizar `DATABASE_SCHEMA.md` si cambia el modelo lógico.

## 6. UI y diseño

- Seguir Material 3 y el Design System del proyecto.
- Priorizar jerarquía visual, legibilidad y consistencia.
- Evitar pantallas sobrecargadas.
- Los estados vacíos deben explicar qué puede hacer el usuario.
- Mantener accesibilidad y soporte para tamaños de pantalla razonables.
- No modificar funcionalidad al ejecutar una tarea exclusivamente visual.

## 7. Control del alcance y validaciones

Si el usuario indica que no se ejecuten builds, tests o validaciones externas durante una tarea, respetarlo. En ese caso, indicar claramente que no se ejecutaron y dejar los comandos recomendados para una etapa posterior.

Si no existe esa restricción, ejecutar solo las validaciones relevantes disponibles en el entorno. No instalar herramientas pesadas ni descargar dependencias innecesarias sin autorización.

## 8. Documentación viva

Cuando cambie una decisión:
- actualizar el documento afectado;
- actualizar este índice si se agrega un documento;
- explicar qué cambió y por qué;
- mantener coherencia entre requisitos, arquitectura, esquema y roadmap.

No crear una segunda fuente de verdad dispersa en prompts o comentarios de código.

## 9. Formato del reporte final

Al terminar una tarea, informar:
- Qué se implementó.
- Archivos creados/modificados.
- Cómo funciona el flujo.
- Decisiones técnicas relevantes.
- Pruebas/compilaciones realmente ejecutadas.
- Validaciones no ejecutadas.
- Riesgos o pendientes.
- Confirmación de que no se añadieron dependencias cloud obligatorias.
