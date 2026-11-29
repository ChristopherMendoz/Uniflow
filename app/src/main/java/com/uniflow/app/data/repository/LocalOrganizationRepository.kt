package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.local.organization.ExamEntity
import com.uniflow.app.data.local.organization.OrganizationDao
import com.uniflow.app.data.local.organization.TaskEntity
import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.ReminderOffset
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.domain.repository.OrganizationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

class LocalOrganizationRepository @Inject constructor(
    private val dao: OrganizationDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : OrganizationRepository {

    override fun observeTasks(programId: String): Flow<List<Task>> =
        dao.observeTasks(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getTasksWithReminder(): List<Task> = withContext(ioDispatcher) { dao.getTasksWithReminder().map { it.toDomain() } }

    override suspend fun getExamsWithReminder(): List<Exam> = withContext(ioDispatcher) { dao.getExamsWithReminder().map { it.toDomain() } }

    override suspend fun getTask(id: String): Task? = withContext(ioDispatcher) { dao.getTask(id)?.toDomain() }

    override suspend fun createTask(task: Task) = withContext(ioDispatcher) { dao.insertTask(task.toEntity()) }

    override suspend fun updateTask(task: Task): Boolean = withContext(ioDispatcher) { dao.updateTask(task.toEntity()) > 0 }

    override suspend fun deleteTask(id: String): Boolean = withContext(ioDispatcher) { dao.deleteTask(id) > 0 }

    override fun observeExams(programId: String): Flow<List<Exam>> =
        dao.observeExams(programId).map { list -> list.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getExam(id: String): Exam? = withContext(ioDispatcher) { dao.getExam(id)?.toDomain() }

    override suspend fun createExam(exam: Exam) = withContext(ioDispatcher) { dao.insertExam(exam.toEntity()) }

    override suspend fun updateExam(exam: Exam): Boolean = withContext(ioDispatcher) { dao.updateExam(exam.toEntity()) > 0 }

    override suspend fun deleteExam(id: String): Boolean = withContext(ioDispatcher) { dao.deleteExam(id) > 0 }
}

/* Claves persistidas: parte del esquema, no renombrarlas sin migración. */
internal val TaskPriority.dbValue: String
    get() = when (this) {
        TaskPriority.LOW -> "low"
        TaskPriority.MEDIUM -> "medium"
        TaskPriority.HIGH -> "high"
    }

internal val TaskStatus.dbValue: String
    get() = when (this) {
        TaskStatus.PENDING -> "pending"
        TaskStatus.DONE -> "done"
    }

internal fun taskPriorityFromDb(value: String): TaskPriority =
    TaskPriority.entries.firstOrNull { it.dbValue == value } ?: throw IllegalStateException("Prioridad de tarea desconocida en la base de datos: $value")

internal fun taskStatusFromDb(value: String): TaskStatus =
    TaskStatus.entries.firstOrNull { it.dbValue == value } ?: throw IllegalStateException("Estado de tarea desconocido en la base de datos: $value")

private fun TaskEntity.toDomain() = Task(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    title = title,
    description = description,
    dueDate = dueDate?.let(LocalDate::ofEpochDay),
    dueMinute = dueMinute,
    priority = taskPriorityFromDb(priority),
    status = taskStatusFromDb(status),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    reminder = reminderMinutes?.let(ReminderOffset::fromMinutes),
)

private fun Task.toEntity() = TaskEntity(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    title = title,
    description = description,
    dueDate = dueDate?.toEpochDay(),
    dueMinute = dueMinute,
    priority = priority.dbValue,
    status = status.dbValue,
    completedAt = completedAt?.toEpochMilli(),
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    reminderMinutes = reminder?.minutesBefore,
)

private fun ExamEntity.toDomain() = Exam(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    title = title,
    date = examDate?.let(LocalDate::ofEpochDay),
    startMinute = startMinute,
    location = location,
    notes = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    reminder = reminderMinutes?.let(ReminderOffset::fromMinutes),
)

private fun Exam.toEntity() = ExamEntity(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    title = title,
    examDate = date?.toEpochDay(),
    startMinute = startMinute,
    location = location,
    notes = notes,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    reminderMinutes = reminder?.minutesBefore,
)
