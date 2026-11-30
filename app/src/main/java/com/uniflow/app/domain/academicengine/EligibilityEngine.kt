package com.uniflow.app.domain.academicengine

import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind

/*
 * Motor de requisitos (PRODUCT_SPEC §6.6–6.7, DATABASE_SCHEMA §7.1). Puro: sin Android ni Room.
 *
 * Reglas:
 * - Una asignatura está disponible si cumple al menos una alternativa (OR); una alternativa se
 *   cumple si se cumplen todas sus condiciones (AND). Sin alternativas, no tiene requisitos.
 * - Prerrequisito (`passed`): la requerida está aprobada o exonerada.
 * - Correquisito (`taken`): la requerida tiene un intento **terminado** (aprobado, exonerado o
 *   reprobado). Un retiro no cuenta, ni un intento en curso: cursarla en el mismo período no basta.
 *   Repetirla después no invalida un intento anterior.
 * - Cursar a la vez (`concurrent`, #122): la requerida ya se cursó (como un correquisito) o se lleva
 *   en el mismo período. Sin [together], basta con que la requerida también pueda cursarse ahora:
 *   las dos quedan disponibles **juntas** ([SubjectEligibility.togetherWith]). Con [together] (las
 *   inscritas o planificadas en el período), solo cuenta si la requerida está entre ellas.
 * - Convalidación (#27): la asignatura cuenta como aprobada y cursada, sin intentos.
 * - Supuestos de planificación (#35): las asignaturas de [assumedApproved] (planificadas en períodos
 *   anteriores) cuentan como aprobadas y cursadas para evaluar las siguientes. No hay excepciones.
 * - Equivalencias: cursar o aprobar una asignatura equivalente cuenta como la original, tanto para
 *   la asignatura evaluada como para las requeridas.
 * - Evalúa la situación **actual**: todo intento terminado es anterior al próximo período. La
 *   planificación de períodos futuros (M5) añadirá esa dimensión.
 * - Una regla incumplida no bloquea nada por sí misma: el resultado explica qué falta.
 */

/** Lo que el historial dice de una asignatura, combinando la propia y sus equivalentes. */
data class SubjectStanding(
    /** Estado consolidado de la propia asignatura; `null` si nunca se cursó. */
    val ownStatus: AttemptStatus? = null,
    val approved: Boolean = false,
    /** Tiene un intento terminado que cuenta como cursada (correquisito). */
    val taken: Boolean = false,
    val inProgress: Boolean = false,
    /** Aprobada solo gracias a una equivalencia. */
    val approvedViaEquivalence: Boolean = false,
    /** Cursada solo gracias a una equivalencia. */
    val takenViaEquivalence: Boolean = false,
    /** Convalidada (#27): aprobada sin intento. */
    val transferred: Boolean = false,
    /** Se supone aprobada por estar planificada antes (#35); no es un dato real. */
    val assumed: Boolean = false,
) {
    companion object {
        val NEVER_TAKEN = SubjectStanding()

        fun of(history: AcademicHistory?, transferred: Boolean = false, assumed: Boolean = false): SubjectStanding {
            val attempts = history?.attempts.orEmpty()
            return SubjectStanding(
                ownStatus = history?.record?.currentStatus,
                approved = transferred || assumed || attempts.any { it.status.isApproved },
                taken = transferred || assumed || attempts.any { it.status.countsAsTaken },
                inProgress = attempts.any { it.status == AttemptStatus.IN_PROGRESS },
                transferred = transferred,
                assumed = assumed,
            )
        }
    }
}

enum class Eligibility {
    /** Aprobada o exonerada (por sí misma o por una equivalencia). */
    APPROVED,

    /** Hay un intento en curso. */
    IN_PROGRESS,

    /** Cumple al menos una alternativa de requisitos (o no tiene). */
    AVAILABLE,

    /** No cumple ninguna alternativa. */
    BLOCKED,
}

