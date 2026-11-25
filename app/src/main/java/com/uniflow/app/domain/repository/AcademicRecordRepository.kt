package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicRecord
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CourseAttempt
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Registro académico e intentos. Operaciones elementales: las reglas (qué intento se puede
 * añadir, editar o borrar) y las transacciones pertenecen a los casos de uso.
 */
interface AcademicRecordRepository {

    /** Registros del programa (estado consolidado de cada asignatura cursada). */
    fun observeRecords(programId: String): Flow<List<AcademicRecord>>

    /** Historiales de todas las asignaturas cursadas en el programa. */
    fun observeHistories(programId: String): Flow<List<AcademicHistory>>

    /** Historial de una asignatura en el programa; `null` si nunca se ha cursado (pendiente). */
    fun observeHistory(programId: String, subjectId: String): Flow<AcademicHistory?>

    suspend fun getHistory(programId: String, subjectId: String): AcademicHistory?

    suspend fun getHistoryById(recordId: String): AcademicHistory?

    suspend fun getAttempt(id: String): CourseAttempt?

    suspend fun createRecord(record: AcademicRecord)

    suspend fun updateRecordStatus(recordId: String, status: AttemptStatus, updatedAt: Instant)

    /** Solo un registro sin intentos; la base rechaza borrar uno con historial. */
    suspend fun deleteRecord(recordId: String)

    suspend fun createAttempt(attempt: CourseAttempt)

    suspend fun updateAttempt(attempt: CourseAttempt): Boolean

    suspend fun deleteAttempt(id: String): Boolean
}
