package com.uniflow.app.domain.usecase.organization

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.domain.repository.OrganizationRepository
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/*
 * Tareas, entregas y exámenes por programa (DATABASE_SCHEMA §3.9, PRODUCT_SPEC §5.6).
 * Reglas (decididas por el usuario):
 * - Una tarea está pendiente o completada, con prioridad baja, media (por defecto) o alta.
 * - Fecha y hora son opcionales; la hora solo tiene sentido con fecha.
 * - La asignatura es opcional y, si se indica, debe estar en el plan del programa.
 * - Tareas y exámenes nunca modifican el historial académico.
 */

data class TaskItem(
    val task: Task,
    /** Nombre de la asignatura; `null` si no tiene o ya no está en el plan (ver [hasSubject]). */
    val subjectName: String?,
    val overdue: Boolean,
) {
    val hasSubject: Boolean get() = task.subjectId != null
}

data class ExamItem(val exam: Exam, val subjectName: String?) {
    val hasSubject: Boolean get() = exam.subjectId != null
}

/** Tareas y exámenes del programa agrupados para mostrarlos. */
data class OrganizationOverview(
    val programId: String,
    val today: LocalDate,
    /** Pendientes con la fecha pasada, de la más antigua a la más reciente. */
    val overdueTasks: List<TaskItem>,
    /** Pendientes con fecha futura (o de hoy sin vencer), por fecha. */
    val upcomingTasks: List<TaskItem>,
    val undatedTasks: List<TaskItem>,
    /** Completadas, las más recientes primero. */
    val doneTasks: List<TaskItem>,
    /** De hoy en adelante, por fecha. */
    val upcomingExams: List<ExamItem>,
    val undatedExams: List<ExamItem>,
    /** Pasados, los más recientes primero. */
    val pastExams: List<ExamItem>,
) {
    val hasTasks: Boolean get() = overdueTasks.isNotEmpty() || upcomingTasks.isNotEmpty() || undatedTasks.isNotEmpty() || doneTasks.isNotEmpty()
    val hasExams: Boolean get() = upcomingExams.isNotEmpty() || undatedExams.isNotEmpty() || pastExams.isNotEmpty()
}

sealed interface OrganizationState {
    data object NoActiveProgram : OrganizationState
    data class Ready(val overview: OrganizationOverview) : OrganizationState
}

enum class OrganizationError {
    TITLE_REQUIRED,

    /** Hora sin fecha. */
    TIME_WITHOUT_DATE,

    /** Hora fuera de 00:00–23:59. */
    INVALID_TIME,

    /** La asignatura no está en el plan del programa. */
    SUBJECT_NOT_IN_PLAN,
}

sealed interface OrganizationResult<out T> {
    data class Success<T>(val value: T) : OrganizationResult<T>
    data class Invalid(val errors: Set<OrganizationError>) : OrganizationResult<Nothing>

    /** No existe o es de otro programa. */
    data object NotFound : OrganizationResult<Nothing>
}

data class TaskInput(
    val title: String,
    val description: String = "",
    val subjectId: String? = null,
    val dueDate: LocalDate? = null,
    val dueMinute: Int? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
)

data class ExamInput(
    val title: String,
    val subjectId: String? = null,
    val date: LocalDate? = null,
    val startMinute: Int? = null,
    val location: String = "",
    val notes: String = "",
)

/** Asignatura que se puede relacionar con una tarea o un examen. */
data class OrganizationSubject(val subjectId: String, val name: String, val code: String?)

internal object OrganizationValidator {
    fun validate(title: String, date: LocalDate?, minute: Int?): Set<OrganizationError> = buildSet {
        if (title.isBlank()) add(OrganizationError.TITLE_REQUIRED)
        if (minute != null && date == null) add(OrganizationError.TIME_WITHOUT_DATE)
        if (minute != null && minute !in 0 until 24 * 60) add(OrganizationError.INVALID_TIME)
    }
}

