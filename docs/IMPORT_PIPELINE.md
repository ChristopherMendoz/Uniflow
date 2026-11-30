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
6. Interpretar períodos, materias, códigos y relaciones. Los créditos que aparezcan en el documento se ignoran: UniFlow no los maneja.
7. Validar duplicados, datos ausentes, referencias y consistencia.
8. Generar un resultado estructurado común.
9. Mostrar pantalla de revisión.
10. Usuario corrige, acepta o cancela.
11. Confirmación transaccional crea/actualiza el pensum personal.

### 2.1 Selección y validación (#45)

- **Entrada:** **Plan curricular → «Importar desde un documento»**, cuando el programa aún no tiene pensum. El archivo se elige con `ACTION_OPEN_DOCUMENT` (SAF) para PDF, DOCX, JPEG, PNG y WebP. La app no pide permisos de almacenamiento.
- **Lectura mínima** (`AndroidDocumentInspector`): nombre, tipo, tamaño y los primeros 12 bytes. No copia el archivo ni lo conserva, y no registra nada en logs.
- **`DocumentValidator`** (puro):
  - reconoce el formato real por su firma: `%PDF`; ZIP (`PK\x03\x04`) si además se declara DOCX; JPEG, PNG o WebP;
  - comprueba que el tipo y la extensión declarados no lo contradigan. Un tipo genérico, sin extensión o con una extensión ajena se acepta;
  - límites: 30 MB para PDF y 20 MB para DOCX o imagen. Si el proveedor no informa el tamaño, se comprobará al leer.
- **Rechazos y su mensaje:**
  - archivo inaccesible (`FILE_NOT_ACCESSIBLE`);
  - vacío (`CORRUPT_DOCUMENT`);
  - demasiado grande (`UNSUPPORTED_FORMAT`, con el máximo);
  - Word 97-2003 (`.doc`, firma OLE), con instrucciones para guardarlo como .docx o PDF;
  - formato desconocido (`UNSUPPORTED_FORMAT`);
  - contenido que no corresponde a su tipo (`CORRUPT_DOCUMENT`).
