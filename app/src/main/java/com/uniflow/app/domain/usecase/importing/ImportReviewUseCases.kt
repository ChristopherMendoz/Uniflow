package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedRequirement
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.repository.ImportRepository
import com.uniflow.app.domain.usecase.curriculum.AddCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.AddRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.AddSubjectToCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.AdoptCurriculumVersionUseCase
import com.uniflow.app.domain.usecase.curriculum.AdoptionResult
import com.uniflow.app.domain.usecase.curriculum.ConditionInput
import com.uniflow.app.domain.usecase.curriculum.CreateCustomCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.RequirementResult
import com.uniflow.app.domain.usecase.curriculum.SubjectInput
import com.uniflow.app.domain.usecase.curriculum.VersionInput
import java.time.Clock
import javax.inject.Inject

/*
 * Revisión humana y confirmación del pensum importado (#50, IMPORT_PIPELINE §7). El borrador
 * se corrige con ediciones puras; solo al confirmar se crea el pensum personal, en una única
 * transacción: o se guarda todo o no se guarda nada.
 */

/** Ediciones del borrador. Lo que el usuario corrige o da por bueno deja de estar «por revisar». */
object ImportDraftEditor {

    /** Sin recortar: se llama con cada tecla, y recortar impediría escribir espacios. Se recorta al guardar. */
    fun renameCurriculum(draft: ExtractionResult, name: String): ExtractionResult =
        draft.copy(curriculum = draft.curriculum.copy(name = draft.curriculum.name.reviewed(name)))

    fun editPeriod(draft: ExtractionResult, periodKey: String, name: String, type: PeriodType): ExtractionResult =
        draft.copy(
            curriculum = draft.curriculum.copy(
                periods = draft.curriculum.periods.map { period ->
                    if (period.key != periodKey) period else period.copy(name = period.name.reviewed(name.trim()), periodType = type)
                },
            ),
            warnings = draft.warnings.filterNot { it.periodKey == periodKey },
        )

    /** Tipo para todos los períodos que aún no lo tienen (p. ej. una malla con columnas I, II, III). */
    fun setMissingPeriodTypes(draft: ExtractionResult, type: PeriodType): ExtractionResult =
        draft.copy(curriculum = draft.curriculum.copy(periods = draft.curriculum.periods.map { if (it.periodType == null) it.copy(periodType = type) else it }))

    fun editSubject(draft: ExtractionResult, subjectKey: String, name: String, code: String?): ExtractionResult =
        updateSubject(draft, subjectKey) {
            it.copy(name = it.name.reviewed(name.trim()), code = it.code.reviewed(code?.trim()?.takeIf { c -> c.isNotEmpty() }))
        }

    /** «Está bien así»: el usuario revisó la asignatura y sus requisitos sin cambiarlos. */
    fun markReviewed(draft: ExtractionResult, subjectKey: String): ExtractionResult =
        updateSubject(draft, subjectKey) { subject ->
            subject.copy(
                name = subject.name.copy(needsReview = false),
                code = subject.code.copy(needsReview = false),
                // Un requisito sin resolver sigue pendiente: hay que elegir la asignatura o quitarlo.
                requirements = subject.requirements.map { r -> if (r.resolvedSubjectKey != null) r.copy(reference = r.reference.copy(needsReview = false)) else r },
            )
        }

    fun setSkipped(draft: ExtractionResult, subjectKey: String, skipped: Boolean): ExtractionResult =
        updateSubject(draft, subjectKey) { it.copy(skipped = skipped) }

    /** Mueve la asignatura al final de otro período (o a «sin período» con `null`). */
    fun moveSubject(draft: ExtractionResult, subjectKey: String, periodKey: String?): ExtractionResult {
        val curriculum = draft.curriculum
        val subject = curriculum.allSubjects.firstOrNull { it.key == subjectKey } ?: return draft
        val periods = curriculum.periods.map { period ->
            val without = period.subjects.filterNot { it.key == subjectKey }
            period.copy(subjects = if (period.key == periodKey) without + subject else without)
        }
        val unassigned = curriculum.unassigned.filterNot { it.key == subjectKey } + listOfNotNull(subject.takeIf { periodKey == null })
        return draft.copy(curriculum = curriculum.copy(periods = periods, unassigned = unassigned))
    }

    fun removeRequirement(draft: ExtractionResult, subjectKey: String, index: Int): ExtractionResult =
        updateSubject(draft, subjectKey) { subject ->
            subject.copy(requirements = subject.requirements.filterIndexed { i, _ -> i != index })
        }

