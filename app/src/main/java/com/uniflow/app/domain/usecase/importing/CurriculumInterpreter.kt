package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ExtractedCurriculum
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedRequirement
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ExtractionWarning
import com.uniflow.app.domain.model.ExtractionWarningCode
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.SourceRef
import java.text.Normalizer
import javax.inject.Inject

/**
 * Interpretación del pensum a partir del texto extraído (#49, IMPORT_PIPELINE §2 y §6). Reglas
 * heurísticas, aisladas del formato (PDF o DOCX) y sin IA ni red.
 *
 * Reconoce:
 * - **Encabezados de período:** «Semestre I», «I Semestre», «Primer semestre», «Cuatrimestre 2»,
 *   «Año 1», «Ciclo III»… con números romanos, arábigos u ordinales.
 * - **Filas de asignatura:** una celda o fragmento con código (MAT-101, INF1201) y el nombre. En
 *   tablas, la fila de títulos (Código, Asignatura, Requisitos…) fija el papel de cada columna.
 *   Las celdas de créditos u horas se ignoran: UniFlow no los maneja.
 * - **Requisitos:** tras «Requisito», «Prerrequisito» o «Correquisito», o en su columna. «o» y
 *   «/» separan alternativas; «y», «,», «;» y «+» unen condiciones dentro de una alternativa.
 *
 * Lo dudoso se marca para revisar (`needsReview`, confianza baja) y nada se descarta en silencio:
 * las advertencias explican lo que el usuario debe comprobar en la revisión (#50).
 */
object CurriculumInterpreter {

    /** Código de asignatura: 2–6 letras, guion o espacio opcional y 2–4 cifras (MAT-101, INF1201, IS 210A). */
    private val CODE = Regex("""\b\p{Lu}{2,6}[- ]?\d{2,4}\p{Lu}?\b""")
    private val CODE_FULL = Regex("""^\p{Lu}{2,6}[- ]?\d{2,4}\p{Lu}?$""")
    private val REQUIREMENT_KEYWORD = Regex("""(?i)\b(co-?r?requisitos?|pre-?r?requisitos?|requisitos?|req\.)\s*:?""")
    private val COREQUISITE = Regex("""(?i)^co-?r?requisito""")
    private val NO_REQUIREMENT = setOf("ninguno", "ninguna", "no tiene", "sin requisitos", "n/a", "na", "-", "—", "–", "admision", "ingreso", "bachillerato")
    private val SKIP_ROW = Regex("""(?i)^(total|sub-?total|suma)\b""")

    private val PERIOD_WORDS = mapOf(
        "semestre" to PeriodType.SEMESTER,
        "cuatrimestre" to PeriodType.QUADRIMESTER,
        "trimestre" to PeriodType.TRIMESTER,
        "ano" to PeriodType.YEAR,
        "bloque" to PeriodType.BLOCK,
        "modulo" to PeriodType.BLOCK,
        "periodo" to PeriodType.OTHER,
        "ciclo" to PeriodType.OTHER,
        "nivel" to PeriodType.OTHER,
        "bimestre" to PeriodType.OTHER,
    )
    private val ORDINALS = mapOf(
        "primer" to 1, "primero" to 1, "primera" to 1, "segundo" to 2, "segunda" to 2, "tercer" to 3, "tercero" to 3, "tercera" to 3,
        "cuarto" to 4, "cuarta" to 4, "quinto" to 5, "quinta" to 5, "sexto" to 6, "sexta" to 6, "septimo" to 7, "septima" to 7,
        "octavo" to 8, "octava" to 8, "noveno" to 9, "novena" to 9, "decimo" to 10, "decima" to 10,
        "undecimo" to 11, "onceavo" to 11, "duodecimo" to 12, "doceavo" to 12,
    )
    private const val NUMBER = """([ivxlc]{1,6}|\d{1,2}|[a-z]+)"""
    private val PERIOD_WORD = PERIOD_WORDS.keys.joinToString("|")
    private val PERIOD_AFTER = Regex("""^($PERIOD_WORD)\s+$NUMBER(?:\s*(?:o|°|º|er|ro|do|to|vo|no))?\.?\s*(.*)$""")
    private val PERIOD_BEFORE = Regex("""^$NUMBER\s*(?:o|°|º|er|ro|do|to|vo|no)?\.?\s+($PERIOD_WORD)\b\.?\s*(.*)$""")

