package com.uniflow.app.feature.curriculum.plan

import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan

/** Fila de asignatura lista para mostrar. Los datos ausentes quedan `null` (se muestran como sin registrar). */
data class SubjectRowUi(
    val curriculumSubjectId: String,
    val name: String,
    val code: String?,
    val credits: Int?,
    /** Número de alternativas de requisitos; 0 = sin requisitos. */
    val requirementAlternatives: Int,
)

data class PlanSectionUi(
    /** Nombre del período; `null` para "sin período asignado". */
    val periodName: String?,
    val knownCredits: Int,
    val hasUnknownCredits: Boolean,
    val subjects: List<SubjectRowUi>,
)

data class CurriculumPlanUi(
    val programName: String?,
    val curriculumName: String,
    val versionLabel: String,
    val sections: List<PlanSectionUi>,
) {
    val isEmpty: Boolean get() = sections.all { it.subjects.isEmpty() }
}

/** Mapeo puro del plan de dominio al modelo de la pantalla. */
fun CurriculumPlan.toUi(): CurriculumPlanUi = CurriculumPlanUi(
    programName = program.customProgramName,
    curriculumName = curriculum.name,
    versionLabel = version.versionLabel,
    sections = sections.map { section ->
        PlanSectionUi(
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
                )
            },
        )
    },
)
