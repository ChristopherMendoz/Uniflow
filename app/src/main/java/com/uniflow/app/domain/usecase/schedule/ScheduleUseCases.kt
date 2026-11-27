package com.uniflow.app.domain.usecase.schedule

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.Schedule
import com.uniflow.app.domain.model.ScheduleBlock
import com.uniflow.app.domain.model.ScheduleConflicts
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.PlannedCourseRepository
import com.uniflow.app.domain.repository.ScheduleRepository
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.Clock
import java.time.DayOfWeek
import javax.inject.Inject

/*
 * Horarios (DATABASE_SCHEMA §3.8, PRODUCT_SPEC §5.5). Reglas (decididas por el usuario):
 * - Un horario por período académico real, provisional o confirmado.
 * - Cada bloque es una asignatura del programa o una actividad con nombre.
 * - Los solapamientos se permiten y se avisan con texto.
 * - Un horario nunca crea intentos ni planificación.
 */

/** Bloque con su nombre visible y los bloques con los que choca. */
data class ScheduleEntry(
    val block: ScheduleBlock,
    /** Nombre de la asignatura o de la actividad; `null` si la asignatura ya no está en el plan. */
    val name: String?,
    val code: String? = null,
    val isSubject: Boolean = block.subjectId != null,
    /** IDs de los bloques con los que se solapa. */
    val conflictsWith: List<String> = emptyList(),
)

data class ScheduleOverview(
    val programId: String,
    /** Todos los períodos del programa, en orden cronológico. */
    val periods: List<AcademicPeriod>,
    val period: AcademicPeriod,
    /** `null` si el período aún no tiene horario (ningún bloque ni estado marcado). */
    val schedule: Schedule?,
    val entries: List<ScheduleEntry>,
) {
    val status: ScheduleStatus get() = schedule?.status ?: ScheduleStatus.PROVISIONAL

    /** Bloques que chocan con algún otro. */
    val conflictCount: Int get() = entries.count { it.conflictsWith.isNotEmpty() }
}

sealed interface ScheduleState {
    data object NoActiveProgram : ScheduleState

    /** El programa actual no tiene períodos: el horario se arma sobre uno. */
    data class NoPeriods(val programId: String) : ScheduleState
    data class Ready(val overview: ScheduleOverview) : ScheduleState
}

enum class ScheduleBlockError {
    /** Actividad sin nombre. */
    NAME_REQUIRED,

    /** Fuera de 00:00–24:00 o el fin no es posterior al inicio. */
    INVALID_TIME,

    /** La asignatura no está en el plan del programa. */
    SUBJECT_NOT_IN_PLAN,
}

sealed interface ScheduleResult<out T> {
    data class Success<T>(val value: T) : ScheduleResult<T>
    data class Invalid(val errors: Set<ScheduleBlockError>) : ScheduleResult<Nothing>

    /** El período o el bloque no existen, o son de otro programa. */
    data object NotFound : ScheduleResult<Nothing>
}

/** Datos del bloque; [subjectId] `null` = actividad con nombre [title]. */
data class ScheduleBlockInput(
    val subjectId: String?,
    val title: String = "",
    val dayOfWeek: DayOfWeek,
    val startMinute: Int,
    val endMinute: Int,
    val location: String = "",
    val instructor: String = "",
    val groupLabel: String = "",
)

object ScheduleBlockValidator {
    fun validate(input: ScheduleBlockInput): Set<ScheduleBlockError> = buildSet {
        if (input.subjectId == null && input.title.isBlank()) add(ScheduleBlockError.NAME_REQUIRED)
        if (input.startMinute < 0 || input.endMinute > ScheduleConflicts.MINUTES_PER_DAY || input.startMinute >= input.endMinute) {
            add(ScheduleBlockError.INVALID_TIME)
        }
    }
}

/** Por qué una asignatura se sugiere primero al elegir la de un bloque. */
enum class SubjectHint { IN_PROGRESS_HERE, PLANNED_HERE }

data class SubjectOption(val subjectId: String, val name: String, val code: String?, val hint: SubjectHint? = null)

/** Contexto del formulario de bloque. [others]: los demás bloques del período, para avisar de choques. */
data class ScheduleBlockFormContext(
    val period: AcademicPeriod,
    val block: ScheduleBlock?,
    val subjects: List<SubjectOption>,
    val others: List<ScheduleEntry>,
)

