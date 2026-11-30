package com.uniflow.app.domain.repository

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.Subject
import kotlinx.coroutines.flow.Flow

/**
 * Persistencia de pensums. Las escrituras son para pensums personales: los casos de uso
 * comprueban el origen antes de llamarlas (docs/DATABASE_SCHEMA.md §7.1).
 */
interface CurriculumRepository {
    fun observeCustomCurricula(ownerProgramId: String): Flow<List<Curriculum>>
    /** Pensums del catálogo de una carrera (#22), por nombre. */
    fun observeCatalogCurricula(academicProgramId: String): Flow<List<Curriculum>>
    fun observeVersions(curriculumId: String): Flow<List<CurriculumVersion>>
    fun observePeriods(versionId: String): Flow<List<CurriculumPeriod>>

    suspend fun getCurriculum(id: String): Curriculum?
    suspend fun getVersion(id: String): CurriculumVersion?
    suspend fun getPeriod(id: String): CurriculumPeriod?

    suspend fun getSubject(id: String): Subject?

    /** Crea el pensum y su primera versión en una sola transacción. */
    suspend fun createCurriculumWithVersion(curriculum: Curriculum, version: CurriculumVersion)
    suspend fun createVersion(version: CurriculumVersion)
    suspend fun versionLabelExists(curriculumId: String, versionLabel: String): Boolean

    /** Añade el período al final de la versión (siguiente secuencia) y lo devuelve. */
    suspend fun appendPeriod(period: CurriculumPeriod): CurriculumPeriod
    suspend fun updatePeriod(period: CurriculumPeriod): Boolean

    /** Asignaturas de una versión con sus datos, ordenadas por período y orden de presentación. */
    fun observePlacedSubjects(versionId: String): Flow<List<PlacedSubject>>
    suspend fun getPlacedSubject(curriculumSubjectId: String): PlacedSubject?

    /**
     * Crea la asignatura y la ubica al final de su período (o de las asignaturas sin período)
     * en una sola transacción. Devuelve la ubicación con el orden asignado.
     */
    suspend fun addSubject(subject: Subject, placement: CurriculumSubject): CurriculumSubject

    /** Actualiza la asignatura y su ubicación juntas. */
    suspend fun updatePlacedSubject(subject: Subject, placement: CurriculumSubject): Boolean

    /** Asigna las secuencias 1..n a los períodos de la versión en el orden dado, en una transacción. */
    suspend fun reorderPeriods(versionId: String, orderedPeriodIds: List<String>)

    /** Borra el período y compacta las secuencias de los restantes, en una transacción. */
    suspend fun deletePeriod(periodId: String): DeleteOutcome

    /** Asigna el orden 1..n a las ubicaciones dadas (de un mismo período), en una transacción. */
    suspend fun reorderSubjects(orderedCurriculumSubjectIds: List<String>)

    /**
     * Borra la ubicación (con sus requisitos y equivalencias propios, en cascada) y la asignatura
     * personal si ya no está ubicada en ningún otro pensum, en una transacción.
     */
    suspend fun deletePlacedSubject(curriculumSubjectId: String): DeleteOutcome

    /** Mueve la asignatura al final de otro período (o a "sin período") de la misma versión. */
    suspend fun movePlacement(curriculumSubjectId: String, periodId: String?): CurriculumSubject?
}
