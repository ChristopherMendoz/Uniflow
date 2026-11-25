package com.uniflow.app.data.local.catalog

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Lectura del catálogo. No tiene operaciones de escritura a propósito: así ninguna operación
 * de progreso del estudiante puede modificar el catálogo. La escritura llegará con su cargador (#21).
 */
@Dao
interface CatalogDao {

    @Query("SELECT * FROM country ORDER BY name COLLATE NOCASE, id")
    fun observeCountries(): Flow<List<CountryEntity>>

    @Query(
        "SELECT * FROM university WHERE country_id = :countryId AND status = 'active' " +
            "ORDER BY name COLLATE NOCASE, id",
    )
    fun observeActiveUniversities(countryId: String): Flow<List<UniversityEntity>>

    @Query(
        "SELECT * FROM faculty WHERE university_id = :universityId AND status = 'active' " +
            "ORDER BY name COLLATE NOCASE, id",
    )
    fun observeActiveFaculties(universityId: String): Flow<List<FacultyEntity>>

    @Query(
        "SELECT * FROM academic_program WHERE university_id = :universityId AND status = 'active' " +
            "AND (:facultyId IS NULL OR faculty_id = :facultyId) ORDER BY name COLLATE NOCASE, id",
    )
    fun observeActiveAcademicPrograms(universityId: String, facultyId: String?): Flow<List<AcademicProgramEntity>>

    @Query("SELECT * FROM university WHERE id = :id")
    suspend fun getUniversity(id: String): UniversityEntity?

    @Query("SELECT * FROM faculty WHERE id = :id")
    suspend fun getFaculty(id: String): FacultyEntity?

    @Query("SELECT * FROM academic_program WHERE id = :id")
    suspend fun getAcademicProgram(id: String): AcademicProgramEntity?
}