private fun CurriculumPlan?.subjectNames(): Map<String, String> =
    this?.sections?.flatMap { it.subjects }?.associate { it.subject.id to it.subject.name }.orEmpty()

/** Plan del programa [programId] si es el programa actual; `null` si no tiene o no es el actual. */
private suspend fun ObserveCurriculumPlanUseCase.planOf(programId: String): CurriculumPlan? =
    (invoke().first() as? CurriculumPlanState.Ready)?.plan?.takeIf { it.program.id == programId }

/** Agrupa tareas y exámenes según el momento [now] (hora local del dispositivo). Pura. */
fun buildOrganizationOverview(programId: String, tasks: List<Task>, exams: List<Exam>, names: Map<String, String>, now: LocalDateTime): OrganizationOverview {
    val today = now.toLocalDate()
    val taskItems = tasks.map { TaskItem(it, it.subjectId?.let(names::get), it.isOverdue(now)) }
    val pending = taskItems.filter { !it.task.isDone }
    val examItems = exams.map { ExamItem(it, it.subjectId?.let(names::get)) }
    return OrganizationOverview(
        programId = programId,
        today = today,
        overdueTasks = pending.filter { it.overdue },
        upcomingTasks = pending.filter { !it.overdue && it.task.dueDate != null },
        undatedTasks = pending.filter { it.task.dueDate == null },
        doneTasks = taskItems.filter { it.task.isDone }.sortedByDescending { it.task.completedAt ?: it.task.updatedAt },
        upcomingExams = examItems.filter { it.exam.date != null && !it.exam.isPast(today) },
        undatedExams = examItems.filter { it.exam.date == null },
        pastExams = examItems.filter { it.exam.isPast(today) }.reversed(),
    )
}

/**
 * Tareas y exámenes del **programa actual**. «Hoy» se calcula en cada emisión con la zona del
 * dispositivo; al cambiar de programa, las consultas anteriores se cancelan.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveOrganizationUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val repository: OrganizationRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    operator fun invoke(): Flow<OrganizationState> = observePlan().flatMapLatest { planState ->
        val (programId, plan) = when (planState) {
            CurriculumPlanState.NoActiveProgram -> return@flatMapLatest flowOf(OrganizationState.NoActiveProgram)
            is CurriculumPlanState.NoCurriculum -> planState.program.id to null
            is CurriculumPlanState.Ready -> planState.plan.program.id to planState.plan
        }
        val names = plan.subjectNames()
        combine(repository.observeTasks(programId), repository.observeExams(programId)) { tasks, exams ->
            OrganizationState.Ready(buildOrganizationOverview(programId, tasks, exams, names, LocalDateTime.ofInstant(clock.instant(), zone)))
        }
    }.distinctUntilChanged()
}

/** Asignaturas del plan del programa, para relacionarlas con una tarea o un examen. */
class GetOrganizationSubjectsUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
) {
    suspend operator fun invoke(programId: String): List<OrganizationSubject> =
        observePlan.planOf(programId)?.sections?.flatMap { it.subjects }.orEmpty()
            .map { OrganizationSubject(it.subject.id, it.subject.name, it.subject.code) }
}

class GetTaskUseCase @Inject constructor(private val repository: OrganizationRepository) {
    suspend operator fun invoke(programId: String, taskId: String): Task? = repository.getTask(taskId)?.takeIf { it.studentProgramId == programId }
}

class GetExamUseCase @Inject constructor(private val repository: OrganizationRepository) {
    suspend operator fun invoke(programId: String, examId: String): Exam? = repository.getExam(examId)?.takeIf { it.studentProgramId == programId }
}

/** Valida la asignatura: debe estar en el plan, salvo que sea la que ya tenía ([current]). */
private suspend fun ObserveCurriculumPlanUseCase.subjectError(programId: String, subjectId: String?, current: String?): OrganizationError? {
    if (subjectId == null || subjectId == current) return null
    return if (subjectId in planOf(programId).subjectNames()) null else OrganizationError.SUBJECT_NOT_IN_PLAN
}

