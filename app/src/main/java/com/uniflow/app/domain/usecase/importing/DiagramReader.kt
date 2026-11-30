package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import kotlin.math.abs

/*
 * Mallas curriculares en forma de diagrama (IMPORT_PIPELINE §4.1): cada asignatura es un
 * recuadro, cada columna un período (encabezados I, II, III… o «Semestre 1»…) y los requisitos
 * son flechas entre recuadros, con tramos horizontales y verticales que pueden cruzarse.
 *
 * Se lee de la imagen de la página (píxeles) junto con las líneas del OCR. Es puro: no depende
 * de Android, para probarlo con imágenes sintéticas. Los parámetros están pensados para una
 * imagen escalada de modo que la tinta de una línea de texto mida unos
 * [DiagramReader.TARGET_INK_HEIGHT] px (se mide en los píxeles: no depende del margen que el OCR
 * deje en sus cajas).
 */

/** Imagen en memoria: un ARGB por píxel, fila a fila. */
class Raster(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(pixels.size == width * height) { "Tamaño de imagen incoherente" }
    }
}

data class DiagramBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Int get() = (left + right) / 2
    fun contains(x: Float, y: Float) = x >= left && x <= right && y >= top && y <= bottom
}

/** Columna (período). [label]: el encabezado tal como se leyó; [type] si lo indica. */
data class DiagramColumn(val sequence: Int, val label: String, val centerX: Int, val type: PeriodType? = null)

/** Recuadro con nombre. [column]: secuencia del período; `null` si no cae en ninguna columna. */
data class DiagramSubject(
    val key: String,
    val name: String,
    val column: Int?,
    val box: DiagramBox,
    val lowConfidence: Boolean,
    /** Código del recuadro («(CO2101)»); `null` si no tiene o tiene varios (p. ej. una optativa). */
    val code: String? = null,
)

/** Flecha de [from] (requerida) a [to]. [certain]: falso si el trazo era ambiguo. */
data class DiagramLink(val from: String, val to: String, val kind: RequirementKind, val certain: Boolean)

/**
 * @property columnsFromHeaders las columnas salieron de encabezados numerados; si no, se numeraron
 * de izquierda a derecha y hay que revisarlas.
 * @property unresolvedLinks flechas que tocan un recuadro pero no se pudieron seguir hasta el otro.
 * @property kindsFromLegend el tipo de cada flecha salió de la leyenda de la malla.
 */
data class CurriculumDiagram(
    val title: String?,
    val columns: List<DiagramColumn>,
    val columnsFromHeaders: Boolean,
    val subjects: List<DiagramSubject>,
    val links: List<DiagramLink>,
    val unresolvedLinks: Int,
    val kindsFromLegend: Boolean,
)

object DiagramReader {

    /**
     * Alto de la tinta de una línea de texto (px) al que se escala la imagen antes de leerla. Con
     * una malla real, el resultado es estable entre −10 % y +10 % de esta escala.
     */
    const val TARGET_INK_HEIGHT = 10.5f

    /**
     * Alto de tinta al que se escala la imagen para leerla a escala [scale] (1 o 2). Al doble se
     * apunta un poco más arriba: con una malla real de puntas pequeñas, la lectura es estable entre
     * ×1,9 y ×2,3 y se degrada antes por debajo (#124).
     */
    fun targetInk(scale: Int): Float = if (scale == 1) TARGET_INK_HEIGHT else TARGET_INK_HEIGHT * 2.15f

    /** Menos recuadros con nombre que esto no se considera una malla en diagrama. */
    const val MIN_SUBJECTS = 6

    /**
     * Medidas en píxeles de la imagen escalada (validadas con mallas reales). Con [s] = 1, la tinta
     * del texto mide [TARGET_INK_HEIGHT] px; con [s] = 2 todo mide el doble, para mallas de flechas
     * finas con puntas pequeñas (#124).
     */
    private class Px(val s: Int) {
        val maxThickness = 6 * s // grosor máximo de una línea
        val minLength = 10 * s // largo mínimo de un tramo
        val maxGap = 6 * s // hueco máximo dentro de un tramo (líneas punteadas, saltos en los cruces)
        val touch = maxThickness / 2 + 3 * s // un extremo «toca» otro tramo
        val dottedTouch = maxThickness + 3 * s // en una línea punteada el último trazo puede quedarse corto
        val boxMinHeight = 25 * s
        val boxMaxHeight = 120 * s
        val boxMinWidth = 60 * s
        val edgeTolerance = 8 * s
        val reach = 30 * s // del borde del recuadro al extremo del tramo (punta de flecha)
        val arrowProfile = 26 * s
    }
    /** Un recuadro de asignatura puede ocupar varias filas (p. ej. un trabajo final): hasta este múltiplo. */
    private const val TALL_FACTOR = 6
    private const val DOTTED_FILL = 0.75f
    private val TITLE_WORDS = listOf("malla", "plan de estudio", "pensum", "curricul")
    private val GENERIC_TITLES = setOf("malla curricular", "malla", "plan de estudios", "plan de estudio", "pensum", "malla academica")
    private val SEMESTER_SUFFIX = Regex("""([ivx]{1,5})\s?s""")
    /** Código entre paréntesis dentro del recuadro: letras y cifras, p. ej. «(CO2101)» o «(CO21O1)». */
    private val CODE = Regex("""\(\s*([A-Z]{2,5}[\s-]?[0-9][0-9A-Z]{1,6})\s*\)""")
    /** Texto de ejemplo de una leyenda («Xxxxx», «(código)»): el recuadro no es una asignatura. */
    private val PLACEHOLDER = Regex("""^\(?(x{3,}|codigo|nombre de la asignatura)\)?$""")

    // ---- Clases de color: 0 fondo, oscuro, gris y 12 tonos ----
    private const val BACKGROUND = 0
    private const val DARK = 1
    private const val GRAY = 2
    private const val HUE0 = 3
    private const val CLASSES = HUE0 + 12

    /**
     * La mejor de dos lecturas de la misma página (p. ej. a escala 1 y 2): más asignaturas, luego
     * más flechas seguras y luego menos sin seguir. `null` solo si las dos lo son.
     */
    fun better(a: CurriculumDiagram?, b: CurriculumDiagram?): CurriculumDiagram? {
        if (a == null || b == null) return a ?: b
        val score = compareBy<CurriculumDiagram>({ it.subjects.size }, { d -> d.links.count { it.certain } }, { -it.unresolvedLinks })
        return if (score.compare(b, a) > 0) b else a
    }