- **Pendiente:** la lectura del contenido llega con los adaptadores (#46–#48). Hasta entonces, la pantalla confirma que el documento es válido y lo dice. La importación se registra (#44) cuando exista un adaptador que la procese.

## 3. Adaptadores por formato

### PDF
- **Texto de PDF digitales: PdfiumAndroidKt** (`io.legere:pdfiumandroid`, decisión del usuario, #43; ver §3.1). Da el texto de cada página y la posición de los caracteres, útil para reconstruir tablas.
- Renderizar páginas a imagen (para OCR) con la misma biblioteca o con `PdfRenderer`.
- Si no hay texto útil, tratarlo como documento escaneado y aplicar OCR.
- Procesar por páginas para limitar memoria.
- **Implementado (#46):** `PdfiumTextExtractor` (data) abre el PDF por SAF y `PdfTextReader` (dominio) lo recorre página por página. Cada página se abre, se lee y se cierra antes de la siguiente, con un máximo de 100 páginas; si hay más, la extracción se marca como parcial (`truncated`).
  - El texto se normaliza (saltos de línea y espacios finales) sin cambiar el contenido.
  - La normalización conserva los tabuladores, que separan columnas (#48).
  - Una página tiene texto útil si contiene al menos 20 letras y estas son la mitad o más de los caracteres visibles. Las páginas sin texto útil se marcan para OCR (#47), y si ninguna tiene texto el documento «parece escaneado».
  - Si cada página con texto tiene menos de 600 letras y no se reconoce ninguna asignatura, el documento «solo tiene títulos»: el plan probablemente es una imagen dentro del PDF (p. ej. diseñado en Canva) y pasa por OCR (#47). PDFium (PdfiumAndroidKt) no informa las imágenes de una página, así que se infiere del poco texto. Solo cambia el mensaje, nunca descarta texto.
  - Errores tipados: contraseña (`PROTECTED_DOCUMENT`), dañado (`CORRUPT_DOCUMENT`), inaccesible (`FILE_NOT_ACCESSIBLE`), sin memoria (`OUT_OF_MEMORY`) y demasiado grande si el tamaño no se conocía al elegirlo.
  - El texto no se guarda ni se registra en logs: pasa a la interpretación (#49). Hasta entonces, la pantalla muestra cuántas páginas tienen texto y el comienzo de la primera.
  - Pruebas instrumentadas (`androidTest`, en el dispositivo) con PDF de muestra no personales generados con Ghostscript: un pensum ficticio, uno sin texto, uno con contraseña y uno truncado.

### Imágenes
- Validar resolución y formato.
- Corregir orientación cuando sea posible.
- Ampliar las imágenes pequeñas antes del OCR: una malla compartida por mensajería (unos 1100 px de ancho) tiene letras de unos 7 px, y el OCR necesita unos 16–24 px por letra. Se amplía hasta que el lado mayor mida 3000 px, como mucho ×3 y sin pasar del máximo del OCR.
- OCR por imagen.
- Permitir al usuario elegir recortes/páginas si mejora resultados.

### DOCX
- **Parser propio, sin dependencias** (#43). Un DOCX es un ZIP con XML. Se lee `word/document.xml` con `java.util.zip` y `XmlPullParser`, que ya están en Android, recorriendo párrafos (`w:p`), tablas (`w:tbl`, `w:tr`, `w:tc`) y saltos.
- Se descartan Apache POI y docx4j: son bibliotecas de escritorio, pesadas, con dependencias de `java.awt` y de XML que Android no trae.
- Aplicar los mismos límites que al respaldo: tamaño, número de entradas y rutas seguras.
- Preservar orden de lectura y estructura de tablas cuando sea posible.
- **Implementado (#48):** `DocxParser` (data) lee `word/document.xml` en el orden del cuerpo.
  - **Tablas:** cada fila es una línea con sus celdas separadas por tabulador, conservando las columnas vacías. Las tablas anidadas se aplanan en su celda y las filas vacías se omiten.
  - **Páginas:** solo los saltos explícitos (`w:br w:type="page"`) y los cambios de sección, que se aplican al terminar el párrafo que los declara. Word no guarda la paginación real.
  - **Se omiten** el texto borrado con control de cambios (`w:delText`), los códigos de campo (`w:instrText`), y los encabezados, pies y notas.
  - **Seguridad:** el analizador no procesa DTD ni entidades externas. Hay un máximo de 2.000 entradas en el ZIP y 30 MB descomprimidos para `word/document.xml`, contados al leer.
  - **Errores tipados:** no es un ZIP, falta `word/document.xml` o el XML no es válido (`CORRUPT_DOCUMENT`); demasiado grande (`UNSUPPORTED_FORMAT`); inaccesible (`FILE_NOT_ACCESSIBLE`).
  - Probado con Robolectric y un `.docx` de muestra ficticio (`src/test/resources/import/pensum-prueba.docx`).

### 3.1 Comparativa y decisión (#43, 2026-11-28)

Medido sobre los artefactos publicados y sobre un prototipo (rama `prototipo/43-verificacion-importacion`, no se fusiona).

| Uso | Opción | Licencia | Tamaño nativo (arm64) | Estado | Decisión |
|---|---|---|---|---|---|
| Texto PDF | **PdfiumAndroidKt 2.0.3** (PDFium) | Apache 2.0 (PDFium: BSD) | 4,9 MB | Activa (2026), minSdk 24 | **Elegida** |
| Texto PDF | PdfBox-Android 2.0.27.0 | Apache 2.0 | Java puro: 3,2 MB más ~11 MB de BouncyCastle | Sin versiones desde enero de 2023 | Descartada |
| Texto PDF | `PdfRenderer.Page.getTextContents()` | Plataforma | 0 | Solo API 35 (`PdfRendererPreV` en 30–34) | No cubre minSdk 26 |
| Texto PDF | `androidx.pdf` | Apache 2.0 | — | Alfa, minSdk 28 | No cubre minSdk 26 |
| OCR | **ML Kit Text Recognition v2, modelo incluido** (`com.google.mlkit:text-recognition` 16.0.1) | Términos de ML Kit (gratuito, no abierto) | 10,6 MB | Activa | **Elegida** |
| OCR | Tesseract4Android 4.9.0 + `tessdata_fast` español (2,1 MB) | Apache 2.0 | Similar al de ML Kit, más los datos del idioma | Activa (JitPack) | Alternativa si ML Kit falla sin red |
| DOCX | **Parser propio** (ZIP + `XmlPullParser`) | — | 0 | — | **Elegida** |

Impacto medido en el APK de depuración universal, con las cuatro arquitecturas y sin R8: de 17,3 MB a 81,2 MB. Por arquitectura, las bibliotecas nativas suman unos 15,5 MB en arm64 y 9,7 MB en armeabi-v7a; el resto son unos 7 MB de código (ML Kit, Play Services básico y Guava).

Antes de publicar hay que limitar las arquitecturas (`abiFilters` arm64-v8a y armeabi-v7a) o distribuir por AAB, y activar R8.

## 4. OCR y procesamiento offline

**ML Kit con el modelo incluido en la app** (decisión del usuario, #43). No usa la variante de Play Services que descarga el modelo, así que funciona sin conexión desde el primer uso.

- **Privacidad:** ML Kit procesa las imágenes en el dispositivo y no las envía. Sí envía métricas de uso y rendimiento a Google, y para eso sus dependencias (`datatransport`) añaden los permisos `INTERNET` y `ACCESS_NETWORK_STATE`.
- **Decisión:** se quitan ambos permisos del manifiesto fusionado (`tools:node="remove"`). UniFlow sigue sin acceso a la red y las métricas no salen del teléfono. Si en el futuro se aceptara declarar `INTERNET`, habría que informar al usuario de esas métricas y declararlas en la sección de seguridad de datos de Google Play.
- **Verificación pendiente en el dispositivo:** comprobar con la app (#47), en modo avión y sin esos permisos, que el OCR funciona. Si no funcionara, la alternativa es Tesseract (§3.1).

Implementado (#47):

- **Adaptador:** `MlKitOcr` (datos) reconoce un `Bitmap` y devuelve líneas con caja, confianza y ángulo. Las reglas viven en el dominio (`OcrLayout`, `OcrPlan`), puras y con pruebas sin el modelo.
- **Cuándo se usa:** en imágenes (JPEG, PNG, WebP), siempre. En PDF, para las páginas sin texto útil y, si el documento «solo tiene títulos», también para las que lo tienen. Se queda con el OCR si la página digital no tenía texto o si el OCR leyó más letras. Máximo 30 páginas por documento; las demás quedan como extracción parcial.
- **Imagen:** las páginas PDF se renderizan a 300 ppp sobre fondo blanco, una a la vez. Las imágenes se reducen al decodificarlas. En ambos casos el lado mayor no pasa de 4000 px, y las fotos se enderezan según su EXIF.
- **Orientación:** si la mediana del ángulo de las líneas pasa de 45°, se vuelve a reconocer girando 90°, 180° o 270° (los dos sentidos cuando aplica) y se queda la orientación con más letras por confianza.
- **Orden de lectura:** filas de arriba abajo y de izquierda a derecha. Dos líneas a la misma altura se unen con dos espacios (como celdas) solo si las separan como mucho 4 alturas de línea; más lejos son columnas distintas de un diagrama y no se mezclan.
- **Baja calidad:** una página con confianza media (ponderada por letras) menor que 0,6 se marca como `lowQuality`. Todo lo que el intérprete saca de ella queda con confianza baja y `needsReview`, más la advertencia `LOW_QUALITY_TEXT` con su página.
- **Errores:** si el motor no está disponible, una imagen falla con `OCR_UNAVAILABLE`. Un PDF conserva su texto digital y solo falla si no tenía ninguno.
- **Mallas en diagrama:** ver §4.1.

### 4.1 Mallas curriculares en diagrama

Muchas mallas son un diagrama: cada asignatura es un recuadro, cada columna un período y los requisitos son flechas entre recuadros. Se leen de la imagen de la página (`DiagramReader`, dominio puro) junto con las líneas del texto, y el intérprete las convierte en el borrador.

- **Cuándo:**
  - **Con texto digital** (#124): si el texto de un PDF no forma un pensum ordenado (ningún período, o más asignaturas sueltas que dentro de un período), sus páginas con texto se leen como diagrama con ese texto exacto, sin OCR. Es el caso de las mallas cuyo dibujo es una imagen con el texto encima. PDFium da cada carácter con su caja y su tamaño de letra; `PdfTextLayout` los agrupa en palabras y líneas (un cambio de tamaño, como los créditos, va aparte). Como mucho 10 páginas.
  - **Con OCR:** en toda página que pasa por OCR y no tiene ya un diagrama digital. En un PDF digital, también se reconocen sus páginas si el texto no forma un pensum (menos de 6 asignaturas).
  - Hacen falta al menos 6 recuadros con nombre.
- **Escala:** la imagen se escala para que la tinta del texto mida unos 10,5 px, medida en los píxeles de las líneas (hasta 200) y no en sus cajas. Con una malla real, el resultado es estable entre −10 % y +10 % de esa escala.
  - **Doble escala** (#124): si la imagen tiene resolución suficiente, se lee también con la tinta a unos 22,5 px y todas las medidas del lector al doble. Las mallas de líneas finas y puntas pequeñas solo se leen bien así. Se queda la lectura con más asignaturas, luego más flechas seguras y luego menos sin seguir.
- **Colores:** cada píxel se clasifica como fondo, oscuro, gris o uno de 12 tonos.
  - El brillo del papel se estima de la propia imagen (percentil 75), así que una foto con sombra o papel gris también funciona.
  - Por debajo del brillo del papel, el color también cuenta por saturación.
- **Recuadros:** dos tramos horizontales del mismo color y ancho, unidos por verticales en sus extremos. Se descartan los que quedan dentro de otro.
  - **Contenido** (#124): el código entre paréntesis («(CO2101)») se guarda como código de la asignatura; con varios (una optativa), queda sin código. Los créditos (una cifra en la esquina superior derecha, en su propia línea o más alta o separada que el nombre) se quitan: UniFlow no los guarda.
  - **Recuadro alto:** uno de hasta 6 filas (p. ej. un trabajo final) cuenta si tiene su código y el ancho de los demás.
  - **Leyenda:** no cuentan el recuadro de ejemplo («Xxxxx», «(código)») ni, si casi todos los recuadros tienen código, uno sin ninguno.
- **Columnas:** salen siempre de la posición de los recuadros. Los encabezados (I, II, 3, «Semestre 4», «IIIS»…; el OCR puede leer la I como l o |) solo fijan la numeración. «IS», «IIS»… son semestres y se nombran «Semestre I», «Semestre II»…
  - **Palabras:** el OCR del teléfono puede juntar «I II III» en una sola línea, así que se mira cada palabra con su propia caja.
  - **Numeración:** basta con que la mayoría de los encabezados leídos (al menos dos) coincida con la posición de su columna para numerarlas todas, aunque falte alguno o se haya leído mal.
  - **Sin encabezados fiables:** las columnas se numeran de izquierda a derecha y la secuencia queda para revisar.
  - **Nombre:** un período sin tipo reconocible se llama «Período I».
- **Flechas:**
  - **Tramos:** rachas horizontales y verticales finas, de hasta 6 px de grosor. Admiten huecos de hasta 6 px, así que también cuentan las líneas punteadas.
  - **Uniones:** dos tramos del mismo color se unen solo por sus extremos (esquinas y derivaciones), nunca por un cruce. Un extremo debe quedar a unos 6 px de la otra línea; en las punteadas, cuyo último trazo puede quedarse corto, hasta 9 px.
  - **Cruces con «salto»** (#124): la línea hace una pequeña curva al cruzar otra.
    - Los dos trozos se reúnen solo si otra línea pasa por el hueco; dos líneas distintas alineadas no se unen.
    - Si la línea sigue al otro lado de la que cruza (según los píxeles), es un cruce y no una derivación. Si tras el salto gira enseguida, se une con el tramo que sigue.
    - La curva de dos saltos seguidos forma un tramo corto paralelo a la línea: se descarta.
    - Una línea con saltos no es punteada: los huecos por donde pasa otra línea no cuentan.
  - **Contactos con los recuadros:** son puntos del borde de los que sale una línea que se aleja, o que arranca pegada al borde. Una línea que pasa paralela al borde no cuenta. Sin punta, la línea debe salir del borde mismo. Cada contacto va al tramo cuyo extremo queda más cerca.
  - **Dirección:** la punta se estrecha junto al borde y se ensancha hacia ambos lados; una esquina se ensancha hacia uno solo. Una punta corta (#124) crece poco a poco desde el borde y corta en seco en su base; una que se aleja hace lo contrario. Una línea que cruza (llega al tope por los dos lados) no es una punta. Los recuadros con punta son los destinos y el resto, los orígenes.
  - **Trazos compartidos** (#124): si varias flechas comparten tramos y quedan varios orígenes y varios destinos, cada destino se une al origen más cercano siguiendo las líneas.
  - **Cursar a la vez** (#122, #124): un trazo que solo tiene puntas (doble punta) entre asignaturas de la misma columna es «cursar a la vez» en todos los sentidos.
- **Tipo de requisito:** lo dice la leyenda de la malla, no el color. Junto a cada entrada («Prerrequisito», «Precedencia», «Correquisito»…) se busca la muestra de trazo y se toman su color y si es punteada. Si la muestra cae en el tono vecino, se acepta. Prerrequisito y requisito son «haber aprobado»; precedencia y correquisito son «haber cursado» (decisión del usuario), salvo que la flecha sea de doble punta. La muestra puede estar al lado, debajo o encima del texto, horizontal o vertical; cada una se asigna a la entrada más cercana.
  - Sin leyenda, un único tipo de flecha se toma como prerrequisito.
  - Con varios tipos y sin leyenda, se marcan para revisar.
- **Dudas:** se marcan para revisar:
  - una flecha con varios orígenes y varios destinos en el mismo trazo;
  - una flecha hacia atrás o dentro de la misma columna;
  - lo que sale de una página de OCR poco fiable.

  Las flechas que tocan un recuadro pero no se pueden seguir hasta otro dan la advertencia `UNREADABLE_LINK`.
- **Resultado medido con el formato 2026** (#124), con datos de prueba (una malla de 57 asignaturas en 10 semestres, 44 requisitos y 9 pares a la vez), por el mismo camino que la app con texto digital:
  - se reconocieron las 10 columnas, las 57 asignaturas con su código y los 9 pares a la vez;
  - de los requisitos, 43 o 44 salieron correctos (3 marcados para revisar), sin ninguno equivocado, entre ×1,9 y ×2,3 de la escala;
  - la malla anterior sigue dando el mismo resultado.
- **Resultado medido** con una malla real de 56 asignaturas y 47 flechas (31 prerrequisitos y 16 precedencias) por el mismo camino que la app: renderizar, medir la tinta, escalar y leer. Se hizo a dos resoluciones, con papel blanco y con papel gris sombreado. En todos los casos se reconocieron las 10 columnas y las 56 asignaturas, 46 flechas con su tipo correcto y 2 sin seguir. No hubo ninguna flecha equivocada.
- **Limitaciones:** no se leen las mallas con los períodos en filas, ni las flechas diagonales o curvas. Una foto girada se reconoce como texto, pero no como diagrama.
- No declarar offline un flujo que dependa de descargar el modelo en el momento de uso.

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
    val prerequisites: List<ExtractedRequirement>
)
```

**Implementado (#44):** el contrato real es `domain/model/Import.kt` (`ExtractionResult`, `ExtractedCurriculum`, `ExtractedPeriod`, `ExtractedSubject`, `ExtractedRequirement`, `ExtractedField`). Respecto al borrador anterior:
- cada período y asignatura lleva una `key` estable dentro del borrador;
- los requisitos se agrupan en alternativas AND/OR (`group`) y pueden resolverse a otra asignatura del borrador;
- las asignaturas sin período van aparte y se pueden omitir (`skipped`);
- `isPartial` marca una extracción parcial;
- la confianza es `FieldConfidence` (alta, media o baja), heurística.

Se guarda como JSON versionado (formato `uniflow-import-draft` 1, DATABASE_SCHEMA §8 v19).

El contrato debe versionarse al cambiar. No utilizar `confidence` como probabilidad calibrada si el proveedor no ofrece una medida fiable. Se puede usar una clasificación de confianza heurística claramente etiquetada.

## 6. Validaciones

- Materias sin nombre.
- Código repetido.
- Nombre repetido posiblemente duplicado.
- Períodos sin secuencia.
- Materia asignada a período inexistente.
- Prerrequisito que apunta a una materia desconocida.
- Ciclos de prerrequisitos.
- Texto incompleto o OCR de baja calidad.
- Filas/columnas de tabla desalineadas.

Las advertencias no deben convertirse automáticamente en errores bloqueantes salvo que impidan crear una estructura coherente.

### 6.1 Interpretación implementada (#49)

`CurriculumInterpreter` (dominio, puro, sin IA ni red) convierte el texto de cualquier formato en un `ExtractionResult`:

- **Encabezados de período:**
  - formas reconocidas: «Semestre I», «I Semestre», «Primer semestre», «Cuatrimestre 2», «Trimestre 3», «Año 4», «3er Ciclo»…, con números romanos, arábigos u ordinales del 1 al 30;
  - el tipo se guarda en `ExtractedPeriod.periodType`, un campo opcional que los borradores anteriores leen como nulo;
  - una frase larga que empieza igual no cuenta como encabezado.
- **Tablas:**
  - una fila de títulos (Código, Asignatura, Prerrequisitos, Correquisitos, Créditos…) fija el papel de cada columna hasta el siguiente período;
  - créditos y horas se ignoran;
  - en DOCX las celdas llegan separadas por tabulador; en PDF, por dos o más espacios.
- **Asignaturas:**
  - con código (2–6 mayúsculas, guion o espacio opcional y 2–4 cifras), la confianza del código es alta y la del nombre, media;
  - en una tabla con títulos, el nombre tiene confianza alta;
  - una línea sin código dentro de un período, con aspecto de nombre, se toma como asignatura con confianza baja y **marcada para revisar**;
  - lo que aparece antes del primer período queda «sin período».
- **Requisitos:**
  - tras «Requisito», «Prerrequisito» o «Correquisito», o en su columna. «o» y «/» separan alternativas, y «y», «,», «;» y «+» unen condiciones;
  - «Ninguno» o «—» significa que no hay requisitos;
  - se resuelven por código y, si no, por nombre sin tildes ni mayúsculas. Un requisito sin resolver se marca para revisar.
- **Nombre del plan:** la primera línea con aspecto de título antes del primer período («Plan de estudios», «Pensum», «Carrera»…). Si no hay, se usa el nombre del archivo, marcado para revisar.
- **Advertencias:** asignatura sin nombre, código repetido, posible duplicado por nombre, período sin número, requisito desconocido, ciclo de requisitos, tabla desalineada (solo DOCX), texto de baja calidad (menos de la mitad de las líneas reconocidas) y extracción parcial (páginas sin texto o documento truncado, también en `isPartial`).
- **En la pantalla:** muestra un resumen (períodos, asignaturas, requisitos, datos dudosos y advertencias). El borrador **todavía no se guarda**: la revisión, la corrección y la confirmación son #50.

## 7. Revisión humana

La pantalla debe:
- Mostrar materias agrupadas por período.
- Permitir editar nombre, código y relaciones.
- Marcar campos inciertos o incompletos.
- Mostrar página y fragmento fuente cuando esté disponible.
- Permitir omitir filas no reconocidas.
- Mostrar resumen de elementos detectados y advertencias.
- Permitir cancelar sin modificar datos definitivos.
- Solicitar confirmación antes de guardar.

Implementado (#50):

- **Flujo:** tras leer e interpretar el documento, «Revisar y guardar» guarda el resultado como borrador del programa actual (documento, ejecución y revisión, #44). Así la revisión sobrevive al cierre de la app. La pantalla de revisión sustituye a la de importación.
- **Revisión:** muestra las asignaturas agrupadas por período, con «Revisar» en lo dudoso (datos con `needsReview` o un problema) y «Omitida» en lo omitido.
  - **Resumen:** nombre del pensum editable, totales y avisos de la lectura.
  - **Período:** se corrigen su nombre y su tipo. Si hay períodos sin tipo (por ejemplo, columnas «I, II, III» de una malla), una tarjeta permite elegirlo para todos a la vez.
  - **Asignatura:**
    - nombre, código opcional y período (incluido «sin período»);
    - página y fragmento de origen;
    - requisitos: quitar, cambiar entre aprobada y cursada, elegir la asignatura de uno no resuelto o añadir uno nuevo;
    - omitirla o marcarla como «está bien así».
  - **Requisito añadido con alternativas:** si la asignatura tiene alternativas (grupos), el requisito nuevo se añade a cada una, porque «(A o B) y X» equivale a «(A y X) o (B y X)».
- **Sugerencias de nombre:** en series numeradas (Matemática I, II…; Inglés 1, 2…), el número debería subir de período en período (`ImportNameSuggestions`). La serie son las asignaturas incluidas con el mismo nombre base, en orden de período. La otra de la serie con número seguro más cercana fija la numeración (si en el período anterior está la n, se propone la n+1). Si ninguna tiene número seguro, se numeran por orden. El OCR lee a veces el número romano como «|» o «l»: la asignatura sigue en la serie, pero ese número no cuenta como seguro, porque no se sabe si era I o II. Se respeta el estilo (romano o arábigo), se ignoran tildes y mayúsculas, y se recalcula con cada corrección. Se muestra en la tarjeta («¿Será…?») y en el diálogo («Usar…»); nunca se aplica sola.
- **Guardado:** cada corrección se guarda en el borrador (`SaveImportDraftUseCase`); solo cuenta la última.
- **Lo que impide guardar (`ImportDraftCheck`):**
  - pensum sin nombre, o sin ninguna asignatura incluida;
  - período con asignaturas pero sin nombre o sin tipo;
  - asignatura sin nombre;
  - requisito sin resolver, a una asignatura omitida o a sí misma;
  - código repetido, o nombre repetido en el mismo período;
  - requisitos en círculo.

  Son las mismas reglas que aplica el pensum personal. Mientras haya alguno, el botón de guardar está desactivado y se explica qué falta.
- **Confirmar (`ConfirmImportUseCase`):** crea el pensum personal con su versión, los períodos que tienen asignaturas incluidas, las asignaturas y los requisitos (un grupo por alternativa). Después lo adopta como el pensum activo del programa, guarda el borrador final como procedencia y cierra la revisión como confirmada.
  - Todo ocurre en **una transacción**: cualquier fallo la revierte y no queda nada a medias.
  - Si el programa ya tenía un pensum activo, la asociación anterior se cierra y se conserva en el historial (#17).
- **Cancelar:** cerrar o volver atrás pide confirmación y descarta el borrador (borra el documento, su ejecución y la revisión). El pensum activo no cambia.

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

Implementado (#44): `ImportErrorCode` (`FILE_NOT_ACCESSIBLE`, `UNSUPPORTED_FORMAT`, `PROTECTED_DOCUMENT`, `CORRUPT_DOCUMENT`, `NO_EXTRACTABLE_TEXT`, `OCR_UNAVAILABLE`, `OUT_OF_MEMORY`, `VALIDATION_ERROR`). La extracción parcial no es un error: es la advertencia `PARTIAL_EXTRACTION` junto con `isPartial`, y el resultado se puede revisar. Las advertencias de §6 son `ExtractionWarningCode`.
