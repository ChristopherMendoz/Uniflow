package com.uniflow.app.domain.usecase.eligibility

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.RequirementResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Motor de requisitos con datos reales de Room: plan, requisitos, equivalencias e historial. */
@RunWith(AndroidJUnit4::class)
class ObserveEligibilityUseCaseTest {

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var useCase: ObserveEligibilityUseCase

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
        env.selectProgram("prog")
        useCase = ObserveEligibilityUseCase(env.observePlan, env.records, env.requirements)
    }

    @After
    fun tearDown() = env.close()

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun subjectId(placement: String) = env.curricula.getPlacedSubject(placement)!!.subject.id

    private suspend fun eligibility(placement: String, predicate: (Eligibility) -> Boolean = { true }): Eligibility =
        (useCase().await { (it as? EligibilityState.Ready)?.byCurriculumSubject?.get(placement)?.eligibility?.let(predicate) == true } as EligibilityState.Ready)
            .byCurriculumSubject.getValue(placement).eligibility

    @Test
    fun sinProgramaOSinPlan() = runTest {
        env.preferences.setActiveProgramId(null)
        assertEquals(EligibilityState.NoActiveProgram, useCase().first())
        env.selectProgram("prog")
        assertEquals(EligibilityState.NoCurriculum, useCase().await { it != EligibilityState.NoActiveProgram })
    }

    @Test
    fun seActualizaAlRegistrarIntentos() = runTest {
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        val s2 = env.period(version, "Semestre 2")
        val prog1 = env.subject(version, s1, "Programación I")
        val math = env.subject(version, s1, "Matemática I")
        val prog2 = env.subject(version, s2, "Programación II")
        env.requirement(prog2, prog1 to RequirementKind.PASSED, math to RequirementKind.TAKEN)

        assertEquals(Eligibility.BLOCKED, eligibility(prog2))

        env.registerAttempt("prog", subjectId(prog1), AttemptInput(status = AttemptStatus.PASSED))
        env.registerAttempt("prog", subjectId(math), AttemptInput(status = AttemptStatus.IN_PROGRESS))
        assertEquals("Matemática en curso todavía no cuenta", Eligibility.BLOCKED, eligibility(prog2) { it == Eligibility.BLOCKED })

        val attempt = env.records.getHistory("prog", subjectId(math))!!.attempts.single()
        env.updateAttempt(attempt.id, AttemptInput(status = AttemptStatus.FAILED))
        assertEquals(Eligibility.AVAILABLE, eligibility(prog2) { it == Eligibility.AVAILABLE })
        assertEquals(Eligibility.APPROVED, eligibility(prog1))
    }

    @Test
    fun equivalenciaConAsignaturaDeOtraVersion() = runTest {
        // Versión vieja con "Programación (2015)", aprobada; la nueva la declara equivalente de "Programación I".
        val old = env.adoptEmptyCurriculum("prog")
        val oldProg = env.subject(old, env.period(old, "S1"), "Programación (2015)")
        env.registerAttempt("prog", subjectId(oldProg), AttemptInput(status = AttemptStatus.PASSED))

        val version = (env.createAndAdopt("prog", "Pensum nuevo", "2024") as com.uniflow.app.domain.usecase.curriculum.CurriculumResult.Success).value.curriculumVersionId
        val s1 = env.period(version, "Semestre 1")
        val prog1 = env.subject(version, s1, "Programación I")
        val prog2 = env.subject(version, s1, "Programación II")
        env.requirement(prog2, prog1 to RequirementKind.PASSED)
        assertTrue(env.addEquivalence(prog1, oldProg) is RequirementResult.Success)

        assertEquals(Eligibility.APPROVED, eligibility(prog1) { it == Eligibility.APPROVED })
        assertEquals(Eligibility.AVAILABLE, eligibility(prog2))
    }

    @Test
    fun elHistorialDeOtroProgramaNoCuenta() = runTest {
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "S1")
        val prog1 = env.subject(version, s1, "Programación I")
        val prog2 = env.subject(version, s1, "Programación II")
        env.requirement(prog2, prog1 to RequirementKind.PASSED)

        // Un programa distinto con su propia asignatura del mismo nombre, aprobada.
        val other = env.adoptEmptyCurriculum("prog2")
        val otherProg1 = env.subject(other, env.period(other, "S1"), "Programación I")
        env.registerAttempt("prog2", subjectId(otherProg1), AttemptInput(status = AttemptStatus.PASSED))

        assertEquals(Eligibility.BLOCKED, eligibility(prog2))
    }
}
