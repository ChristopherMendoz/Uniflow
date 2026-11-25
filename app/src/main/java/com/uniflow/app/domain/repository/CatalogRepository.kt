package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.AcademicProgram
import com.uniflow.app.domain.model.Country
import com.uniflow.app.domain.model.Faculty
import com.uniflow.app.domain.model.University
import kotlinx.coroutines.flow.Flow

/**
 * Consulta del catálogo institucional. **Solo lectura:** ningún caso de uso del estudiante puede
 * modificar el catálogo. Su carga y actualización pertenecen al cargador del catálogo (#21, M8).
 *
 * Los listados solo incluyen entradas activas (para nuevas selecciones); las consultas por ID
 * devuelven también las retiradas, porque un programa puede seguir referenciándolas.
 */
interface CatalogRepository {
    fun observeCountries(): Flow<List<Country>>
    fun observeUniversities(countryId: String): Flow<List<University>>
    fun observeFaculties(universityId: String): Flow<List<Faculty>>

    /** Carreras de una universidad; si [facultyId] no es nulo, solo las de esa facultad. */
    fun observeAcademicPrograms(universityId: String, facultyId: String? = null): Flow<List<AcademicProgram>>

    suspend fun getUniversity(id: String): University?
    suspend fun getFaculty(id: String): Faculty?
    suspend fun getAcademicProgram(id: String): AcademicProgram?
}