    /**
     * Alto de la tinta oscura de una línea de texto: el bloque más largo de filas seguidas con
     * algún píxel oscuro dentro de su caja ([pixels], [width] × [height]). 0 si no hay tinta oscura.
     */
    fun inkHeight(pixels: IntArray, width: Int, height: Int): Int {
        var best = 0
        var run = 0
        for (y in 0 until height) {
            val dark = (0 until width).any { x -> classOf(pixels[y * width + x]) == DARK }
            run = if (dark) run + 1 else 0
            best = maxOf(best, run)
        }
        return best
    }

    /**
     * Lee la malla de [raster] con el texto de [lines] (en píxeles de la misma imagen). [scale]: 1 si
     * la tinta del texto mide [TARGET_INK_HEIGHT] px, 2 si la imagen está al doble.
     */
    fun read(raster: Raster, lines: List<OcrLine>, scale: Int = 1): CurriculumDiagram? {
        val px = Px(scale)
        val image = Classified(raster, px)
        val horizontal = image.segments(horizontal = true)
        val vertical = image.segments(horizontal = false)
        val boxes = boxes(horizontal, vertical, px)
        if (boxes.count { !it.tall } < MIN_SUBJECTS) return null

        val textLines = lines.filter { it.text.isNotBlank() }
        val header = headerRow(textLines, boxes.map { it.box })
        val belowHeader = header?.let { row -> row.maxOf { it.line.bottom } } ?: Int.MIN_VALUE
        // Recuadros con nombre, debajo de los encabezados y que no son la leyenda.
        val regularWidth = boxes.filter { !it.tall }.map { it.box.right - it.box.left }.sorted().let { it[it.size / 2] }
        val named = boxes.mapNotNull { box ->
            if (box.box.top < belowHeader) return@mapNotNull null
            val inside = textLines.filter { box.box.contains((it.left + it.right) / 2f, it.centerY) }
            if (inside.isEmpty() || inside.any { legendKind(it.text) != null }) return@mapNotNull null
            val content = contentOf(box.box, inside) ?: return@mapNotNull null
            // Un recuadro alto solo es una asignatura si tiene su código y el ancho de las demás
            // (p. ej. un trabajo final que ocupa toda la columna); si no, es un marco o la leyenda.
            if (box.tall && (content.code == null || box.box.right - box.box.left > regularWidth * 1.6f)) return@mapNotNull null
            Named(box, inside, content)
        }.let { all ->
            // Si casi todas tienen código, un recuadro sin ninguno es de la leyenda o un rótulo.
            if (all.count { it.content.codes > 0 } >= 0.8f * all.size) all.filter { it.content.codes > 0 } else all
        }
        if (named.size < MIN_SUBJECTS) return null

        val (columns, fromHeaders) = columns(header, named.map { it.found.box })
        val spacing = medianSpacing(columns.map { it.centerX })
        val subjects = named.mapIndexed { index, (box, inside, content) ->
            val column = columns.minByOrNull { abs(it.centerX - box.box.centerX) }
                ?.takeIf { abs(it.centerX - box.box.centerX) <= spacing * 0.75f }
            DiagramSubject(
                key = "d${index + 1}",
                name = content.name,
                code = content.code,
                column = column?.sequence,
                box = box.box,
                lowConfidence = OcrLayout.isLowQuality(inside),
            )
        }

        val subjectBoxes = named.map { it.found }
        val connectors = bridgeCrossings((horizontal + vertical).filter { insideFraction(it, subjectBoxes, px) < 0.7f }, px)
        val legend = legendStyles(textLines, horizontal, vertical, image)
        val (links, unresolved, styles) = links(image, subjectBoxes, subjects, connectors)
        val single = styles.size == 1
        val kinded = links.map { (link, style) ->
            if (link.kind == RequirementKind.CONCURRENT) return@map link
            val kind = legendKindOf(style, legend)
            link.copy(kind = kind ?: RequirementKind.PASSED, certain = link.certain && (kind != null || single))
        }
        return CurriculumDiagram(
            title = title(textLines, boxes.map { it.box }),
            columns = columns,
            columnsFromHeaders = fromHeaders,
            subjects = subjects,
            links = kinded.distinctBy { Triple(it.from, it.to, it.kind) },
            unresolvedLinks = unresolved,
            kindsFromLegend = legend.isNotEmpty(),
        )
    }

    // ---- Píxeles ----

    private class Classified(raster: Raster, val px: Px) {
        val width = raster.width
        val height = raster.height
        /** Brillo del papel: en una foto no es blanco puro (sombra, papel gris). */
        private val paper = paperLevel(raster.pixels)
        val classes = ByteArray(width * height).also { out ->
            for (i in out.indices) out[i] = classOf(raster.pixels[i], paper).toByte()
        }

        fun at(x: Int, y: Int): Int = if (x in 0 until width && y in 0 until height) classes[y * width + x].toInt() else BACKGROUND

        /** Tramos horizontales (o verticales): rachas largas de una clase, agrupadas si son finas. */
        fun segments(horizontal: Boolean): List<Segment> {
            val (outer, inner) = if (horizontal) height to width else width to height
            val result = mutableListOf<Segment>()
            val active = mutableListOf<Segment>()
            val start = IntArray(CLASSES) { -1 }
            val end = IntArray(CLASSES) { -1 }
            for (pos in 0 until outer) {
                start.fill(-1)
                val runs = mutableListOf<Triple<Int, Int, Int>>()
                fun flush(k: Int) {
                    if (start[k] >= 0 && end[k] - start[k] + 1 >= px.minLength) runs += Triple(k, start[k], end[k])
                }
                for (t in 0 until inner) {
                    val k = if (horizontal) at(t, pos) else at(pos, t)
                    if (k == BACKGROUND) continue
                    if (start[k] >= 0 && t - end[k] <= px.maxGap + 1) {
                        end[k] = t
                    } else {
                        flush(k)
                        start[k] = t
                        end[k] = t
                    }
                }
                for (k in 0 until CLASSES) flush(k)
                active.removeAll { pos - it.p1 > 1 }
                for ((k, a, b) in runs) {
                    val match = active.firstOrNull { s ->
                        s.k == k && minOf(b, s.b) - maxOf(a, s.a) > 0.8f * maxOf(b - a, s.b - s.a)
                    }
                    if (match != null) {
                        match.p1 = pos
                        match.a = minOf(match.a, a)
                        match.b = maxOf(match.b, b)
                    } else {
                        Segment(horizontal, k, a, b, pos, pos).also { active += it; result += it }
                    }
                }
            }
            return result.filter { it.thickness <= px.maxThickness }
        }
    }

