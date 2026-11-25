package com.uniflow.app.domain.usecase.curriculum

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CurriculumPlanUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() {
        env = CurriculumTestEnvironment()
    }

    @After
    fun tearDown() = env.close()

    private suspend fun plan() = (env.observePlan().first() as CurriculumPlanState.Ready).plan

    @Test
    fun sinProgramaActual_oSinPensum() = runTest {
        assertEquals(CurriculumPlanState.NoActiveProgram, env.observePlan().first())

        env.createProfileAndProgram()
        env.selectProgram("prog")
        assertEquals("prog", (env.observePlan().first() as CurriculumPlanState.NoCurriculum).program.id)
    }

    @Test
    fun planAgrupadoPorPeriodoConLasSinPeriodoAlFinalYSusRequisitos() = runTest {
        env.createProfileAndProgram()
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum()
        val s1 = env.period(version, "Semestre 1")
        val s2 = env.period(version, "Semestre 2")
        env.period(version, "Semestre 3")
        val intro = env.subject(version, s1, "Introducción a la programación", "INF-100", 3)
        val math = env.subject(version, s1, "Matemática I", credits = null)
        val prog1 = env.subject(version, s2, "Programación I", credits = 4)
        env.subject(version, null, "Electiva libre")
        env.requirement(prog1, intro to PASSED, math to TAKEN)
        env.requirement(prog1, math to PASSED)

        val plan = plan()
        assertEquals(listOf("Semestre 1", "Semestre 2", "Semestre 3", null), plan.sections.map { it.period?.name })
        assertEquals(listOf("Introducción a la programación", "Matemática I"), plan.sections[0].subjects.map { it.subject.name })
        assertTrue("El semestre 3 aparece aunque no tenga asignaturas", plan.sections[2].subjects.isEmpty())
        assertEquals(listOf("Electiva libre"), plan.sections[3].subjects.map { it.subject.name })
        assertEquals(3, plan.sections[0].knownCredits)
        assertTrue(plan.sections[0].hasUnknownCredits)
        assertEquals(2, plan.requirementsBySubject[prog1]?.size)
        assertEquals(4, plan.subjectCount)
    }

    @Test
    fun soloMuestraElPlanDelProgramaActual() = runTest {
        env.createProfileAndProgram("prog", "Sistemas")
        env.createProfileAndProgram("prog2", "Derecho")
        val v1 = env.adoptEmptyCurriculum("prog")
        val v2 = env.adoptEmptyCurriculum("prog2")
        env.subject(v1, null, "Programación I")
        env.subject(v2, null, "Derecho Romano")

        env.selectProgram("prog")
        assertEquals(listOf("Programación I"), plan().sections.flatMap { s -> s.subjects.map { it.subject.name } })
        env.selectProgram("prog2")
        assertEquals("prog2", plan().program.id)
        assertEquals(listOf("Derecho Romano"), plan().sections.flatMap { s -> s.subjects.map { it.subject.name } })
    }

    @Test
    fun conLaVistaAbierta_cambiarDePrograma_cambiaElPlanSinMezclarDatos() = runTest {
        env.createProfileAndProgram("prog", "Sistemas")
        env.createProfileAndProgram("prog2", "Derecho")
        env.subject(env.adoptEmptyCurriculum("prog"), null, "Programación I")
        env.subject(env.adoptEmptyCurriculum("prog2"), null, "Derecho Romano")
        env.selectProgram("prog")

        // Una sola suscripción, como la de la pantalla; Room emite desde sus hilos, así que se usa tiempo real.
        withContext(Dispatchers.Default) {
            val seen = Channel<List<String>>(Channel.UNLIMITED)
            val job = launch {
                env.observePlan().collect { state ->
                    (state as? CurriculumPlanState.Ready)?.plan?.let { plan ->
                        seen.send(listOf(plan.program.id) + plan.sections.flatMap { s -> s.subjects.map { it.subject.name } })
                    }
                }
            }
            withTimeout(5_000) { assertEquals(listOf("prog", "Programación I"), seen.receive()) }
            env.selectProgram("prog2")
            withTimeout(5_000) {
                var latest = seen.receive()
                while (latest.first() != "prog2") latest = seen.receive()
                assertEquals(listOf("prog2", "Derecho Romano"), latest)
            }
            job.cancel()
        }
    }

    @Test
    fun detalle_resuelveRequisitosYSoloSiPerteneceAlPlanActual() = runTest {
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", "Derecho")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum()
        val s1 = env.period(version, "Semestre 1")
        val intro = env.subject(version, s1, "Introducción a la programación")
        val math = env.subject(version, s1, "Matemática I")
        val prog1 = env.subject(version, null, "Programación I", code = null)
        env.requirement(prog1, intro to PASSED, math to TAKEN)
        env.requirement(prog1, math to PASSED)

        val detail = env.subjectDetail(prog1)!!
        assertNull(detail.period)
        assertNull(detail.subject.subject.code)
        assertEquals(
            listOf(
                listOf(ResolvedCondition(PASSED, intro, "Introducción a la programación"), ResolvedCondition(TAKEN, math, "Matemática I")),
                listOf(ResolvedCondition(PASSED, math, "Matemática I")),
            ),
            detail.requirementAlternatives,
        )
        assertEquals("Semestre 1", env.subjectDetail(intro)?.period?.name)

        // Una asignatura de otro programa no se muestra con el programa actual.
        val other = env.subject(env.adoptEmptyCurriculum("prog2"), null, "Derecho Romano")
        assertNull(env.subjectDetail(other))
        assertNull(env.subjectDetail("no-existe"))
    }
}
