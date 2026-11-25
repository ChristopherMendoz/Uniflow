package com.uniflow.app.domain.usecase.curriculum

enum class CurriculumValidationError {
    NAME_REQUIRED,
    VERSION_LABEL_REQUIRED,

    /** Ya existe una versión con esa etiqueta en el pensum. */
    VERSION_LABEL_DUPLICATE,

    /** La fecha de fin de vigencia es anterior a la de inicio. */
    EFFECTIVE_RANGE_INVALID,
    PERIOD_NAME_REQUIRED,
}

sealed interface CurriculumResult<out T> {
    data class Success<T>(val value: T) : CurriculumResult<T>
    data class Invalid(val errors: Set<CurriculumValidationError>) : CurriculumResult<Nothing>
    data object NotFound : CurriculumResult<Nothing>

    /** El pensum es del catálogo o pertenece a otro programa: no se puede modificar. */
    data object NotEditable : CurriculumResult<Nothing>
}