    private enum class Column { CODE, NAME, REQUIREMENT, COREQUISITE, IGNORED }

    private val HEADER_WORDS = listOf(
        Column.COREQUISITE to listOf("correquisito", "co-requisito", "corequisito"),
        Column.REQUIREMENT to listOf("prerrequisito", "pre-requisito", "prerequisito", "requisito", "req"),
        Column.CODE to listOf("codigo", "cod", "clave", "sigla"),
        Column.NAME to listOf("asignatura", "materia", "nombre", "curso", "componente", "unidad"),
        Column.IGNORED to listOf("credito", "creditos", "cr", "uv", "horas", "ht", "hp", "hpr", "thp", "hrs"),
    )

    private class PeriodDraft(val key: String, val name: String, val sequence: Int?, val type: PeriodType?, val source: SourceRef) {
        val subjects = mutableListOf<SubjectDraft>()
    }

    private class SubjectDraft(
        val key: String,
        val code: String?,
        val name: String?,
        val nameConfidence: FieldConfidence,
        val requirements: List<Pair<RequirementKind, List<List<String>>>>,
        val source: SourceRef,
    )

    fun interpret(documentName: String, text: DocumentText): ExtractionResult {
        // Una malla en diagrama (recuadros y flechas) se interpreta por su forma, no por el texto.
        if (text.pages.any { it.diagram != null }) return interpretDiagrams(documentName, text)
        val periods = mutableListOf<PeriodDraft>()
        val unassigned = mutableListOf<SubjectDraft>()
        val warnings = mutableListOf<ExtractionWarning>()
        var titleLine: Pair<String, Int>? = null
        var columns: List<Column>? = null
        var subjectCounter = 0
        var recognizedLines = 0
        var candidateLines = 0

        for (page in text.pages) {
            for (raw in page.text.lines()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                val source = SourceRef(page.number, line.take(SOURCE_MAX))
                val cells = cellsOf(raw)

                val period = header(line, cells)
                if (period != null) {
                    periods += PeriodDraft("p${periods.size + 1}", period.first, period.second, period.third, source)
                    columns = null
                    recognizedLines++
                    continue
                }
                val roles = tableHeader(cells)
                if (roles != null) {
                    columns = roles
                    recognizedLines++
                    continue
                }
                if (periods.isEmpty() && titleLine == null && looksLikeTitle(line)) {
                    titleLine = line to page.number
                    recognizedLines++
                    continue
                }
                candidateLines++
                val current = columns
                // Solo las tablas con tabulador (DOCX) conservan las celdas vacías: en PDF no se puede saber.
                if (current != null && '\t' in raw && cells.size != current.size) {
                    warnings += ExtractionWarning(ExtractionWarningCode.MISALIGNED_TABLE, page = page.number)
                }
                val subject = subjectOf(line, cells, current, insidePeriod = periods.isNotEmpty(), key = "s${subjectCounter + 1}", source = source)
                if (subject != null) {
                    subjectCounter++
                    recognizedLines++
                    (periods.lastOrNull()?.subjects ?: unassigned) += subject
                }
            }
        }

        val curriculumName = titleLine?.let { (line, page) -> ExtractedField(line, FieldConfidence.MEDIUM, SourceRef(page, line), needsReview = false) }
            ?: ExtractedField(documentName.substringBeforeLast('.').ifBlank { null }, FieldConfidence.LOW, null, needsReview = true)

        val allSubjects = periods.flatMap { it.subjects } + unassigned
        val resolved = resolveRequirements(allSubjects)
        val extractedPeriods = periods.map { period ->
            ExtractedPeriod(
                key = period.key,
                name = ExtractedField(period.name, FieldConfidence.HIGH, period.source, needsReview = false),
                sequence = ExtractedField(period.sequence, if (period.sequence != null) FieldConfidence.HIGH else null, period.source, needsReview = period.sequence == null),
                subjects = period.subjects.map { resolved.getValue(it.key) },
                periodType = period.type,
            )
        }
        val extracted = ExtractedCurriculum(curriculumName, extractedPeriods, unassigned.map { resolved.getValue(it.key) })

        // Mucho texto sin reconocer después de los títulos: probablemente el formato no es el esperado.
        if (candidateLines >= LOW_QUALITY_MIN_LINES && (recognizedLines - periods.size) * 2 < candidateLines) {
            warnings += ExtractionWarning(ExtractionWarningCode.LOW_QUALITY_TEXT)
        }
        return finish(documentName, text, extracted, warnings)
    }

