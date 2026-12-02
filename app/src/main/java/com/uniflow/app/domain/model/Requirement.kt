package com.uniflow.app.domain.model

/*
 * Requisitos curriculares (docs/DATABASE_SCHEMA.md §7, PRODUCT_SPEC §6.6).
 *
 * Una asignatura puede cursarse si cumple **al menos uno** de sus grupos (OR); un grupo se
 * cumple si se cumplen **todas** sus condiciones (AND). Sin grupos, no tiene requisitos.
 * Ejemplo (A y B) o C: grupo 1 = [A, B], grupo 2 = [C].
 */

enum class RequirementKind {
    /** Prerrequisito: la asignatura requerida debe estar aprobada. */
    PASSED,

    /**
     * Correquisito: la asignatura requerida debe haberse cursado en un período anterior,
     * aprobada o no. Lo cumple cualquier intento anterior, aunque después se repita.
     */
    TAKEN,

    /**
     * Cursar a la vez (#122): la requerida se lleva en el **mismo período** que la objetivo, o ya
     * se cursó antes (cualquier intento terminado, como [TAKEN]). Las mallas lo marcan entre
     * asignaturas del mismo semestre que no se pueden inscribir por separado.
     */
    CONCURRENT,
}

data class RequirementCondition(
    val id: String,
    val groupId: String,
    val kind: RequirementKind,
    val requiredCurriculumSubjectId: String,
)

data class RequirementGroup(
    val id: String,
    /** Asignatura que exige el grupo. */
    val targetCurriculumSubjectId: String,
    val displayOrder: Int,
    val conditions: List<RequirementCondition>,
    /**
     * Si la asignatura es de elegir, la opción a la que pertenece esta alternativa (#156); `null` = vale
     * para toda la asignatura. Para habilitarla basta con cumplir alguna alternativa, como siempre; la
     * opción sirve para avisar al elegirla si no se cumple su requisito.
     */
    val electiveOption: String? = null,
)

/** Cursar o aprobar [equivalentCurriculumSubjectId] cuenta como [curriculumSubjectId]. */
data class SubjectEquivalence(
    val id: String,
    val curriculumSubjectId: String,
    val equivalentCurriculumSubjectId: String,
    val notes: String?,
)