/** Una condición evaluada, con el estado de la asignatura requerida para explicarla. */
data class ConditionCheck(
    val kind: RequirementKind,
    val requiredCurriculumSubjectId: String,
    val satisfied: Boolean,
    /** Estado consolidado de la requerida (`null` = nunca cursada). */
    val requiredStatus: AttemptStatus?,
    val requiredInProgress: Boolean,
    /** Se cumple por una asignatura equivalente, no por la requerida. */
    val viaEquivalence: Boolean,
    /**
     * Cursar a la vez sin cumplir todavía: se cumple llevando la requerida en el mismo período,
     * porque también puede cursarse ahora.
     */
    val together: Boolean = false,
)

data class AlternativeCheck(val conditions: List<ConditionCheck>) {
    val satisfied: Boolean get() = conditions.all { it.satisfied || it.together }
    val missing: List<ConditionCheck> get() = conditions.filterNot { it.satisfied || it.together }
}

data class SubjectEligibility(
    val curriculumSubjectId: String,
    val eligibility: Eligibility,
    /** Alternativas en su orden; vacía si no tiene requisitos. */
    val alternatives: List<AlternativeCheck>,
    val standing: SubjectStanding,
) {
    /**
     * La alternativa que explica el resultado: la primera cumplida (antes una que no obligue a
     * llevar otra a la vez) o, si está bloqueada, la que menos condiciones tiene pendientes (la más
     * cercana). `null` si no tiene requisitos.
     */
    val explainingAlternative: AlternativeCheck?
        get() = alternatives.firstOrNull { a -> a.conditions.all { it.satisfied } }
            ?: alternatives.firstOrNull { it.satisfied }
            ?: alternatives.minByOrNull { it.missing.size }

    /** Lo que falta para que esté disponible (vacío si ya lo está). */
    val missing: List<ConditionCheck> get() = if (eligibility == Eligibility.BLOCKED) explainingAlternative?.missing.orEmpty() else emptyList()

    /**
     * Disponible solo si se lleva en el mismo período con estas asignaturas (IDs de ubicación). Vacía
     * si no depende de ninguna o no está disponible.
     */
    val togetherWith: List<String>
        get() = if (eligibility == Eligibility.AVAILABLE) {
            explainingAlternative?.conditions.orEmpty().filter { it.together }.map { it.requiredCurriculumSubjectId }
        } else {
            emptyList()
        }
}

/** Una asignatura del plan: su ubicación y su asignatura (el historial va por asignatura). */
data class PlanEntry(val curriculumSubjectId: String, val subjectId: String)

object EligibilityEngine {