    /** Validación, calidad del OCR y extracción parcial: comunes al texto y a los diagramas. */
    private fun finish(documentName: String, text: DocumentText, extracted: ExtractedCurriculum, found: List<ExtractionWarning>): ExtractionResult {
        val warnings = found.toMutableList()
        warnings += validate(extracted)
        // OCR poco fiable (#47): todo lo que salió de esas páginas se revisa, aunque el formato encajara.
        val lowQualityPages = text.lowQualityPages.toSet()
        lowQualityPages.forEach { warnings += ExtractionWarning(ExtractionWarningCode.LOW_QUALITY_TEXT, page = it) }
        val curriculum = if (lowQualityPages.isEmpty()) extracted else markForReview(extracted, lowQualityPages)
        val partial = text.truncated || text.pagesNeedingOcr.isNotEmpty()
        if (partial) warnings += ExtractionWarning(ExtractionWarningCode.PARTIAL_EXTRACTION)
        return ExtractionResult(
            documentName = documentName,
            detectedLanguage = "es",
            pageCount = text.pageCount,
            curriculum = curriculum,
            warnings = warnings.distinct(),
            isPartial = partial,
        )
    }

    // ---- Mallas en diagrama ----

    /**
     * Cada columna es un período y cada recuadro una asignatura (sin código); las flechas son
     * requisitos (todos deben cumplirse: un solo grupo). Si una malla ocupa varias páginas, los
     * períodos con el mismo número se unen.
     */
    private fun interpretDiagrams(documentName: String, text: DocumentText): ExtractionResult {
        val warnings = mutableListOf<ExtractionWarning>()
        val periods = sortedMapOf<Int, MutableList<ExtractedSubject>>()
        val periodNames = mutableMapOf<Int, Pair<String, PeriodType?>>()
        val periodSources = mutableMapOf<Int, SourceRef>()
        val fromHeaders = mutableMapOf<Int, Boolean>()
        val unassigned = mutableListOf<ExtractedSubject>()
        var title: Pair<String, Int>? = null
        var counter = 0

        for (page in text.pages) {
            val diagram = page.diagram ?: continue
            if (title == null) diagram.title?.let { title = it to page.number }
            if (diagram.unresolvedLinks > 0) warnings += ExtractionWarning(ExtractionWarningCode.UNREADABLE_LINK, page = page.number)
            // Claves únicas en todo el borrador, aunque haya varias páginas.
            val keys = diagram.subjects.associate { it.key to "s${++counter}" }
            val names = diagram.subjects.associate { it.key to it.name }
            for (subject in diagram.subjects) {
                val source = SourceRef(page.number, subject.name.take(SOURCE_MAX))
                val requirements = diagram.links.filter { it.to == subject.key }.map { link ->
                    val required = names.getValue(link.from)
                    ExtractedRequirement(
                        kind = link.kind,
                        group = 1,
                        reference = ExtractedField(required, if (link.certain) FieldConfidence.HIGH else FieldConfidence.LOW, SourceRef(page.number, required.take(SOURCE_MAX)), needsReview = !link.certain),
                        resolvedSubjectKey = keys.getValue(link.from),
                    )
                }
                val extracted = ExtractedSubject(
                    key = keys.getValue(subject.key),
                    // Las mallas en diagrama no suelen tener códigos: su ausencia no es un dato dudoso.
                    code = ExtractedField(null, null, null, needsReview = false),
                    name = ExtractedField(
                        subject.name,
                        if (subject.lowConfidence) FieldConfidence.LOW else FieldConfidence.MEDIUM,
                        source,
                        needsReview = subject.lowConfidence,
                    ),
                    requirements = requirements,
                )
                val column = subject.column
                if (column == null) {
                    unassigned += extracted
                } else {
                    periods.getOrPut(column) { mutableListOf() } += extracted
                    val header = diagram.columns.first { it.sequence == column }
                    periodNames.putIfAbsent(column, header.label to header.type)
                    periodSources.putIfAbsent(column, SourceRef(page.number, header.label.take(SOURCE_MAX)))
                    fromHeaders.putIfAbsent(column, diagram.columnsFromHeaders)
                }
            }
        }

        val extractedPeriods = periods.entries.mapIndexed { index, (sequence, subjects) ->
            val (label, type) = periodNames.getValue(sequence)
            val headed = fromHeaders.getValue(sequence)
            // «I» a secas no dice si es semestre, cuatrimestre…: se nombra «Período I» y el tipo queda sin reconocer.
            val name = if (type != null) label else "Período $label"
            ExtractedPeriod(
                key = "p${index + 1}",
                name = ExtractedField(name, FieldConfidence.MEDIUM, periodSources.getValue(sequence), needsReview = false),
                sequence = ExtractedField(sequence, if (headed) FieldConfidence.HIGH else FieldConfidence.LOW, periodSources.getValue(sequence), needsReview = !headed),
                subjects = subjects,
                periodType = type,
            )
        }
        val curriculumName = title?.let { (line, page) -> ExtractedField(line, FieldConfidence.MEDIUM, SourceRef(page, line.take(SOURCE_MAX)), needsReview = false) }
            ?: ExtractedField(documentName.substringBeforeLast('.').ifBlank { null }, FieldConfidence.LOW, null, needsReview = true)
        return finish(documentName, text, ExtractedCurriculum(curriculumName, extractedPeriods, unassigned), warnings)
    }

