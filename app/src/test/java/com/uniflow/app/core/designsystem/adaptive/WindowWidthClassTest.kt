package com.uniflow.app.core.designsystem.adaptive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowWidthClassTest {

    @Test
    fun umbralesDeMaterial3() {
        assertEquals(WindowWidthClass.COMPACT, WindowWidthClass.of(320))
        assertEquals(WindowWidthClass.COMPACT, WindowWidthClass.of(599))
        assertEquals(WindowWidthClass.MEDIUM, WindowWidthClass.of(600))
        assertEquals(WindowWidthClass.MEDIUM, WindowWidthClass.of(839))
        assertEquals(WindowWidthClass.EXPANDED, WindowWidthClass.of(840))
        assertEquals(WindowWidthClass.EXPANDED, WindowWidthClass.of(1280))
    }

    @Test
    fun soloLaCompactaUsaBarraInferior() {
        assertFalse(WindowWidthClass.COMPACT.usesNavigationRail)
        assertTrue(WindowWidthClass.MEDIUM.usesNavigationRail)
        assertTrue(WindowWidthClass.EXPANDED.usesNavigationRail)
    }

    @Test
    fun elAnchoDelContenidoCreceConLaVentana_peroConLimite() {
        val widths = WindowWidthClass.entries.map { it.contentMaxWidth.value }
        assertEquals(widths.sorted(), widths)
        assertEquals(480f, WindowWidthClass.COMPACT.contentMaxWidth.value)
        assertTrue("No se estiran las líneas de texto", WindowWidthClass.EXPANDED.contentMaxWidth.value <= 720f)
    }
}