    /** Asigna la asignatura a la que apunta un requisito que no se pudo resolver (o corrige uno resuelto). */
    fun resolveRequirement(draft: ExtractionResult, subjectKey: String, index: Int, requiredKey: String): ExtractionResult {
        val required = draft.curriculum.allSubjects.firstOrNull { it.key == requiredKey } ?: return draft
        return updateSubject(draft, subjectKey) { subject ->
            subject.copy(
                requirements = subject.requirements.mapIndexed { i, r ->
                    if (i != index) r else r.copy(reference = r.reference.reviewed(required.name.value ?: r.reference.value), resolvedSubjectKey = requiredKey)
                },
            )
        }
    }

    fun setRequirementKind(draft: ExtractionResult, subjectKey: String, index: Int, kind: RequirementKind): ExtractionResult =
        updateSubject(draft, subjectKey) { subject ->
            subject.copy(requirements = subject.requirements.mapIndexed { i, r -> if (i == index) r.copy(kind = kind, reference = r.reference.copy(needsReview = r.resolvedSubjectKey == null)) else r })
        }

    /**
     * Añade un requisito obligatorio. Si la asignatura tiene alternativas (grupos), se añade a
     * cada una: «(A o B) y X» equivale a «(A y X) o (B y X)».
     */
    fun addRequirement(draft: ExtractionResult, subjectKey: String, requiredKey: String, kind: RequirementKind): ExtractionResult {
        val required = draft.curriculum.allSubjects.firstOrNull { it.key == requiredKey } ?: return draft
        return updateSubject(draft, subjectKey) { subject ->
            val groups = subject.requirements.map { it.group }.distinct().ifEmpty { listOf(1) }
            subject.copy(
                requirements = subject.requirements + groups.map { group ->
                    ExtractedRequirement(kind, group, ExtractedField(required.name.value, FieldConfidence.HIGH, null, needsReview = false), requiredKey)
                },
            )
        }
    }

    private fun updateSubject(draft: ExtractionResult, subjectKey: String, transform: (ExtractedSubject) -> ExtractedSubject): ExtractionResult {
        fun ExtractedSubject.apply() = if (key == subjectKey) transform(this) else this
        val curriculum = draft.curriculum
        return draft.copy(
            curriculum = curriculum.copy(
                periods = curriculum.periods.map { period -> period.copy(subjects = period.subjects.map { it.apply() }) },
                unassigned = curriculum.unassigned.map { it.apply() },
            ),
            // Las advertencias de la extracción sobre esta asignatura ya las atendió el usuario.
            warnings = draft.warnings.filterNot { it.subjectKey == subjectKey },
        )
    }

    private fun <T> ExtractedField<T>.reviewed(value: T?): ExtractedField<T> =
        copy(value = value, confidence = FieldConfidence.HIGH, needsReview = false)
}

/** Lo que impide confirmar el borrador. Se muestra en la revisión para que el usuario lo resuelva. */
sealed interface DraftProblem {
    data object CurriculumNameMissing : DraftProblem
    data object NothingToImport : DraftProblem
    data class PeriodWithoutName(val periodKey: String) : DraftProblem
    data class PeriodWithoutType(val periodKey: String) : DraftProblem
    data class SubjectWithoutName(val subjectKey: String) : DraftProblem

    /** Un requisito no apunta a ninguna asignatura del borrador: hay que elegirla o quitarlo. */
    data class UnresolvedRequirement(val subjectKey: String) : DraftProblem

    /** Requiere una asignatura omitida: hay que incluirla o quitar el requisito. */
    data class RequiresSkipped(val subjectKey: String, val requiredKey: String) : DraftProblem
    data class SelfRequirement(val subjectKey: String) : DraftProblem
    data class DuplicateCode(val subjectKey: String) : DraftProblem
    data class DuplicateNameInPeriod(val subjectKey: String) : DraftProblem

    /** Requisitos en círculo: ninguna de estas asignaturas se podría cursar. */
    data class Cycle(val subjectKeys: List<String>) : DraftProblem
}

/** Comprobación pura antes de confirmar: las mismas reglas que aplica el pensum personal. */
object ImportDraftCheck {