    /** Percentil 75 del canal más brillante: en una malla casi todo es papel. */
    private fun paperLevel(pixels: IntArray): Int {
        val histogram = IntArray(256)
        var samples = 0
        for (i in pixels.indices step 7) {
            val p = pixels[i]
            histogram[maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)]++
            samples++
        }
        var seen = 0
        for (level in 0..255) {
            seen += histogram[level]
            if (seen * 4 >= samples * 3) return level
        }
        return 255
    }

    private fun classOf(argb: Int, paper: Int = 255): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val max = maxOf(r, g, b)
        val chroma = max - minOf(r, g, b)
        return when {
            // Cerca del brillo del papel y casi sin color: fondo (también en fotos con sombra).
            chroma < 40 && max >= paper - 45 -> BACKGROUND
            // Color también por saturación en lo que es más oscuro que el papel: en una foto
            // oscura el morado sigue siendo morado aunque sus valores bajen. Los tonos claros
            // (antialias sobre el papel) no cuentan, para no engrosar las líneas.
            // Y las líneas finas y pálidas de una imagen pequeña ampliada (azul claro casi gris).
            chroma >= 50 || (chroma >= 30 && chroma * 4 >= max && max < paper - 45) ||
                (chroma >= 24 && chroma * 8 >= max && max < paper - 40) -> {
                val hue = when (max) {
                    r -> ((g - b).toFloat() / chroma).let { if (it < 0) it + 6 else it }
                    g -> (b - r).toFloat() / chroma + 2
                    else -> (r - g).toFloat() / chroma + 4
                } * 60f
                HUE0 + (hue / 30f).toInt().mod(12)
            }
            max < minOf(110, paper - 60) -> DARK
            chroma < 40 && max < minOf(200, paper - 45) -> GRAY
            else -> BACKGROUND
        }
    }

    /** Tramo: [a]..[b] a lo largo, [p0]..[p1] a lo ancho (filas si es horizontal). */
    private class Segment(val horizontal: Boolean, val k: Int, var a: Int, var b: Int, val p0: Int, var p1: Int) {
        val thickness: Int get() = p1 - p0 + 1
        val center: Float get() = (p0 + p1) / 2f
        val ends: List<Pair<Float, Float>>
            get() = if (horizontal) listOf(a.toFloat() to center, b.toFloat() to center) else listOf(center to a.toFloat(), center to b.toFloat())

        fun touches(point: Pair<Float, Float>, touch: Int): Boolean {
            val (x, y) = point
            return if (horizontal) abs(y - center) <= touch && x >= a - touch && x <= b + touch
            else abs(x - center) <= touch && y >= a - touch && y <= b + touch
        }
    }

    /**
     * Une los trozos de una misma línea cortada al cruzar otra (sobre todo las punteadas): si no,
     * sus extremos junto a la otra línea parecerían una derivación y unirían dos flechas distintas.
     */
    private fun bridgeCrossings(segments: List<Segment>, px: Px): List<Segment> {
        // También absorbe trozos finos paralelos de la misma línea (antialias en el cruce), que
        // tocarían a las dos líneas a la vez.
        // Un hueco mayor que el de una línea punteada solo se salva si otra línea cruza por él: dos
        // líneas distintas pueden quedar alineadas con un hueco pequeño entre ellas.
        fun crossedGap(line: Segment, from: Int, to: Int) = from <= to + px.maxGap || segments.any { c ->
            c.horizontal != line.horizontal && c.center > to && c.center < from && c.a <= line.center + px.touch && c.b >= line.center - px.touch
        }
        val kept = mutableListOf<Segment>()
        for (next in segments.sortedByDescending { it.b - it.a }) {
            val same = kept.firstOrNull { s ->
                s.horizontal == next.horizontal && s.k == next.k && abs(s.center - next.center) <= 2.5f * px.s &&
                    next.a <= s.b + 3 * px.maxGap && next.b >= s.a - 3 * px.maxGap &&
                    (if (next.a > s.b) crossedGap(s, next.a, s.b) else if (s.a > next.b) crossedGap(s, s.a, next.b) else true)
            }
            // Tramo corto pegado en paralelo a uno largo: la curva de un salto al cruzar, no una línea.
            val arc = same == null && next.b - next.a <= 3 * px.minLength && kept.any { s ->
                s.horizontal == next.horizontal && s.k == next.k && abs(s.center - next.center) <= 5 * px.s &&
                    next.a >= s.a - px.s && next.b <= s.b + px.s
            }
            if (same != null) {
                same.a = minOf(same.a, next.a)
                same.b = maxOf(same.b, next.b)
            } else if (!arc) {
                kept += Segment(next.horizontal, next.k, next.a, next.b, next.p0, next.p1)
            }
        }
        return kept
    }

    // ---- Recuadros ----

    /** [tall]: más alto que un recuadro normal; solo vale si resulta ser una asignatura con código. */
    private class FoundBox(val box: DiagramBox, val k: Int, val tall: Boolean = false)

    /** Dos tramos horizontales (arriba y abajo) con el mismo ancho y verticales en sus extremos. */
    private fun boxes(horizontal: List<Segment>, vertical: List<Segment>, px: Px): List<FoundBox> {
        val verticalByClass = vertical.groupBy { it.k }
        val found = mutableListOf<FoundBox>()
        for (top in horizontal) for (bottom in horizontal) {
            if (bottom === top || bottom.k != top.k) continue
            val dy = bottom.p0 - top.p1
            if (dy !in px.boxMinHeight..px.boxMaxHeight * TALL_FACTOR) continue
            if (abs(top.a - bottom.a) > px.edgeTolerance || abs(top.b - bottom.b) > px.edgeTolerance) continue
            val left = minOf(top.a, bottom.a)
            val right = maxOf(top.b, bottom.b)
            if (right - left < px.boxMinWidth) continue
            val y1 = top.p0
            val y2 = bottom.p1
            val sides = verticalByClass[top.k].orEmpty()
            // El lado puede faltar un poco en las esquinas. El cuadrito de créditos puede tapar más
            // arriba de un lado, pero entonces el otro debe estar completo (si no, son líneas sueltas).
            val corner = maxOf(12 * px.s, (y2 - y1) / 8)
            val credit = maxOf(corner, (y2 - y1) / 4)
            fun side(x: Int, top: Int) = sides.any { abs(it.center - x) <= px.edgeTolerance && it.a <= y1 + top && it.b >= y2 - corner }
            val complete = side(left, corner) && side(right, corner)
            val creditCovered = (side(left, corner) && side(right, credit)) || (side(left, credit) && side(right, corner))
            if (complete || creditCovered) found += FoundBox(DiagramBox(left, y1, right, y2), top.k, tall = dy > px.boxMaxHeight)
        }
        val unique = mutableListOf<FoundBox>()
        for (box in found.sortedWith(compareBy({ it.box.left }, { it.box.top }))) {
            if (unique.none { abs(it.box.left - box.box.left) <= 6 * px.s && abs(it.box.top - box.box.top) <= 6 * px.s }) unique += box
        }
        fun DiagramBox.inside(outer: DiagramBox) = left >= outer.left && right <= outer.right && top >= outer.top && bottom <= outer.bottom
        // Un «recuadro» dentro de otro sale de trazos del texto (letras subrayadas, tablas internas…).
        // Uno alto que contiene recuadros normales es un marco (una columna, la leyenda): no cuenta.
        val regular = unique.filter { !it.tall }
        return regular.filter { inner -> regular.none { outer -> outer !== inner && inner.box.inside(outer.box) } } +
            unique.filter { it.tall && regular.none { inner -> inner.box.inside(it.box) } }
    }

    private fun insideFraction(segment: Segment, boxes: List<FoundBox>, px: Px): Float {
        val m = 3 * px.s
        var inside = 0
        var total = 0
        for (t in segment.a..segment.b step 2) {
            total++
            val (x, y) = if (segment.horizontal) t.toFloat() to segment.center else segment.center to t.toFloat()
            if (boxes.any { x >= it.box.left - m && x <= it.box.right + m && y >= it.box.top - m && y <= it.box.bottom + m }) inside++
        }
        return inside.toFloat() / maxOf(1, total)
    }

    /** [codes]: cuántos códigos tenía el recuadro (una optativa puede tener varios y quedarse sin [code]). */
    private data class Content(val name: String, val code: String?, val codes: Int = if (code != null) 1 else 0)

    private data class Named(val found: FoundBox, val inside: List<OcrLine>, val content: Content)

    /**
     * Nombre y código de un recuadro. Se quitan los créditos (una cifra suelta en la esquina
     * superior derecha: UniFlow no los guarda) y el código entre paréntesis. `null` si es un
     * recuadro de ejemplo de la leyenda o se queda sin nombre.
     */
    private fun contentOf(box: DiagramBox, lines: List<OcrLine>): Content? {
        val width = box.right - box.left
        val height = box.bottom - box.top
        // Los créditos van en su propia línea, o al final de una pero más altos o más separados que
        // una palabra; «Optativa 1» conserva su número.
        fun isCredit(word: OcrLine, line: List<OcrLine>): Boolean {
            if (!word.text.trim().let { t -> t.length <= 2 && t.all { it.isDigit() } }) return false
            if ((word.left + word.right) / 2f <= box.left + 0.7f * width || word.centerY >= box.top + 0.4f * height) return false
            if (line.size <= 1) return true
            if (word !== line.last()) return false
            val previous = line[line.size - 2]
            val others = line.dropLast(1)
            val gap = word.left - previous.right
            // Encimado con la palabra anterior: es otro objeto del dibujo, no la siguiente palabra.
            return abs(others.map { it.centerY }.average() - word.centerY) > 0.1f * word.height || gap > 0.4f * word.height || gap < 0
        }
        val kept = lines.mapNotNull { line ->
            val all = line.words.ifEmpty { listOf(line) }
            val words = all.filterNot { isCredit(it, all) }
            if (words.isEmpty()) null else line.copy(text = words.joinToString(" ") { it.text.trim() })
        }
        val plainWords = kept.flatMap { it.text.split(' ') }.map { CurriculumInterpreter.plain(it) }.filter { it.isNotEmpty() && it != "#" }
        if (plainWords.isNotEmpty() && plainWords.all { PLACEHOLDER.matches(it) }) return null
        val text = nameOf(kept)
        val codes = CODE.findAll(text).map { it.groupValues[1].replace(Regex("""[\s-]"""), "") }.toList()
        val name = CODE.replace(text, " ").replace(Regex("""\s+"""), " ").trim()
        if (name.count { it.isLetter() } < 2) return null
        return Content(name, codes.distinct().singleOrNull(), codes.distinct().size)
    }

    private fun nameOf(lines: List<OcrLine>): String {
        val ordered = lines.sortedWith(compareBy({ it.top }, { it.left })).map { it.text.trim() }
        val builder = StringBuilder()
        for (part in ordered) {
            when {
                builder.isEmpty() -> builder.append(part)
                // Palabra cortada con guion al final de la línea.
                builder.endsWith("-") && part.firstOrNull()?.isLowerCase() == true -> builder.setLength(builder.length - 1).also { builder.append(part) }
                else -> builder.append(' ').append(part)
            }
        }
        return builder.toString().replace(Regex("""\s+"""), " ").trim()
    }

    // ---- Columnas ----

    private class HeaderCell(val line: OcrLine, val sequence: Int, val type: PeriodType?)

    /**
     * Fila de encabezados: tres o más líneas a la misma altura que son números de período
     * (I, II, 1, «Semestre 3»…), fuera de los recuadros y con la secuencia creciente.
     */
    private fun headerRow(lines: List<OcrLine>, boxes: List<DiagramBox>): List<HeaderCell>? {
        val cells = lines.flatMap { line ->
            if (boxes.any { it.contains((line.left + line.right) / 2f, line.centerY) }) return@flatMap emptyList()
            headerOf(line.text)?.let { (sequence, type) -> return@flatMap listOf(HeaderCell(line, sequence, type)) }
            // «I II III» en una sola línea: cada palabra es un encabezado, con su propia caja.
            line.words.mapNotNull { word -> headerOf(word.text)?.let { (sequence, type) -> HeaderCell(word, sequence, type) } }
        }
        val rows = cells.groupBy { cell -> cells.first { abs(it.line.centerY - cell.line.centerY) <= maxOf(it.line.height, cell.line.height) }.line }
        return rows.values
            .map { row -> row.sortedBy { it.line.left }.distinctBy { it.sequence } }
            .filter { row -> row.size >= 2 && row.zipWithNext().all { (a, b) -> b.sequence > a.sequence } }
            .maxByOrNull { it.size }
    }

    /** Número de período de un encabezado de columna. Acepta números sueltos (I, IV, 3). */
    internal fun headerOf(text: String): Pair<Int, PeriodType?>? {
        val plain = CurriculumInterpreter.plain(text).trim('.', ':', ' ')
        if (plain.isEmpty()) return null
        // El OCR confunde a veces la I romana con l o |.
        val numeral = plain.replace('|', 'i').replace('l', 'i')
        CurriculumInterpreter.sequenceOf(numeral)?.takeIf { numeral.length <= 5 && numeral.all { it.isLetterOrDigit() } }?.let { return it to null }
        // «IS», «IIS», «XS»: número romano de semestre con la S pegada (#124).
        SEMESTER_SUFFIX.matchEntire(numeral)?.let { match ->
            CurriculumInterpreter.sequenceOf(match.groupValues[1])?.let { return it to PeriodType.SEMESTER }
        }
        return CurriculumInterpreter.periodHeading(text)?.let { (_, sequence, type) -> sequence?.let { it to type } }
    }

    /**
     * Las columnas salen siempre de la posición de los recuadros. Los encabezados leídos solo
     * fijan la numeración: basta con que la mayoría coincida con la posición de su columna
     * (p. ej. IV en la cuarta, VII en la séptima) para numerar todas, aunque el OCR no haya leído
     * o haya leído mal alguno.
     */
    private fun columns(header: List<HeaderCell>?, boxes: List<DiagramBox>): Pair<List<DiagramColumn>, Boolean> {
        val width = boxes.map { it.right - it.left }.sorted().let { it[it.size / 2] }
        val centers = boxes.map { it.centerX }.sorted()
        val groups = mutableListOf(mutableListOf(centers.first()))
        for (x in centers.drop(1)) {
            if (x - groups.last().last() > width / 2) groups += mutableListOf(x) else groups.last() += x
        }
        val clusters = groups.map { it.sum() / it.size }

        if (header != null) {
            val matches = header.mapNotNull { cell ->
                val x = (cell.line.left + cell.line.right) / 2
                val index = clusters.indices.minByOrNull { abs(clusters[it] - x) } ?: return@mapNotNull null
                if (abs(clusters[index] - x) <= width) index to cell else null
            }
            val (offset, votes) = matches.groupingBy { (index, cell) -> cell.sequence - index }.eachCount()
                .maxByOrNull { it.value }?.toPair() ?: (0 to 0)
            if (offset >= 1 && votes >= 2 && votes * 2 > matches.size) {
                val type = header.mapNotNull { it.type }.distinct().singleOrNull()
                val roman = header.any { cell -> cell.line.text.trim().all { it.isLetter() } }
                return clusters.mapIndexed { index, x ->
                    val sequence = index + offset
                    val read = matches.firstOrNull { (i, cell) -> i == index && cell.sequence == sequence }?.second?.line?.text?.trim()
                    // «IS», «IIS»…: se nombra «Semestre I», «Semestre II»… (#124).
                    val label = when {
                        type == PeriodType.SEMESTER && header.any { SEMESTER_SUFFIX.matches(CurriculumInterpreter.plain(it.line.text)) } -> "Semestre ${roman(sequence)}"
                        read != null -> read
                        roman -> roman(sequence)
                        else -> sequence.toString()
                    }
                    DiagramColumn(sequence, label, x, type)
                } to true
            }
        }
        // Sin encabezados fiables: numeradas de izquierda a derecha, para revisar.
        return clusters.mapIndexed { index, x -> DiagramColumn(index + 1, "${index + 1}", x) } to false
    }

    private fun roman(number: Int): String {
        val values = listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
        var rest = number
        return buildString {
            for ((value, symbol) in values) while (rest >= value) {
                append(symbol)
                rest -= value
            }
        }
    }

    private fun medianSpacing(centers: List<Int>): Float {
        val gaps = centers.sorted().zipWithNext { a, b -> b - a }.sorted()
        return if (gaps.isEmpty()) Float.MAX_VALUE else gaps[gaps.size / 2].toFloat()
    }

    private fun title(lines: List<OcrLine>, boxes: List<DiagramBox>): String? {
        val firstBox = boxes.minOfOrNull { it.top } ?: return null
        return lines
            .filter { it.bottom < firstBox && boxes.none { box -> box.contains((it.left + it.right) / 2f, it.centerY) } }
            .sortedBy { it.top }
            .map { it.text.trim() }
            .filter { CurriculumInterpreter.looksLikeTitle(it) }
            // «Malla curricular de…» antes que el nombre de la universidad o la facultad. Si es solo
            // «Malla curricular», la carrera suele ir en la línea siguiente (#124).
            .let { titles ->
                val index = titles.indexOfFirst { t -> TITLE_WORDS.any { it in CurriculumInterpreter.plain(t) } }
                when {
                    index < 0 -> titles.firstOrNull()
                    CurriculumInterpreter.plain(titles[index]) in GENERIC_TITLES -> titles.getOrNull(index + 1) ?: titles[index]
                    else -> titles[index]
                }
            }
    }

    // ---- Leyenda ----

    private data class Style(val k: Int, val dotted: Boolean)

    /**
     * Tipo que la leyenda da a un estilo de flecha. La muestra de la leyenda puede tener un tono
     * apenas distinto y caer en la clase de tono vecina: se acepta la vecina si no hay una exacta.
     */
    private fun legendKindOf(style: Style, legend: Map<Style, RequirementKind>): RequirementKind? {
        legend[style]?.let { return it }
        if (style.k < HUE0) return null
        return legend.entries.firstOrNull { (sample, _) ->
            sample.dotted == style.dotted && sample.k >= HUE0 && (sample.k - style.k).mod(12).let { it == 1 || it == 11 }
        }?.value
    }

    /** Tipo de requisito que nombra una entrada de la leyenda. Precedencia = haber cursado (decisión del usuario). */
    internal fun legendKind(text: String): RequirementKind? {
        val plain = CurriculumInterpreter.plain(text)
        return when {
            Regex("""co-?r?requisito|precedencia|precedente""").containsMatchIn(plain) -> RequirementKind.TAKEN
            // También «prequisito», con la errata de alguna malla.
            Regex("""pre-?r?r?e?quisito|^requisito""").containsMatchIn(plain) -> RequirementKind.PASSED
            else -> null
        }
    }

    /**
     * Estilo (color y trazo) de la muestra de cada entrada de la leyenda: un trazo de al menos dos
     * alturas de línea al lado, debajo o encima del texto, horizontal o vertical. Cada muestra se
     * asigna a la entrada más cercana, para no tomar la de la vecina.
     */
    private fun legendStyles(lines: List<OcrLine>, horizontal: List<Segment>, vertical: List<Segment>, image: Classified): Map<Style, RequirementKind> {
        val entries = lines.mapNotNull { line -> legendKind(line.text)?.let { line to it } }
        if (entries.isEmpty()) return emptyMap()
        fun Segment.mid() = if (this.horizontal) (a + b) / 2f to center else center to (a + b) / 2f
        fun distance(segment: Segment, line: OcrLine): Float {
            val (x, y) = segment.mid()
            return abs(x - (line.left + line.right) / 2f) + abs(y - line.centerY)
        }
        val nearby = (horizontal + vertical).filter { segment ->
            entries.any { (line, _) ->
                val reach = 8 * line.height
                segment.b - segment.a >= 2 * line.height && segment.mid().let { (x, y) ->
                    x >= line.left - reach && x <= line.right + reach && abs(y - line.centerY) <= 3 * line.height
                }
            }
        }
        val owner = nearby.groupBy { segment -> entries.minBy { (line, _) -> distance(segment, line) }.first }
        val result = mutableMapOf<Style, RequirementKind>()
        for ((line, kind) in entries) {
            val candidates = owner[line].orEmpty()
            // De color antes que oscuro (podría ser el propio texto) y oscuro antes que gris.
            val sample = (candidates.filter { it.k >= HUE0 }.ifEmpty { candidates.filter { it.k == DARK } }.ifEmpty { candidates })
                .minByOrNull { distance(it, line) }
                ?: continue
            result.putIfAbsent(Style(sample.k, dotted(sample, image)), kind)
        }
        return result
    }

    /**
     * Línea punteada: le falta tinta a lo largo. No cuentan los huecos por donde pasa otra línea
     * (una línea continua que «salta» al cruzarla).
     */
    private fun dotted(segment: Segment, image: Classified): Boolean {
        val c = segment.center.toInt()
        val g = image.px.s
        fun at(t: Int, d: Int) = if (segment.horizontal) image.at(t, c + d) else image.at(c + d, t)
        fun crossed(t: Int) = (2 * g..5 * g).any { at(t, it) != BACKGROUND } && (2 * g..5 * g).any { at(t, -it) != BACKGROUND }
        var hits = 0
        var gapStart = -1
        for (t in segment.a..segment.b + 1) {
            val hit = t <= segment.b && (-1..1).any { d -> at(t, d) == segment.k }
            if (hit) hits++
            if (!hit && gapStart < 0) gapStart = t
            if (hit || t > segment.b) {
                if (gapStart >= 0 && crossed((gapStart + t - 1) / 2)) hits += minOf(t, segment.b + 1) - gapStart
                if (hit) gapStart = -1
            }
        }
        return hits.toFloat() / maxOf(1, segment.b - segment.a + 1) < DOTTED_FILL
    }

    // ---- Flechas ----

    /** [gap]: píxeles entre el borde del recuadro y la línea. */
    private class Contact(val box: Int, val k: Int, val x: Int, val y: Int, val dx: Int, val dy: Int, val gap: Int = 0)

    private class Links(val links: List<Pair<DiagramLink, Style>>, val unresolved: Int, val styles: Set<Style>) {
        operator fun component1() = links
        operator fun component2() = unresolved
        operator fun component3() = styles
    }

    /**
     * Tramos unidos solo por sus extremos (esquinas y derivaciones), nunca por cruces. Cada grupo
     * une los recuadros que toca: los que reciben la punta de flecha son los destinos.
     */
    private fun links(image: Classified, boxes: List<FoundBox>, subjects: List<DiagramSubject>, connectors: List<Segment>): Links {
        val parent = IntArray(connectors.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        val touch = image.px.touch
        val dotted = BooleanArray(connectors.size) { dotted(connectors[it], image) }
        fun touchOf(i: Int, j: Int) = if (dotted[i] || dotted[j]) image.px.dottedTouch else touch
        /**
         * Tramo que sigue a [s] al otro lado de [t] cuando [s] termina sobre el interior de [t]: la
         * línea «salta» al cruzar y gira enseguida, así que el trozo tras el salto es demasiado corto
         * para ser un tramo. `null` si no hay: entonces es una derivación real.
         */
        fun afterHop(si: Int, end: Pair<Float, Float>, ti: Int): Int? {
            val s = connectors[si]
            val t = connectors[ti]
            if (s.horizontal == t.horizontal) return null
            val along = if (t.horizontal) end.first else end.second
            if (along <= t.a + touch || along >= t.b - touch) return null // esquina, no cruce
            val across = if (t.horizontal) end.second else end.first
            if (abs(across - t.center) > touch) return null
            // Lado de t en que queda el cuerpo de s: la continuación está en el otro.
            val side = (s.a + s.b) / 2f - t.center
            return connectors.indices.firstOrNull { ui ->
                val u = connectors[ui]
                ui != si && ui != ti && u.k == s.k && u.ends.any { (fx, fy) ->
                    val fAcross = if (t.horizontal) fy else fx
                    val fAlong = if (t.horizontal) fx else fy
                    abs(fAlong - along) <= touch && abs(fAcross - t.center) <= 2 * touch && (fAcross - t.center) * side < 0
                }
            }
        }
        /** La línea de [s] sigue al otro lado de [t] (la cruza con un salto): no es una derivación. */
        fun crossesOver(s: Segment, end: Pair<Float, Float>, t: Segment): Boolean {
            if (s.horizontal == t.horizontal) return false
            val along = if (t.horizontal) end.first else end.second
            if (along <= t.a + touch || along >= t.b - touch) return false
            val outward = if ((if (s.horizontal) end.first else end.second) > (s.a + s.b) / 2f) 1 else -1
            val line = s.center.toInt()
            val g = image.px.s
            var run = 0
            for (d in (t.thickness / 2 + 2 * g)..(2 * touch)) {
                val pos = t.center.toInt() + outward * d
                val hit = (-g..g).any { o -> (if (s.horizontal) image.at(pos, line + o) else image.at(line + o, pos)) == s.k }
                run = if (hit) run + 1 else 0
                if (run >= 3 * g) return true
            }
            return false
        }
        for (i in connectors.indices) for (j in connectors.indices) {
            if (i == j) continue
            val s = connectors[i]
            val t = connectors[j]
            if (s.k != t.k) continue
            for (end in s.ends) {
                if (!t.touches(end, touchOf(i, j))) continue
                val hop = afterHop(i, end, j)
                when {
                    hop != null -> parent[find(i)] = find(hop)
                    crossesOver(s, end, t) -> Unit
                    else -> parent[find(i)] = find(j)
                }
            }
        }

        // Cada extremo de un recuadro, con el tramo al que llega y su posición en él.
        class End(val box: Int, val segment: Int, val pos: Float)
        class Group { val sources = mutableListOf<End>(); val targets = mutableListOf<End>(); var style: Style? = null }
        val groups = mutableMapOf<Int, Group>()
        for ((index, box) in boxes.withIndex()) {
            for (contact in contacts(image, index, box)) {
                // El tramo cuyo extremo queda más cerca: otro alineado puede terminar un poco antes.
                val hit = connectors.indices
                    .filter { i -> connectors[i].k == contact.k && endNear(connectors[i], contact, image.px) }
                    .minByOrNull { i -> connectors[i].ends.minOf { (ex, ey) -> abs(ex - contact.x) + abs(ey - contact.y) } } ?: continue
                val arrow = isArrow(image, contact)
                // Sin punta, la línea sale del borde mismo; si no, pasa cerca o gira antes de llegar.
                if (!arrow && contact.gap > 2 * image.px.s) continue
                val group = groups.getOrPut(find(hit)) { Group() }
                if (group.style == null) group.style = Style(contact.k, dotted(connectors[hit], image))
                val segment = connectors[hit]
                val pos = segment.ends.minBy { (ex, ey) -> abs(ex - contact.x) + abs(ey - contact.y) }.let { (ex, ey) -> if (segment.horizontal) ex else ey }
                val end = End(index, hit, pos)
                if (arrow) group.targets += end else group.sources += end
            }
        }
        val links = mutableListOf<Pair<DiagramLink, Style>>()
        var unresolved = 0
        for (group in groups.values) {
            val style = group.style ?: continue
            val targetBoxes = group.targets.map { it.box }.toSet()
            val sources = group.sources.filter { it.box !in targetBoxes }
            if (sources.isEmpty() && targetBoxes.size >= 2) {
                // Solo puntas: una flecha de doble punta (o varias unidas) entre asignaturas del
                // mismo período es «cursar a la vez» (#122) en todos los sentidos.
                val columns = targetBoxes.map { subjects[it].column }.toSet()
                if (columns.size == 1 && columns.single() != null) {
                    for (a in targetBoxes) for (b in targetBoxes) if (a != b) {
                        links += DiagramLink(subjects[a].key, subjects[b].key, RequirementKind.CONCURRENT, certain = true) to style
                    }
                    continue
                }
            }
            if (sources.isEmpty() || targetBoxes.isEmpty()) {
                unresolved += maxOf(1, targetBoxes.size)
                continue
            }
            // Varios orígenes y varios destinos en un mismo trazo (líneas que comparten tramos):
            // cada destino se une al origen más cercano siguiendo las líneas.
            val sourceBoxes = sources.map { it.box }.toSet()
            val pairs = if (sourceBoxes.size == 1 || targetBoxes.size == 1) {
                sourceBoxes.flatMap { source -> targetBoxes.map { source to it } }.map { it to true }
            } else {
                val distance = pathDistances(connectors, group.let { g -> connectors.indices.filter { find(it) == find(g.sources.first().segment) } }, image.px)
                group.targets.groupBy { it.box }.flatMap { (target, ends) ->
                    val byDistance = sources.groupBy { it.box }.mapValues { (_, starts) ->
                        starts.minOf { start -> ends.minOf { end -> distance(start.segment, start.pos, end.segment, end.pos) } }
                    }
                    val best = byDistance.values.min()
                    byDistance.filterValues { it <= best * 1.1f + 1 }.keys.map { (it to target) to false }
                }
            }
            for ((pair, certain) in pairs) {
                val from = subjects[pair.first]
                val to = subjects[pair.second]
                // Una flecha hacia atrás o dentro de la misma columna es rara: se revisa.
                val forward = from.column == null || to.column == null || to.column > from.column
                links += DiagramLink(from.key, to.key, RequirementKind.PASSED, certain && forward) to style
            }
        }
        return Links(links, unresolved, groups.values.mapNotNull { it.style }.toSet())
    }

    /**
     * Distancia siguiendo las líneas entre dos puntos de un mismo trazo ([members]: sus tramos).
     * Los nodos son los extremos de cada tramo y los puntos donde un extremo toca otro tramo.
     */
    private fun pathDistances(connectors: List<Segment>, members: List<Int>, px: Px): (Int, Float, Int, Float) -> Float {
        // Por tramo: posiciones (a lo largo) de sus nodos y el ID de cada nodo.
        val nodes = mutableMapOf<Int, MutableList<Pair<Float, Int>>>()
        var next = 0
        fun add(segment: Int, pos: Float, id: Int = next++): Int = id.also { nodes.getOrPut(segment) { mutableListOf() } += pos to it }
        for (i in members) connectors[i].let { add(i, it.a.toFloat()); add(i, it.b.toFloat()) }
        for (i in members) for (j in members) {
            if (i == j) continue
            val (si, sj) = connectors[i] to connectors[j]
            for ((ex, ey) in si.ends) if (sj.touches(ex to ey, px.touch)) {
                val id = add(i, if (si.horizontal) ex else ey)
                add(j, if (sj.horizontal) ex else ey, id)
            }
        }
        val edges = mutableMapOf<Int, MutableList<Pair<Int, Float>>>()
        for ((_, list) in nodes) {
            val sorted = list.sortedBy { it.first }
            for ((a, b) in sorted.zipWithNext()) {
                val w = b.first - a.first
                edges.getOrPut(a.second) { mutableListOf() } += b.second to w
                edges.getOrPut(b.second) { mutableListOf() } += a.second to w
            }
        }
        fun nearest(segment: Int, pos: Float): Pair<Int, Float>? =
            nodes[segment]?.minByOrNull { abs(it.first - pos) }?.let { it.second to abs(it.first - pos) }
        return { fromSegment, fromPos, toSegment, toPos ->
            val (start, startOffset) = nearest(fromSegment, fromPos) ?: (-1 to 0f)
            val (goal, goalOffset) = nearest(toSegment, toPos) ?: (-2 to 0f)
            val best = mutableMapOf(start to 0f)
            val queue = java.util.PriorityQueue<Pair<Int, Float>>(compareBy { it.second }).apply { add(start to 0f) }
            var found = Float.MAX_VALUE
            while (queue.isNotEmpty()) {
                val (node, d) = queue.poll()
                if (d > (best[node] ?: Float.MAX_VALUE)) continue
                if (node == goal) {
                    found = d
                    break
                }
                for ((other, w) in edges[node].orEmpty()) {
                    val nd = d + w
                    if (nd < (best[other] ?: Float.MAX_VALUE)) {
                        best[other] = nd
                        queue.add(other to nd)
                    }
                }
            }
            if (found == Float.MAX_VALUE) found else found + startOffset + goalOffset
        }
    }

    /** Puntos donde una línea toca el borde del recuadro y se aleja de él. */
    private fun contacts(image: Classified, index: Int, found: FoundBox): List<Contact> {
        val box = found.box
        val result = mutableListOf<Contact>()
        val sides = listOf(
            Triple((box.left..box.right).map { it to box.top }, 0, -1),
            Triple((box.left..box.right).map { it to box.bottom }, 0, 1),
            Triple((box.top..box.bottom).map { box.left to it }, -1, 0),
            Triple((box.top..box.bottom).map { box.right to it }, 1, 0),
        )
        for ((points, dx, dy) in sides) {
            var run: IntArray? = null // k, primer índice, último índice, desplazamiento mínimo, hueco mínimo
            fun close() {
                val r = run ?: return
                run = null
                val (k, first, last, offset) = listOf(r[0], r[1], r[2], r[3])
                val gap = r[4]
                val (sx, sy) = points[(first + last) / 2]
                val x = sx + dx * offset
                val y = sy + dy * offset
                // Debe alejarse de la caja; si no, es una línea que pasa paralela al borde
                // (salvo que arranque pegada a él y gire enseguida, como las punteadas).
                val g = image.px.s
                val span = (0 until 18 * g).filter { t -> image.at(x + dx * t, y + dy * t) == k }
                if (span.isNotEmpty() && (span.last() - span.first() >= 7 * g || gap <= g)) result += Contact(index, k, x, y, dx, dy, gap)
            }
            for ((i, point) in points.withIndex()) {
                val hit = firstClass(image, point.first, point.second, dx, dy, found.k)
                val current = run
                if (current != null && (hit == null || hit[0] != current[0])) close()
                if (hit == null) continue
                val open = run
                if (open == null) {
                    run = intArrayOf(hit[0], i, i, hit[1], hit[2])
                } else {
                    open[2] = i
                    open[3] = minOf(open[3], hit[1])
                    open[4] = minOf(open[4], hit[2])
                }
            }
            close()
        }
        return result
    }

    /**
     * Primera clase de línea al alejarse del borde: localiza el borde (su clase), lo salta y busca
     * unos píxeles más, porque la punta puede no tocarlo. Pide tres píxeles seguidos de la misma
     * clase para no confundirse con el antialias entre el borde y la línea.
     * Devuelve [clase, desplazamiento, hueco tras el borde] o `null`.
     */
    private fun firstClass(image: Classified, x: Int, y: Int, dx: Int, dy: Int, borderClass: Int): IntArray? {
        val g = image.px.s
        var o = -3 * g
        while (o < 5 * g && image.at(x + dx * o, y + dy * o) != borderClass) o++
        while (o < 8 * g && image.at(x + dx * o, y + dy * o) == borderClass) o++
        for (o2 in o until o + 7 * g) {
            val k = image.at(x + dx * o2, y + dy * o2)
            if (k == BACKGROUND || k == GRAY) continue
            if ((1 until 3 * g).all { i -> image.at(x + dx * (o2 + i), y + dy * (o2 + i)) == k }) {
                return intArrayOf(k, o2, o2 - o)
            }
        }
        return null
    }

    private fun endNear(segment: Segment, contact: Contact, px: Px): Boolean = segment.ends.any { (ex, ey) ->
        val along = (ex - contact.x) * contact.dx + (ey - contact.y) * contact.dy
        val across = abs((ex - contact.x) * contact.dy) + abs((ey - contact.y) * contact.dx)
        along >= -4 * px.s && along <= px.reach && across <= px.edgeTolerance
    }

    /** Punta de flecha: estrecha junto al borde y se ensancha hacia ambos lados al alejarse (una esquina, hacia uno). */
    private fun isArrow(image: Classified, contact: Contact): Boolean {
        val g = image.px.s
        val widths = (0 until image.px.arrowProfile).map { t ->
            val cx = contact.x + contact.dx * t
            val cy = contact.y + contact.dy * t
            if (image.at(cx, cy) != contact.k) return@map 0
            val (px, py) = if (contact.dx == 0) 1 to 0 else 0 to 1
            var negative = 0
            while (negative < 14 * g && image.at(cx - px * (negative + 1), cy - py * (negative + 1)) == contact.k) negative++
            var positive = 0
            while (positive < 14 * g && image.at(cx + px * (positive + 1), cy + py * (positive + 1)) == contact.k) positive++
            // Una línea que cruza llega al tope por los dos lados: no es la punta.
            minOf(negative, positive).takeIf { it < 14 * g } ?: 0
        }
        val near = widths.take(6 * g).maxOrNull() ?: 0
        val far = widths.drop(6 * g).maxOrNull() ?: 0
        if (far >= 4 * g && far >= near + 2 * g) return true
        // Punta corta (#124): estrecha en el borde, se ensancha en pocos píxeles y vuelve al grosor del asta.
        // Apunta hacia el recuadro: crece poco a poco desde el borde y la base corta en seco (una
        // punta que se aleja crece de golpe y se afina despacio).
        val head = widths.take(12 * g)
        val peak = head.maxOrNull() ?: 0
        val base = head.lastIndexOf(peak)
        val tip = widths.take(2).maxOrNull() ?: 0
        // Con desenfoque (una imagen ampliada), la base se estrecha en 2 o 3 píxeles en vez de 1.
        val behind = widths.subList(minOf(base + 1, widths.size), minOf(base + 1 + 2 * g, widths.size))
        return peak >= 2 * g && tip <= peak - 2 * g && behind.any { it <= peak - 2 * g }
    }
}
