package com.uniflow.app.data.catalog

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogValidatorTest {

    private val json = Json { ignoreUnknownKeys = false }
    private val manifest = json.decodeFromString<CatalogManifest>(CatalogFixtures.MANIFEST)
    private val countries = json.decodeFromString<CatalogFile>(CatalogFixtures.COUNTRIES)
    private val university = json.decodeFromString<CatalogFile>(CatalogFixtures.UNIVERSITY)

    private fun validate(file: CatalogFile = university, m: CatalogManifest = manifest) =
        CatalogValidator.validate(CatalogBundle(m, listOf(countries, file)))

    private fun messages(file: CatalogFile) = validate(file).map { it.message }

    private val curriculum get() = university.curricula.single()
    private val version get() = curriculum.versions.single()
    private fun withVersion(transform: (CurriculumVersionJson) -> CurriculumVersionJson) =
        university.copy(curricula = listOf(curriculum.copy(versions = listOf(transform(version)))))

    @Test
    fun catalogoDeEjemploValido() {
        assertEquals(emptyList<CatalogIssue>(), validate())
    }

    @Test
    fun asignaturasDeElegir_necesitanAlMenosDosOpcionesDistintas() {
        fun withOptions(options: List<String>) =
            withVersion { v -> v.copy(subjects = v.subjects.map { if (it.id == "mate1") it.copy(electiveOptions = options) else it }) }
        assertEquals(emptyList<CatalogIssue>(), validate(withOptions(listOf("A", "B"))))
        assertTrue(messages(withOptions(listOf("A"))).any { it.contains("al menos dos opciones") })
        assertTrue(messages(withOptions(listOf("A", "A"))).any { it.contains("repetidas") })
        assertTrue(messages(withOptions(listOf("A", " "))).any { it.contains("vacía") })
        assertTrue(messages(withOptions(listOf("A", "B\nC"))).any { it.contains("saltos de línea") })
    }

    @Test
    fun requisitosPorOpcion_debenCoincidirConLasOpcionesDeLaAsignatura() {
        fun withTags(tags: List<String?>) = withVersion { v ->
            v.copy(
                subjects = v.subjects.map { if (it.id == "prog2") it.copy(electiveOptions = listOf("A", "B")) else it },
                requirements = v.requirements.map { if (it.subjectId == "prog2") it.copy(electiveOptionOf = tags) else it },
            )
        }
        assertEquals(emptyList<CatalogIssue>(), validate(withTags(listOf("A", "B"))))
        assertEquals(emptyList<CatalogIssue>(), validate(withTags(listOf("A", null))))
        assertTrue(messages(withTags(listOf("A"))).any { it.contains("una entrada por alternativa") })
        assertTrue(messages(withTags(listOf("A", "Z"))).any { it.contains("opción que la asignatura no tiene") })
    }

    @Test
    fun versionDeEsquemaNoSoportada_seRechaza() {
        assertTrue(validate(m = manifest.copy(schemaVersion = 2)).any { it.path == "manifest" })
        assertTrue(validate(university.copy(schemaVersion = 3)).isNotEmpty())
    }

    @Test
    fun soloDatosVerificadosConFuente() {
        val unverified = university.copy(universities = university.universities.map { it.copy(sourceStatus = "unverified") })
        assertTrue(messages(unverified).any { it.startsWith("Solo se publican datos verificados") })
        val noSource = university.copy(academicPrograms = university.academicPrograms.map { it.copy(source = null) })
        assertTrue(messages(noSource).any { it.startsWith("Falta la fuente verificada") })
    }

    @Test
    fun referenciasInexistentesOIncoherentes() {
        val badCountry = university.copy(universities = university.universities.map { it.copy(countryId = "zz") })
        assertTrue(messages(badCountry).contains("País inexistente: zz"))

        val otherUniversityFaculty = university.copy(
            universities = university.universities + university.universities.single().copy(id = "xx-otra"),
            faculties = listOf(university.faculties.single().copy(universityId = "xx-otra")),
        )
        assertTrue(messages(otherUniversityFaculty).any { it.contains("no pertenece a la universidad") })
    }

    @Test
    fun idsRepetidosYClavesDesconocidas() {
        assertTrue(messages(university.copy(faculties = university.faculties + university.faculties)).contains("ID repetido: xx-up-fcs"))
        assertTrue(messages(withVersion { v -> v.copy(periods = v.periods.map { it.copy(type = "bimestre") }) }).any { it.startsWith("Tipo de período desconocido") })
        assertTrue(
            messages(withVersion { v -> v.copy(requirements = listOf(RequirementJson("prog1", listOf(listOf(ConditionJson("intro", "corequisite")))))) })
                .contains("Tipo de condición desconocido: corequisite"),
        )
        assertTrue(messages(withVersion { v -> v.copy(subjects = v.subjects.map { it.copy(periodId = "s9") }) }).any { it.startsWith("Período inexistente") })
    }

    @Test
    fun cicloDeRequisitos_seRechazaConSuCamino() {
        val cyclic = withVersion { v ->
            v.copy(requirements = v.requirements + RequirementJson("intro", listOf(listOf(ConditionJson("prog2", "taken")))))
        }
        assertTrue(messages(cyclic).any { it.startsWith("Ciclo de requisitos: intro → prog2") })
    }

    @Test
    fun idsDePeriodoRepetidosEntreVersiones_seRechazan() {
        // En la base los períodos son globales: dos versiones no pueden reutilizar "s1".
        val second = version.copy(id = "xx-up-sis-2020", label = "2020", requirements = emptyList())
        val file = university.copy(curricula = listOf(curriculum.copy(versions = listOf(version, second))))
        assertTrue(validate(file).any { it.path == "periods" && it.message == "ID repetido: s1" })
    }

    @Test
    fun unaAsignaturaCompartidaEntreVersiones_debeConservarSuNombre() {
        val second = version.copy(id = "xx-up-sis-2020", label = "2020", requirements = emptyList(),
            periods = version.periods.map { it.copy(id = "2020-${it.id}") },
            subjects = version.subjects.map { s -> s.copy(periodId = s.periodId?.let { "2020-$it" }, name = if (s.id == "intro") "Otra" else s.name) })
        val file = university.copy(curricula = listOf(curriculum.copy(versions = listOf(version, second))))
        assertTrue(messages(file).any { it.contains("tiene otro nombre en otra versión") })
    }
}
