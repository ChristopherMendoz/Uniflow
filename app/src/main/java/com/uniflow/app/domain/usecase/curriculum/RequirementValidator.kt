package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind

/** Condición tal como la define el estudiante. */
data class ConditionInput(
    val requiredCurriculumSubjectId: String,
    val kind: RequirementKind,
)

sealed interface RequirementError {
    /** Un grupo necesita al menos una condición. */
    data object EmptyGroup : RequirementError

    /** Una asignatura no puede requerirse a sí misma. */
    data object SelfReference : RequirementError

    /** Las asignaturas indicadas no existen o no pertenecen a la versión. */
    data class NotInVersion(val curriculumSubjectIds: Set<String>) : RequirementError

    /** La misma asignatura aparece más de una vez en el grupo. */
    data class DuplicateCondition(val curriculumSubjectId: String) : RequirementError

    /**
     * El requisito crearía un ciclo. [path] empieza y termina en la asignatura objetivo y sigue
     * la cadena "requiere a": p. ej. [B, A, C, B] = B requiere A, A requiere C y C requiere B.
     * [pathNames] tiene los mismos pasos con el nombre de cada asignatura, para explicarlo.
     */
    data class Cycle(val path: List<String>, val pathNames: List<String>) : RequirementError
}

sealed interface RequirementWarning {
    /**
     * La asignatura requerida está en el mismo período curricular que la objetivo o en uno
     * posterior. Se permite (el pensum oficial puede tenerlo así), pero se avisa.
     */
    data class RequiredNotBefore(val curriculumSubjectId: String) : RequirementWarning
}

data class RequirementValidation(
    val errors: List<RequirementError>,
    val warnings: List<RequirementWarning>,
) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Validación pura de un grupo de requisitos dentro de una versión (docs/DATABASE_SCHEMA.md §7.3).
 *
 * Prerrequisito y correquisito exigen cursar la requerida **antes** que la objetivo, así que no
 * pueden formar ciclos; cursar a la vez (#122) sí puede ser mutuo ([RequirementCycles]).
 */
object RequirementValidator {

    /**
     * @param subjects asignaturas de la versión.
     * @param periods períodos de la versión, para las advertencias de orden.
     * @param otherGroups el resto de grupos de la versión (sin el que se está editando).
     */
    fun validate(
        targetCurriculumSubjectId: String,
        conditions: List<ConditionInput>,
        subjects: List<PlacedSubject>,
        periods: List<CurriculumPeriod>,
        otherGroups: List<RequirementGroup>,
    ): RequirementValidation {
        val byId = subjects.associateBy { it.placement.id }
        val errors = mutableListOf<RequirementError>()
        val warnings = mutableListOf<RequirementWarning>()

        if (conditions.isEmpty()) errors += RequirementError.EmptyGroup
        val requiredIds = conditions.map { it.requiredCurriculumSubjectId }
        if (targetCurriculumSubjectId in requiredIds) errors += RequirementError.SelfReference

        val missing = (requiredIds + targetCurriculumSubjectId).filterNot { it in byId }.toSet()
        if (missing.isNotEmpty()) errors += RequirementError.NotInVersion(missing)

        requiredIds.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach {
            errors += RequirementError.DuplicateCondition(it)
        }
        if (errors.isNotEmpty()) return RequirementValidation(errors, warnings)

        // Grafo "requiere a" con los grupos existentes más el nuevo.
        val edges = otherGroups.flatMap { group ->
            group.conditions.map { RequirementEdge(group.targetCurriculumSubjectId, it.requiredCurriculumSubjectId, it.kind) }
        } + conditions.map { RequirementEdge(targetCurriculumSubjectId, it.requiredCurriculumSubjectId, it.kind) }

        RequirementCycles.through(targetCurriculumSubjectId, edges)?.let { path ->
            errors += RequirementError.Cycle(path, path.map { byId.getValue(it).subject.name })
        }

        val sequenceOf = periods.associate { it.id to it.sequence }
        val targetSequence = byId.getValue(targetCurriculumSubjectId).placement.curriculumPeriodId?.let(sequenceOf::get)
        if (targetSequence != null) {
            // Cursar a la vez espera el mismo período: no se avisa.
            conditions.filter { it.kind != RequirementKind.CONCURRENT }.map { it.requiredCurriculumSubjectId }.forEach { id ->
                val requiredSequence = byId.getValue(id).placement.curriculumPeriodId?.let(sequenceOf::get)
                if (requiredSequence != null && requiredSequence >= targetSequence) {
                    warnings += RequirementWarning.RequiredNotBefore(id)
                }
            }
        }
        return RequirementValidation(errors, warnings)
    }
}
