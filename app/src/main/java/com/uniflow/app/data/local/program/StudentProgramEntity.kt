package com.uniflow.app.data.local.program

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.catalog.FacultyEntity
import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.data.local.profile.StudentProfileEntity

/**
 * Tabla `student_program` (esquema v4; `day_shift` desde v3; referencias al catálogo desde v4).
 *
 * - `university_id`, `faculty_id`, `academic_program_id`: referencias opcionales al catálogo
 *   con RESTRICT (una entrada usada no se puede borrar; el catálogo la retira con `status`).
 *
 * - `day_shift`: horario de la modalidad diurna (clave estable o NULL). La regla de que solo
 *   tenga valor con `study_mode = 'day'` la aplican los casos de uso.
 *
 * - `student_id` → `student_profile.id` con RESTRICT: borrar el perfil no puede eliminar
 *   programas ni su historial en cascada.
 * - `study_mode` y `status` guardan claves de texto estables (ver StudentProgramMapper).
 * - `start_date` y `expected_end_date` son fechas de calendario guardadas como día de época
 *   (`LocalDate.toEpochDay`), no como instantes, para que la zona horaria no las desplace.
 */
@Entity(
    tableName = "student_program",
    foreignKeys = [
        ForeignKey(
            entity = StudentProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = UniversityEntity::class,
            parentColumns = ["id"],
            childColumns = ["university_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = FacultyEntity::class,
            parentColumns = ["id"],
            childColumns = ["faculty_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AcademicProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_id"]),
        Index(value = ["university_id"]),
        Index(value = ["faculty_id"]),
        Index(value = ["academic_program_id"]),
    ],
)
data class StudentProgramEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "student_id")
    val studentId: String,
    @ColumnInfo(name = "custom_program_name")
    val customProgramName: String?,
    @ColumnInfo(name = "study_mode")
    val studyMode: String,
    @ColumnInfo(name = "day_shift")
    val dayShift: String?,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "start_date")
    val startDate: Long?,
    @ColumnInfo(name = "expected_end_date")
    val expectedEndDate: Long?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "university_id")
    val universityId: String? = null,
    @ColumnInfo(name = "faculty_id")
    val facultyId: String? = null,
    @ColumnInfo(name = "academic_program_id")
    val academicProgramId: String? = null,
    /** Carga máxima de asignaturas por período para planificar (v15, #35); `NULL` = sin límite. */
    @ColumnInfo(name = "max_subjects_per_period")
    val maxSubjectsPerPeriod: Int? = null,
)