    fun problems(draft: ExtractionResult): List<DraftProblem> {
        val curriculum = draft.curriculum
        val included = curriculum.allSubjects.filterNot { it.skipped }
        val includedKeys = included.map { it.key }.toSet()
        val skippedKeys = curriculum.allSubjects.filter { it.skipped }.map { it.key }.toSet()
        val problems = mutableListOf<DraftProblem>()

        if (curriculum.name.value.isNullOrBlank()) problems += DraftProblem.CurriculumNameMissing
        if (included.isEmpty()) problems += DraftProblem.NothingToImport
        for (period in curriculum.periods) {
            if (period.subjects.none { !it.skipped }) continue // Un período vacío no se crea.
            if (period.name.value.isNullOrBlank()) problems += DraftProblem.PeriodWithoutName(period.key)
            if (period.periodType == null) problems += DraftProblem.PeriodWithoutType(period.key)
        }
        for (subject in included) {
            if (subject.name.value.isNullOrBlank()) problems += DraftProblem.SubjectWithoutName(subject.key)
            val requirements = subject.requirements
            if (requirements.any { it.resolvedSubjectKey == null }) problems += DraftProblem.UnresolvedRequirement(subject.key)
            requirements.mapNotNull { it.resolvedSubjectKey }.filter { it in skippedKeys }.distinct()
                .forEach { problems += DraftProblem.RequiresSkipped(subject.key, it) }
            if (requirements.any { it.resolvedSubjectKey == subject.key }) problems += DraftProblem.SelfRequirement(subject.key)
        }
        included.filter { !it.code.value.isNullOrBlank() }.groupBy { it.code.value!!.trim().lowercase() }.values
            .filter { it.size > 1 }.forEach { duplicates -> duplicates.drop(1).forEach { problems += DraftProblem.DuplicateCode(it.key) } }
        val placements = buildList {
            curriculum.periods.forEach { period -> period.subjects.filterNot { it.skipped }.forEach { add(period.key to it) } }
            curriculum.unassigned.filterNot { it.skipped }.forEach { add(null to it) }
        }
        placements.filter { !it.second.name.value.isNullOrBlank() }
            .groupBy { (period, subject) -> period to subject.name.value!!.trim().lowercase() }.values
            .filter { it.size > 1 }.forEach { duplicates -> duplicates.drop(1).forEach { problems += DraftProblem.DuplicateNameInPeriod(it.second.key) } }
        cycle(included, includedKeys)?.let { problems += DraftProblem.Cycle(it) }
        return problems
    }

    /** Un ciclo de requisitos entre las asignaturas incluidas, o `null`. */
    private fun cycle(subjects: List<ExtractedSubject>, included: Set<String>): List<String>? {
        val edges = subjects.associate { s -> s.key to s.requirements.mapNotNull { it.resolvedSubjectKey }.filter { it in included && it != s.key }.distinct() }
        val state = mutableMapOf<String, Int>() // 1 = en la pila, 2 = terminado
        val stack = mutableListOf<String>()
        fun visit(key: String): List<String>? {
            state[key] = 1
            stack += key
            for (next in edges[key].orEmpty()) {
                when (state[next]) {
                    1 -> return stack.subList(stack.indexOf(next), stack.size).toList()
                    null -> visit(next)?.let { return it }
                }
            }
            stack.removeAt(stack.lastIndex)
            state[key] = 2
            return null
        }
        for (key in edges.keys) if (state[key] == null) visit(key)?.let { return it }
        return null
    }
}

/** Lleva el resultado de la extracción a un borrador guardado para revisarlo (sobrevive al cierre de la app). */
class StartImportReviewUseCase @Inject constructor(
    private val startImport: StartImportUseCase,
    private val completeExtraction: CompleteExtractionUseCase,
    private val failImport: FailImportUseCase,
) {
    suspend operator fun invoke(programId: String, document: DocumentInput, result: ExtractionResult): ImportResult<String> =
        when (val started = startImport(programId, document)) {
            is ImportResult.Success -> completeExtraction(started.value.jobId, result).also { completed ->
                if (completed is ImportResult.NotFound) failImport(started.value.jobId, ImportErrorCode.VALIDATION_ERROR)
            }
            is ImportResult.Invalid -> started
            ImportResult.NotFound -> ImportResult.NotFound
        }
}

