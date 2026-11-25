package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import java.time.LocalDate

/** Datos editables de un programa, tal como los introduce el estudiante. */
data class ProgramInput(
    val name: String,
    val studyMode: StudyMode,
    val startDate: LocalDate? = null,
    val expectedEndDate: LocalDate? = null,
    /** Solo se conserva si [studyMode] es [StudyMode.DAY]; en otro caso se descarta. */
    val dayShift: DayShift? = null,
)

enum class ProgramValidationError {
    /** El nombre está vacío o solo contiene espacios. */
    NAME_REQUIRED,

    /** La fecha prevista de finalización es anterior a la de inicio. */
    END_DATE_BEFORE_START_DATE,

    /** Un programa archivado no puede elegirse como activo. */
    PROGRAM_ARCHIVED,
}

sealed interface ProgramResult {
    data class Success(val program: StudentProgram) : ProgramResult
    data class Invalid(val errors: Set<ProgramValidationError>) : ProgramResult

    /** No existe un perfil local al que asociar el programa. */
    data object ProfileMissing : ProgramResult
    data object NotFound : ProgramResult
}

/** Horario efectivo: un horario diurno no tiene sentido en otra modalidad. */
internal val ProgramInput.normalizedDayShift: DayShift?
    get() = dayShift.takeIf { studyMode == StudyMode.DAY }

internal object ProgramValidator {

    /** Devuelve los errores de validación; vacío si los datos son válidos. */
    fun validate(input: ProgramInput): Set<ProgramValidationError> =
        validateFields(input.name, input.startDate, input.expectedEndDate)

    /**
     * Reglas de los campos descriptivos, independientes de la modalidad. Permite a un formulario
     * informar de todos los errores a la vez aunque la modalidad todavía no esté elegida.
     */
    fun validateFields(
        name: String,
        startDate: LocalDate?,
        expectedEndDate: LocalDate?,
    ): Set<ProgramValidationError> = buildSet {
        if (name.isBlank()) add(ProgramValidationError.NAME_REQUIRED)
        if (startDate != null && expectedEndDate != null && expectedEndDate.isBefore(startDate)) {
            add(ProgramValidationError.END_DATE_BEFORE_START_DATE)
        }
    }
}
