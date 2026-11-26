package com.uniflow.app.feature.curriculum.plan

import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan

/** Fila de asignatura lista para mostrar. Los datos ausentes quedan `null` (se muestran como sin registrar). */
data class SubjectRowUi(
    val curriculumSubjectId: String,
    val name: String,
    val code: String?,
    /** Número de alternativas de requisitos; 0 = sin requisitos. */
    val requirementAlternatives: Int,
    /** Estado consolidado en el programa; `null` = pendiente (nunca cursada). */
    val status: AttemptStatus? = null,
    /** ID de la asignatura (no de su ubicación): el historial académico se registra con él. */
    val subjectId: String = "",
    /** Convalidada (#27): cuenta como aprobada sin intento. */
    val transferred: Boolean = false,
) {
    val isApproved: Boolean get() = transferred || status?.isApproved == true

    /** En el modo de selección, las ya aprobadas, exoneradas o convalidadas no se pueden marcar. */
    val isSelectable: Boolean get() = !isApproved
}

data class PlanSectionUi(
    /** Nombre del período; `null` para "sin período asignado". */
    val periodName: String?,
    val subjects: List<SubjectRowUi>,
    val periodId: String? = null,
    val periodType: PeriodType? = null,
    /** Parte del año en que se ofrece este período del plan (#92); `null` si la regla no aplica. */
    val curricularTerm: Int? = null,
) {
    /** Asignaturas aprobadas o exoneradas de la sección. */
    val approvedCount: Int get() = subjects.count { it.isApproved }
}

data class CurriculumPlanUi(
    val programName: String?,
    val curriculumName: String,
    val versionLabel: String,
    val sections: List<PlanSectionUi>,
    val versionId: String = "",
    /** Solo los pensums personales se editan; los del catálogo se modifican mediante una copia. */
    val isEditable: Boolean = false,
    val programId: String = "",
) {
    val isEmpty: Boolean get() = sections.all { it.subjects.isEmpty() }
}

/** Mapeo puro del plan de dominio al modelo de la pantalla. */
fun CurriculumPlan.toUi(): CurriculumPlanUi = CurriculumPlanUi(
    programName = program.customProgramName,
    curriculumName = curriculum.name,
    versionLabel = version.versionLabel,
    versionId = version.id,
    isEditable = curriculum.origin == CurriculumOrigin.CUSTOM,
    programId = program.id,
    sections = sections.map { section ->
        PlanSectionUi(
            periodId = section.period?.id,
            periodType = section.period?.periodType,
            curricularTerm = section.period?.let(OfferingRule::curricularTerm),
            periodName = section.period?.name,
            subjects = section.subjects.map { placed ->
                SubjectRowUi(
                    curriculumSubjectId = placed.placement.id,
                    name = placed.subject.name,
                    code = placed.subject.code,
                    requirementAlternatives = requirementsBySubject[placed.placement.id].orEmpty().size,
                    status = recordStatusBySubject[placed.subject.id],
                    subjectId = placed.subject.id,
                    transferred = placed.subject.id in transferredSubjects,
                )
            },
        )
    },
)