/** Descarta la revisión: borra el documento, la ejecución y el borrador. El pensum no cambia. */
class DiscardImportReviewUseCase @Inject constructor(
    private val imports: ImportRepository,
    private val discardImport: DiscardImportUseCase,
) {
    suspend operator fun invoke(programId: String, reviewId: String): ImportResult<Unit> {
        val review = try {
            imports.getReview(reviewId)
        } catch (e: com.uniflow.app.domain.model.UnreadableDraftException) {
            null
        }
        val jobId = review?.importJobId ?: return ImportResult.NotFound
        val documentId = imports.getJob(jobId)?.importedDocumentId ?: return ImportResult.NotFound
        return discardImport(programId, documentId)
    }
}

sealed interface ConfirmImportResult {
    /** Pensum creado y adoptado como el activo del programa. */
    data class Success(val curriculumVersionId: String) : ConfirmImportResult

    /** Hay que resolver estos problemas antes de confirmar; no se guardó nada. */
    data class Blocked(val problems: List<DraftProblem>) : ConfirmImportResult

    /** La revisión ya no existe, es de otro programa o ya se cerró. */
    data object NotFound : ConfirmImportResult

    /** Algo falló al guardar; la transacción se revirtió y no quedó nada a medias. */
    data object Failed : ConfirmImportResult
}

/**
 * Confirma el borrador: crea el pensum personal con sus períodos, asignaturas y requisitos, lo
 * adopta como activo del programa y cierra la revisión como confirmada, todo en una transacción.
 * Si el programa ya tenía un pensum activo, la asociación anterior se cierra y se conserva en el
 * historial (no se borra nada). El borrador final queda guardado como procedencia.
 */
class ConfirmImportUseCase @Inject constructor(
    private val getReview: GetImportReviewUseCase,
    private val imports: ImportRepository,
    private val createCustomCurriculum: CreateCustomCurriculumUseCase,
    private val addPeriod: AddCurriculumPeriodUseCase,
    private val addSubject: AddSubjectToCurriculumUseCase,
    private val addRequirementGroup: AddRequirementGroupUseCase,
    private val adoptVersion: AdoptCurriculumVersionUseCase,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, reviewId: String, draft: ExtractionResult, versionLabel: String): ConfirmImportResult {
        ImportDraftCheck.problems(draft).takeIf { it.isNotEmpty() }?.let { return ConfirmImportResult.Blocked(it) }
        return try {
            transactionRunner.run { confirm(programId, reviewId, draft, versionLabel) }
        } catch (e: Abort) {
            e.result
        }
    }

    private suspend fun confirm(programId: String, reviewId: String, draft: ExtractionResult, versionLabel: String): ConfirmImportResult {
        val review = (getReview(programId, reviewId) as? ImportResult.Success)?.value
        if (review?.status != ImportReviewStatus.IN_REVIEW) throw Abort(ConfirmImportResult.NotFound)
        val curriculum = draft.curriculum

        val created = createCustomCurriculum(programId, curriculum.name.value.orEmpty(), version = VersionInput(versionLabel))
        val versionId = (created as? CurriculumResult.Success)?.value?.second?.id ?: throw Abort(failure(created))

        val placed = mutableMapOf<String, String>() // clave del borrador → curriculum_subject
        suspend fun place(subject: ExtractedSubject, periodId: String?) {
            val result = addSubject(versionId, periodId, SubjectInput(name = subject.name.value.orEmpty(), code = subject.code.value))
            placed[subject.key] = (result as? CurriculumResult.Success)?.value?.placement?.id ?: throw Abort(ConfirmImportResult.Failed)
        }
        for (period in curriculum.periods) {
            val subjects = period.subjects.filterNot { it.skipped }
            if (subjects.isEmpty()) continue
            val added = addPeriod(versionId, period.name.value.orEmpty(), period.periodType ?: throw Abort(ConfirmImportResult.Failed))
            val periodId = (added as? CurriculumResult.Success)?.value?.id ?: throw Abort(ConfirmImportResult.Failed)
            subjects.forEach { place(it, periodId) }
        }
        curriculum.unassigned.filterNot { it.skipped }.forEach { place(it, null) }

        for (subject in curriculum.allSubjects.filterNot { it.skipped }) {
            val target = placed.getValue(subject.key)
            for (group in subject.requirements.groupBy { it.group }.toSortedMap().values) {
                val conditions = group.map { ConditionInput(placed.getValue(it.resolvedSubjectKey!!), it.kind) }
                    .distinctBy { it.requiredCurriculumSubjectId }
                if (addRequirementGroup(target, conditions) !is RequirementResult.Success) throw Abort(ConfirmImportResult.Failed)
            }
        }

        if (adoptVersion(programId, versionId) !is AdoptionResult.Success) throw Abort(ConfirmImportResult.Failed)
        val now = clock.instant()
        // El borrador corregido queda como procedencia del pensum creado.
        if (!imports.updateDraft(reviewId, draft, now)) throw Abort(ConfirmImportResult.NotFound)
        if (!imports.closeReview(reviewId, ImportReviewStatus.CONFIRMED, now)) throw Abort(ConfirmImportResult.NotFound)
        return ConfirmImportResult.Success(versionId)
    }

    private fun failure(result: CurriculumResult<*>): ConfirmImportResult =
        if (result is CurriculumResult.NotFound) ConfirmImportResult.NotFound else ConfirmImportResult.Failed

    /** Revierte la transacción y devuelve [result]. */
    private class Abort(val result: ConfirmImportResult) : RuntimeException()
}

