package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.domain.model.CatalogEntryStatus
import com.uniflow.app.domain.model.CatalogSourceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CatalogMapperTest {

    @Test
    fun clavesPersistidas_sonEstables() {
        assertEquals(
            mapOf(CatalogSourceStatus.VERIFIED to "verified", CatalogSourceStatus.UNVERIFIED to "unverified"),
            CatalogSourceStatus.entries.associateWith { it.dbValue },
        )
        assertEquals(
            mapOf(CatalogEntryStatus.ACTIVE to "active", CatalogEntryStatus.WITHDRAWN to "withdrawn"),
            CatalogEntryStatus.entries.associateWith { it.dbValue },
        )
    }

    @Test
    fun valoresDesconocidos_noSeSustituyenSilenciosamente() {
        assertThrows(IllegalStateException::class.java) { catalogSourceStatusFromDb("official") }
        assertThrows(IllegalStateException::class.java) { catalogEntryStatusFromDb("deleted") }
    }

    @Test
    fun universidad_seConvierteConSusEstados() {
        val university = UniversityEntity("uni", "ni", "Universidad de Prueba", "UP", "https://example.org", "unverified", "withdrawn").toDomain()
        assertEquals(CatalogSourceStatus.UNVERIFIED, university.sourceStatus)
        assertEquals(CatalogEntryStatus.WITHDRAWN, university.status)
        assertEquals("https://example.org", university.website)
    }
}
