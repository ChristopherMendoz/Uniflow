package com.uniflow.app.domain.academicengine

import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicRecord
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.AttemptStatus.EXEMPTED
import com.uniflow.app.domain.model.AttemptStatus.FAILED
import com.uniflow.app.domain.model.AttemptStatus.IN_PROGRESS
import com.uniflow.app.domain.model.AttemptStatus.PASSED
import com.uniflow.app.domain.model.AttemptStatus.WITHDRAWN
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.RequirementKind.CONCURRENT as V
import com.uniflow.app.domain.model.RequirementKind.PASSED as P
import com.uniflow.app.domain.model.RequirementKind.TAKEN as T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Motor puro: sin Android ni Room. Las ubicaciones son "c<X>" y sus asignaturas "s<X>". */
class EligibilityEngineTest {

    private val entries = listOf("A", "B", "C", "D", "E").map { PlanEntry("c$it", "s$it") }

    /** Historial de una asignatura con sus intentos en orden. */
    private fun history(subject: String, vararg statuses: AttemptStatus) = AcademicHistory(
        record = AcademicRecord("r$subject", "prog", "s$subject", statuses.last(), Instant.EPOCH, Instant.EPOCH),
        attempts = statuses.mapIndexed { i, status -> CourseAttempt("a$subject$i", "r$subject", null, i + 1, status, null, Instant.EPOCH, Instant.EPOCH) },
    )

    /** Grupos de [target]: cada lista es una alternativa (OR) de condiciones (AND). */
    private fun requires(target: String, vararg alternatives: List<Pair<String, RequirementKind>>): Pair<String, List<RequirementGroup>> =
        "c$target" to alternatives.mapIndexed { i, conditions ->
            RequirementGroup("g$target$i", "c$target", i + 1, conditions.mapIndexed { j, (req, kind) -> RequirementCondition("k$target$i$j", "g$target$i", kind, "c$req") })
        }

    private fun evaluate(
        groups: Map<String, List<RequirementGroup>> = emptyMap(),
        histories: List<AcademicHistory> = emptyList(),
        equivalents: Map<String, List<String>> = emptyMap(),
    ) = EligibilityEngine.evaluate(entries, groups, equivalents, histories.associateBy { it.record.subjectId })

    @Test
    fun sinRequisitosNiHistorial_todasDisponibles() {
        val result = evaluate()
        assertTrue(result.values.all { it.eligibility == Eligibility.AVAILABLE && it.alternatives.isEmpty() && it.missing.isEmpty() })
        assertNull(result.getValue("cA").explainingAlternative)
    }

    @Test
    fun estadosPropios_aprobadaExoneradaEnCurso() {
        val result = evaluate(
            groups = mapOf(requires("A", listOf("E" to P)), requires("B", listOf("E" to P)), requires("C", listOf("E" to P))),
            histories = listOf(history("A", PASSED), history("B", FAILED, EXEMPTED), history("C", FAILED, IN_PROGRESS)),
        )
        // El estado propio manda aunque sus requisitos no se cumplan (p. ej. se aprobó antes de cargar el plan).
        assertEquals(Eligibility.APPROVED, result.getValue("cA").eligibility)
        assertEquals(Eligibility.APPROVED, result.getValue("cB").eligibility)
        assertEquals(Eligibility.IN_PROGRESS, result.getValue("cC").eligibility)
    }

    @Test
    fun prerrequisito_exigeAprobada_yLaReprobadaQuedaDisponibleParaRepetir() {
        val groups = mapOf(requires("B", listOf("A" to P)))
        val blocked = evaluate(groups, listOf(history("A", FAILED)))
        assertEquals(Eligibility.BLOCKED, blocked.getValue("cB").eligibility)
        val missing = blocked.getValue("cB").missing.single()
        assertEquals("cA", missing.requiredCurriculumSubjectId)
        assertEquals(FAILED, missing.requiredStatus)
        assertEquals(Eligibility.AVAILABLE, blocked.getValue("cA").eligibility)

        assertEquals(Eligibility.AVAILABLE, evaluate(groups, listOf(history("A", FAILED, PASSED))).getValue("cB").eligibility)
        assertEquals(Eligibility.AVAILABLE, evaluate(groups, listOf(history("A", EXEMPTED))).getValue("cB").eligibility)
    }

