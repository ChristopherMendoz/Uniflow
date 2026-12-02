package com.uniflow.app.domain.usecase.record

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.data.catalog.CatalogFixtures
import com.uniflow.app.data.catalog.CatalogInstaller
import com.uniflow.app.data.local.RoomTransactionRunner
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Asignaturas de elegir, como las optativas (#155): la opción elegida se guarda en el intento. */
@RunWith(AndroidJUnit4::class)
class ElectiveChoiceTest {

    private lateinit var env: CurriculumTestEnvironment

    /** «Matemática I» del catálogo de pruebas pasa a ser de elegir entre dos opciones. */
    private val elective = "mate1"

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val university = CatalogFixtures.UNIVERSITY.replace(
            """"name": "Matemática I", "periodId": "s1", "order": 2""",
            """"name": "Matemática I", "periodId": "s1", "order": 2, "electiveOptions": ["Opción A", "Opción B"]""",
        )
        val source = CatalogFixtures.source("test-university.json" to university)
        CatalogInstaller(source, env.database.catalogImportDao(), RoomTransactionRunner(env.database), env.clock).installBundled()
    }

    @After
    fun tearDown() = env.close()

    private suspend fun register(choice: String?, subject: String = elective) =
        env.registerAttempt("prog", subject, AttemptInput(status = AttemptStatus.IN_PROGRESS, electiveChoice = choice))

    @Test
    fun unCatalogoNuevoRellenaLasOpcionesDeAsignaturasYaInstaladas_sinPisarLasExistentes() = runTest {
        val other = CurriculumTestEnvironment()
        try {
            // Catálogo anterior: la asignatura se instala sin opciones.
            other.installTestCatalog()
            assertEquals(emptyList<String>(), other.curricula.getSubject(elective)!!.electiveOptions)

            fun install(version: String, options: String) {
                val university = CatalogFixtures.UNIVERSITY.replace(
                    """"name": "Matemática I", "periodId": "s1", "order": 2""",
                    """"name": "Matemática I", "periodId": "s1", "order": 2, "electiveOptions": $options""",
                )
                val manifest = CatalogFixtures.MANIFEST.replace("2026.11.0", version)
                val source = CatalogFixtures.source("test-university.json" to university, CatalogInstaller.MANIFEST to manifest)
                kotlinx.coroutines.runBlocking {
                    CatalogInstaller(source, other.database.catalogImportDao(), RoomTransactionRunner(other.database), other.clock).installBundled()
                }
            }
            install("2026.12.0", """["Opción A", "Opción B"]""")
            assertEquals(listOf("Opción A", "Opción B"), other.curricula.getSubject(elective)!!.electiveOptions)

            // Un catálogo posterior no cambia opciones que ya existen.
            install("2026.12.1", """["Otra", "Distinta"]""")
            assertEquals(listOf("Opción A", "Opción B"), other.curricula.getSubject(elective)!!.electiveOptions)
        } finally {
            other.close()
        }
    }

    @Test
    fun cadaOpcionTieneSuRequisito_yElContextoAvisaSiNoSeCumple() = runTest {
        val other = CurriculumTestEnvironment()
        try {
            other.createProfileAndProgram("prog")
            other.selectProgram("prog")
            // «Programación II» pasa a ser de elegir; sus dos alternativas pertenecen cada una a una opción.
            val university = CatalogFixtures.UNIVERSITY
                .replace(""""name": "Programación II", "periodId": "s3", "order": 1""", """"name": "Programación II", "periodId": "s3", "order": 1, "electiveOptions": ["Opción A", "Opción B"]""")
                .replace("""[ { "subjectId": "intro", "kind": "passed" } ]
            ] }""", """[ { "subjectId": "intro", "kind": "passed" } ]
            ], "electiveOptionOf": ["Opción A", "Opción B"] }""")
            val source = CatalogFixtures.source("test-university.json" to university)
            CatalogInstaller(source, other.database.catalogImportDao(), RoomTransactionRunner(other.database), other.clock).installBundled()
            other.adoptCatalogVersion("prog", "xx-up-sis-2015")

            val before = other.getAttemptContext("prog", "prog2", null)!!.electiveRequirementChecks
            assertEquals(setOf("Opción A", "Opción B"), before.keys)
            assertEquals(false, before.getValue("Opción A").satisfied)
            assertEquals(
                listOf("Matemática I", "Programación I"),
                before.getValue("Opción A").missing.map { it.requiredName }.sorted(),
            )
            assertEquals(listOf("Introducción a la programación"), before.getValue("Opción B").missing.map { it.requiredName })

            // Con «Introducción» aprobada se cumple la opción B, no la A (que pide «Programación I»).
            other.registerAttempt("prog", "intro", AttemptInput(status = AttemptStatus.PASSED))
            val after = other.getAttemptContext("prog", "prog2", null)!!.electiveRequirementChecks
            assertEquals(true, after.getValue("Opción B").satisfied)
            assertEquals(false, after.getValue("Opción A").satisfied)

            // Es solo un aviso: se puede registrar la opción cuyo requisito no se cumple.
            val result = other.registerAttempt("prog", "prog2", AttemptInput(status = AttemptStatus.IN_PROGRESS, electiveChoice = "Opción A"))
            assertTrue(result is AcademicRecordResult.Success)
        } finally {
            other.close()
        }
    }

    @Test
    fun sinRequisitosPropiosPorOpcion_noHayNadaQueAvisar() = runTest {
        // «Matemática I» es de elegir pero sus opciones no tienen requisitos propios.
        assertEquals(emptyMap<String, ElectiveOptionCheck>(), env.getAttemptContext("prog", elective, null)!!.electiveRequirementChecks)
    }

    @Test
    fun lasOpcionesDelCatalogoSeLeenEnLaAsignatura() = runTest {
        assertEquals(listOf("Opción A", "Opción B"), env.curricula.getSubject(elective)!!.electiveOptions)
        assertEquals(emptyList<String>(), env.curricula.getSubject("intro")!!.electiveOptions)
    }

    @Test
    fun laOpcionElegidaQuedaGuardadaEnElIntento() = runTest {
        val attempt = (register("Opción B") as AcademicRecordResult.Success).value
        assertEquals("Opción B", attempt.electiveChoice)
        assertEquals("Opción B", env.records.getHistory("prog", elective)!!.attempts.single().electiveChoice)
    }

    @Test
    fun sinIndicarLaOpcionSePermite_yDespuesSeCorrige() = runTest {
        val attempt = (register(null) as AcademicRecordResult.Success).value
        assertEquals(null, attempt.electiveChoice)
        val updated = env.updateAttempt(attempt.id, AttemptInput(status = AttemptStatus.PASSED, electiveChoice = "Opción A"))
        assertEquals("Opción A", ((updated as AcademicRecordResult.Success<CourseAttempt>).value).electiveChoice)
    }

    @Test
    fun unaOpcionQueNoEsDeLaAsignaturaSeRechaza_sinCrearRegistro() = runTest {
        assertEquals(
            AcademicRecordResult.Invalid(setOf(AttemptValidationError.ELECTIVE_CHOICE_INVALID)),
            register("Otra cosa"),
        )
        assertEquals(null, env.records.getHistory("prog", elective))
        // Una asignatura que no es de elegir tampoco admite opción.
        assertTrue(register("Opción A", subject = "intro") is AcademicRecordResult.Invalid)
    }

    @Test
    fun corregirConUnaOpcionInvalida_noCambiaElIntento() = runTest {
        val attempt = (register("Opción A") as AcademicRecordResult.Success).value
        val result = env.updateAttempt(attempt.id, AttemptInput(status = AttemptStatus.PASSED, electiveChoice = "Nada"))
        assertEquals(AcademicRecordResult.Invalid(setOf(AttemptValidationError.ELECTIVE_CHOICE_INVALID)), result)
        assertEquals("Opción A", env.records.getHistory("prog", elective)!!.attempts.single().electiveChoice)
    }
}