    // ---- Calidad del OCR ----

    private fun markForReview(curriculum: ExtractedCurriculum, pages: Set<Int>): ExtractedCurriculum {
        fun <T> ExtractedField<T>.doubtful(): ExtractedField<T> =
            if (source?.page in pages) copy(confidence = FieldConfidence.LOW, needsReview = true) else this
        fun ExtractedSubject.doubtful(): ExtractedSubject = copy(
            code = code.doubtful(),
            name = name.doubtful(),
            requirements = requirements.map { it.copy(reference = it.reference.doubtful()) },
        )
        return curriculum.copy(
            name = curriculum.name.doubtful(),
            periods = curriculum.periods.map { period ->
                period.copy(name = period.name.doubtful(), subjects = period.subjects.map { it.doubtful() })
            },
            unassigned = curriculum.unassigned.map { it.doubtful() },
        )
    }

    // ---- Encabezados de período ----

    /** (nombre, secuencia, tipo) si la línea es un encabezado de período. */
    /** Encabezado de período en un texto suelto (columnas de una malla en diagrama). */
    internal fun periodHeading(text: String): Triple<String, Int?, PeriodType>? = header(text.trim(), listOf(text.trim()))

    private fun header(line: String, cells: List<String>): Triple<String, Int?, PeriodType>? {
        // En una tabla, solo cuenta si las demás celdas están vacías (fila que hace de título).
        val candidate = if (cells.size > 1) cells.filter { it.isNotBlank() }.singleOrNull() ?: return null else line
        if (candidate.length > HEADER_MAX || CODE.containsMatchIn(candidate)) return null
        val plain = plain(candidate).trimEnd(':', '.')
        val (word, number, rest) = PERIOD_AFTER.matchEntire(plain)?.destructured?.let { (w, n, r) -> Triple(w, n, r) }
            ?: PERIOD_BEFORE.matchEntire(plain)?.destructured?.let { (n, w, r) -> Triple(w, n, r) }
            ?: return null
        val sequence = sequenceOf(number) ?: return null
        // Un resto largo («Semestre 1 de la carrera de…») no es un encabezado.
        if (rest.split(' ').count { it.isNotBlank() } > 3) return null
        return Triple(candidate.trimEnd(':').trim(), sequence, PERIOD_WORDS.getValue(word))
    }