/** Período que se muestra por defecto: el primero en curso; si no hay, el primero planificado; si no, el último. */
fun defaultSchedulePeriod(periods: List<AcademicPeriod>): AcademicPeriod? =
    periods.firstOrNull { it.status == AcademicPeriodStatus.IN_PROGRESS }
        ?: periods.firstOrNull { it.status == AcademicPeriodStatus.PLANNED }
        ?: periods.lastOrNull()

/** Nombre y código de cada asignatura del plan, por ID de asignatura. */
private fun CurriculumPlan?.subjectsById(): Map<String, Pair<String, String?>> =
    this?.sections?.flatMap { it.subjects }?.associate { it.subject.id to (it.subject.name to it.subject.code) }.orEmpty()

private fun entries(blocks: List<ScheduleBlock>, subjects: Map<String, Pair<String, String?>>): List<ScheduleEntry> {
    val conflicts = ScheduleConflicts.detect(blocks)
    return blocks.map { block ->
        val subject = block.subjectId?.let(subjects::get)
        ScheduleEntry(
            block = block,
            name = if (block.subjectId != null) subject?.first else block.title,
            code = subject?.second,
            conflictsWith = conflicts[block.id].orEmpty(),
        )
    }
}

/**
 * Horario de un período del **programa actual**. [periodId] `null` o de otro programa: se usa
 * [defaultSchedulePeriod]. Al cambiar de programa, las consultas anteriores se cancelan.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveScheduleUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val periodRepository: AcademicPeriodRepository,
    private val scheduleRepository: ScheduleRepository,
) {
    operator fun invoke(periodId: String?): Flow<ScheduleState> = observePlan().flatMapLatest { planState ->
        val (programId, plan) = when (planState) {
            CurriculumPlanState.NoActiveProgram -> return@flatMapLatest flowOf(ScheduleState.NoActiveProgram)
            is CurriculumPlanState.NoCurriculum -> planState.program.id to null
            is CurriculumPlanState.Ready -> planState.plan.program.id to planState.plan
        }
        val subjects = plan.subjectsById()
        periodRepository.observePeriods(programId).flatMapLatest { periods ->
            val period = periods.firstOrNull { it.id == periodId } ?: defaultSchedulePeriod(periods)
            if (period == null) {
                flowOf(ScheduleState.NoPeriods(programId))
            } else {
                combine(scheduleRepository.observeSchedule(period.id), scheduleRepository.observeBlocks(period.id)) { schedule, blocks ->
                    ScheduleState.Ready(ScheduleOverview(programId, periods, period, schedule, entries(blocks, subjects)))
                }
            }
        }
    }.distinctUntilChanged()
}

/** Asignaturas que se pueden poner en un bloque y los demás bloques del período. */
class GetScheduleBlockFormUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val periodRepository: AcademicPeriodRepository,
    private val scheduleRepository: ScheduleRepository,
    private val recordRepository: AcademicRecordRepository,
    private val plannedRepository: PlannedCourseRepository,
) {
    suspend operator fun invoke(programId: String, periodId: String, blockId: String?): ScheduleResult<ScheduleBlockFormContext> {
        val period = periodRepository.getPeriod(periodId)?.takeIf { it.studentProgramId == programId } ?: return ScheduleResult.NotFound
        val schedule = scheduleRepository.getSchedule(periodId)
        val block = blockId?.let { id ->
            scheduleRepository.getBlock(id)?.takeIf { it.scheduleId == schedule?.id } ?: return ScheduleResult.NotFound
        }
        val plan = (observePlan().first() as? CurriculumPlanState.Ready)?.plan?.takeIf { it.program.id == programId }

        val inProgressHere = recordRepository.observeHistories(programId).first()
            .filter { history -> history.attempts.any { it.academicPeriodId == periodId && it.status == AttemptStatus.IN_PROGRESS } }
            .map { it.record.subjectId }.toSet()
        val plannedHere = plannedRepository.getPlanned(programId).filter { it.academicPeriodId == periodId }.map { it.subjectId }.toSet()
        val approved = plan?.recordStatusBySubject?.filterValues { it.isApproved }?.keys.orEmpty() + plan?.transferredSubjects.orEmpty()

        // Las aprobadas no se suelen poner en un horario; se conserva la del bloque que se edita.
        val options = plan?.sections?.flatMap { it.subjects }.orEmpty()
            .filter { it.subject.id !in approved || it.subject.id == block?.subjectId }
            .map { placed ->
                val hint = when (placed.subject.id) {
                    in inProgressHere -> SubjectHint.IN_PROGRESS_HERE
                    in plannedHere -> SubjectHint.PLANNED_HERE
                    else -> null
                }
                SubjectOption(placed.subject.id, placed.subject.name, placed.subject.code, hint)
            }
            .sortedBy { it.hint?.ordinal ?: Int.MAX_VALUE } // Estable: dentro de cada grupo, orden del plan.

        val blocks = scheduleRepository.getBlocks(periodId)
        val others = entries(blocks, plan.subjectsById()).filter { it.block.id != blockId }
        return ScheduleResult.Success(ScheduleBlockFormContext(period, block, options, others))
    }
}

