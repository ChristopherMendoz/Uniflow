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

    /** Menos recuadros con nombre que esto no se considera una malla en diagrama. */
    const val MIN_SUBJECTS = 6

    // ---- Parámetros, en píxeles de la imagen escalada (validados con una malla real) ----
    private const val MAX_THICKNESS = 6 // grosor máximo de una línea
    private const val MIN_LENGTH = 10 // largo mínimo de un tramo
    private const val MAX_GAP = 9 // hueco máximo dentro de un tramo (líneas punteadas)
    private const val TOUCH = MAX_THICKNESS + 3 // un extremo «toca» otro tramo
    private const val BOX_MIN_HEIGHT = 25
    private const val BOX_MAX_HEIGHT = 120
    private const val BOX_MIN_WIDTH = 60
    private const val EDGE_TOLERANCE = 8
    private const val REACH = 30 // del borde del recuadro al extremo del tramo (punta de flecha)
    private const val ARROW_PROFILE = 26
    private const val DOTTED_FILL = 0.75f
    private val TITLE_WORDS = listOf("malla", "plan de estudio", "pensum", "curricul")

    // ---- Clases de color: 0 fondo, oscuro, gris y 12 tonos ----
    private const val BACKGROUND = 0
    private const val DARK = 1
    private const val GRAY = 2
    private const val HUE0 = 3
    private const val CLASSES = HUE0 + 12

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

    fun read(raster: Raster, lines: List<OcrLine>): CurriculumDiagram? {
        val image = Classified(raster)
        val horizontal = image.segments(horizontal = true)
        val vertical = image.segments(horizontal = false)
        val boxes = boxes(horizontal, vertical)
        if (boxes.size < MIN_SUBJECTS) return null

        val textLines = lines.filter { it.text.isNotBlank() }
        val header = headerRow(textLines, boxes.map { it.box })
        val belowHeader = header?.let { row -> row.maxOf { it.line.bottom } } ?: Int.MIN_VALUE
        // Recuadros con nombre, debajo de los encabezados y que no son la leyenda.
        val named = boxes.mapNotNull { box ->
            if (box.box.top < belowHeader) return@mapNotNull null
            val inside = textLines.filter { box.box.contains((it.left + it.right) / 2f, it.centerY) }
            if (inside.isEmpty() || inside.any { legendKind(it.text) != null }) return@mapNotNull null
            box to inside
        }
        if (named.size < MIN_SUBJECTS) return null

        val (columns, fromHeaders) = columns(header, named.map { it.first.box })
        val spacing = medianSpacing(columns.map { it.centerX })
        val subjects = named.mapIndexed { index, (box, inside) ->
            val column = columns.minByOrNull { abs(it.centerX - box.box.centerX) }
                ?.takeIf { abs(it.centerX - box.box.centerX) <= spacing * 0.75f }
            DiagramSubject(
                key = "d${index + 1}",
                name = nameOf(inside),
                column = column?.sequence,
                box = box.box,
                lowConfidence = OcrLayout.isLowQuality(inside),
            )
        }

        val subjectBoxes = named.map { it.first }
        val connectors = bridgeCrossings((horizontal + vertical).filter { insideFraction(it, subjectBoxes) < 0.7f })
        val legend = legendStyles(textLines, horizontal, image)
        val (links, unresolved, styles) = links(image, subjectBoxes, subjects, connectors)
        val single = styles.size == 1
        val kinded = links.map { (link, style) ->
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

    private class Classified(raster: Raster) {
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
                    if (start[k] >= 0 && end[k] - start[k] + 1 >= MIN_LENGTH) runs += Triple(k, start[k], end[k])
                }
                for (t in 0 until inner) {
                    val k = if (horizontal) at(t, pos) else at(pos, t)
                    if (k == BACKGROUND) continue
                    if (start[k] >= 0 && t - end[k] <= MAX_GAP + 1) {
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
            return result.filter { it.thickness <= MAX_THICKNESS }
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
            chroma >= 60 || (chroma >= 30 && chroma * 4 >= max && max < paper - 45) -> {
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

        fun touches(point: Pair<Float, Float>): Boolean {
            val (x, y) = point
            return if (horizontal) abs(y - center) <= TOUCH && x >= a - TOUCH && x <= b + TOUCH
            else abs(x - center) <= TOUCH && y >= a - TOUCH && y <= b + TOUCH
        }
    }

    /**
     * Une los trozos de una misma línea cortada al cruzar otra (sobre todo las punteadas): si no,
     * sus extremos junto a la otra línea parecerían una derivación y unirían dos flechas distintas.
     */
    private fun bridgeCrossings(segments: List<Segment>): List<Segment> {
        // También absorbe trozos finos paralelos de la misma línea (antialias en el cruce), que
        // tocarían a las dos líneas a la vez.
        val kept = mutableListOf<Segment>()
        for (next in segments.sortedByDescending { it.b - it.a }) {
            val same = kept.firstOrNull { s ->
                s.horizontal == next.horizontal && s.k == next.k && abs(s.center - next.center) <= 2.5f &&
                    next.a <= s.b + 3 * MAX_GAP && next.b >= s.a - 3 * MAX_GAP
            }
            if (same != null) {
                same.a = minOf(same.a, next.a)
                same.b = maxOf(same.b, next.b)
            } else {
                kept += Segment(next.horizontal, next.k, next.a, next.b, next.p0, next.p1)
            }
        }
        return kept
    }

    // ---- Recuadros ----

    private class FoundBox(val box: DiagramBox, val k: Int)

    /** Dos tramos horizontales (arriba y abajo) con el mismo ancho y verticales en sus extremos. */
    private fun boxes(horizontal: List<Segment>, vertical: List<Segment>): List<FoundBox> {
        val verticalByClass = vertical.groupBy { it.k }
        val found = mutableListOf<FoundBox>()
        for (top in horizontal) for (bottom in horizontal) {
            if (bottom === top || bottom.k != top.k) continue
            val dy = bottom.p0 - top.p1
            if (dy !in BOX_MIN_HEIGHT..BOX_MAX_HEIGHT) continue
            if (abs(top.a - bottom.a) > EDGE_TOLERANCE || abs(top.b - bottom.b) > EDGE_TOLERANCE) continue
            val left = minOf(top.a, bottom.a)
            val right = maxOf(top.b, bottom.b)
            if (right - left < BOX_MIN_WIDTH) continue
            val y1 = top.p0
            val y2 = bottom.p1
            val sides = verticalByClass[top.k].orEmpty()
            fun side(x: Int) = sides.any { abs(it.center - x) <= EDGE_TOLERANCE && it.a <= y1 + 12 && it.b >= y2 - 12 }
            if (side(left) && side(right)) found += FoundBox(DiagramBox(left, y1, right, y2), top.k)
        }
        val unique = mutableListOf<FoundBox>()
        for (box in found.sortedWith(compareBy({ it.box.left }, { it.box.top }))) {
            if (unique.none { abs(it.box.left - box.box.left) <= 6 && abs(it.box.top - box.box.top) <= 6 }) unique += box
        }
        // Un «recuadro» dentro de otro sale de trazos del texto (letras subrayadas, tablas internas…).
        return unique.filter { inner ->
            unique.none { outer ->
                outer !== inner && inner.box.left >= outer.box.left && inner.box.right <= outer.box.right &&
                    inner.box.top >= outer.box.top && inner.box.bottom <= outer.box.bottom
            }
        }
    }

    private fun insideFraction(segment: Segment, boxes: List<FoundBox>): Float {
        var inside = 0
        var total = 0
        for (t in segment.a..segment.b step 2) {
            total++
            val (x, y) = if (segment.horizontal) t.toFloat() to segment.center else segment.center to t.toFloat()
            if (boxes.any { x >= it.box.left - 3 && x <= it.box.right + 3 && y >= it.box.top - 3 && y <= it.box.bottom + 3 }) inside++
        }
        return inside.toFloat() / maxOf(1, total)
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
                    val label = matches.firstOrNull { (i, cell) -> i == index && cell.sequence == sequence }?.second?.line?.text?.trim()
                        ?: if (roman) roman(sequence) else sequence.toString()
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
            // «Malla curricular de…» antes que el nombre de la universidad o la facultad.
            .let { titles -> titles.firstOrNull { t -> TITLE_WORDS.any { it in CurriculumInterpreter.plain(t) } } ?: titles.firstOrNull() }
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
            Regex("""pre-?r?requisito|^requisito""").containsMatchIn(plain) -> RequirementKind.PASSED
            else -> null
        }
    }

    /** Estilo (color y trazo) de la muestra junto a cada entrada de la leyenda. */
    private fun legendStyles(lines: List<OcrLine>, horizontal: List<Segment>, image: Classified): Map<Style, RequirementKind> {
        val result = mutableMapOf<Style, RequirementKind>()
        for (line in lines) {
            val kind = legendKind(line.text) ?: continue
            val reach = 8 * line.height
            // La muestra es un trazo de al menos dos alturas de línea junto al texto.
            val candidates = horizontal
                .filter { abs(it.center - line.centerY) <= line.height && it.b - it.a >= 2 * line.height }
                .filter { (it.b <= line.left + line.height && it.b >= line.left - reach) || (it.a >= line.right - line.height && it.a <= line.right + reach) }
            // De color antes que oscuro (podría ser el propio texto) y oscuro antes que gris.
            val sample = (candidates.filter { it.k >= HUE0 }.ifEmpty { candidates.filter { it.k == DARK } }.ifEmpty { candidates })
                .minByOrNull { minOf(abs(it.b - line.left), abs(it.a - line.right)) }
                ?: continue
            result.putIfAbsent(Style(sample.k, fill(sample, image) < DOTTED_FILL), kind)
        }
        return result
    }

    private fun fill(segment: Segment, image: Classified): Float {
        val c = segment.center.toInt()
        var hits = 0
        for (t in segment.a..segment.b) {
            val hit = (-1..1).any { d -> (if (segment.horizontal) image.at(t, c + d) else image.at(c + d, t)) == segment.k }
            if (hit) hits++
        }
        return hits.toFloat() / maxOf(1, segment.b - segment.a + 1)
    }

    // ---- Flechas ----

    private class Contact(val box: Int, val k: Int, val x: Int, val y: Int, val dx: Int, val dy: Int)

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
        for (i in connectors.indices) for (j in i + 1 until connectors.size) {
            val s = connectors[i]
            val t = connectors[j]
            if (s.k == t.k && (s.ends.any { t.touches(it) } || t.ends.any { s.touches(it) })) parent[find(i)] = find(j)
        }

        class Group { val sources = mutableSetOf<Int>(); val targets = mutableSetOf<Int>(); var style: Style? = null }
        val groups = mutableMapOf<Int, Group>()
        for ((index, box) in boxes.withIndex()) {
            for (contact in contacts(image, index, box)) {
                val hit = connectors.indices.firstOrNull { i -> connectors[i].k == contact.k && endNear(connectors[i], contact) } ?: continue
                val group = groups.getOrPut(find(hit)) { Group() }
                if (group.style == null) group.style = Style(contact.k, fill(connectors[hit], image) < DOTTED_FILL)
                if (isArrow(image, contact)) group.targets += contact.box else group.sources += contact.box
            }
        }
        val links = mutableListOf<Pair<DiagramLink, Style>>()
        var unresolved = 0
        for (group in groups.values) {
            val style = group.style ?: continue
            val sources = group.sources - group.targets
            if (sources.isEmpty() || group.targets.isEmpty()) {
                unresolved += maxOf(1, group.targets.size)
                continue
            }
            // Varios orígenes y varios destinos en un mismo trazo: no se sabe qué va con qué.
            val certain = sources.size == 1 || group.targets.size == 1
            for (source in sources) for (target in group.targets) {
                val from = subjects[source]
                val to = subjects[target]
                // Una flecha hacia atrás o dentro de la misma columna es rara: se revisa.
                val forward = from.column == null || to.column == null || to.column > from.column
                links += DiagramLink(from.key, to.key, RequirementKind.PASSED, certain && forward) to style
            }
        }
        return Links(links, unresolved, groups.values.mapNotNull { it.style }.toSet())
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
                val span = (0 until 18).filter { t -> image.at(x + dx * t, y + dy * t) == k }
                if (span.isNotEmpty() && (span.last() - span.first() >= 7 || gap <= 1)) result += Contact(index, k, x, y, dx, dy)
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
        var o = -3
        while (o < 5 && image.at(x + dx * o, y + dy * o) != borderClass) o++
        while (o < 8 && image.at(x + dx * o, y + dy * o) == borderClass) o++
        for (o2 in o until o + 7) {
            val k = image.at(x + dx * o2, y + dy * o2)
            if (k == BACKGROUND || k == GRAY) continue
            if (image.at(x + dx * (o2 + 1), y + dy * (o2 + 1)) == k && image.at(x + dx * (o2 + 2), y + dy * (o2 + 2)) == k) {
                return intArrayOf(k, o2, o2 - o)
            }
        }
        return null
    }

    private fun endNear(segment: Segment, contact: Contact): Boolean = segment.ends.any { (ex, ey) ->
        val along = (ex - contact.x) * contact.dx + (ey - contact.y) * contact.dy
        val across = abs((ex - contact.x) * contact.dy) + abs((ey - contact.y) * contact.dx)
        along >= -4 && along <= REACH && across <= EDGE_TOLERANCE
    }

    /** Punta de flecha: estrecha junto al borde y se ensancha hacia ambos lados al alejarse (una esquina, hacia uno). */
    private fun isArrow(image: Classified, contact: Contact): Boolean {
        val widths = (0 until ARROW_PROFILE).map { t ->
            val cx = contact.x + contact.dx * t
            val cy = contact.y + contact.dy * t
            if (image.at(cx, cy) != contact.k) return@map 0
            val (px, py) = if (contact.dx == 0) 1 to 0 else 0 to 1
            var negative = 0
            while (negative < 14 && image.at(cx - px * (negative + 1), cy - py * (negative + 1)) == contact.k) negative++
            var positive = 0
            while (positive < 14 && image.at(cx + px * (positive + 1), cy + py * (positive + 1)) == contact.k) positive++
            minOf(negative, positive)
        }
        val near = widths.take(6).maxOrNull() ?: 0
        val far = widths.drop(6).maxOrNull() ?: 0
        return far >= 4 && far >= near + 2
    }
}
