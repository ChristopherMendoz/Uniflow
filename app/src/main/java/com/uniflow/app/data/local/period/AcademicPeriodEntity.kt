package com.uniflow.app.data.local.period

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.program.StudentProgramEntity

/**
 * Período académico real de un programa (esquema v10, docs/DATABASE_SCHEMA.md §3.5 y §8).
 *
 * - FK al programa con RESTRICT: los programas no se borran (se archivan), y un programa con
 *   períodos no podría borrarse sin perder su historial.
 * - `UNIQUE(student_program_id, name)`: dos períodos del mismo programa no se llaman igual. El
 *   índice también sirve para consultar por programa. La comprobación sin distinguir mayúsculas
 *   la hace el dominio.
 * - Fechas como día de época; `period_type` y `status`, claves de texto estables (mappers).
 * - Los intentos (#25) referenciarán esta tabla con RESTRICT: un período con intentos no se borra.
 */
@Entity(
    tableName = "academic_period",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["student_program_id", "name"], unique = true)],
)
data class AcademicPeriodEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "period_type") val periodType: String,
    @ColumnInfo(name = "start_date") val startDate: Long?,
    @ColumnInfo(name = "end_date") val endDate: Long?,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Parte del año (1.º/2.º semestre...); `NULL` = no aplica o sin indicar (v13, #92). */
    @ColumnInfo(name = "term_of_year") val termOfYear: Int? = null,
)
