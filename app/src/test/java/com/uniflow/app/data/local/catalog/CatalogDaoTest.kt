package com.uniflow.app.data.local.catalog

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CatalogDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CatalogDao

    /** El DAO del catálogo no escribe; los datos de prueba se insertan con SQL directo, como hará el cargador (#21). */
    private fun sql(statement: String) = database.openHelper.writableDatabase.execSQL(statement)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).build()
        dao = database.catalogDao()
        sql("INSERT INTO country (id, iso_code, name) VALUES ('ni', 'NI', 'Nicaragua'), ('cr', 'CR', 'Costa Rica')")
        sql(
            "INSERT INTO university (id, country_id, name, short_name, website, source_status, status) VALUES " +
                "('uni', 'ni', 'Universidad Nacional de Ingeniería', 'UNI', NULL, 'verified', 'active'), " +
                "('anterior', 'ni', 'Antigua Universidad', NULL, NULL, 'unverified', 'withdrawn'), " +
                "('ucr', 'cr', 'Universidad de Costa Rica', 'UCR', NULL, 'verified', 'active')",
        )
        sql(
            "INSERT INTO faculty (id, university_id, name, status) VALUES " +
                "('fec', 'uni', 'Facultad de Electrotecnia y Computación', 'active'), " +
                "('fcys', 'uni', 'Facultad de Ciencias y Sistemas', 'active'), " +
                "('fold', 'uni', 'Facultad cerrada', 'withdrawn')",
        )
        sql(
            "INSERT INTO academic_program (id, university_id, faculty_id, name, degree_title, description, " +
                "source_status, status) VALUES " +
                "('sist', 'uni', 'fcys', 'Ingeniería de Sistemas', 'Ingeniero de Sistemas', NULL, 'verified', 'active'), " +
                "('elec', 'uni', 'fec', 'Ingeniería Electrónica', NULL, NULL, 'unverified', 'active'), " +
                "('old', 'uni', 'fec', 'Carrera cerrada', NULL, NULL, 'verified', 'withdrawn')",
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun listados_soloIncluyenEntradasActivasOrdenadasPorNombre() = runTest {
        assertEquals(listOf("Costa Rica", "Nicaragua"), dao.observeCountries().first().map { it.name })
        assertEquals(listOf("uni"), dao.observeActiveUniversities("ni").first().map { it.id })
        assertEquals(listOf("fcys", "fec"), dao.observeActiveFaculties("uni").first().map { it.id })
        // Orden alfabético sin distinguir mayúsculas: "Ingeniería de…" antes que "Ingeniería Electrónica".
        assertEquals(listOf("sist", "elec"), dao.observeActiveAcademicPrograms("uni", null).first().map { it.id })
        assertEquals(listOf("sist"), dao.observeActiveAcademicPrograms("uni", "fcys").first().map { it.id })
    }

    @Test
    fun consultaPorId_devuelveTambienLasRetiradasYConservaLosCampos() = runTest {
        assertEquals("withdrawn", dao.getUniversity("anterior")?.status)
        assertEquals("withdrawn", dao.getFaculty("fold")?.status)
        val program = dao.getAcademicProgram("sist")
        assertEquals(
            AcademicProgramEntity("sist", "uni", "fcys", "Ingeniería de Sistemas", "Ingeniero de Sistemas", null, "verified", "active"),
            program,
        )
        assertNull(dao.getAcademicProgram("no-existe"))
    }

    @Test
    fun codigoIsoDePais_esUnico() {
        assertThrows(SQLiteConstraintException::class.java) {
            sql("INSERT INTO country (id, iso_code, name) VALUES ('otro', 'NI', 'Duplicado')")
        }
    }

    @Test
    fun clavesForaneas_rechazanReferenciasInexistentesYProtegenLoReferenciado() {
        assertThrows(SQLiteConstraintException::class.java) {
            sql("INSERT INTO faculty (id, university_id, name, status) VALUES ('x', 'no-existe', 'X', 'active')")
        }
        // Una universidad con facultades y carreras no se puede borrar (RESTRICT): se retira.
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM university WHERE id = 'uni'") }
    }

    @Test
    fun programaDelEstudiante_puedeReferenciarElCatalogoYLoProtegeDelBorrado() = runTest {
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        val program = StudentProgramEntity(
            id = "prog", studentId = "perfil", customProgramName = "Sistemas", studyMode = "day", dayShift = null,
            status = "active", startDate = null, expectedEndDate = null, createdAt = 1L, updatedAt = 1L,
            universityId = "uni", facultyId = "fcys", academicProgramId = "sist",
        )
        database.studentProgramDao().insert(program)
        assertEquals(program, database.studentProgramDao().getProgram("prog"))

        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM academic_program WHERE id = 'sist'") }
        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL(
                "UPDATE student_program SET academic_program_id = 'no-existe' WHERE id = 'prog'",
            )
        }
    }

    /**
     * Las anotaciones de Room no se conservan en tiempo de ejecución, así que se revisa el código
     * fuente del DAO: no puede declarar escrituras y todas sus consultas deben ser SELECT.
     */
    @Test
    fun daoDelCatalogo_noTieneOperacionesDeEscritura() {
        val source = File("src/main/java/com/uniflow/app/data/local/catalog/CatalogDao.kt").readText()

        listOf("@Insert", "@Update", "@Delete", "@Upsert", "@RawQuery").forEach { annotation ->
            assertFalse("CatalogDao no debe declarar $annotation", source.contains(annotation))
        }
        val queries = Regex("""@Query\(\s*"([^"]*)""").findAll(source).map { it.groupValues[1].trim() }.toList()
        assertTrue("Se esperaban consultas en CatalogDao", queries.isNotEmpty())
        queries.forEach { assertTrue("Consulta no permitida en el catálogo: $it", it.startsWith("SELECT", ignoreCase = true)) }
    }
}
