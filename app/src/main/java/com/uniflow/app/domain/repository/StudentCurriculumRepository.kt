package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.StudentCurriculum
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface StudentCurriculumRepository {
    fun observeActive(studentProgramId: String): Flow<StudentCurriculum?>

    /** Todas las asociaciones del programa, de la más reciente a la más antigua. */
    fun observeHistory(studentProgramId: String): Flow<List<StudentCurriculum>>
    suspend fun getActive(studentProgramId: String): StudentCurriculum?

    /**
     * Cierra la asociación activa del programa (si hay) con [StudentCurriculum.adoptedAt] de
     * [newAssociation] como fecha de fin, e inserta [newAssociation] como activa, en una transacción.
     */
    suspend fun adopt(newAssociation: StudentCurriculum)
}
