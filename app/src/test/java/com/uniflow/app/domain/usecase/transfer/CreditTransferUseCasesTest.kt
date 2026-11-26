package com.uniflow.app.domain.usecase.transfer

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.eligibility.EligibilityState
import com.uniflow.app.domain.usecase.progress.ObserveProgramProgressUseCase
import com.uniflow.app.domain.usecase.progress.ProgressState
import com.uniflow.app.domain.usecase.record.AcademicRecordResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.domain.usecase.record.AttemptValidationError
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CreditTransferUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var prog1: String
    private lateinit var prog2: String
    private lateinit var subject1: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        prog1 = env.subject(version, s1, "Programación I")
        prog2 = env.subject(version, s1, "Programación II")
        env.requirement(prog2, prog1 to RequirementKind.PASSED)
        subject1 = env.curricula.getPlacedSubject(prog1)!!.subject.id
    }

    @After
    fun tearDown() = env.close()

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun input(institution: String = "Universidad de Origen") =
        CreditTransferInput(institution, " Programación básica ", LocalDate.of(2025, 3, 10), null)

    @Test
    fun convalidar_cuentaComoAprobadaSinCrearIntentos() = runTest {
        val transfer = (env.registerTransfer("prog", subject1, input()) as CreditTransferResult.Success).value
        assertEquals("Programación básica", transfer.sourceSubjectName)
        assertNull("No crea intentos", env.records.getHistory("prog", subject1))

        val eligibility = env.observeEligibility().await { it is EligibilityState.Ready && it.byCurriculumSubject[prog1]?.eligibility == Eligibility.APPROVED }
        assertEquals(Eligibility.AVAILABLE, (eligibility as EligibilityState.Ready).byCurriculumSubject.getValue(prog2).eligibility)

        val progress = ObserveProgramProgressUseCase(env.observePlan)().await { (it as? ProgressState.Ready)?.progress?.approved == 1 }
        assertEquals(2, (progress as ProgressState.Ready).progress.totalSubjects)
    }

    @Test
    fun reglas_institucionObligatoria_unaPorAsignatura_sinAprobadaNiEnCurso() = runTest {
        assertEquals(CreditTransferResult.Invalid(setOf(CreditTransferError.INSTITUTION_REQUIRED)), env.registerTransfer("prog", subject1, input(" ")))

        env.registerAttempt("prog", subject1, AttemptInput(status = AttemptStatus.IN_PROGRESS))
        assertEquals(CreditTransferResult.Invalid(setOf(CreditTransferError.ATTEMPT_IN_PROGRESS)), env.registerTransfer("prog", subject1, input()))

        val attempt = env.records.getHistory("prog", subject1)!!.attempts.single()
        env.updateAttempt(attempt.id, AttemptInput(status = AttemptStatus.FAILED))
        assertTrue("Con un intento reprobado sí se puede convalidar", env.registerTransfer("prog", subject1, input()) is CreditTransferResult.Success)
        assertEquals(CreditTransferResult.Invalid(setOf(CreditTransferError.ALREADY_TRANSFERRED)), env.registerTransfer("prog", subject1, input()))
        assertEquals("El intento reprobado se conserva", 1, env.records.getHistory("prog", subject1)!!.attempts.size)
    }

    @Test
    fun unaConvalidada_noAdmiteIntentos_yAlEliminarlaVuelve() = runTest {
        val transfer = (env.registerTransfer("prog", subject1, input()) as CreditTransferResult.Success).value
        assertEquals(
            AcademicRecordResult.Invalid(setOf(AttemptValidationError.ALREADY_APPROVED)),
            env.registerAttempt("prog", subject1, AttemptInput(status = AttemptStatus.IN_PROGRESS)),
        )

        val updated = env.updateTransfer(transfer.id, input("Otra universidad")) as CreditTransferResult.Success
        assertEquals("Otra universidad", updated.value.sourceInstitution)

        assertEquals(CreditTransferResult.Success(Unit), env.deleteTransfer(transfer.id))
        assertTrue(env.registerAttempt("prog", subject1, AttemptInput(status = AttemptStatus.IN_PROGRESS)) is AcademicRecordResult.Success)
    }
}
