package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.RequirementKind.CONCURRENT
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import com.uniflow.app.domain.model.Subject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RequirementValidatorTest {

    private val periods = (1..4).map { CurriculumPeriod("p$it", "v", "Semestre $it", it, PeriodType.SEMESTER) }

    /** Asignaturas A..F; el número indica su semestre. */
    private val subjects = mapOf("A" to 1, "B" to 1, "C" to 2, "D" to 3, "E" to 4, "F" to null).map { (id, period) ->
        PlacedSubject(
            CurriculumSubject(id, "v", "s$id", period?.let { "p$it" }, 1, null),
            Subject("s$id", CurriculumOrigin.CUSTOM, "prog", null, "Asignatura $id", null),
        )
    }

    private fun c(id: String, kind: RequirementKind = PASSED) = ConditionInput(id, kind)

    private fun group(id: String, target: String, vararg required: Pair<String, RequirementKind>) =
        RequirementGroup(id, target, 1, required.map { (r, k) -> RequirementCondition("$id-$r", id, k, r) })

    private fun validate(target: String, conditions: List<ConditionInput>, groups: List<RequirementGroup> = emptyList()) =
        RequirementValidator.validate(target, conditions, subjects, periods, groups)

    @Test
    fun alternativasAndOr_sonValidas() {
        // E requiere (A y B) o C: dos grupos para la misma asignatura.
        val first = validate("E", listOf(c("A"), c("B")))
        val second = validate("E", listOf(c("C", TAKEN)), groups = listOf(group("g1", "E", "A" to PASSED, "B" to PASSED)))
        assertTrue(first.isValid)
        assertTrue(second.isValid)
        assertEquals(emptyList<RequirementWarning>(), first.warnings + second.warnings)
    }

    @Test
    fun grupoVacio_autorreferenciaYDuplicados_seRechazan() {
        assertEquals(listOf(RequirementError.EmptyGroup), validate("E", emptyList()).errors)
        assertTrue(RequirementError.SelfReference in validate("E", listOf(c("E"))).errors)
        assertEquals(listOf(RequirementError.DuplicateCondition("A")), validate("E", listOf(c("A"), c("A", TAKEN))).errors)
    }

    @Test
    fun referenciasFueraDeLaVersion_seRechazan() {
        assertEquals(
            listOf(RequirementError.NotInVersion(setOf("X", "Y"))),
            validate("Y", listOf(c("A"), c("X"))).errors,
        )
    }

    @Test
    fun cicloDirecto_seExplicaConElCamino() {
        // C requiere D, y ahora D requeriría C.
        val result = validate("D", listOf(c("C")), groups = listOf(group("g1", "C", "D" to PASSED)))
        assertEquals(
            listOf(RequirementError.Cycle(listOf("D", "C", "D"), listOf("Asignatura D", "Asignatura C", "Asignatura D"))),
            result.errors,
        )
    }

    @Test
    fun cicloIndirecto_conCorrequisitos_tambienSeDetecta() {
        // B requiere A (correquisito), C requiere B; ahora A requeriría C: A → C → B → A.
        val groups = listOf(group("g1", "B", "A" to TAKEN), group("g2", "C", "B" to PASSED))
        val cycle = validate("A", listOf(c("C")), groups).errors.single() as RequirementError.Cycle
        assertEquals(listOf("A", "C", "B", "A"), cycle.path)
    }

    @Test
    fun alEditarUnGrupo_noSeComparaConsigoMismo() {
        // El validador recibe los demás grupos; sustituir el grupo propio no crea un ciclo falso.
        val others = listOf(group("g2", "D", "C" to PASSED))
        assertTrue(validate("E", listOf(c("D")), others).isValid)
    }

    @Test
    fun requeridaEnUnPeriodoIgualOPosterior_avisaPeroNoImpide() {
        val result = validate("C", listOf(c("A"), c("D"), c("B"), c("F")))
        assertTrue(result.isValid)
        // D (semestre 3) es posterior a C (semestre 2); F no tiene período y no se evalúa.
        assertEquals(listOf(RequirementWarning.RequiredNotBefore("D")), result.warnings)
        assertEquals(
            listOf(RequirementWarning.RequiredNotBefore("B")),
            validate("A", listOf(c("B"))).warnings,
        )
    }

    // ---- Cursar a la vez (#122) ----

    @Test
    fun aLaVezMutuo_esValidoYSinAvisoPorMismoPeriodo() {
        // A y B son del semestre 1: una flecha de doble punta se guarda como dos condiciones.
        val result = validate("A", listOf(c("B", CONCURRENT)), groups = listOf(group("g1", "B", "A" to CONCURRENT)))
        assertTrue(result.isValid)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun aLaVezConUnaCondicionDeAntes_formaUnCicloImposible() {
        // B se cursa a la vez con A, pero A exige haber aprobado B antes: imposible.
        val result = validate("A", listOf(c("B")), groups = listOf(group("g1", "B", "A" to CONCURRENT)))
        val cycle = result.errors.single() as RequirementError.Cycle
        assertEquals(listOf("A", "B", "A"), cycle.path)
    }

    @Test
    fun cadenaDeALaVez_conUnPrerrequisitoHaciaFuera_esValida() {
        // A ↔ B a la vez y B requiere aprobar C (de un semestre anterior en un plan real): sin ciclo.
        val result = validate("B", listOf(c("A", CONCURRENT), c("C")), groups = listOf(group("g1", "A", "B" to CONCURRENT)))
        assertTrue(result.errors.isEmpty())
    }
}
