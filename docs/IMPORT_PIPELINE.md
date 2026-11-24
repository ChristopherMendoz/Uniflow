# UniFlow — Import Pipeline

**Versión:** 0.1  
**Objetivo:** convertir documentos académicos en datos estructurados revisables, sin asumir exactitud automática.

## 1. Principio

La importación es un asistente de captura, no una autoridad académica. Ningún pensum extraído se activa sin revisión y confirmación explícita del usuario.

## 2. Flujo general

1. Usuario selecciona un archivo mediante Storage Access Framework.
2. Validar MIME type, extensión, tamaño y accesibilidad.
3. Identificar formato y características (PDF digital, PDF escaneado, imagen, DOCX).
4. Extraer texto/tablas o aplicar OCR.
5. Normalizar texto sin perder la referencia al contenido original.
6. Interpretar períodos, materias, códigos, créditos y relaciones.
7. Validar duplicados, datos ausentes, referencias y consistencia.
8. Generar un resultado estructurado común.
9. Mostrar pantalla de revisión.
10. Usuario corrige, acepta o cancela.
11. Confirmación transaccional crea/actualiza el pensum personal.

## 3. Adaptadores por formato

### PDF
- Usar PdfRenderer para renderizado de páginas cuando sea necesario.
- Usar un extractor de texto compatible con Android para PDFs digitales, sujeto a verificación de licencia, tamaño y compatibilidad.
- Si no hay texto útil, tratarlo como documento escaneado y aplicar OCR.
- Procesar por páginas para limitar memoria.

### Imágenes
- Validar resolución y formato.
- Corregir orientación cuando sea posible.
- OCR por imagen.
- Permitir al usuario elegir recortes/páginas si mejora resultados.

### DOCX
- Usar una biblioteca compatible con Android y validar su soporte de tablas, párrafos, encabezados y saltos.
- No asumir que un parser de escritorio funciona sin cambios en Android.
- Preservar orden de lectura y estructura de tablas cuando sea posible.

## 4. OCR y procesamiento offline

ML Kit Text Recognition es una opción a evaluar. Si se requiere funcionamiento offline garantizado desde el primer uso, elegir una distribución/modelo que esté incluido o descargado previamente y verificarlo en un dispositivo sin conexión. No declarar offline un flujo que depende de descargar el modelo en el momento de uso.

## 5. Contrato de extracción común

Representar la extracción independientemente del proveedor:

```kotlin
data class ExtractionResult(
    val documentName: String,
    val detectedLanguage: String?,
    val pages: List<ExtractedPage>,
    val curriculum: ExtractedCurriculum,
    val warnings: List<ExtractionWarning>
)

data class ExtractedField<T>(
    val value: T?,
    val confidence: Float?,
    val sourcePage: Int?,
    val sourceText: String?,
    val needsReview: Boolean
)

data class ExtractedCurriculum(
    val name: ExtractedField<String>,
    val periods: List<ExtractedPeriod>
)

data class ExtractedPeriod(
    val name: ExtractedField<String>,
    val sequence: ExtractedField<Int>,
    val subjects: List<ExtractedSubject>
)

data class ExtractedSubject(
    val code: ExtractedField<String>,
    val name: ExtractedField<String>,
    val credits: ExtractedField<Double>,
    val prerequisites: List<ExtractedRequirement>
)
```

El contrato real debe adaptarse al dominio final y versionarse. No utilizar `confidence` como probabilidad calibrada si el proveedor no ofrece una medida fiable. Se puede usar una clasificación de confianza heurística claramente etiquetada.

## 6. Validaciones

- Materias sin nombre.
- Código repetido.
- Nombre repetido posiblemente duplicado.
- Créditos inválidos o fuera de rango razonable.
- Períodos sin secuencia.
- Materia asignada a período inexistente.
- Prerrequisito que apunta a una materia desconocida.
- Ciclos de prerrequisitos.
- Texto incompleto o OCR de baja calidad.
- Filas/columnas de tabla desalineadas.
- Conflictos entre créditos detectados en distintas secciones.

Las advertencias no deben convertirse automáticamente en errores bloqueantes salvo que impidan crear una estructura coherente.

## 7. Revisión humana

La pantalla debe:
- Mostrar materias agrupadas por período.
- Permitir editar nombre, código, créditos y relaciones.
- Marcar campos inciertos o incompletos.
- Mostrar página y fragmento fuente cuando esté disponible.
- Permitir omitir filas no reconocidas.
- Mostrar resumen de elementos detectados y advertencias.
- Permitir cancelar sin modificar datos definitivos.
- Solicitar confirmación antes de guardar.

## 8. Privacidad

- Procesamiento local primero.
- No subir el documento automáticamente.
- Si se ofrece IA remota, solicitar consentimiento explícito e indicar qué contenido se enviará.
- Enviar solo fragmentos necesarios cuando sea posible.
- No incrustar claves API privadas en el APK.
- No escribir el texto completo del documento en logs.
- El usuario decide si conserva el archivo original.

## 9. Manejo de errores

Cada fallo debe tener código y mensaje comprensible:
- Archivo no accesible.
- Formato no compatible.
- Documento protegido.
- Documento corrupto.
- Sin texto extraíble.
- OCR no disponible.
- Memoria insuficiente.
- Extracción parcial.
- Error de validación.

Una extracción parcial debe poder revisarse; nunca presentarse como completa sin advertencia.
