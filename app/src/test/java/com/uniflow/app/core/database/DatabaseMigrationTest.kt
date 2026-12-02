package com.uniflow.app.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifica el esquema exportado en `app/schemas/` y sirve de plantilla para las migraciones.
 *
 * Al añadir `Migration(N, N + 1)`: crear la base en la versión N con [helper], insertar datos
 * representativos, ejecutar `helper.runMigrationsAndValidate(NAME, N + 1, true, migración)` y
 * comprobar que los datos se conservan.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migracion1A2_conservaElPerfilYCreaLaTablaDeProgramas() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                    "VALUES ('perfil-1', 'Estudiante', 1000, 2000)",
            )
            close()
        }

        // Valida que el esquema resultante coincide con el exportado en 2.json.
        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, Migration1To2)

        db.query("SELECT id, display_name, created_at, updated_at FROM student_profile").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("perfil-1", cursor.getString(0))
            assertEquals("Estudiante", cursor.getString(1))
            assertEquals(1000L, cursor.getLong(2))
            assertEquals(2000L, cursor.getLong(3))
        }

        // La tabla nueva acepta programas del perfil existente...
        db.execSQL(
            "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, " +
                "start_date, expected_end_date, created_at, updated_at) " +
                "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'day', 'active', NULL, NULL, 3000, 3000)",
        )
        // ...y la clave foránea rechaza un perfil inexistente.
        db.execSQL("PRAGMA foreign_keys = ON")
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, " +
                    "start_date, expected_end_date, created_at, updated_at) " +
                    "VALUES ('prog-2', 'no-existe', 'X', 'day', 'active', NULL, NULL, 3000, 3000)",
            )
        }
        db.close()
    }

    @Test
    fun migracion2A3_anadeElHorarioDiurnoSinAlterarLosProgramas() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL(
                "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                    "VALUES ('perfil-1', 'Estudiante', 1000, 2000)",
            )
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, " +
                    "start_date, expected_end_date, created_at, updated_at) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'day', 'archived', 20000, 21000, 3000, 4000)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 3, true, Migration2To3)

        db.query(
            "SELECT id, student_id, custom_program_name, study_mode, day_shift, status, start_date, " +
                "expected_end_date, created_at, updated_at FROM student_program",
        ).use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("prog-1", cursor.getString(0))
            assertEquals("perfil-1", cursor.getString(1))
            assertEquals("Ingeniería", cursor.getString(2))
            assertEquals("day", cursor.getString(3))
            assertTrue("Los programas existentes quedan sin horario indicado", cursor.isNull(4))
            assertEquals("archived", cursor.getString(5))
            assertEquals(20000L, cursor.getLong(6))
            assertEquals(21000L, cursor.getLong(7))
            assertEquals(3000L, cursor.getLong(8))
            assertEquals(4000L, cursor.getLong(9))
        }
        // La columna nueva admite valores y la FK sigue activa.
        db.execSQL("UPDATE student_program SET day_shift = 'morning' WHERE id = 'prog-1'")
        db.execSQL("PRAGMA foreign_keys = ON")
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL("DELETE FROM student_profile WHERE id = 'perfil-1'")
        }
        db.close()
    }

    @Test
    fun migracion3A4_creaElCatalogoYConservaLosProgramas() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL(
                "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                    "VALUES ('perfil-1', 'Estudiante', 1000, 2000)",
            )
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, day_shift, status, " +
                    "start_date, expected_end_date, created_at, updated_at) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'day', 'morning', 'active', 20000, 21000, 3000, 4000)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 4, true, Migration3To4)

        db.query(
            "SELECT id, student_id, custom_program_name, study_mode, day_shift, status, start_date, expected_end_date, " +
                "created_at, updated_at, university_id, faculty_id, academic_program_id FROM student_program",
        ).use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("prog-1", cursor.getString(0))
            assertEquals("perfil-1", cursor.getString(1))
            assertEquals("Ingeniería", cursor.getString(2))
            assertEquals("day", cursor.getString(3))
            assertEquals("morning", cursor.getString(4))
            assertEquals("active", cursor.getString(5))
            assertEquals(20000L, cursor.getLong(6))
            assertEquals(21000L, cursor.getLong(7))
            assertEquals(3000L, cursor.getLong(8))
            assertEquals(4000L, cursor.getLong(9))
            assertTrue("Sin referencias al catálogo tras migrar", cursor.isNull(10) && cursor.isNull(11) && cursor.isNull(12))
        }
        db.query("SELECT COUNT(*) FROM student_profile").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }

        // Las tablas del catálogo existen vacías y las nuevas FK están activas.
        db.query("SELECT COUNT(*) FROM country").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL("UPDATE student_program SET university_id = 'no-existe' WHERE id = 'prog-1'")
        }
        db.execSQL("INSERT INTO country (id, iso_code, name) VALUES ('ni', 'NI', 'Nicaragua')")
        db.execSQL(
            "INSERT INTO university (id, country_id, name, short_name, website, source_status, status) " +
                "VALUES ('uni', 'ni', 'UNI', NULL, NULL, 'verified', 'active')",
        )
        db.execSQL("UPDATE student_program SET university_id = 'uni' WHERE id = 'prog-1'")
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM university WHERE id = 'uni'") }
        db.close()
    }

    @Test
    fun migracion4A5_creaLasTablasDePensumSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 4).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL("INSERT INTO country (id, iso_code, name) VALUES ('ni', 'NI', 'Nicaragua')")
            execSQL(
                "INSERT INTO university (id, country_id, name, short_name, website, source_status, status) " +
                    "VALUES ('uni', 'ni', 'UNI', NULL, NULL, 'verified', 'active')",
            )
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, day_shift, status, " +
                    "start_date, expected_end_date, created_at, updated_at, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'saturday', NULL, 'active', NULL, NULL, 3000, 4000, 'uni', NULL, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 5, true, Migration4To5)

        db.query("SELECT custom_program_name, study_mode, university_id, created_at FROM student_program").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("Ingeniería", cursor.getString(0))
            assertEquals("saturday", cursor.getString(1))
            assertEquals("uni", cursor.getString(2))
            assertEquals(3000L, cursor.getLong(3))
        }
        db.query("SELECT COUNT(*) FROM university").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }

        // Las tablas nuevas aceptan un pensum del programa y aplican sus restricciones.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO curriculum (id, origin, owner_program_id, academic_program_id, name, description, source_status, " +
                "derived_from_version_id, created_at, updated_at) VALUES ('cur', 'custom', 'prog-1', NULL, 'Pensum', NULL, NULL, NULL, 1, 1)",
        )
        db.execSQL(
            "INSERT INTO curriculum_version (id, curriculum_id, version_label, effective_from, effective_to, status, " +
                "source_revision, created_at, updated_at) VALUES ('v1', 'cur', '2024', NULL, NULL, 'active', NULL, 1, 1)",
        )
        db.execSQL("INSERT INTO curriculum_period (id, curriculum_version_id, name, sequence, period_type) VALUES ('p1', 'v1', 'Año 1', 1, 'year')")
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL("INSERT INTO curriculum_period (id, curriculum_version_id, name, sequence, period_type) VALUES ('p2', 'v1', 'X', 1, 'year')")
        }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM student_program WHERE id = 'prog-1'") }
        db.close()
    }

    @Test
    fun migracion5A6_creaLasTablasDeAsignaturasYConservaElPensum() {
        helper.createDatabase(TEST_DB, 5).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, day_shift, status, start_date, " +
                    "expected_end_date, created_at, updated_at, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'day', NULL, 'active', NULL, NULL, 3000, 4000, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO curriculum (id, origin, owner_program_id, academic_program_id, name, description, source_status, " +
                    "derived_from_version_id, created_at, updated_at) VALUES ('cur', 'custom', 'prog-1', NULL, 'Pensum', NULL, NULL, NULL, 1, 1)",
            )
            execSQL(
                "INSERT INTO curriculum_version (id, curriculum_id, version_label, effective_from, effective_to, status, " +
                    "source_revision, created_at, updated_at) VALUES ('v1', 'cur', '2024', NULL, NULL, 'active', NULL, 1, 1)",
            )
            execSQL("INSERT INTO curriculum_period (id, curriculum_version_id, name, sequence, period_type) VALUES ('p1', 'v1', 'Semestre 1', 1, 'semester')")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 6, true, Migration5To6)

        db.query("SELECT name, sequence, period_type FROM curriculum_period").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("Semestre 1", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals("semester", cursor.getString(2))
        }
        db.query("SELECT COUNT(*) FROM curriculum").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) VALUES ('s1', 'custom', 'prog-1', NULL, 'Programación', NULL, NULL)")
        db.execSQL(
            "INSERT INTO curriculum_subject (id, curriculum_version_id, subject_id, curriculum_period_id, display_order, credits, " +
                "notes, source_curriculum_subject_id) VALUES ('cs1', 'v1', 's1', 'p1', 1, NULL, NULL, NULL)",
        )
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO curriculum_subject (id, curriculum_version_id, subject_id, curriculum_period_id, display_order, credits, " +
                    "notes, source_curriculum_subject_id) VALUES ('cs2', 'v1', 's1', NULL, 1, NULL, NULL, NULL)",
            )
        }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM curriculum_period WHERE id = 'p1'") }
        db.close()
    }

    @Test
    fun migracion6A7_creaLasTablasDeRequisitosYConservaLasAsignaturas() {
        helper.createDatabase(TEST_DB, 6).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, day_shift, status, start_date, " +
                    "expected_end_date, created_at, updated_at, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'day', NULL, 'active', NULL, NULL, 3000, 4000, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO curriculum (id, origin, owner_program_id, academic_program_id, name, description, source_status, " +
                    "derived_from_version_id, created_at, updated_at) VALUES ('cur', 'custom', 'prog-1', NULL, 'Pensum', NULL, NULL, NULL, 1, 1)",
            )
            execSQL(
                "INSERT INTO curriculum_version (id, curriculum_id, version_label, effective_from, effective_to, status, " +
                    "source_revision, created_at, updated_at) VALUES ('v1', 'cur', '2024', NULL, NULL, 'active', NULL, 1, 1)",
            )
            listOf("a", "b").forEach { id ->
                execSQL("INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) VALUES ('s$id', 'custom', 'prog-1', 'C-$id', 'Asignatura $id', NULL, 4)")
                execSQL(
                    "INSERT INTO curriculum_subject (id, curriculum_version_id, subject_id, curriculum_period_id, display_order, " +
                        "credits, notes, source_curriculum_subject_id) VALUES ('$id', 'v1', 's$id', NULL, 1, NULL, NULL, NULL)",
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 7, true, Migration6To7)

        db.query("SELECT s.code, s.default_credits FROM curriculum_subject cs JOIN subject s ON s.id = cs.subject_id ORDER BY cs.id").use { cursor ->
            assertEquals(2, cursor.count)
            cursor.moveToFirst()
            assertEquals("C-a", cursor.getString(0))
            assertEquals(4, cursor.getInt(1))
        }

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO requirement_group (id, target_curriculum_subject_id, display_order) VALUES ('g1', 'b', 1)")
        db.execSQL("INSERT INTO requirement_condition (id, group_id, kind, required_curriculum_subject_id) VALUES ('c1', 'g1', 'taken', 'a')")
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL("INSERT INTO requirement_condition (id, group_id, kind, required_curriculum_subject_id) VALUES ('c2', 'g1', 'passed', 'a')")
        }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM curriculum_subject WHERE id = 'a'") }
        db.close()
    }

    @Test
    fun migracion7A8_creaLaAsociacionDePensumSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 7).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, day_shift, status, start_date, " +
                    "expected_end_date, created_at, updated_at, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Ingeniería', 'saturday', NULL, 'active', NULL, NULL, 3000, 4000, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO curriculum (id, origin, owner_program_id, academic_program_id, name, description, source_status, " +
                    "derived_from_version_id, created_at, updated_at) VALUES ('cur', 'custom', 'prog-1', NULL, 'Pensum', NULL, NULL, NULL, 1, 1)",
            )
            execSQL(
                "INSERT INTO curriculum_version (id, curriculum_id, version_label, effective_from, effective_to, status, " +
                    "source_revision, created_at, updated_at) VALUES ('v1', 'cur', '2024', NULL, NULL, 'active', NULL, 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 8, true, Migration7To8)

        db.query("SELECT custom_program_name, study_mode FROM student_program").use { cursor ->
            cursor.moveToFirst()
            assertEquals("Ingeniería", cursor.getString(0))
            assertEquals("saturday", cursor.getString(1))
        }
        db.query("SELECT COUNT(*) FROM student_curriculum").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO student_curriculum (id, student_program_id, curriculum_version_id, adopted_at, ended_at, active_flag) " +
                "VALUES ('a1', 'prog-1', 'v1', 1, NULL, 1)",
        )
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO student_curriculum (id, student_program_id, curriculum_version_id, adopted_at, ended_at, active_flag) " +
                    "VALUES ('a2', 'prog-1', 'v1', 2, NULL, 1)",
            )
        }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM curriculum_version WHERE id = 'v1'") }
        db.close()
    }

    @Test
    fun migracion8A9_creaElRegistroDeVersionDelCatalogoSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 8).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL("INSERT INTO country (id, iso_code, name) VALUES ('ni', 'NI', 'Nicaragua')")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 9, true, Migration8To9)

        db.query("SELECT display_name FROM student_profile").use { it.moveToFirst(); assertEquals("Estudiante", it.getString(0)) }
        db.query("SELECT name FROM country").use { it.moveToFirst(); assertEquals("Nicaragua", it.getString(0)) }
        db.execSQL(
            "INSERT INTO catalog_revision (catalog_version, schema_version, published_at, content_sha256, installed_at) " +
                "VALUES ('2026.11.0', 1, 20000, 'abc', 1)",
        )
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO catalog_revision (catalog_version, schema_version, published_at, content_sha256, installed_at) " +
                    "VALUES ('2026.11.0', 1, 20000, 'otro', 2)",
            )
        }
        db.close()
    }

    @Test
    fun migracion9A10_creaLosPeriodosAcademicosSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 9).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            listOf("prog-1", "prog-2").forEach {
                execSQL(
                    "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                        "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                        "VALUES ('$it', 'perfil-1', 'Programa $it', 'saturday', 'active', 19000, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 10, true, Migration9To10)

        db.query("SELECT id, custom_program_name, start_date FROM student_program ORDER BY id").use { cursor ->
            assertEquals(2, cursor.count)
            cursor.moveToFirst()
            assertEquals("prog-1", cursor.getString(0))
            assertEquals("Programa prog-1", cursor.getString(1))
            assertEquals(19000L, cursor.getLong(2))
        }
        db.query("SELECT COUNT(*) FROM academic_period").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }

        db.execSQL("PRAGMA foreign_keys = ON")
        fun insert(id: String, program: String, name: String) = db.execSQL(
            "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at) " +
                "VALUES ('$id', '$program', '$name', 'semester', NULL, NULL, 'planned', 1, 1)",
        )
        insert("p1", "prog-1", "2026 – I")
        // El mismo nombre se admite en otro programa, no en el mismo.
        insert("p2", "prog-2", "2026 – I")
        assertThrows(SQLiteConstraintException::class.java) { insert("p3", "prog-1", "2026 – I") }
        // Programa inexistente, y un programa con períodos no se puede borrar.
        assertThrows(SQLiteConstraintException::class.java) { insert("p4", "no-existe", "X") }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM student_program WHERE id = 'prog-1'") }
        db.close()
    }

    @Test
    fun migracion10A11_creaElRegistroAcademicoSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 10).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                    "VALUES ('mat', 'custom', 'prog-1', NULL, 'Matemática', NULL, 4)",
            )
            execSQL(
                "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at) " +
                    "VALUES ('p1', 'prog-1', '2026 – I', 'semester', 20500, NULL, 'in_progress', 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 11, true, Migration10To11)

        db.query("SELECT name, default_credits FROM subject").use { it.moveToFirst(); assertEquals("Matemática", it.getString(0)); assertEquals(4, it.getInt(1)) }
        db.query("SELECT name, start_date, status FROM academic_period").use {
            it.moveToFirst()
            assertEquals("2026 – I", it.getString(0))
            assertEquals(20500L, it.getLong(1))
            assertEquals("in_progress", it.getString(2))
        }
        db.query("SELECT COUNT(*) FROM academic_record").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO academic_record (id, student_program_id, subject_id, current_status, created_at, updated_at) " +
                "VALUES ('r1', 'prog-1', 'mat', 'failed', 1, 1)",
        )
        db.execSQL(
            "INSERT INTO course_attempt (id, academic_record_id, academic_period_id, attempt_number, status, notes, created_at, updated_at) " +
                "VALUES ('a1', 'r1', 'p1', 1, 'failed', NULL, 1, 1)",
        )
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO course_attempt (id, academic_record_id, academic_period_id, attempt_number, status, notes, created_at, updated_at) " +
                    "VALUES ('a2', 'r1', NULL, 1, 'passed', NULL, 1, 1)",
            )
        }
        // El historial protege el período, la asignatura y el registro.
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM academic_period WHERE id = 'p1'") }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM subject WHERE id = 'mat'") }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM academic_record WHERE id = 'r1'") }
        db.close()
    }

    @Test
    fun migracion11A12_creaLaPlanificacionSinTocarElHistorial() {
        helper.createDatabase(TEST_DB, 11).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                    "VALUES ('mat', 'custom', 'prog-1', NULL, 'Matemática', NULL, NULL), ('fis', 'custom', 'prog-1', NULL, 'Física', NULL, NULL)",
            )
            execSQL(
                "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at) " +
                    "VALUES ('p1', 'prog-1', '2027 – I', 'semester', NULL, NULL, 'planned', 1, 1)",
            )
            execSQL("INSERT INTO academic_record (id, student_program_id, subject_id, current_status, created_at, updated_at) VALUES ('r1', 'prog-1', 'mat', 'failed', 1, 1)")
            execSQL(
                "INSERT INTO course_attempt (id, academic_record_id, academic_period_id, attempt_number, status, notes, created_at, updated_at) " +
                    "VALUES ('a1', 'r1', NULL, 1, 'failed', NULL, 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 12, true, Migration11To12)

        db.query("SELECT status FROM course_attempt").use { it.moveToFirst(); assertEquals("failed", it.getString(0)) }
        db.query("SELECT COUNT(*) FROM planned_course").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO planned_course (id, student_program_id, academic_period_id, subject_id, created_at) VALUES ('pl1', 'prog-1', 'p1', 'mat', 1)")
        db.execSQL("INSERT INTO planned_course (id, student_program_id, academic_period_id, subject_id, created_at) VALUES ('pl2', 'prog-1', 'p1', 'fis', 1)")
        // Una asignatura se planifica una sola vez por programa.
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL("INSERT INTO planned_course (id, student_program_id, academic_period_id, subject_id, created_at) VALUES ('pl3', 'prog-1', 'p1', 'mat', 1)")
        }
        // Borrar el período quita su planificación, pero no el historial.
        db.execSQL("DELETE FROM academic_period WHERE id = 'p1'")
        db.query("SELECT COUNT(*) FROM planned_course").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM course_attempt").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migracion12A13_anadeLaParteDelAnioSinRestringirLosPeriodosExistentes() {
        helper.createDatabase(TEST_DB, 12).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at) " +
                    "VALUES ('p1', 'prog-1', '2026 – II', 'semester', 20600, NULL, 'in_progress', 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 13, true, Migration12To13)

        db.query("SELECT name, start_date, status, term_of_year FROM academic_period").use {
            it.moveToFirst()
            assertEquals("2026 – II", it.getString(0))
            assertEquals(20600L, it.getLong(1))
            assertEquals("in_progress", it.getString(2))
            assertTrue("Sin parte del año: sin restricción", it.isNull(3))
        }
        db.execSQL("UPDATE academic_period SET term_of_year = 2 WHERE id = 'p1'")
        db.query("SELECT term_of_year FROM academic_period").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migracion13A14_creaLasConvalidacionesSinTocarElHistorial() {
        helper.createDatabase(TEST_DB, 13).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                    "VALUES ('mat', 'custom', 'prog-1', NULL, 'Matemática', NULL, NULL)",
            )
            execSQL("INSERT INTO academic_record (id, student_program_id, subject_id, current_status, created_at, updated_at) VALUES ('r1', 'prog-1', 'mat', 'failed', 1, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 14, true, Migration13To14)

        db.query("SELECT current_status FROM academic_record").use { it.moveToFirst(); assertEquals("failed", it.getString(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        val insert = "INSERT INTO credit_transfer (id, student_program_id, subject_id, source_institution, source_subject_name, " +
            "resolution_date, notes, created_at, updated_at) VALUES "
        db.execSQL(insert + "('t1', 'prog-1', 'mat', 'Otra universidad', NULL, 20000, NULL, 1, 1)")
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL(insert + "('t2', 'prog-1', 'mat', 'Otra', NULL, NULL, NULL, 1, 1)") }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM subject WHERE id = 'mat'") }
        db.close()
    }

    @Test
    fun migracion14A15_anadeLaCargaMaximaSinLimiteParaLosProgramasExistentes() {
        helper.createDatabase(TEST_DB, 14).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', 19000, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 15, true, Migration14To15)

        db.query("SELECT custom_program_name, start_date, max_subjects_per_period FROM student_program").use {
            it.moveToFirst()
            assertEquals("Programa", it.getString(0))
            assertEquals(19000L, it.getLong(1))
            assertTrue("Sin límite", it.isNull(2))
        }
        db.close()
    }

    @Test
    fun migracion15A16_creaLosHorariosSinTocarLosPeriodos() {
        helper.createDatabase(TEST_DB, 15).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id, max_subjects_per_period) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL, 5)",
            )
            execSQL(
                "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at, term_of_year) " +
                    "VALUES ('p1', 'prog-1', '2026 – I', 'semester', NULL, NULL, 'in_progress', 1, 1, 1)",
            )
            execSQL(
                "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                    "VALUES ('mat', 'custom', 'prog-1', NULL, 'Matemática', NULL, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 16, true, Migration15To16)

        db.query("SELECT name, status, term_of_year FROM academic_period").use {
            it.moveToFirst()
            assertEquals("2026 – I", it.getString(0))
            assertEquals("in_progress", it.getString(1))
            assertEquals(1, it.getInt(2))
        }
        db.query("SELECT max_subjects_per_period FROM student_program").use { it.moveToFirst(); assertEquals(5, it.getInt(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO schedule (id, student_program_id, academic_period_id, status, created_at, updated_at) VALUES ('h1', 'prog-1', 'p1', 'provisional', 1, 1)")
        assertThrows("Un horario por período", SQLiteConstraintException::class.java) {
            db.execSQL("INSERT INTO schedule (id, student_program_id, academic_period_id, status, created_at, updated_at) VALUES ('h2', 'prog-1', 'p1', 'confirmed', 1, 1)")
        }
        val block = "INSERT INTO schedule_block (id, schedule_id, subject_id, title, day_of_week, start_minute, end_minute, location, instructor, group_label, created_at, updated_at) VALUES "
        db.execSQL(block + "('b1', 'h1', 'mat', NULL, 1, 480, 600, 'Aula 3', NULL, 'A', 1, 1)")
        db.execSQL(block + "('b2', 'h1', NULL, 'Trabajo', 2, 840, 1080, NULL, NULL, NULL, 1, 1)")
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL(block + "('b3', 'nadie', NULL, 'X', 1, 0, 60, NULL, NULL, NULL, 1, 1)") }

        // Borrar el período borra su horario y sus bloques.
        db.execSQL("DELETE FROM academic_period WHERE id = 'p1'")
        db.query("SELECT COUNT(*) FROM schedule_block").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM schedule").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migracion16A17_creaTareasYExamenesSinTocarLosHorarios() {
        helper.createDatabase(TEST_DB, 16).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id, max_subjects_per_period) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at, term_of_year) " +
                    "VALUES ('p1', 'prog-1', '2026 – I', 'semester', NULL, NULL, 'in_progress', 1, 1, 1)",
            )
            execSQL("INSERT INTO schedule (id, student_program_id, academic_period_id, status, created_at, updated_at) VALUES ('h1', 'prog-1', 'p1', 'confirmed', 1, 1)")
            execSQL(
                "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                    "VALUES ('mat', 'custom', 'prog-1', NULL, 'Matemática', NULL, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 17, true, Migration16To17)

        db.query("SELECT status FROM schedule").use { it.moveToFirst(); assertEquals("confirmed", it.getString(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO task (id, student_program_id, subject_id, title, description, due_date, due_minute, priority, status, completed_at, created_at, updated_at) " +
                "VALUES ('t1', 'prog-1', 'mat', 'Informe', NULL, 20500, 1439, 'high', 'pending', NULL, 1, 1)",
        )
        db.execSQL(
            "INSERT INTO exam (id, student_program_id, subject_id, title, exam_date, start_minute, location, notes, created_at, updated_at) " +
                "VALUES ('e1', 'prog-1', 'mat', 'Parcial', 20510, 480, 'Aula 2', NULL, 1, 1)",
        )
        assertThrows(SQLiteConstraintException::class.java) {
            db.execSQL(
                "INSERT INTO task (id, student_program_id, subject_id, title, description, due_date, due_minute, priority, status, completed_at, created_at, updated_at) " +
                    "VALUES ('t2', 'nadie', NULL, 'X', NULL, NULL, NULL, 'low', 'pending', NULL, 1, 1)",
            )
        }
        assertThrows("El programa no se borra con tareas", SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM student_program WHERE id = 'prog-1'") }

        // Borrar la asignatura conserva la tarea y el examen, sin asignatura.
        db.execSQL("DELETE FROM subject WHERE id = 'mat'")
        db.query("SELECT subject_id, title FROM task").use { it.moveToFirst(); assertTrue(it.isNull(0)); assertEquals("Informe", it.getString(1)) }
        db.query("SELECT subject_id FROM exam").use { it.moveToFirst(); assertTrue(it.isNull(0)) }
        db.close()
    }

    @Test
    fun migracion17A18_anadeElRecordatorioSinAvisoParaLoExistente() {
        helper.createDatabase(TEST_DB, 17).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id, max_subjects_per_period) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO task (id, student_program_id, subject_id, title, description, due_date, due_minute, priority, status, completed_at, created_at, updated_at) " +
                    "VALUES ('t1', 'prog-1', NULL, 'Informe', NULL, 20500, 1439, 'high', 'pending', NULL, 1, 1)",
            )
            execSQL(
                "INSERT INTO exam (id, student_program_id, subject_id, title, exam_date, start_minute, location, notes, created_at, updated_at) " +
                    "VALUES ('e1', 'prog-1', NULL, 'Parcial', 20510, 480, 'Aula 2', NULL, 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 18, true, Migration17To18)

        db.query("SELECT title, due_minute, reminder_minutes FROM task").use {
            it.moveToFirst()
            assertEquals("Informe", it.getString(0))
            assertEquals(1439, it.getInt(1))
            assertTrue("Sin recordatorio", it.isNull(2))
        }
        db.query("SELECT location, reminder_minutes FROM exam").use {
            it.moveToFirst()
            assertEquals("Aula 2", it.getString(0))
            assertTrue(it.isNull(1))
        }
        db.close()
    }

    @Test
    fun migracion18A19_creaLasTablasDeImportacionSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 18).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            execSQL(
                "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                    "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id, max_subjects_per_period) " +
                    "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO task (id, student_program_id, subject_id, title, description, due_date, due_minute, priority, status, completed_at, created_at, updated_at, reminder_minutes) " +
                    "VALUES ('t1', 'prog-1', NULL, 'Informe', NULL, 20500, NULL, 'medium', 'pending', NULL, 1, 1, 1440)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 19, true, Migration18To19)

        db.query("SELECT reminder_minutes FROM task").use { it.moveToFirst(); assertEquals(1440, it.getInt(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO imported_document (id, student_program_id, display_name, mime_type, size_bytes, source_uri, retained_locally, created_at) VALUES ('d1', 'prog-1', 'pensum.pdf', 'application/pdf', 10, NULL, 0, 1)")
        db.execSQL("INSERT INTO import_job (id, imported_document_id, status, started_at, finished_at, error_code) VALUES ('j1', 'd1', 'succeeded', 1, 2, NULL)")
        db.execSQL("INSERT INTO import_review (id, import_job_id, status, draft_format_version, draft_json, created_at, updated_at, confirmed_at) VALUES ('r1', 'j1', 'in_review', 1, '{}', 1, 1, NULL)")
        assertThrows("Una revisión por ejecución", SQLiteConstraintException::class.java) {
            db.execSQL("INSERT INTO import_review (id, import_job_id, status, draft_format_version, draft_json, created_at, updated_at, confirmed_at) VALUES ('r2', 'j1', 'in_review', 1, '{}', 1, 1, NULL)")
        }
        db.execSQL("DELETE FROM imported_document WHERE id = 'd1'")
        db.query("SELECT (SELECT COUNT(*) FROM import_job) + (SELECT COUNT(*) FROM import_review)").use { it.moveToFirst(); assertEquals("En cascada", 0, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migracion19A20_conservaLosRequisitosYAdmiteCursarALaVez() {
        helper.createDatabase(TEST_DB, 19).apply {
            // Sin claves foráneas activas: solo interesa que la fila sobreviva tal cual.
            execSQL("INSERT INTO requirement_condition (id, group_id, kind, required_curriculum_subject_id) VALUES ('c1', 'g1', 'taken', 's1')")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 20, true, Migration19To20)

        db.query("SELECT kind FROM requirement_condition WHERE id = 'c1'").use { it.moveToFirst(); assertEquals("taken", it.getString(0)) }
        db.execSQL("INSERT INTO requirement_condition (id, group_id, kind, required_curriculum_subject_id) VALUES ('c2', 'g1', 'concurrent', 's2')")
        db.query("SELECT COUNT(*) FROM requirement_condition").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migracion20A21_anadeLasColumnasDeElegirSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 20).apply {
            // Sin claves foráneas activas: solo interesa que las filas sobrevivan tal cual.
            execSQL("INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) VALUES ('a1', 'catalog', NULL, 'X-1', 'Programación', NULL, NULL)")
            execSQL(
                "INSERT INTO course_attempt (id, academic_record_id, academic_period_id, attempt_number, status, notes, created_at, updated_at) " +
                    "VALUES ('t1', 'r1', NULL, 1, 'passed', 'Buena', 1, 2)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 21, true, Migration20To21)

        db.query("SELECT name, code, elective_options FROM subject WHERE id = 'a1'").use {
            it.moveToFirst()
            assertEquals("Programación", it.getString(0))
            assertEquals("X-1", it.getString(1))
            assertTrue("Las asignaturas existentes no son de elegir", it.isNull(2))
        }
        db.query("SELECT notes, status, elective_choice FROM course_attempt WHERE id = 't1'").use {
            it.moveToFirst()
            assertEquals("Buena", it.getString(0))
            assertEquals("passed", it.getString(1))
            assertTrue("Los intentos existentes no tienen opción elegida", it.isNull(2))
        }
        db.execSQL("UPDATE subject SET elective_options = 'A' || char(10) || 'B' WHERE id = 'a1'")
        db.execSQL("UPDATE course_attempt SET elective_choice = 'B' WHERE id = 't1'")
        db.query("SELECT elective_choice FROM course_attempt WHERE id = 't1'").use { it.moveToFirst(); assertEquals("B", it.getString(0)) }
        db.close()
    }

    @Test
    fun migracion21A22_anadeLaOpcionDeLosRequisitosSinTocarLoExistente() {
        helper.createDatabase(TEST_DB, 21).apply {
            execSQL("INSERT INTO requirement_group (id, target_curriculum_subject_id, display_order) VALUES ('g1', 's1', 1)")
            execSQL("INSERT INTO requirement_condition (id, group_id, kind, required_curriculum_subject_id) VALUES ('c1', 'g1', 'passed', 's2')")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 22, true, Migration21To22)

        db.query("SELECT target_curriculum_subject_id, display_order, elective_option FROM requirement_group WHERE id = 'g1'").use {
            it.moveToFirst()
            assertEquals("s1", it.getString(0))
            assertEquals(1, it.getInt(1))
            assertTrue("Los requisitos existentes valen para toda la asignatura", it.isNull(2))
        }
        db.query("SELECT kind FROM requirement_condition WHERE id = 'c1'").use { it.moveToFirst(); assertEquals("passed", it.getString(0)) }
        db.execSQL("UPDATE requirement_group SET elective_option = 'Opción A' WHERE id = 'g1'")
        db.query("SELECT elective_option FROM requirement_group").use { it.moveToFirst(); assertEquals("Opción A", it.getString(0)) }
        db.close()
    }

    @Test
    fun baseV1_abreConRoomEnLaVersionActualYConservaDatos() = runTest {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                    "VALUES ('perfil-1', 'Estudiante', 1000, 2000)",
            )
            close()
        }

        // Room valida el hash de identidad: falla si el JSON exportado no coincide con las entidades.
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
            TEST_DB,
        ).addMigrations(*DatabaseMigrations.ALL).build()

        val profile = database.studentProfileDao().getProfile()
        assertEquals("perfil-1", profile?.id)
        assertEquals("Estudiante", profile?.displayName)
        assertEquals(1000L, profile?.createdAt)
        assertEquals(2000L, profile?.updatedAt)
        database.close()
    }

    /**
     * Regresión (#58): una base creada en cualquier versión publicada llega a la actual con la cadena
     * completa de migraciones, conserva el perfil y supera la validación de esquema de Room.
     */
    @Test
    fun cadaVersionAnterior_migraHastaLaActualConservandoElPerfil() {
        for (version in 1 until AppDatabase.VERSION) {
            val name = "regresion-v$version.db"
            helper.createDatabase(name, version).apply {
                execSQL(
                    "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                        "VALUES ('perfil-$version', 'Estudiante $version', 1000, 2000)",
                )
                close()
            }
            val migrated = helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true, *DatabaseMigrations.ALL)
            migrated.query("SELECT display_name FROM student_profile WHERE id = 'perfil-$version'").use {
                assertTrue("v$version: el perfil se conserva", it.moveToFirst())
                assertEquals("Estudiante $version", it.getString(0))
            }
            migrated.close()
        }
    }

    @Test
    fun migracionesSonConsecutivasHastaLaVersionActual() {
        val migrations = DatabaseMigrations.ALL
        migrations.forEachIndexed { index, migration ->
            assertEquals("Cada migración avanza una versión", migration.startVersion + 1, migration.endVersion)
            if (index > 0) assertEquals(migrations[index - 1].endVersion, migration.startVersion)
        }
        val lastVersion = migrations.lastOrNull()?.endVersion ?: 1
        assertEquals("Las migraciones deben llegar a la versión actual", AppDatabase.VERSION, lastVersion)
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
