package com.uniflow.app.domain.usecase.period

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** Datos de un período tal como los introduce el estudiante. */
data class AcademicPeriodInput(
    val name: String,
    val periodType: PeriodType,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED,
    /** Parte del año (1..partes del tipo); `null` = no aplica. */
    val termOfYear: Int? = null,
)

enum class AcademicPeriodValidationError {
    NAME_REQUIRED,

    /** Ya hay otro período con ese nombre en el programa (sin distinguir mayúsculas). */
    NAME_DUPLICATE,

    /** La fecha de fin es anterior a la de inicio. */
    DATE_RANGE_INVALID,

    /** La parte del año no existe para el tipo de período (p. ej. 3.er semestre). */
    TERM_INVALID,
}

sealed interface AcademicPeriodResult<out T> {
    data class Success<T>(val value: T) : AcademicPeriodResult<T>
    data class Invalid(val errors: Set<AcademicPeriodValidationError>) : AcademicPeriodResult<Nothing>
    data object NotFound : AcademicPeriodResult<Nothing>

    /** Hay datos que dependen del período (intentos académicos): no se puede eliminar. */
    data object Blocked : AcademicPeriodResult<Nothing>
}

/** Reglas comunes de creación y edición. [otherNames] son los nombres de los demás períodos del programa. */
internal object AcademicPeriodValidator {
    fun validate(input: AcademicPeriodInput, otherNames: List<String>): Set<AcademicPeriodValidationError> = buildSet {
        val name = input.name.trim()
        if (name.isEmpty()) add(AcademicPeriodValidationError.NAME_REQUIRED)
        if (name.isNotEmpty() && otherNames.any { it.normalized() == name.normalized() }) {
            add(AcademicPeriodValidationError.NAME_DUPLICATE)
        }
        val start = input.startDate
        val end = input.endDate
        if (start != null && end != null && end.isBefore(start)) add(AcademicPeriodValidationError.DATE_RANGE_INVALID)
        input.termOfYear?.let { term ->
            val terms = OfferingRule.termsPerYear(input.periodType)
            if (terms == null || term !in 1..terms) add(AcademicPeriodValidationError.TERM_INVALID)
        }
    }

    private fun String.normalized() = trim().lowercase(Locale.ROOT)
}

/** Crea un período en un programa del perfil local. */
class CreateAcademicPeriodUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val periodRepository: AcademicPeriodRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, input: AcademicPeriodInput): AcademicPeriodResult<AcademicPeriod> {
        val profile = profileRepository.getProfile() ?: return AcademicPeriodResult.NotFound
        programRepository.getProgram(programId)?.takeIf { it.studentId == profile.id }
            ?: return AcademicPeriodResult.NotFound

        val errors = AcademicPeriodValidator.validate(input, periodRepository.getPeriods(programId).map { it.name })
        if (errors.isNotEmpty()) return AcademicPeriodResult.Invalid(errors)

        val now = clock.instant()
        val period = AcademicPeriod(
            id = idGenerator.newId(),
            studentProgramId = programId,
            name = input.name.trim(),
            periodType = input.periodType,
            startDate = input.startDate,
            endDate = input.endDate,
            status = input.status,
            createdAt = now,
            updatedAt = now,
            termOfYear = input.termOfYear,
        )
        periodRepository.createPeriod(period)
        return AcademicPeriodResult.Success(period)
    }
}

/** Edita los datos de un período. No cambia su programa. */
class UpdateAcademicPeriodUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(periodId: String, input: AcademicPeriodInput): AcademicPeriodResult<AcademicPeriod> {
        val current = periodRepository.getPeriod(periodId) ?: return AcademicPeriodResult.NotFound
        val otherNames = periodRepository.getPeriods(current.studentProgramId).filter { it.id != periodId }.map { it.name }
        val errors = AcademicPeriodValidator.validate(input, otherNames)
        if (errors.isNotEmpty()) return AcademicPeriodResult.Invalid(errors)

        val updated = current.copy(
            name = input.name.trim(),
            periodType = input.periodType,
            startDate = input.startDate,
            endDate = input.endDate,
            status = input.status,
            updatedAt = clock.instant(),
            termOfYear = input.termOfYear,
        )
        if (!periodRepository.updatePeriod(updated)) return AcademicPeriodResult.NotFound
        return AcademicPeriodResult.Success(updated)
    }
}

/** Cambia solo el estado: iniciar, cerrar o reabrir un período. */
class SetAcademicPeriodStatusUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(periodId: String, status: AcademicPeriodStatus): AcademicPeriodResult<AcademicPeriod> {
        val current = periodRepository.getPeriod(periodId) ?: return AcademicPeriodResult.NotFound
        if (current.status == status) return AcademicPeriodResult.Success(current)
        val updated = current.copy(status = status, updatedAt = clock.instant())
        if (!periodRepository.updatePeriod(updated)) return AcademicPeriodResult.NotFound
        return AcademicPeriodResult.Success(updated)
    }
}

/** Elimina un período. La base lo impide si tiene intentos académicos asociados. */
class DeleteAcademicPeriodUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
) {
    suspend operator fun invoke(periodId: String): AcademicPeriodResult<Unit> = when (periodRepository.deletePeriod(periodId)) {
        DeleteOutcome.DELETED -> AcademicPeriodResult.Success(Unit)
        DeleteOutcome.NOT_FOUND -> AcademicPeriodResult.NotFound
        DeleteOutcome.BLOCKED -> AcademicPeriodResult.Blocked
    }
}

/** Períodos de un programa concreto (p. ej. para elegir en qué período se cursó una asignatura). */
class ObserveProgramAcademicPeriodsUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
) {
    operator fun invoke(programId: String): Flow<List<AcademicPeriod>> = periodRepository.observePeriods(programId)
}

class GetAcademicPeriodUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
) {
    suspend operator fun invoke(periodId: String): AcademicPeriod? = periodRepository.getPeriod(periodId)
}

sealed interface AcademicPeriodsState {
    /** No hay programa actual válido (ver ActiveProgramState). */
    data object NoActiveProgram : AcademicPeriodsState
    data class Ready(val program: StudentProgram, val periods: List<AcademicPeriod>) : AcademicPeriodsState
}

/**
 * Períodos del **programa actual**. Al cambiar de programa, la consulta anterior se cancela
 * (`flatMapLatest`), así que nunca se mezclan períodos de dos programas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveAcademicPeriodsUseCase @Inject constructor(
    private val observeActiveProgram: ObserveActiveProgramUseCase,
    private val periodRepository: AcademicPeriodRepository,
) {
    operator fun invoke(): Flow<AcademicPeriodsState> = observeActiveProgram().flatMapLatest { state ->
        if (state !is ActiveProgramState.Selected) return@flatMapLatest flowOf(AcademicPeriodsState.NoActiveProgram)
        periodRepository.observePeriods(state.program.id).map { AcademicPeriodsState.Ready(state.program, it) }
    }.distinctUntilChanged()
}
