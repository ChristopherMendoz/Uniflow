package com.uniflow.app.core.designsystem.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpacingTest {

    @Test
    fun `la escala de espaciado usa multiplos de 4 dp`() {
        val spacing = Spacing()
        val values = listOf(
            spacing.xxs, spacing.xs, spacing.sm, spacing.md, spacing.lg,
            spacing.xl, spacing.xxl, spacing.xxxl, spacing.huge,
        ).map { it.value }

        values.forEach { assertEquals("$it no es múltiplo de 4", 0f, it % 4f) }
        assertEquals("La escala debe ser estrictamente creciente", values.sorted(), values)
        assertEquals(values.size, values.toSet().size)
    }

    @Test
    fun `el objetivo tactil minimo es de al menos 48 dp`() {
        assertTrue(Spacing().minTouchTarget.value >= 48f)
    }
}
