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
 * Todas las condiciones (prerrequisito y correquisito) exigen cursar la requerida **antes** que
 * la objetivo, así que juntas forman un grafo dirigido que debe ser acíclico.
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
        val edges = mutableMapOf<String, MutableSet<String>>()
        otherGroups.forEach { group ->
            group.conditions.forEach { edges.getOrPut(group.targetCurriculumSubjectId) { mutableSetOf() } += it.requiredCurriculumSubjectId }
        }
        edges.getOrPut(targetCurriculumSubjectId) { mutableSetOf() } += requiredIds

        findCycleThrough(targetCurriculumSubjectId, edges)?.let { path ->
            errors += RequirementError.Cycle(path, path.map { byId.getValue(it).subject.name })
        }

        val sequenceOf = periods.associate { it.id to it.sequence }
        val targetSequence = byId.getValue(targetCurriculumSubjectId).placement.curriculumPeriodId?.let(sequenceOf::get)
        if (targetSequence != null) {
            requiredIds.forEach { id ->
                val requiredSequence = byId.getValue(id).placement.curriculumPeriodId?.let(sequenceOf::get)
                if (requiredSequence != null && requiredSequence >= targetSequence) {
                    warnings += RequirementWarning.RequiredNotBefore(id)
                }
            }
        }
        return RequirementValidation(errors, warnings)
    }

    /** Camino que sale de [start] y vuelve a él siguiendo [edges], o `null` si no hay ciclo. */
    private fun findCycleThrough(start: String, edges: Map<String, Set<String>>): List<String>? {
        val visited = mutableSetOf<String>()
        fun dfs(node: String, path: List<String>): List<String>? {
            for (next in edges[node].orEmpty().sorted()) {
                if (next == start) return path + next
                if (visited.add(next)) dfs(next, path + next)?.let { return it }
            }
            return null
        }
        return dfs(start, listOf(start))
    }
}