    internal fun sequenceOf(token: String): Int? = token.toIntOrNull()?.takeIf { it in 1..30 }
        ?: ORDINALS[token]
        ?: roman(token)

    private fun roman(token: String): Int? {
        val values = mapOf('i' to 1, 'v' to 5, 'x' to 10, 'l' to 50, 'c' to 100)
        if (token.isEmpty() || token.any { it !in values }) return null
        var total = 0
        for (i in token.indices) {
            val value = values.getValue(token[i])
            val next = token.getOrNull(i + 1)?.let(values::getValue) ?: 0
            total += if (value < next) -value else value
        }
        return total.takeIf { it in 1..30 }
    }

    // ---- Tablas ----

    private fun cellsOf(raw: String): List<String> = when {
        '\t' in raw -> raw.split('\t').map { it.trim() }
        else -> raw.trim().split(Regex("""\s{2,}""")).map { it.trim() }
    }

    /** Papel de cada columna si la fila es de títulos (al menos dos títulos reconocidos, uno de ellos el nombre o el código). */
    private fun tableHeader(cells: List<String>): List<Column>? {
        if (cells.size < 2) return null
        val roles = cells.map { cell ->
            val words = plain(cell).split(Regex("""[^a-z-]+""")).filter { it.isNotBlank() }
            // Coincidencia exacta o por raíz («requisitos», «créditos»); las claves cortas, solo exactas.
            HEADER_WORDS.firstOrNull { (_, keys) -> words.any { w -> keys.any { k -> w == k || (k.length >= 4 && w.startsWith(k)) } } }?.first
        }
        val known = roles.filterNotNull()
        if (known.size < 2 || (Column.NAME !in known && Column.CODE !in known)) return null
        if (cells.any { CODE.containsMatchIn(it) }) return null
        return roles.map { it ?: Column.IGNORED }
    }

    // ---- Asignaturas ----

    private fun subjectOf(line: String, cells: List<String>, columns: List<Column>?, insidePeriod: Boolean, key: String, source: SourceRef): SubjectDraft? {
        if (SKIP_ROW.containsMatchIn(plain(line))) return null
        // Con fila de títulos: cada celda según su columna.
        if (columns != null && cells.size > 1) {
            var code: String? = null
            var name: String? = null
            val requirements = mutableListOf<Pair<RequirementKind, List<List<String>>>>()
            cells.forEachIndexed { index, cell ->
                if (cell.isBlank()) return@forEachIndexed
                when (columns.getOrNull(index)) {
                    Column.CODE -> code = CODE.find(cell)?.value ?: cell.takeIf { CODE_FULL.matches(it) }
                    Column.NAME -> name = cleanName(cell)
                    Column.REQUIREMENT -> parseRequirementText(cell)?.let { requirements += RequirementKind.PASSED to it }
                    Column.COREQUISITE -> parseRequirementText(cell)?.let { requirements += RequirementKind.TAKEN to it }
                    Column.IGNORED, null -> Unit
                }
            }
            if (code == null && name == null) return null
            return SubjectDraft(key, code, name, FieldConfidence.HIGH, requirements, source)
        }

        // Sin columnas: la parte anterior a «Requisito…» es la asignatura; la posterior, sus requisitos.
        val keyword = REQUIREMENT_KEYWORD.find(line)
        val subjectPart = keyword?.let { line.substring(0, it.range.first) } ?: line
        val requirements = mutableListOf<Pair<RequirementKind, List<List<String>>>>()
        if (keyword != null) {
            val kind = if (COREQUISITE.containsMatchIn(keyword.value.trim())) RequirementKind.TAKEN else RequirementKind.PASSED
            parseRequirementText(line.substring(keyword.range.last + 1))?.let { requirements += kind to it }
        }
        val partCells = cellsOf(subjectPart).filter { it.isNotBlank() }
        val codeMatch = CODE.find(subjectPart)
        if (codeMatch != null && codeMatch.range.first <= CODE_START_MAX) {
            val code = codeMatch.value
            // El nombre: el resto del fragmento sin el código ni las cifras sueltas (créditos u horas).
            val rest = subjectPart.removeRange(codeMatch.range)
            val name = cleanName(rest.split(Regex("""\s{2,}|\t""")).map { it.trim() }.filter { hasLetters(it) }.maxByOrNull { it.length } ?: rest)
            // Celdas finales hechas solo de códigos (sin palabra clave): posibles requisitos, con menos confianza.
            if (keyword == null && partCells.size >= 3) {
                partCells.drop(2).filter { cell -> CODE.findAll(cell).any() && !hasWords(cell.replace(CODE, "")) }
                    .forEach { cell -> parseRequirementText(cell)?.let { requirements += RequirementKind.PASSED to it } }
            }
            return SubjectDraft(key, code, name, FieldConfidence.MEDIUM, requirements, source)
        }
        // Sin código: dentro de un período, una línea con aspecto de nombre es una asignatura dudosa.
        val name = cleanName(subjectPart)
        if (insidePeriod && name != null && looksLikeSubjectName(name)) {
            return SubjectDraft(key, null, name, FieldConfidence.LOW, requirements, source)
        }
        return null
    }

