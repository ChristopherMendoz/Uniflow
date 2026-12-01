package com.uniflow.app.domain.usecase.progress

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.AttemptStatus.EXEMPTED
import com.uniflow.app.domain.model.AttemptStatus.FAILED
import com.uniflow.app.domain.model.AttemptStatus.IN_PROGRESS
import com.uniflow.app.domain.model.AttemptStatus.PASSED
import com.uniflow.app.domain.model.AttemptStatus.WITHDRAWN
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.PlanSection
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ProgressTest {

    // ---- Cálculo puro ----

    private val program = StudentProgram("prog", "p", "Sistemas", StudyMode.SATURDAY, null, ProgramStatus.ACTIVE, null, null, Instant.EPOCH, Instant.EPOCH)

    /** Plan con [count] asignaturas (s1..sN) repartidas en dos secciones, una sin período. */
    private fun plan(count: Int, statuses: Map<String, AttemptStatus> = emptyMap()): CurriculumPlan {
        val subjects = (1..count).map { i ->
            PlacedSubject(CurriculumSubject("c$i", "v", "s$i", null, i, null), Subject("s$i", CurriculumOrigin.CUSTOM, "prog", null, "Asignatura $i", null))
        }
        return CurriculumPlan(
            program = program,
            curriculum = Curriculum("c", CurriculumOrigin.CUSTOM, "prog", null, "Pensum", null, null, null, Instant.EPOCH, Instant.EPOCH),
            version = CurriculumVersion("v", "c", "1", null, null, CurriculumVersionStatus.ACTIVE, null, Instant.EPOCH, Instant.EPOCH),
            sections = listOf(PlanSection(null, subjects.take(count / 2)), PlanSection(null, subjects.drop(count / 2))),
            requirementsBySubject = emptyMap(),
            recordStatusBySubject = statuses,
        )
    }

    @Test
    fun cuentaCadaEstado_yAprobadaIncluyeExonerada() {
        val progress = ProgressCalculator.calculate(
            plan(8, mapOf("s1" to PASSED, "s2" to EXEMPTED, "s3" to IN_PROGRESS, "s4" to FAILED, "s5" to WITHDRAWN)),
        )
        assertEquals(ProgramProgress(totalSubjects = 8, approved = 2, inProgress = 1, toRetake = 2, pending = 3), progress)
        assertEquals(25, progress.percent)
        assertEquals(0.25f, progress.fraction)
        assertEquals("La suma de categorías es el total", 8, progress.approved + progress.inProgress + progress.toRetake + progress.pending)
    }

    @Test
    fun porcentaje_seRedondeaHaciaAbajo_yNoLlegaA100AntesDeTerminar() {
        // 55 de 56 = 98,2 %
        val almost = ProgressCalculator.calculate(plan(56, (1..55).associate { "s$it" to PASSED }))
        assertEquals(98, almost.percent)
        // 1 de 3 = 33,3 %
        assertEquals(33, ProgressCalculator.calculate(plan(3, mapOf("s1" to PASSED))).percent)
        assertEquals(100, ProgressCalculator.calculate(plan(2, mapOf("s1" to PASSED, "s2" to EXEMPTED))).percent)
    }

    @Test
    fun planVacio_esDatoIncompleto_sinPorcentaje() {
        val empty = ProgressCalculator.calculate(plan(0))
        assertTrue(empty.isEmpty)
        assertEquals(0, empty.percent)
        assertEquals(0f, empty.fraction)
        assertFalse(ProgressCalculator.calculate(plan(1)).isEmpty)
    }

    @Test
    fun registrosDeAsignaturasFueraDelPlan_noCuentan() {
        val progress = ProgressCalculator.calculate(plan(2, mapOf("s1" to PASSED, "de-otra-version" to PASSED)))
        assertEquals(1, progress.approved)
        assertEquals(2, progress.totalSubjects)
    }

    @Test
    fun casoDeUso_traduceLosEstadosDelPlan() = runTest {
        assertEquals(ProgressState.NoActiveProgram, ObserveProgramProgressUseCase { flowOf(CurriculumPlanState.NoActiveProgram) }().first())
        assertEquals(ProgressState.NoCurriculum, ObserveProgramProgressUseCase { flowOf(CurriculumPlanState.NoCurriculum(program)) }().first())
    }

    @Test
    fun variosProgramas_cadaUnoConSuAvance_ySinPlanNoAparece() = runTest {
        val other = program.copy(id = "otro")
        val useCase = ObserveProgramsProgressUseCase { p ->
            flowOf(if (p.id == program.id) CurriculumPlanState.Ready(plan(4, mapOf("s1" to PASSED))) else CurriculumPlanState.NoCurriculum(p))
        }
        val progress = useCase(listOf(program, other)).first()
        assertEquals(setOf("prog"), progress.keys)
        assertEquals(25, progress.getValue("prog").percent)
        assertEquals(emptyMap<String, ProgramProgress>(), ObserveProgramsProgressUseCase { flowOf(CurriculumPlanState.NoCurriculum(it)) }(emptyList()).first())
    }

    // ---- Con datos reales ----

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun repetirUnaAsignatura_noLaCuentaDosVeces_yElAvanceSeActualiza() = runTest {
        val env = CurriculumTestEnvironment()
        try {
            env.createProfileAndProgram("prog")
            env.selectProgram("prog")
            val version = env.adoptEmptyCurriculum("prog")
            val period = env.period(version, "Semestre 1")
            val subjects = listOf("Matemática", "Física", "Química", "Programación").map { name ->
                env.curricula.getPlacedSubject(env.subject(version, period, name))!!.subject.id
            }
            val useCase = ObserveProgramProgressUseCase(env.observePlan)

            env.registerAttempt("prog", subjects[0], AttemptInput(status = FAILED))
            env.registerAttempt("prog", subjects[0], AttemptInput(status = FAILED))
            env.registerAttempt("prog", subjects[0], AttemptInput(status = PASSED))
            env.registerAttempt("prog", subjects[1], AttemptInput(status = IN_PROGRESS))

            val ready = useCase().await { (it as? ProgressState.Ready)?.progress?.inProgress == 1 } as ProgressState.Ready
            assertEquals(ProgramProgress(totalSubjects = 4, approved = 1, inProgress = 1, toRetake = 0, pending = 2), ready.progress)
            assertEquals(25, ready.progress.percent)
        } finally {
            env.close()
        }
    }
}
