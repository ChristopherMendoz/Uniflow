package com.uniflow.app.data.local.catalog

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.curriculum.RequirementConditionEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity

/**
 * Versión del catálogo instalada (esquema v9, docs/DATABASE_SCHEMA.md §3.11). Una fila por
 * versión cargada; si la versión ya está, el cargador no vuelve a importarla.
 */
@Entity(tableName = "catalog_revision")
data class CatalogRevisionEntity(
    @PrimaryKey @ColumnInfo(name = "catalog_version") val catalogVersion: String,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    /** Fecha de publicación como día de época. */
    @ColumnInfo(name = "published_at") val publishedAt: Long,
    /** SHA-256 del manifiesto y los archivos importados, para trazabilidad. */
    @ColumnInfo(name = "content_sha256") val contentSha256: String,
    @ColumnInfo(name = "installed_at") val installedAt: Long,
)

/**
 * Escritura del catálogo, **solo para el cargador** (data/catalog). Separado de [CatalogDao], que
 * sigue siendo de solo lectura para las operaciones del estudiante.
 *
 * `IGNORE` en lugar de `REPLACE`: una fila existente (del catálogo o personal) nunca se
 * sobrescribe ni se borra, así que repetir la carga no duplica ni pisa nada. `IGNORE` no omite
 * errores de clave foránea, que siguen abortando la transacción.
 */
@Dao
interface CatalogImportDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCountries(rows: List<CountryEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertUniversities(rows: List<UniversityEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFaculties(rows: List<FacultyEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAcademicPrograms(rows: List<AcademicProgramEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCurricula(rows: List<CurriculumEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertVersions(rows: List<CurriculumVersionEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPeriods(rows: List<CurriculumPeriodEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSubjects(rows: List<SubjectEntity>)
    /**
     * Rellena las opciones de elegir de una asignatura **del catálogo** ya instalada que aún no las
     * tenía (#155). Solo completa un `NULL`: nunca cambia opciones existentes ni toca asignaturas
     * personales.
     */
    @Query("UPDATE subject SET elective_options = :options WHERE id = :id AND origin = 'catalog' AND elective_options IS NULL")
    suspend fun fillElectiveOptions(id: String, options: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPlacements(rows: List<CurriculumSubjectEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRequirementGroups(rows: List<RequirementGroupEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRequirementConditions(rows: List<RequirementConditionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRevision(revision: CatalogRevisionEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM catalog_revision WHERE catalog_version = :catalogVersion)")
    suspend fun isInstalled(catalogVersion: String): Boolean

    @Query("SELECT * FROM catalog_revision ORDER BY installed_at DESC, catalog_version DESC")
    suspend fun revisions(): List<CatalogRevisionEntity>
}
