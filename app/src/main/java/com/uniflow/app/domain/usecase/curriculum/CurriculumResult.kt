package com.uniflow.app.domain.usecase.curriculum

enum class CurriculumValidationError {
    NAME_REQUIRED,
    VERSION_LABEL_REQUIRED,

    /** Ya existe una versión con esa etiqueta en el pensum. */
    VERSION_LABEL_DUPLICATE,

    /** La fecha de fin de vigencia es anterior a la de inicio. */
    EFFECTIVE_RANGE_INVALID,
    PERIOD_NAME_REQUIRED,
    SUBJECT_NAME_REQUIRED,

    /** Créditos negativos. */
    CREDITS_INVALID,

    /** Ya hay una asignatura con ese código en la versión. */
    SUBJECT_CODE_DUPLICATE,

    /** Ya hay una asignatura con ese nombre en el mismo período. */
    SUBJECT_DUPLICATE_IN_PERIOD,

    /** El período indicado no pertenece a la versión de la asignatura. */
    PERIOD_NOT_IN_VERSION,

    /** El nuevo orden no contiene exactamente los mismos elementos que el actual. */
    ORDER_MISMATCH,
}

sealed interface CurriculumResult<out T> {
    data class Success<T>(val value: T) : CurriculumResult<T>
    data class Invalid(val errors: Set<CurriculumValidationError>) : CurriculumResult<Nothing>
    data object NotFound : CurriculumResult<Nothing>

    /** El pensum es del catálogo o pertenece a otro programa: no se puede modificar. */
    data object NotEditable : CurriculumResult<Nothing>

    /**
     * La operación se bloquea para no perder datos relacionados. [relatedNames] explica cuáles
     * (p. ej. las asignaturas que requieren a la que se quiere eliminar).
     */
    data class Blocked(val reason: BlockReason, val relatedNames: List<String> = emptyList()) : CurriculumResult<Nothing>
}

enum class BlockReason {
    /** El período tiene asignaturas: hay que moverlas o eliminarlas antes. */
    PERIOD_HAS_SUBJECTS,

    /** La asignatura es requisito de otras: hay que quitar esos requisitos antes. */
    SUBJECT_IS_REQUIRED,

    /** La base de datos rechazó el borrado por datos que dependen de él (p. ej. historial académico). */
    HAS_DEPENDENT_DATA,
}

