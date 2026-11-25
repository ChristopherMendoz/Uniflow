package com.uniflow.app.domain.repository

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
}
