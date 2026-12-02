package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.curriculum.RequirementConditionEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupWithConditions
import com.uniflow.app.data.local.curriculum.SubjectEquivalenceEntity
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.SubjectEquivalence

/* Claves persistidas de las condiciones: no renombrar sin migración. */
internal val RequirementKind.dbValue: String
    get() = when (this) {
        RequirementKind.PASSED -> "passed"
        RequirementKind.TAKEN -> "taken"
        RequirementKind.CONCURRENT -> "concurrent"
    }

internal fun requirementKindFromDb(value: String): RequirementKind =
    RequirementKind.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Tipo de requisito desconocido en la base de datos: $value")

internal fun RequirementConditionEntity.toDomain() = RequirementCondition(
    id = id,
    groupId = groupId,
    kind = requirementKindFromDb(kind),
    requiredCurriculumSubjectId = requiredCurriculumSubjectId,
)

internal fun RequirementCondition.toEntity() = RequirementConditionEntity(
    id = id,
    groupId = groupId,
    kind = kind.dbValue,
    requiredCurriculumSubjectId = requiredCurriculumSubjectId,
)

/** Las condiciones no tienen orden propio; se ordenan de forma estable por la asignatura requerida. */
internal fun RequirementGroupWithConditions.toDomain() = RequirementGroup(
    id = group.id,
    targetCurriculumSubjectId = group.targetCurriculumSubjectId,
    displayOrder = group.displayOrder,
    conditions = conditions.map { it.toDomain() }.sortedWith(compareBy({ it.requiredCurriculumSubjectId }, { it.id })),
    electiveOption = group.electiveOption,
)

internal fun RequirementGroup.toEntity() = RequirementGroupEntity(
    id = id,
    targetCurriculumSubjectId = targetCurriculumSubjectId,
    displayOrder = displayOrder,
    electiveOption = electiveOption,
)

internal fun SubjectEquivalenceEntity.toDomain() = SubjectEquivalence(
    id = id,
    curriculumSubjectId = curriculumSubjectId,
    equivalentCurriculumSubjectId = equivalentCurriculumSubjectId,
    notes = notes,
)

internal fun SubjectEquivalence.toEntity() = SubjectEquivalenceEntity(
    id = id,
    curriculumSubjectId = curriculumSubjectId,
    equivalentCurriculumSubjectId = equivalentCurriculumSubjectId,
    notes = notes,
)