/**
 * Sugerencias de nombre para series numeradas (Matemática I, II, III…): el número debería subir
 * de período en período. Se calculan con el borrador actual, así que cada corrección mejora las
 * siguientes (corregir «Matemática» → «Matemática I» hace que la de después sugiera «Matemática II»).
 */
object ImportNameSuggestions {

    /** Número al final del nombre. «|» y «l» sueltos son una I romana (o varias) mal leídas por el OCR. */
    private val TRAILING_NUMBER = Regex("""^(.*\S)\s+(\d{1,2}|[ivxIVX|l]{1,4})\.?$""")

    /**
     * @property number el número, si se pudo leer.
     * @property reliable el número es seguro: con «|» o «l» no se sabe si era I, II…
     */
    private data class Parsed(val base: String, val key: String, val number: Int?, val reliable: Boolean, val roman: Boolean)

    private data class Member(val subjectKey: String, val parsed: Parsed)

    private fun parse(name: String): Parsed? {
        val trimmed = name.trim()
        val match = TRAILING_NUMBER.matchEntire(trimmed)
        val parsed = if (match != null) {
            val token = match.groupValues[2]
            val doubtful = token.any { it == '|' || it == 'l' }
            val value = token.toIntOrNull() ?: CurriculumInterpreter.sequenceOf(token.lowercase().replace('|', 'i').replace('l', 'i'))
            Parsed(match.groupValues[1], CurriculumInterpreter.plain(match.groupValues[1]), value, reliable = value != null && !doubtful, roman = token.toIntOrNull() == null)
        } else {
            Parsed(trimmed, CurriculumInterpreter.plain(trimmed), null, reliable = false, roman = true)
        }
        return parsed.takeIf { it.key.count { c -> c.isLetter() } >= 3 }
    }

    /**
     * Nombre sugerido para [subjectKey], o `null` si su número ya encaja con la serie (o no hay serie).
     *
     * La serie son las asignaturas incluidas con el mismo nombre base (sin tildes ni mayúsculas),
     * en orden de período. Si alguna otra tiene un número seguro, la más cercana fija la
     * numeración; si ninguna lo tiene (p. ej. «Programación» y «Programación |»), se numeran por
     * su orden: I, II…
     */
    fun suggestion(draft: ExtractionResult, subjectKey: String): String? {
        val members = draft.curriculum.periods
            .flatMap { period -> period.subjects.filterNot { it.skipped } }
            .mapNotNull { subject -> subject.name.value?.let(::parse)?.let { Member(subject.key, it) } }
        val position = members.indexOfFirst { it.subjectKey == subjectKey }
        if (position < 0) return null
        val current = members[position].parsed
        val series = members.withIndex().filter { it.value.parsed.key == current.key }
        if (series.size < 2) return null
        val order = series.indexOfFirst { it.index == position }

        val anchors = series.withIndex().filter { (i, member) -> i != order && member.value.parsed.reliable }
        val anchor = anchors.minByOrNull { (i, _) -> kotlin.math.abs(i - order) }
        val expected = anchor?.let { (i, member) -> member.value.parsed.number!! + (order - i) } ?: (order + 1)
        if (expected < 1 || (current.reliable && current.number == expected)) return null

        val reference = anchor?.value?.value?.parsed
        val digits = reference?.let { !it.roman } ?: series.any { it.value.parsed.reliable && !it.value.parsed.roman }
        val base = reference?.base ?: current.base
        return "$base ${if (digits) expected.toString() else roman(expected)}"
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
}
