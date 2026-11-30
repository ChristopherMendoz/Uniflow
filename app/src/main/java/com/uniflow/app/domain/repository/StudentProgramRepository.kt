package com.uniflow.app.domain.repository

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a los programas del estudiante. No ofrece borrado: los programas se archivan.
 * Las reglas de validación pertenecen a los casos de uso.
 */
interface StudentProgramRepository {

    /** Programas del estudiante con el estado indicado, en orden de creación. */
    fun observePrograms(studentId: String, status: ProgramStatus): Flow<List<StudentProgram>>

    suspend fun getProgram(id: String): StudentProgram?

    /** Inserta un programa nuevo. Falla si el `id` ya existe o el perfil no existe. */
    suspend fun createProgram(program: StudentProgram)

    /** Actualiza un programa existente. Devuelve `false` si no existía. */
    suspend fun updateProgram(program: StudentProgram): Boolean

    /** Tiene un pensum adoptado (activo o histórico) o uno personal propio. */
    suspend fun hasCurriculum(id: String): Boolean

    /**
     * Borra un programa sin datos asociados. [DeleteOutcome.BLOCKED] si algo lo referencia
     * (pensum, períodos, tareas, exámenes…): no se borra nada. Sus importaciones se borran con él.
     */
    suspend fun deleteProgram(id: String): DeleteOutcome
}
