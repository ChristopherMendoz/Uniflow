package com.uniflow.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v20 → v21: asignaturas de elegir, como las optativas (issue #155).
 *
 * - `subject.elective_options`: las opciones entre las que se elige, una por línea; `NULL` en las
 *   asignaturas normales.
 * - `course_attempt.elective_choice`: la opción que el estudiante eligió en ese intento; `NULL` si
 *   la asignatura no es de elegir o aún no la ha indicado.
 *
 * Solo se añaden dos columnas opcionales: los datos existentes no cambian.
 */
internal object Migration20To21 : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `subject` ADD COLUMN `elective_options` TEXT")
        db.execSQL("ALTER TABLE `course_attempt` ADD COLUMN `elective_choice` TEXT")
    }
}
