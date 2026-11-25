package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.curriculum.RequirementConditionEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupWithConditions
import com.uniflow.app.domain.model.RequirementKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RequirementMapperTest {

    @Test
    fun clavesPersistidas_sonEstables() {
        assertEquals(mapOf(RequirementKind.PASSED to "passed", RequirementKind.TAKEN to "taken"), RequirementKind.entries.associateWith { it.dbValue })
        assertThrows(IllegalStateException::class.java) { requirementKindFromDb("corequisite") }
    }

    @Test
    fun grupo_conCondicionesEnOrdenEstable() {
        val row = RequirementGroupWithConditions(
            RequirementGroupEntity("g", "t", 2),
            listOf(RequirementConditionEntity("c2", "g", "taken", "z"), RequirementConditionEntity("c1", "g", "passed", "a")),
        )
        val group = row.toDomain()
        assertEquals(listOf("a", "z"), group.conditions.map { it.requiredCurriculumSubjectId })
        assertEquals(listOf(RequirementKind.PASSED, RequirementKind.TAKEN), group.conditions.map { it.kind })
        assertEquals(row.group, group.toEntity())
    }
}
