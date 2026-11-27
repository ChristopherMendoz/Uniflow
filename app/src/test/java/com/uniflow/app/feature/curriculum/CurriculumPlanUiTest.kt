package com.uniflow.app.feature.curriculum

import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan
import com.uniflow.app.domain.usecase.curriculum.PlanSection
import com.uniflow.app.feature.curriculum.plan.PlanSectionUi
import com.uniflow.app.feature.curriculum.plan.SubjectRowUi
import com.uniflow.app.feature.curriculum.plan.toUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CurriculumPlanUiTest {

    private val program = StudentProgram("prog", "perfil", "Sistemas", StudyMode.DAY, null, ProgramStatus.ACTIVE, null, null, Instant.EPOCH, Instant.EPOCH)
    private val curriculum = Curriculum("c", CurriculumOrigin.CUSTOM, "prog", null, "Pensum", null, null, null, Instant.EPOCH, Instant.EPOCH)
    private val version = CurriculumVersion("v", "c", "2024", null, null, CurriculumVersionStatus.ACTIVE, null, Instant.EPOCH, Instant.EPOCH)
    private val period = CurriculumPeriod("p1", "v", "Semestre 1", 1, PeriodType.SEMESTER)

    private fun placed(id: String, name: String, code: String?) = PlacedSubject(
        CurriculumSubject(id, "v", "s$id", "p1", 1, null),
        Subject("s$id", CurriculumOrigin.CUSTOM, "prog", code, name, null),
    )

    @Test
    fun mapeo_conservaLosDatosAusentesComoNulosYCuentaLasAprobadas() {
        val plan = CurriculumPlan(
            program, curriculum, version,
            sections = listOf(
                PlanSection(period, listOf(placed("a", "Cálculo", "MAT-1"), placed("b", "Seminario", null), placed("c", "Física", null))),
                PlanSection(null, emptyList()),
            ),
            requirementsBySubject = mapOf("a" to listOf(RequirementGroup("g1", "a", 1, emptyList()), RequirementGroup("g2", "a", 2, emptyList()))),
            recordStatusBySubject = mapOf("sa" to AttemptStatus.PASSED, "sb" to AttemptStatus.FAILED),
        )

        val ui = plan.toUi()

        assertEquals("Sistemas", ui.programName)
        assertEquals("2024", ui.versionLabel)
        assertEquals("v", ui.versionId)
        assertEquals(program.id, ui.programId)
        assertTrue("Un pensum personal es editable", ui.isEditable)
        assertFalse(plan.copy(curriculum = curriculum.copy(origin = CurriculumOrigin.CATALOG)).toUi().isEditable)
        assertEquals(
            PlanSectionUi(
                periodName = "Semestre 1",
                subjects = listOf(
                    SubjectRowUi("a", "Cálculo", "MAT-1", 2, AttemptStatus.PASSED, subjectId = "sa"),
                    SubjectRowUi("b", "Seminario", null, 0, AttemptStatus.FAILED, subjectId = "sb"),
                    SubjectRowUi("c", "Física", null, 0, subjectId = "sc"),
                ),
                periodId = "p1",
                periodType = PeriodType.SEMESTER,
                curricularTerm = 1,
            ),
            ui.sections[0],
        )
        assertEquals(1, ui.sections[0].approvedCount)
        assertEquals(null, ui.sections[1].periodName)
        assertFalse(ui.isEmpty)
    }

    @Test
    fun planSinAsignaturas_estaVacio() {
        assertTrue(CurriculumPlan(program, curriculum, version, listOf(PlanSection(period, emptyList())), emptyMap()).toUi().isEmpty)
    }
}
