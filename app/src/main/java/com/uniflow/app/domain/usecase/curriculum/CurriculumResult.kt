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
}

sealed interface CurriculumResult<out T> {
    data class Success<T>(val value: T) : CurriculumResult<T>
    data class Invalid(val errors: Set<CurriculumValidationError>) : CurriculumResult<Nothing>
    data object NotFound : CurriculumResult<Nothing>

    /** El pensum es del catálogo o pertenece a otro programa: no se puede modificar. */
    data object NotEditable : CurriculumResult<Nothing>
}
