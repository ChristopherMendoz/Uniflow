package com.uniflow.app.domain.model

/**
 * Oferta de asignaturas según la parte del año (#92, PRODUCT_SPEC §5.4).
 *
 * Una asignatura solo se ofrece en la parte del año que le corresponde por su posición en el plan.
 * Con semestres, los períodos impares del plan (I, III, V...) caen en el 1.er semestre del año y los
 * pares en el 2.º; con cuatrimestres, I→1.º, II→2.º, III→3.º, IV→1.º...
 *
 * Supuestos (decisión del usuario, 2026-11-25): el período I del plan cae en la 1.ª parte del año;
 * semestres 2 por año, cuatrimestres 3 y trimestres 4. Años, bloques y "otro" no tienen restricción.
 */
object OfferingRule {

    /** Partes del año de un tipo de período; `null` si la regla no aplica. */
    fun termsPerYear(type: PeriodType): Int? = when (type) {
        PeriodType.SEMESTER -> 2
        PeriodType.QUADRIMESTER -> 3
        PeriodType.TRIMESTER -> 4
        PeriodType.YEAR, PeriodType.BLOCK, PeriodType.OTHER -> null
    }

    /** Parte del año en que se ofrece un período del plan (secuencia desde 1), o `null`. */
    fun curricularTerm(period: CurriculumPeriod): Int? =
        termsPerYear(period.periodType)?.let { terms -> (period.sequence - 1).mod(terms) + 1 }

    /**
     * `true`/`false` si la asignatura (ubicada en [curricular]) se ofrece o no en [real]; `null` si
     * la regla no aplica: sin período en el plan, tipos distintos, o período real sin parte del año.
     */
    fun isOffered(curricular: CurriculumPeriod?, real: AcademicPeriod): Boolean? =
        isOffered(curricular?.periodType, curricular?.let(::curricularTerm), real)

    /** Igual que [isOffered], con el tipo y la parte del año del período del plan ya calculados. */
    fun isOffered(curricularType: PeriodType?, curricularTerm: Int?, real: AcademicPeriod): Boolean? =
        isOffered(curricularType, curricularTerm, real.periodType, real.termOfYear)

    /** Igual que [isOffered], para un período hipotético de tipo [type] y parte del año [term] (#36). */
    fun isOffered(curricular: CurriculumPeriod?, type: PeriodType, term: Int?): Boolean? =
        isOffered(curricular?.periodType, curricular?.let(::curricularTerm), type, term)

    private fun isOffered(curricularType: PeriodType?, curricularTerm: Int?, realType: PeriodType, realTerm: Int?): Boolean? {
        if (curricularType == null || curricularType != realType) return null
        val expected = curricularTerm ?: return null
        val actual = realTerm ?: return null
        return expected == actual
    }
}
