package com.uniflow.app.domain.usecase.curriculum

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var version: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram()
        env.selectProgram("prog")
        version = env.adoptEmptyCurriculum()
    }

    @After
    fun tearDown() = env.close()

    private suspend fun periodNames() = env.curricula.observePeriods(version).first().map { it.name to it.sequence }
    private suspend fun subjectsIn(period: String?) =
        env.curricula.observePlacedSubjects(version).first().filter { it.placement.curriculumPeriodId == period }.map { it.subject.name }

    @Test
    fun unaCarreraCompletaSinCatalogo_seConstruyeYSeVeEnElPlan() = runTest {
        val s1 = env.period(version, "Semestre 1")
        val s2 = env.period(version, "Semestre 2")
        val intro = env.subject(version, s1, "Introducción a la programación", "INF-100", 4)
        env.subject(version, s1, "Matemática I", credits = 5)
        val p1 = env.subject(version, s2, "Programación I", "INF-101", 4)
        env.requirement(p1, intro to PASSED)

        val plan = (env.observePlan().first() as CurriculumPlanState.Ready).plan
        assertEquals(listOf("Semestre 1", "Semestre 2"), plan.sections.map { it.period?.name })
        assertEquals(9, plan.sections[0].knownCredits)
        assertEquals(1, plan.requirementsBySubject[p1]?.size)
    }

    @Test
    fun reordenarPeriodos_cambiaLaSecuenciaSinChocarConLaUnicidad() = runTest {
        val a = env.period(version, "A")
        val b = env.period(version, "B")
        val c = env.period(version, "C")

        assertEquals(CurriculumResult.Success(Unit), env.reorderPeriods(version, listOf(c, a, b)))
        assertEquals(listOf("C" to 1, "A" to 2, "B" to 3), periodNames())

        assertEquals(CurriculumResult.Invalid(setOf(CurriculumValidationError.ORDER_MISMATCH)), env.reorderPeriods(version, listOf(a, b)))
        assertEquals(CurriculumResult.Invalid(setOf(CurriculumValidationError.ORDER_MISMATCH)), env.reorderPeriods(version, listOf(a, b, "x")))
    }

    @Test
    fun eliminarPeriodo_vacioCompactaSecuencias_conAsignaturasSeBloquea() = runTest {
        val a = env.period(version, "A")
        val b = env.period(version, "B")
        env.period(version, "C")
        env.subject(version, b, "Física")

        assertEquals(CurriculumResult.Blocked(BlockReason.PERIOD_HAS_SUBJECTS, listOf("Física")), env.deletePeriod(b))
        assertEquals(CurriculumResult.Success(Unit), env.deletePeriod(a))
        assertEquals(listOf("B" to 1, "C" to 2), periodNames())
    }

    @Test
    fun reordenarAsignaturas_dentroDeSuPeriodo() = runTest {
        val s1 = env.period(version, "S1")
        val x = env.subject(version, s1, "X")
        val y = env.subject(version, s1, "Y")
        val z = env.subject(version, s1, "Z")
        env.subject(version, null, "Libre")

        assertEquals(CurriculumResult.Success(Unit), env.reorderSubjects(version, s1, listOf(z, x, y)))
        assertEquals(listOf("Z", "X", "Y"), subjectsIn(s1))
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.ORDER_MISMATCH)),
            env.reorderSubjects(version, null, listOf(x)),
        )
    }

    @Test
    fun eliminarAsignatura_requisitoDeOtras_seBloqueaIndicandoCuales() = runTest {
        val s1 = env.period(version, "S1")
        val intro = env.subject(version, s1, "Introducción")
        val p1 = env.subject(version, s1, "Programación I")
        val p2 = env.subject(version, s1, "Programación II")
        env.requirement(p1, intro to PASSED)
        env.requirement(p2, intro to TAKEN)

        assertEquals(
            CurriculumResult.Blocked(BlockReason.SUBJECT_IS_REQUIRED, listOf("Programación I", "Programación II")),
            env.deleteSubject(intro),
        )
        assertNotNull(env.curricula.getPlacedSubject(intro))
    }

    @Test
    fun eliminarAsignatura_borraSusRequisitosYSuAsignaturaPersonal() = runTest {
        val s1 = env.period(version, "S1")
        val intro = env.subject(version, s1, "Introducción")
        val p1 = env.subject(version, s1, "Programación I")
        env.requirement(p1, intro to PASSED)
        val subjectId = env.curricula.getPlacedSubject(p1)!!.subject.id

        assertEquals(CurriculumResult.Success(Unit), env.deleteSubject(p1))
        assertNull(env.curricula.getPlacedSubject(p1))
        assertTrue("Sus requisitos se borran con ella", env.requirements.observeGroups(version).first().isEmpty())
        env.database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM subject WHERE id = '$subjectId'").use {
            it.moveToFirst()
            assertEquals("La asignatura personal sin ubicaciones también se borra", 0, it.getInt(0))
        }
        // Ya no es requisito de nadie: Introducción se puede borrar.
        assertEquals(CurriculumResult.Success(Unit), env.deleteSubject(intro))
    }

    @Test
    fun losCambiosPersistenAlReabrirLosRepositorios() = runTest {
        val s1 = env.period(version, "Semestre 1")
        env.subject(version, s1, "Cálculo", credits = 5)
        env.updatePeriod(s1, "Primer semestre", com.uniflow.app.domain.model.PeriodType.SEMESTER)

        // Un repositorio nuevo sobre la misma base equivale a reiniciar la app (la base es la fuente de verdad).
        val reopened = com.uniflow.app.data.repository.LocalCurriculumRepository(env.database.curriculumDao(), kotlinx.coroutines.Dispatchers.Unconfined)
        assertEquals(listOf("Primer semestre"), reopened.observePeriods(version).first().map { it.name })
        assertEquals(listOf("Cálculo"), reopened.observePlacedSubjects(version).first().map { it.subject.name })
    }

    @Test
    fun guardarEdicion_siElCambioDePeriodoNoEsValido_noGuardaNada() = runTest {
        val s1 = env.period(version, "S1")
        val s2 = env.period(version, "S2")
        env.subject(version, s2, "Física")
        val target = env.subject(version, s1, "Química", credits = 3)

        // Renombrar a "Física" y moverla a S2, donde ya hay una "Física": se revierte también el nombre.
        val result = env.saveSubjectEdit(target, SubjectInput("Física", credits = 4), s2)

        assertEquals(CurriculumResult.Invalid(setOf(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD)), result)
        val stored = env.curricula.getPlacedSubject(target)!!
        assertEquals("Química", stored.subject.name)
        assertEquals(3, stored.effectiveCredits)
        assertEquals(s1, stored.placement.curriculumPeriodId)
    }

    @Test
    fun guardarEdicion_conCambioDePeriodo_actualizaYMueve() = runTest {
        val s1 = env.period(version, "S1")
        val s2 = env.period(version, "S2")
        val target = env.subject(version, s1, "Química")

        assertEquals(CurriculumResult.Success(Unit), env.saveSubjectEdit(target, SubjectInput("Química General", "QUI-1", 4), s2))
        val stored = env.curricula.getPlacedSubject(target)!!
        assertEquals("Química General", stored.subject.name)
        assertEquals(s2, stored.placement.curriculumPeriodId)
    }

    @Test
    fun pensumDelCatalogo_noAdmiteEdicion() = runTest {
        val dao = env.database.curriculumDao()
        dao.insertCurriculumWithVersion(
            CurriculumEntity("cat", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("cat-v", "cat", "2020", null, null, "active", null, 1L, 1L),
        )
        dao.appendPeriod(CurriculumPeriodEntity("cp", "cat-v", "S1", 0, "semester"))

        assertEquals(CurriculumResult.NotEditable, env.reorderPeriods("cat-v", listOf("cp")))
        assertEquals(CurriculumResult.NotEditable, env.deletePeriod("cp"))
        assertNotNull(dao.getPeriod("cp"))
    }
}
