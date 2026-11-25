package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumVersion
import kotlinx.coroutines.flow.Flow

/**
 * Persistencia de pensums. Las escrituras son para pensums personales: los casos de uso
 * comprueban el origen antes de llamarlas (docs/DATABASE_SCHEMA.md §7.1).
 */
interface CurriculumRepository {
    fun observeCustomCurricula(ownerProgramId: String): Flow<List<Curriculum>>
    fun observeVersions(curriculumId: String): Flow<List<CurriculumVersion>>
    fun observePeriods(versionId: String): Flow<List<CurriculumPeriod>>

    suspend fun getCurriculum(id: String): Curriculum?
    suspend fun getVersion(id: String): CurriculumVersion?
    suspend fun getPeriod(id: String): CurriculumPeriod?

    /** Crea el pensum y su primera versión en una sola transacción. */
    suspend fun createCurriculumWithVersion(curriculum: Curriculum, version: CurriculumVersion)
    suspend fun createVersion(version: CurriculumVersion)
    suspend fun versionLabelExists(curriculumId: String, versionLabel: String): Boolean

    /** Añade el período al final de la versión (siguiente secuencia) y lo devuelve. */
    suspend fun appendPeriod(period: CurriculumPeriod): CurriculumPeriod
    suspend fun updatePeriod(period: CurriculumPeriod): Boolean
}
