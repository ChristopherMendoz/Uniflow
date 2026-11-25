package com.uniflow.app.data.catalog

/**
 * Catálogo de ejemplo **ficticio**, solo para pruebas (no se incluye en la app). Imita la forma
 * de un pensum real: (Programación I aprobada Y Matemática I cursada) O Introducción aprobada.
 */
internal object CatalogFixtures {

    const val MANIFEST = """
    { "schemaVersion": 1, "catalogVersion": "2026.11.0", "publishedAt": "2026-11-20",
      "files": ["countries.json", "test-university.json"] }
    """

    const val COUNTRIES = """
    { "schemaVersion": 1, "countries": [ { "id": "xx", "isoCode": "XX", "name": "País de prueba" } ] }
    """

    const val UNIVERSITY = """
    {
      "schemaVersion": 1,
      "universities": [ { "id": "xx-up", "countryId": "xx", "name": "Universidad de Prueba", "shortName": "UP",
        "sourceStatus": "verified", "source": { "title": "Documento de prueba", "retrievedAt": "2026-11-01" } } ],
      "faculties": [ { "id": "xx-up-fcs", "universityId": "xx-up", "name": "Facultad de Ciencias" } ],
      "academicPrograms": [ { "id": "xx-up-sis", "universityId": "xx-up", "facultyId": "xx-up-fcs", "name": "Ingeniería de Prueba",
        "sourceStatus": "verified", "source": { "title": "Documento de prueba", "retrievedAt": "2026-11-01" } } ],
      "curricula": [ {
        "id": "xx-up-sis-plan", "academicProgramId": "xx-up-sis", "name": "Plan de Prueba", "sourceStatus": "verified",
        "source": { "title": "Plan oficial de prueba", "url": "https://example.org/plan.pdf", "retrievedAt": "2026-11-01" },
        "versions": [ {
          "id": "xx-up-sis-2015", "label": "2015", "effectiveFrom": "2015-02-01",
          "periods": [
            { "id": "s1", "name": "Semestre 1", "sequence": 1, "type": "semester" },
            { "id": "s2", "name": "Semestre 2", "sequence": 2, "type": "semester" },
            { "id": "s3", "name": "Semestre 3", "sequence": 3, "type": "semester" }
          ],
          "subjects": [
            { "id": "intro", "name": "Introducción a la programación", "code": "INF-100", "credits": 4, "periodId": "s1", "order": 1 },
            { "id": "mate1", "name": "Matemática I", "credits": 5, "periodId": "s1", "order": 2 },
            { "id": "prog1", "name": "Programación I", "code": "INF-101", "credits": 4, "periodId": "s2", "order": 1 },
            { "id": "prog2", "name": "Programación II", "periodId": "s3", "order": 1 }
          ],
          "requirements": [
            { "subjectId": "prog1", "options": [ [ { "subjectId": "intro", "kind": "passed" } ] ] },
            { "subjectId": "prog2", "options": [
              [ { "subjectId": "prog1", "kind": "passed" }, { "subjectId": "mate1", "kind": "taken" } ],
              [ { "subjectId": "intro", "kind": "passed" } ]
            ] }
          ]
        } ]
      } ]
    }
    """

    fun source(vararg overrides: Pair<String, String>): CatalogAssetSource {
        val files = mapOf(
            CatalogInstaller.MANIFEST to MANIFEST,
            "countries.json" to COUNTRIES,
            "test-university.json" to UNIVERSITY,
        ) + overrides
        return CatalogAssetSource { path -> files[path] ?: throw java.io.IOException("No existe: $path") }
    }
}