    @Test
    fun correquisito_secumpleConUnIntentoTerminado_inclusoReprobado() {
        val groups = mapOf(requires("B", listOf("A" to T)))
        assertEquals(Eligibility.AVAILABLE, evaluate(groups, listOf(history("A", FAILED))).getValue("cB").eligibility)
        assertEquals(Eligibility.AVAILABLE, evaluate(groups, listOf(history("A", PASSED))).getValue("cB").eligibility)
        assertEquals(Eligibility.BLOCKED, evaluate(groups).getValue("cB").eligibility)
    }

    @Test
    fun correquisito_noLoCumplenUnRetiroNiUnIntentoEnCurso() {
        val groups = mapOf(requires("B", listOf("A" to T)))
        assertEquals(Eligibility.BLOCKED, evaluate(groups, listOf(history("A", WITHDRAWN))).getValue("cB").eligibility)

        val inProgress = evaluate(groups, listOf(history("A", IN_PROGRESS))).getValue("cB")
        assertEquals("Cursarla en el mismo período no basta", Eligibility.BLOCKED, inProgress.eligibility)
        assertTrue(inProgress.missing.single().requiredInProgress)
    }

    @Test
    fun correquisito_repetirDespuesNoInvalidaElIntentoAnterior() {
        // Programación reprobada y ahora repetida (en curso): Analítica puede cursarse junto con ella.
        val result = evaluate(mapOf(requires("B", listOf("A" to T))), listOf(history("A", FAILED, IN_PROGRESS)))
        assertEquals(Eligibility.AVAILABLE, result.getValue("cB").eligibility)
        assertEquals(Eligibility.IN_PROGRESS, result.getValue("cA").eligibility)
    }

    @Test
    fun alternativasOr_yCondicionesAnd() {
        // B exige (A aprobada Y C cursada) O D aprobada.
        val groups = mapOf(requires("B", listOf("A" to P, "C" to T), listOf("D" to P)))

        val onlyA = evaluate(groups, listOf(history("A", PASSED))).getValue("cB")
        assertEquals(Eligibility.BLOCKED, onlyA.eligibility)
        assertEquals("La más cercana es la que solo le falta C", listOf("cC"), onlyA.missing.map { it.requiredCurriculumSubjectId })
        assertEquals(2, onlyA.alternatives.size)
        assertFalse(onlyA.alternatives.any { it.satisfied })

        val firstAlternative = evaluate(groups, listOf(history("A", PASSED), history("C", FAILED))).getValue("cB")
        assertEquals(Eligibility.AVAILABLE, firstAlternative.eligibility)
        assertEquals(firstAlternative.alternatives[0], firstAlternative.explainingAlternative)

        val secondAlternative = evaluate(groups, listOf(history("D", PASSED))).getValue("cB")
        assertEquals(Eligibility.AVAILABLE, secondAlternative.eligibility)
        assertEquals(secondAlternative.alternatives[1], secondAlternative.explainingAlternative)
        assertTrue(secondAlternative.missing.isEmpty())
    }

    @Test
    fun mezclaDeTiposEnUnaAlternativa() {
        // Haber aprobado A y haber cursado C.
        val groups = mapOf(requires("B", listOf("A" to P, "C" to T)))
        val result = evaluate(groups, listOf(history("A", FAILED), history("C", FAILED))).getValue("cB")
        assertEquals(Eligibility.BLOCKED, result.eligibility)
        assertEquals(listOf(RequirementKind.PASSED), result.missing.map { it.kind })
    }

    @Test
    fun equivalencias_cuentanParaLaRequerida_yParaLaPropia() {
        // A tiene como equivalente la asignatura "sX" (p. ej. de otra versión), aprobada.
        val groups = mapOf(requires("B", listOf("A" to P)))
        val equivalents = mapOf("cA" to listOf("sX"))
        val result = evaluate(groups, listOf(history("X", PASSED)), equivalents)

        assertEquals(Eligibility.APPROVED, result.getValue("cA").eligibility)
        assertTrue(result.getValue("cA").standing.approvedViaEquivalence)
        val condition = result.getValue("cB").alternatives.single().conditions.single()
        assertTrue(condition.satisfied)
        assertTrue(condition.viaEquivalence)
        assertNull("La requerida en sí nunca se cursó", condition.requiredStatus)
    }

    @Test
    fun equivalencia_soloCursada_cumpleCorrequisitoPeroNoPrerrequisito() {
        val equivalents = mapOf("cA" to listOf("sX"))
        val histories = listOf(history("X", FAILED))
        assertEquals(Eligibility.AVAILABLE, evaluate(mapOf(requires("B", listOf("A" to T))), histories, equivalents).getValue("cB").eligibility)
        assertEquals(Eligibility.BLOCKED, evaluate(mapOf(requires("B", listOf("A" to P))), histories, equivalents).getValue("cB").eligibility)
    }

