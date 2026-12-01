# UniFlow — Documentación técnica

**Versión documental:** 0.1  
**Estado:** Base de diseño aprobada para iniciar implementación  
**Producto:** UniFlow — gestor personal de trayectoria académica universitaria  
**Plataforma inicial:** Android

## Propósito

Este directorio contiene la fuente de referencia del producto y de sus decisiones técnicas. Antes de implementar una funcionalidad, el agente de desarrollo debe leer estos documentos y comprobar que su propuesta es consistente con ellos.

## Índice y autoridad de cada documento

| Documento | Define |
|---|---|
| `PRODUCT_SPEC.md` | Visión, usuarios, funcionalidades, reglas de producto y alcance |
| `ARCHITECTURE.md` | Arquitectura Android, capas, tecnologías y límites entre componentes |
| `DATABASE_SCHEMA.md` | Modelo de datos local, entidades, relaciones e invariantes |
| `IMPLEMENTATION_ROADMAP.md` | Fases, entregables, dependencias y criterios de aceptación |
| `IMPORT_PIPELINE.md` | Importación de PDF/DOCX/imágenes, OCR, extracción y revisión |
| `CATALOG_AND_BACKUP.md` | Catálogo offline/actualizable, contribuciones, exportación y restauración |
| `AI_DEVELOPMENT_RULES.md` | Reglas obligatorias para Claude Code y otros agentes de programación |
| `USER_GUIDE.md` | Guía de usuario: instalar, usar las funciones esenciales, respaldos y privacidad |

La guía de desarrollo (requisitos, comandos, estructura del código y publicación) está en el [`README`](../README.md) de la raíz.

## Orden de lectura recomendado

1. `PRODUCT_SPEC.md`
2. `ARCHITECTURE.md`
3. `DATABASE_SCHEMA.md`
4. `IMPORT_PIPELINE.md`
5. `CATALOG_AND_BACKUP.md`
6. `IMPLEMENTATION_ROADMAP.md`
7. `AI_DEVELOPMENT_RULES.md`

## Jerarquía ante contradicciones

- Los requisitos de producto se rigen por `PRODUCT_SPEC.md`.
- Las decisiones de implementación se rigen por `ARCHITECTURE.md`.
- La estructura persistente y sus invariantes se rigen por `DATABASE_SCHEMA.md`.
- Los flujos especializados se rigen por sus documentos complementarios.
- Si un requisito parece imposible o contradictorio, el agente debe detenerse, explicar el conflicto y proponer una actualización documental. No debe resolverlo silenciosamente con una decisión incompatible.

## Principios no negociables

- Local-first y offline-first: la experiencia esencial debe funcionar sin cuenta, conexión ni servicio remoto.
- Room/SQLite es la fuente de verdad local.
- No incorporar servicios de pago ni backend obligatorio.
- No almacenar secretos de proveedores en el APK.
- No confirmar automáticamente información extraída de un documento.
- No sobrescribir historial académico al cambiar de pensum.
- No destruir datos durante migraciones.
- No implementar funcionalidades futuras solo porque la arquitectura las contempla.
- No reemplazar ni eliminar código existente sin inspeccionar primero el repositorio y justificar el cambio.

## Estado de decisiones

Las decisiones aquí descritas son la línea base de UniFlow 0.1. Cualquier cambio posterior debe quedar reflejado en los documentos afectados y en el historial de decisiones.