    /** Alternativas (OR) de grupos de referencias (AND); `null` si no hay requisitos. */
    private fun parseRequirementText(text: String): List<List<String>>? {
        val cleaned = text.trim().trim(':', '.', ' ')
        if (cleaned.isBlank() || plain(cleaned) in NO_REQUIREMENT) return null
        val groups = cleaned.split(Regex("""\s+[oO]\s+|/|\|"""))
            .map { alternative ->
                alternative.split(Regex(""",|;|\s+[yY]\s+|\+"""))
                    .map { it.trim().trim('.', ':', '(', ')') }
                    .filter { it.isNotBlank() && plain(it) !in NO_REQUIREMENT }
                    .map { CODE.find(it)?.value ?: it }
            }
            .filter { it.isNotEmpty() }
        return groups.ifEmpty { null }
    }

    private fun resolveRequirements(subjects: List<SubjectDraft>): Map<String, ExtractedSubject> {
        val byCode = subjects.filter { it.code != null }.groupBy { normalizeCode(it.code!!) }.mapValues { it.value.first().key }
        val byName = subjects.filter { it.name != null }.groupBy { plain(it.name!!) }.mapValues { it.value.first().key }
        return subjects.associate { subject ->
            var group = 0
            val requirements = subject.requirements.flatMap { (kind, alternatives) ->
                alternatives.flatMap { references ->
                    group++
                    references.map { reference ->
                        val resolved = byCode[normalizeCode(reference)] ?: byName[plain(reference)]
                        ExtractedRequirement(
                            kind = kind,
                            group = group,
                            reference = ExtractedField(reference, FieldConfidence.MEDIUM, subject.source, needsReview = resolved == null),
                            resolvedSubjectKey = resolved?.takeIf { it != subject.key },
                        )
                    }
                }
            }
            subject.key to ExtractedSubject(
                key = subject.key,
                code = ExtractedField(subject.code, subject.code?.let { FieldConfidence.HIGH }, subject.source, needsReview = false),
                name = ExtractedField(
                    subject.name,
                    subject.name?.let { subject.nameConfidence },
                    subject.source,
                    needsReview = subject.name == null || subject.nameConfidence == FieldConfidence.LOW,
                ),
                requirements = requirements,
            )
        }
    }

    // ---- Validaciones (IMPORT_PIPELINE §6), todas no bloqueantes ----