    @Test
    fun correquisitoCumplidoPorIntentoPropio_noSeAtribuyeAEquivalencia() {
        val result = evaluate(
            mapOf(requires("B", listOf("A" to T))),
            listOf(history("A", FAILED), history("X", PASSED)),
            mapOf("cA" to listOf("sX")),
        ).getValue("cB").alternatives.single().conditions.single()
        assertTrue(result.satisfied)
        assertFalse(result.viaEquivalence)
    }

    @Test
    fun requeridaFueraDelPlan_seEvaluaComoNuncaCursada() {
        val groups = mapOf("cB" to listOf(RequirementGroup("g", "cB", 1, listOf(RequirementCondition("k", "g", P, "c-desconocida")))))
        val result = evaluate(groups).getValue("cB")
        assertEquals(Eligibility.BLOCKED, result.eligibility)
        assertNull(result.missing.single().requiredStatus)
    }

    // ---- Cursar a la vez (#122) ----

    /** A y B se exigen a la vez (como la flecha de doble punta de una malla). */
    private val pair = mapOf(requires("A", listOf("B" to V)), requires("B", listOf("A" to V)))

    @Test
    fun aLaVez_sinCursar_ambasDisponiblesJuntas() {
        val result = evaluate(pair)
        assertEquals(Eligibility.AVAILABLE, result.getValue("cA").eligibility)
        assertEquals(listOf("cB"), result.getValue("cA").togetherWith)
        assertEquals(listOf("cA"), result.getValue("cB").togetherWith)
        assertTrue(result.getValue("cA").missing.isEmpty())
    }

    @Test
    fun aLaVez_siLaParejaEstaBloqueada_tambienLaOtra() {
        // B además exige aprobar C: sin C, B no puede cursarse, así que A tampoco (no se puede llevar sola).
        val groups = mapOf(requires("A", listOf("B" to V)), requires("B", listOf("A" to V, "C" to P)))
        val result = evaluate(groups)
        assertEquals(Eligibility.BLOCKED, result.getValue("cB").eligibility)
        assertEquals(Eligibility.BLOCKED, result.getValue("cA").eligibility)
        assertEquals(V, result.getValue("cA").missing.single().kind)

        val withC = evaluate(groups, listOf(history("C", PASSED)))
        assertEquals(Eligibility.AVAILABLE, withC.getValue("cA").eligibility)
        assertEquals(Eligibility.AVAILABLE, withC.getValue("cB").eligibility)
    }

    @Test
    fun aLaVez_cursadaAntesAunqueReprobada_seCumpleSinPareja() {
        // Se reprobó A y se aprobó B: al repetir A no hace falta llevar B otra vez (decisión del usuario).
        val result = evaluate(pair, listOf(history("A", FAILED), history("B", PASSED)))
        assertEquals(Eligibility.AVAILABLE, result.getValue("cA").eligibility)
        assertTrue(result.getValue("cA").togetherWith.isEmpty())
        assertTrue(result.getValue("cA").alternatives.single().conditions.single().satisfied)
    }

    @Test
    fun aLaVez_conLasDelPeriodo_soloCuentaSiLaParejaEstaEnEl() {
        val separated = EligibilityEngine.evaluate(entries, pair, emptyMap(), emptyMap(), together = setOf("sA"))
        assertEquals(Eligibility.BLOCKED, separated.getValue("cA").eligibility)
        val together = EligibilityEngine.evaluate(entries, pair, emptyMap(), emptyMap(), together = setOf("sA", "sB"))
        assertEquals(Eligibility.AVAILABLE, together.getValue("cA").eligibility)
        assertTrue(together.getValue("cA").togetherWith.isEmpty())
    }

    @Test
    fun aLaVez_otraOpcionSinPareja_seExplicaPrimero() {
        val groups = mapOf(requires("A", listOf("B" to V), listOf("C" to P)), requires("B", listOf("A" to V)))
        val result = evaluate(groups, listOf(history("C", PASSED)))
        assertEquals(Eligibility.AVAILABLE, result.getValue("cA").eligibility)
        assertTrue("La opción por C no obliga a llevar B", result.getValue("cA").togetherWith.isEmpty())
    }

    @Test
    fun aLaVez_enCursoLaPareja_noCuentaComoCursada() {
        val result = evaluate(pair, listOf(history("B", IN_PROGRESS)))
        assertEquals(Eligibility.BLOCKED, result.getValue("cA").eligibility)
    }
}
