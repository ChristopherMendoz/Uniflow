package com.uniflow.app.feature.curriculum.plan

import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan

/** Fila de asignatura lista para mostrar. Los datos ausentes quedan `null` (se muestran como sin registrar). */
data class SubjectRowUi(
    val curriculumSubjectId: String,
    val name: String,
    val code: String?,
    val credits: Int?,
    /** Número de alternativas de requisitos; 0 = sin requisitos. */
    val requirementAlternatives: Int,
    /** Estado consolidado en el programa; `null` = pendiente (nunca cursada). */
    val status: AttemptStatus? = null,
    /** ID de la asignatura (no de su ubicación): el historial académico se registra con él. */
    val subjectId: String = "",
) {
    /** En el modo de selección, las ya aprobadas o exoneradas no se pueden marcar. */
    val isSelectable: Boolean get() = status?.isApproved != true
}

data class PlanSectionUi(
    /** Nombre del período; `null` para "sin período asignado". */
    val periodName: String?,
    val knownCredits: Int,
    val hasUnknownCredits: Boolean,
    val subjects: List<SubjectRowUi>,
    val periodId: String? = null,
    val periodType: PeriodType? = null,
)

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
            periodName = section.period?.name,
            knownCredits = section.knownCredits,
            hasUnknownCredits = section.hasUnknownCredits,
            subjects = section.subjects.map { placed ->
                SubjectRowUi(
                    curriculumSubjectId = placed.placement.id,
                    name = placed.subject.name,
                    code = placed.subject.code,
                    credits = placed.effectiveCredits,
                    requirementAlternatives = requirementsBySubject[placed.placement.id].orEmpty().size,
                    status = recordStatusBySubject[placed.subject.id],
                    subjectId = placed.subject.id,
                )
            },
        )
    },
)