    fun validate(curriculum: ExtractedCurriculum): List<ExtractionWarning> {
        val warnings = mutableListOf<ExtractionWarning>()
        val subjects = curriculum.allSubjects
        curriculum.periods.filter { it.sequence.value == null }.forEach { warnings += ExtractionWarning(ExtractionWarningCode.PERIOD_WITHOUT_SEQUENCE, periodKey = it.key) }
        subjects.filter { it.name.value.isNullOrBlank() }.forEach { warnings += warning(ExtractionWarningCode.SUBJECT_WITHOUT_NAME, it) }
        subjects.filter { it.code.value != null }.groupBy { normalizeCode(it.code.value!!) }.values.filter { it.size > 1 }
            .forEach { duplicates -> duplicates.drop(1).forEach { warnings += warning(ExtractionWarningCode.DUPLICATE_CODE, it) } }
        subjects.filter { !it.name.value.isNullOrBlank() }.groupBy { plain(it.name.value!!) }.values.filter { it.size > 1 }
            .forEach { duplicates -> duplicates.drop(1).forEach { warnings += warning(ExtractionWarningCode.POSSIBLE_DUPLICATE_NAME, it) } }
        subjects.filter { s -> s.requirements.any { it.resolvedSubjectKey == null } }.forEach { warnings += warning(ExtractionWarningCode.UNKNOWN_REQUIREMENT, it) }
        cycleMembers(subjects).forEach { key -> warnings += ExtractionWarning(ExtractionWarningCode.REQUIREMENT_CYCLE, subjectKey = key, page = subjects.first { it.key == key }.name.source?.page) }
        return warnings
    }

    private fun warning(code: ExtractionWarningCode, subject: ExtractedSubject) =
        ExtractionWarning(code, page = subject.name.source?.page ?: subject.code.source?.page, subjectKey = subject.key)

    /** Asignaturas que forman parte de un ciclo de requisitos (A requiere B y B requiere A, directa o indirectamente). */
    private fun cycleMembers(subjects: List<ExtractedSubject>): Set<String> {
        val edges = subjects.associate { s -> s.key to s.requirements.mapNotNull { it.resolvedSubjectKey }.toSet() }
        val members = mutableSetOf<String>()
        for (start in edges.keys) {
            val stack = ArrayDeque(edges.getValue(start))
            val seen = mutableSetOf<String>()
            while (stack.isNotEmpty()) {
                val next = stack.removeLast()
                if (next == start) {
                    members += start
                    break
                }
                if (seen.add(next)) stack.addAll(edges[next].orEmpty())
            }
        }
        return members
    }

    // ---- Texto ----

    /** Minúsculas, sin tildes y con espacios simples: para comparar, nunca para mostrar. */
    fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase().replace(Regex("""\s+"""), " ").trim()

    private fun normalizeCode(code: String) = code.uppercase().replace(Regex("""[-\s]"""), "")

    private fun hasLetters(text: String) = text.count { it.isLetter() } >= 2

    private fun hasWords(text: String) = Regex("""\p{L}{3,}""").containsMatchIn(text)

    /**
     * Nombre sin puntuación sobrante. Las cifras finales se conservan («Inglés 2»): los créditos u
     * horas llegan en otras celdas, que ya se descartaron.
     */
    private fun cleanName(text: String): String? = text
        .trim().trim('-', '–', '—', ':', '|', '.', ' ')
        .replace(Regex("""\s{2,}"""), " ")
        .takeIf { hasLetters(it) }

    private fun looksLikeSubjectName(name: String): Boolean {
        val plain = plain(name)
        return name.length in 3..NAME_MAX && name.first().isLetter() && !name.endsWith(':') &&
            listOf("plan de estudio", "pensum", "total", "credito", "horas", "pagina", "facultad", "universidad").none { it in plain }
    }

    internal fun looksLikeTitle(line: String): Boolean {
        val plain = plain(line)
        return line.length <= TITLE_MAX && hasLetters(line) && !CODE.containsMatchIn(line) &&
            listOf("plan de estudio", "pensum", "malla", "carrera", "ingenieria", "licenciatura", "programa").any { it in plain }
    }

    private const val SOURCE_MAX = 200
    private const val HEADER_MAX = 60
    private const val NAME_MAX = 90
    private const val TITLE_MAX = 120
    private const val CODE_START_MAX = 12
    private const val LOW_QUALITY_MIN_LINES = 6
}

/** Interpreta el texto leído como un pensum (#49). El resultado es un borrador para revisar (#50). */
class InterpretCurriculumUseCase @Inject constructor() {
    operator fun invoke(documentName: String, text: DocumentText): ExtractionResult = CurriculumInterpreter.interpret(documentName, text)
}