/** Crea o corrige un bloque. Crea el horario del período (provisional) si aún no existe. */
class SaveScheduleBlockUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val periodRepository: AcademicPeriodRepository,
    private val scheduleRepository: ScheduleRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, periodId: String, blockId: String?, input: ScheduleBlockInput): ScheduleResult<String> {
        val errors = ScheduleBlockValidator.validate(input).toMutableSet()
        return transactionRunner.run {
            periodRepository.getPeriod(periodId)?.takeIf { it.studentProgramId == programId } ?: return@run ScheduleResult.NotFound
            val existingSchedule = scheduleRepository.getSchedule(periodId)
            val existing = blockId?.let { id ->
                scheduleRepository.getBlock(id)?.takeIf { it.scheduleId == existingSchedule?.id } ?: return@run ScheduleResult.NotFound
            }
            val subjectId = input.subjectId
            if (subjectId != null && subjectId != existing?.subjectId) {
                val plan = (observePlan().first() as? CurriculumPlanState.Ready)?.plan?.takeIf { it.program.id == programId }
                if (plan == null || subjectId !in plan.subjectsById()) errors += ScheduleBlockError.SUBJECT_NOT_IN_PLAN
            }
            if (errors.isNotEmpty()) return@run ScheduleResult.Invalid(errors)

            val now = clock.instant()
            val schedule = existingSchedule
                ?: Schedule(idGenerator.newId(), programId, periodId, ScheduleStatus.PROVISIONAL, now, now).also { scheduleRepository.createSchedule(it) }
            val block = ScheduleBlock(
                id = existing?.id ?: idGenerator.newId(),
                scheduleId = schedule.id,
                subjectId = subjectId,
                title = if (subjectId == null) input.title.trim() else null,
                dayOfWeek = input.dayOfWeek,
                startMinute = input.startMinute,
                endMinute = input.endMinute,
                location = input.location.trim().ifEmpty { null },
                instructor = input.instructor.trim().ifEmpty { null },
                groupLabel = input.groupLabel.trim().ifEmpty { null },
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            if (existing == null) {
                scheduleRepository.createBlock(block)
            } else if (!scheduleRepository.updateBlock(block)) {
                return@run ScheduleResult.NotFound
            }
            ScheduleResult.Success(block.id)
        }
    }
}

/** Cuántos bloques del horario se quitarían al borrar un período. */
class CountScheduleBlocksInPeriodUseCase @Inject constructor(
    private val scheduleRepository: ScheduleRepository,
) {
    suspend operator fun invoke(periodId: String): Int = scheduleRepository.countBlocks(periodId)
}

class DeleteScheduleBlockUseCase @Inject constructor(
    private val scheduleRepository: ScheduleRepository,
) {
    suspend operator fun invoke(blockId: String): ScheduleResult<Unit> =
        if (scheduleRepository.deleteBlock(blockId)) ScheduleResult.Success(Unit) else ScheduleResult.NotFound
}

/** Marca el horario del período como provisional o confirmado; lo crea si aún no existe. */
class SetScheduleStatusUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
    private val scheduleRepository: ScheduleRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, periodId: String, status: ScheduleStatus): ScheduleResult<Unit> = transactionRunner.run {
        periodRepository.getPeriod(periodId)?.takeIf { it.studentProgramId == programId } ?: return@run ScheduleResult.NotFound
        val now = clock.instant()
        val schedule = scheduleRepository.getSchedule(periodId)
        if (schedule == null) {
            scheduleRepository.createSchedule(Schedule(idGenerator.newId(), programId, periodId, status, now, now))
        } else if (schedule.status != status) {
            scheduleRepository.updateStatus(schedule.id, status, now)
        }
        ScheduleResult.Success(Unit)
    }
}
