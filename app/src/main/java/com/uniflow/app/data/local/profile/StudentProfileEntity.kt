package com.uniflow.app.data.local.profile

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tabla `student_profile` (esquema v1). Fechas en epoch millis UTC (docs/DATABASE_SCHEMA.md §1.9).
 * Es la raíz del modelo personal: los programas del estudiante la referenciarán (M2).
 */
@Entity(tableName = "student_profile")
data class StudentProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