/** Crea o corrige una tarea. Corregirla no cambia su estado. */
class SaveTaskUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val repository: OrganizationRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, taskId: String?, input: TaskInput): OrganizationResult<String> {
        val existing = taskId?.let { id -> repository.getTask(id)?.takeIf { it.studentProgramId == programId } ?: return OrganizationResult.NotFound }
        val errors = OrganizationValidator.validate(input.title, input.dueDate, input.dueMinute) +
            listOfNotNull(observePlan.subjectError(programId, input.subjectId, existing?.subjectId))
        if (errors.isNotEmpty()) return OrganizationResult.Invalid(errors)

        val now = clock.instant()
        val task = Task(
            id = existing?.id ?: idGenerator.newId(),
            studentProgramId = programId,
            subjectId = input.subjectId,
            title = input.title.trim(),
            description = input.description.trim().ifEmpty { null },
            dueDate = input.dueDate,
            dueMinute = input.dueMinute,
            priority = input.priority,
            status = existing?.status ?: TaskStatus.PENDING,
            completedAt = existing?.completedAt,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        if (existing == null) repository.createTask(task) else if (!repository.updateTask(task)) return OrganizationResult.NotFound
        return OrganizationResult.Success(task.id)
    }
}

/** Marca una tarea como completada o la devuelve a pendiente. */
class SetTaskDoneUseCase @Inject constructor(
    private val repository: OrganizationRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, taskId: String, done: Boolean): OrganizationResult<Unit> {
        val task = repository.getTask(taskId)?.takeIf { it.studentProgramId == programId } ?: return OrganizationResult.NotFound
        if (task.isDone == done) return OrganizationResult.Success(Unit)
        val now = clock.instant()
        val updated = task.copy(
            status = if (done) TaskStatus.DONE else TaskStatus.PENDING,
            completedAt = if (done) now else null,
            updatedAt = now,
        )
        return if (repository.updateTask(updated)) OrganizationResult.Success(Unit) else OrganizationResult.NotFound
    }
}

class DeleteTaskUseCase @Inject constructor(private val repository: OrganizationRepository) {
    suspend operator fun invoke(programId: String, taskId: String): OrganizationResult<Unit> {
        repository.getTask(taskId)?.takeIf { it.studentProgramId == programId } ?: return OrganizationResult.NotFound
        return if (repository.deleteTask(taskId)) OrganizationResult.Success(Unit) else OrganizationResult.NotFound
    }
}

class SaveExamUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val repository: OrganizationRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, examId: String?, input: ExamInput): OrganizationResult<String> {
        val existing = examId?.let { id -> repository.getExam(id)?.takeIf { it.studentProgramId == programId } ?: return OrganizationResult.NotFound }
        val errors = OrganizationValidator.validate(input.title, input.date, input.startMinute) +
            listOfNotNull(observePlan.subjectError(programId, input.subjectId, existing?.subjectId))
        if (errors.isNotEmpty()) return OrganizationResult.Invalid(errors)

        val now = clock.instant()
        val exam = Exam(
            id = existing?.id ?: idGenerator.newId(),
            studentProgramId = programId,
            subjectId = input.subjectId,
            title = input.title.trim(),
            date = input.date,
            startMinute = input.startMinute,
            location = input.location.trim().ifEmpty { null },
            notes = input.notes.trim().ifEmpty { null },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        if (existing == null) repository.createExam(exam) else if (!repository.updateExam(exam)) return OrganizationResult.NotFound
        return OrganizationResult.Success(exam.id)
    }
}

class DeleteExamUseCase @Inject constructor(private val repository: OrganizationRepository) {
    suspend operator fun invoke(programId: String, examId: String): OrganizationResult<Unit> {
        repository.getExam(examId)?.takeIf { it.studentProgramId == programId } ?: return OrganizationResult.NotFound
        return if (repository.deleteExam(examId)) OrganizationResult.Success(Unit) else OrganizationResult.NotFound
    }
}
