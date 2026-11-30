package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.RequirementKind.CONCURRENT
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ciclos de requisitos con cursar a la vez (#122). */
class RequirementCyclesTest {

    @Test
    fun soloCondicionesDeAntes_cicloDirectoEIndirecto() {
        val edges = listOf(RequirementEdge("A", "B", PASSED), RequirementEdge("B", "C", TAKEN), RequirementEdge("C", "A", PASSED))
        assertEquals(listOf("A", "B", "C", "A"), RequirementCycles.through("A", edges))
        assertEquals(setOf("A", "B", "C"), RequirementCycles.members(edges))
    }

    @Test
    fun aLaVezMutuoOEnTrio_noEsCiclo() {
        val edges = listOf(
            RequirementEdge("A", "B", CONCURRENT), RequirementEdge("B", "A", CONCURRENT),
            RequirementEdge("B", "C", CONCURRENT), RequirementEdge("C", "A", CONCURRENT),
        )
        assertTrue(RequirementCycles.members(edges).isEmpty())
        assertNull(RequirementCycles.any(edges))
    }

    @Test
    fun aLaVezYAntesEntreLasMismas_esCiclo() {
        // La condición de a la vez puede estar en cualquiera de las dos: se recorre en ambos sentidos.
        val edges = listOf(RequirementEdge("A", "B", CONCURRENT), RequirementEdge("B", "A", PASSED))
        assertEquals(listOf("A", "B", "A"), RequirementCycles.through("A", edges))
        assertEquals(setOf("A", "B"), RequirementCycles.members(edges))
        assertEquals(listOf("A", "B"), RequirementCycles.any(edges))
    }

    @Test
    fun grupoALaVezQueRequiereAlgoAnterior_noEsCiclo() {
        val edges = listOf(RequirementEdge("A", "B", CONCURRENT), RequirementEdge("B", "A", CONCURRENT), RequirementEdge("A", "X", PASSED), RequirementEdge("B", "X", TAKEN))
        assertTrue(RequirementCycles.members(edges).isEmpty())
    }
}