    /**
     * @param entries asignaturas del plan.
     * @param groups alternativas de requisitos por ubicación (`targetCurriculumSubjectId`).
     * @param equivalentSubjects por ubicación, las asignaturas que cuentan como ella.
     * @param histories historial del programa por ID de asignatura.
     * @param together IDs de asignatura que se llevan en el mismo período que la evaluada (inscritas o
     * planificadas en él). `null`: cursar a la vez se cumple si la requerida también puede cursarse.
     * @return la elegibilidad de cada asignatura, por ID de ubicación.
     */
    fun evaluate(
        entries: List<PlanEntry>,
        groups: Map<String, List<RequirementGroup>>,
        equivalentSubjects: Map<String, List<String>>,
        histories: Map<String, AcademicHistory>,
        transferredSubjects: Set<String> = emptySet(),
        assumedApproved: Set<String> = emptySet(),
        together: Set<String>? = null,
    ): Map<String, SubjectEligibility> {
        val subjectByPlacement = entries.associate { it.curriculumSubjectId to it.subjectId }

        fun standing(curriculumSubjectId: String): SubjectStanding {
            val subjectId = subjectByPlacement[curriculumSubjectId]
            val own = SubjectStanding.of(
                subjectId?.let(histories::get),
                transferred = subjectId != null && subjectId in transferredSubjects,
                assumed = subjectId != null && subjectId in assumedApproved,
            )
            val equivalents = equivalentSubjects[curriculumSubjectId].orEmpty()
                .map { SubjectStanding.of(histories[it], transferred = it in transferredSubjects, assumed = it in assumedApproved) }
            val approvedByEquivalent = !own.approved && equivalents.any { it.approved }
            val takenByEquivalent = !own.taken && equivalents.any { it.taken }
            return own.copy(
                approved = own.approved || approvedByEquivalent,
                taken = own.taken || takenByEquivalent,
                inProgress = own.inProgress || equivalents.any { it.inProgress },
                approvedViaEquivalence = approvedByEquivalent,
                takenViaEquivalence = takenByEquivalent,
            )
        }

        val standings = entries.associate { it.curriculumSubjectId to standing(it.curriculumSubjectId) }
        // Una requerida puede no estar en `entries` (datos incoherentes): se evalúa como nunca cursada.
        fun standingOf(id: String) = standings[id] ?: SubjectStanding.NEVER_TAKEN

        /** La requerida (o una equivalente) se lleva en el mismo período. */
        fun enrolledTogether(placementId: String): Boolean {
            val set = together ?: return false
            return subjectByPlacement[placementId] in set || equivalentSubjects[placementId].orEmpty().any { it in set }
        }

        fun conditionSatisfied(condition: RequirementCondition): Pair<Boolean, Boolean> {
            val required = standingOf(condition.requiredCurriculumSubjectId)
            return when (condition.kind) {
                RequirementKind.PASSED -> required.approved to required.approvedViaEquivalence
                RequirementKind.TAKEN -> required.taken to required.takenViaEquivalence
                RequirementKind.CONCURRENT -> (required.taken || enrolledTogether(condition.requiredCurriculumSubjectId)) to required.takenViaEquivalence
            }
        }

        val sortedGroups = entries.associate { entry ->
            entry.curriculumSubjectId to groups[entry.curriculumSubjectId].orEmpty().sortedBy { it.displayOrder }
                .map { group -> group.conditions.sortedWith(compareBy({ it.kind }, { it.requiredCurriculumSubjectId })) }
        }

        // Sin [together]: las que podrían cursarse ahora si se llevan juntas. Se parte de todas las
        // pendientes y se quitan las que no cumplen ni contando con las demás, hasta que no cambia.
        val canStart = if (together != null) {
            emptySet()
        } else {
            val candidates = entries.map { it.curriculumSubjectId }
                .filter { id -> standingOf(id).let { !it.approved && !it.inProgress } }
                .toMutableSet()
            do {
                val removed = candidates.filter { id ->
                    val alternatives = sortedGroups[id].orEmpty()
                    alternatives.isNotEmpty() && alternatives.none { conditions ->
                        conditions.all { c ->
                            conditionSatisfied(c).first || (c.kind == RequirementKind.CONCURRENT && c.requiredCurriculumSubjectId in candidates)
                        }
                    }
                }
                candidates -= removed.toSet()
            } while (removed.isNotEmpty())
            candidates
        }

        return entries.associate { entry ->
            val id = entry.curriculumSubjectId
            val own = standingOf(id)
            val alternatives = sortedGroups[id].orEmpty().map { conditions ->
                AlternativeCheck(
                    conditions.map { condition ->
                        val required = standingOf(condition.requiredCurriculumSubjectId)
                        val (satisfied, viaEquivalence) = conditionSatisfied(condition)
                        ConditionCheck(
                            kind = condition.kind,
                            requiredCurriculumSubjectId = condition.requiredCurriculumSubjectId,
                            satisfied = satisfied,
                            requiredStatus = required.ownStatus,
                            requiredInProgress = required.inProgress,
                            viaEquivalence = viaEquivalence,
                            together = !satisfied && condition.kind == RequirementKind.CONCURRENT &&
                                id in canStart && condition.requiredCurriculumSubjectId in canStart,
                        )
                    },
                )
            }
            val eligibility = when {
                own.approved -> Eligibility.APPROVED
                own.inProgress -> Eligibility.IN_PROGRESS
                alternatives.isEmpty() || alternatives.any { it.satisfied } -> Eligibility.AVAILABLE
                else -> Eligibility.BLOCKED
            }
            id to SubjectEligibility(id, eligibility, alternatives, own)
        }
    }
}
