package com.uniflow.app.domain.usecase.record

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.AttemptStatus.EXEMPTED
import com.uniflow.app.domain.model.AttemptStatus.FAILED
import com.uniflow.app.domain.model.AttemptStatus.IN_PROGRESS
import com.uniflow.app.domain.model.AttemptStatus.PASSED
import com.uniflow.app.domain.model.AttemptStatus.WITHDRAWN
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.BlockReason
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.record.AttemptValidationError.ALREADY_APPROVED
import com.uniflow.app.domain.usecase.record.AttemptValidationError.ATTEMPT_IN_PROGRESS
import com.uniflow.app.domain.usecase.record.AttemptValidationError.NOT_LAST_ATTEMPT
import com.uniflow.app.domain.usecase.record.AttemptValidationError.PERIOD_ALREADY_USED
import com.uniflow.app.domain.usecase.record.AttemptValidationError.PERIOD_NOT_IN_PROGRAM
import com.uniflow.app.domain.usecase.record.AttemptValidationError.STATUS_ONLY_FOR_LAST
import com.uniflow.app.domain.usecase.record.AttemptValidationError.SUBJECT_NOT_IN_PROGRAM
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AcademicRecordUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment

    /** Asignatura personal de "prog" (ID de la asignatura, no de su ubicación). */
    private lateinit var subject: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
        val version = env.adoptEmptyCurriculum("prog")
        val placement = env.subject(version, env.period(version, "Semestre 1"), "Programación")
        subject = env.curricula.getPlacedSubject(placement)!!.subject.id
    }

    @After
    fun tearDown() = env.close()

    private suspend fun period(name: String, program: String = "prog"): String =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER)) as AcademicPeriodResult.Success).value.id

    private suspend fun register(status: AttemptStatus, periodId: String? = null, program: String = "prog", subjectId: String = subject) =
        env.registerAttempt(program, subjectId, AttemptInput(periodId, status))

    private suspend fun registered(status: AttemptStatus, periodId: String? = null): CourseAttempt =
        (register(status, periodId) as AcademicRecordResult.Success).value

    private suspend fun history(program: String = "prog", subjectId: String = subject): AcademicHistory? =
        env.records.getHistory(program, subjectId)

    private fun invalid(vararg errors: AttemptValidationError) = AcademicRecordResult.Invalid(errors.toSet())

    // ---- Reglas del modelo ----

    @Test
    fun estados_aprobadaYCursada() {
        assertEquals(setOf(PASSED, EXEMPTED), AttemptStatus.entries.filter { it.isApproved }.toSet())
        // Un retiro o un intento en curso no cumplen un correquisito.
        assertEquals(setOf(PASSED, EXEMPTED, FAILED), AttemptStatus.entries.filter { it.countsAsTaken }.toSet())
        assertEquals(setOf(IN_PROGRESS, PASSED, EXEMPTED), AttemptStatus.entries.filter { it.isOnlyAllowedLast }.toSet())
    }

    // ---- Registrar ----

    @Test
    fun reprobadaYLuegoAprobada_conservaAmbosIntentos() = runTest {
        val first = registered(FAILED, period("2025 – II"))
        val second = registered(PASSED, period("2026 – I"))

        val h = history()!!
        assertEquals(PASSED, h.record.currentStatus)
        assertEquals(listOf(1, 2), h.attempts.map { it.attemptNumber })
        assertEquals("El primer intento no cambia", first, h.attempts[0])
        assertEquals(second, h.attempts[1])
    }

    @Test
    fun repeticionMultiple_conRetiro_numeraEnOrden() = runTest {
        registered(WITHDRAWN)
        registered(FAILED)
        registered(FAILED)
        assertEquals(FAILED, history()!!.record.currentStatus)
        registered(EXEMPTED)

        val h = history()!!
        assertEquals(listOf(WITHDRAWN, FAILED, FAILED, EXEMPTED), h.attempts.map { it.status })
        assertEquals(listOf(1, 2, 3, 4), h.attempts.map { it.attemptNumber })
        assertEquals(EXEMPTED, h.record.currentStatus)
    }

    @Test
    fun noSeAnadeIntentoConUnoEnCurso_niTrasAprobar() = runTest {
        registered(IN_PROGRESS)
        assertEquals(invalid(ATTEMPT_IN_PROGRESS), register(FAILED))

        val inProgress = history()!!.attempts.single()
        env.updateAttempt(inProgress.id, AttemptInput(status = PASSED))
        assertEquals(invalid(ALREADY_APPROVED), register(FAILED))
        assertEquals(1, history()!!.attempts.size)
    }

    @Test
    fun periodo_debeSerDelPrograma_yNoRepetirse() = runTest {
        val own = period("2026 – I")
        val foreign = period("2026 – I", program = "prog2")

        assertEquals(invalid(PERIOD_NOT_IN_PROGRAM), register(FAILED, foreign))
        assertEquals(invalid(PERIOD_NOT_IN_PROGRAM), register(FAILED, "no-existe"))
        registered(FAILED, own)
        assertEquals(invalid(PERIOD_ALREADY_USED), register(FAILED, own))
        // Varios intentos sin período sí se admiten (historial antiguo).
        registered(WITHDRAWN)
        registered(FAILED)
    }

    @Test
    fun asignaturaPersonalDeOtroPrograma_seRechaza_yNoCreaRegistro() = runTest {
        assertEquals(invalid(SUBJECT_NOT_IN_PROGRAM), register(PASSED, program = "prog2"))
        assertNull(history(program = "prog2"))
        assertEquals(AcademicRecordResult.NotFound, register(PASSED, subjectId = "no-existe"))
        assertEquals(AcademicRecordResult.NotFound, register(PASSED, program = "no-existe"))
    }

    @Test
    fun asignaturaDelCatalogo_tieneUnRegistroIndependientePorPrograma() = runTest {
        env.database.openHelper.writableDatabase.execSQL(
            "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                "VALUES ('cat-mat', 'catalog', NULL, NULL, 'Matemática I', NULL, NULL)",
        )
        assertTrue(register(PASSED, program = "prog", subjectId = "cat-mat") is AcademicRecordResult.Success)
        assertTrue(register(FAILED, program = "prog2", subjectId = "cat-mat") is AcademicRecordResult.Success)

        assertEquals(PASSED, history("prog", "cat-mat")!!.record.currentStatus)
        assertEquals(FAILED, history("prog2", "cat-mat")!!.record.currentStatus)
        assertEquals(listOf("cat-mat"), env.records.observeRecords("prog2").first().map { it.subjectId })
    }

    // ---- Corregir ----

    @Test
    fun editar_registraElResultadoDeUnIntentoEnCurso_yRecalcula() = runTest {
        val attempt = registered(IN_PROGRESS, period("2026 – I"))
        assertEquals(IN_PROGRESS, history()!!.record.currentStatus)

        val result = env.updateAttempt(attempt.id, AttemptInput(attempt.academicPeriodId, PASSED, "  Final en julio "))
        val updated = (result as AcademicRecordResult.Success).value
        assertEquals(1, updated.attemptNumber)
        assertEquals("Final en julio", updated.notes)
        assertEquals(PASSED, history()!!.record.currentStatus)
    }

    @Test
    fun editar_unIntentoAnterior_soloComoReprobadoORetirado() = runTest {
        val first = registered(FAILED)
        registered(IN_PROGRESS)

        assertEquals(invalid(STATUS_ONLY_FOR_LAST), env.updateAttempt(first.id, AttemptInput(status = PASSED)))
        assertEquals(invalid(STATUS_ONLY_FOR_LAST), env.updateAttempt(first.id, AttemptInput(status = IN_PROGRESS)))

        assertTrue(env.updateAttempt(first.id, AttemptInput(status = WITHDRAWN)) is AcademicRecordResult.Success)
        assertEquals("Editar un intento anterior no cambia el consolidado", IN_PROGRESS, history()!!.record.currentStatus)
        assertEquals(AcademicRecordResult.NotFound, env.updateAttempt("no-existe", AttemptInput(status = FAILED)))
    }

    @Test
    fun editar_noRepiteElPeriodoDeOtroIntento() = runTest {
        val p1 = period("2025 – II")
        val p2 = period("2026 – I")
        registered(FAILED, p1)
        val second = registered(IN_PROGRESS, p2)

        assertEquals(invalid(PERIOD_ALREADY_USED), env.updateAttempt(second.id, AttemptInput(p1, IN_PROGRESS)))
        // Conservar su propio período sí es válido.
        assertTrue(env.updateAttempt(second.id, AttemptInput(p2, FAILED)) is AcademicRecordResult.Success)
    }

    // ---- Eliminar ----

    @Test
    fun eliminar_soloElUltimo_yElConsolidadoVuelveAlAnterior() = runTest {
        val first = registered(FAILED)
        val second = registered(PASSED)

        assertEquals(invalid(NOT_LAST_ATTEMPT), env.deleteLastAttempt(first.id))
        assertEquals(AcademicRecordResult.Success(Unit), env.deleteLastAttempt(second.id))
        val h = history()!!
        assertEquals(listOf(first), h.attempts)
        assertEquals(FAILED, h.record.currentStatus)

        // Tras borrar, se puede volver a registrar el siguiente intento con el mismo número.
        assertEquals(2, registered(PASSED).attemptNumber)
    }

    @Test
    fun eliminar_elUnicoIntento_dejaLaAsignaturaPendiente() = runTest {
        val only = registered(IN_PROGRESS)
        env.deleteLastAttempt(only.id)
        assertNull(history())
        assertEquals(AcademicRecordResult.NotFound, env.deleteLastAttempt(only.id))
    }

    // ---- Historial y borrados protegidos ----

    @Test
    fun historial_observaLosCambios() = runTest {
        suspend fun awaitAttempts(n: Int) = withContext(Dispatchers.Default) {
            withTimeout(5_000) { env.observeAcademicHistory("prog", subject).first { (it?.attempts?.size ?: 0) == n } }
        }
        assertNull(awaitAttempts(0))
        registered(FAILED)
        registered(IN_PROGRESS)
        val h = awaitAttempts(2)!!
        assertEquals(listOf(FAILED, IN_PROGRESS), h.attempts.map { it.status })
        assertEquals(listOf(IN_PROGRESS), env.observeAcademicRecords("prog").first().map { it.currentStatus })
    }

    @Test
    fun unPeriodoConIntentos_noSePuedeEliminar() = runTest {
        val used = period("2026 – I")
        val unused = period("2026 – II")
        registered(FAILED, used)

        assertEquals(AcademicPeriodResult.Blocked, env.deleteAcademicPeriod(used))
        assertEquals(AcademicPeriodResult.Success(Unit), env.deleteAcademicPeriod(unused))
        assertFalse(history()!!.attempts.isEmpty())
    }

    @Test
    fun unaAsignaturaConHistorial_noSePuedeEliminarDelPensum() = runTest {
        registered(FAILED)
        val placement = env.database.openHelper.readableDatabase
            .query("SELECT id FROM curriculum_subject WHERE subject_id = ?", arrayOf(subject))
            .use { it.moveToFirst(); it.getString(0) }

        val result = env.deleteSubject(placement)
        assertEquals(CurriculumResult.Blocked(BlockReason.HAS_DEPENDENT_DATA), result)
        assertEquals("El historial se conserva", 1, history()!!.attempts.size)
        assertEquals(placement, env.curricula.getPlacedSubject(placement)?.placement?.id)
    }
}
