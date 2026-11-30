package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.Task
import kotlinx.coroutines.flow.Flow

/** Tareas y exámenes por programa. Las reglas pertenecen a los casos de uso. */
interface OrganizationRepository {
    /** Por fecha (las que no tienen, al final), hora y creación. */
    fun observeTasks(programId: String): Flow<List<Task>>
    suspend fun getTask(id: String): Task?
    suspend fun createTask(task: Task)
    suspend fun updateTask(task: Task): Boolean
    suspend fun deleteTask(id: String): Boolean

    /** Pendientes con fecha y recordatorio, de todos los programas (#41). */
    suspend fun getTasksWithReminder(): List<Task>

    fun observeExams(programId: String): Flow<List<Exam>>
    suspend fun getExam(id: String): Exam?
    suspend fun createExam(exam: Exam)
    suspend fun updateExam(exam: Exam): Boolean
    suspend fun deleteExam(id: String): Boolean

    /** Con fecha y recordatorio, de todos los programas (#41). */
    suspend fun getExamsWithReminder(): List<Exam>
}
