package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.RequirementKind

/** [target] requiere [required] con una condición de tipo [kind]. */
data class RequirementEdge(val target: String, val required: String, val kind: RequirementKind)

/**
 * Ciclos de requisitos (DATABASE_SCHEMA §7.3). Prerrequisito y correquisito exigen cursar la
 * requerida **antes**: un ciclo de esas condiciones hace imposible cursar sus asignaturas. Cursar a
 * la vez (#122) exige el **mismo** período, en ambos sentidos: A ↔ B a la vez es válido, pero no un
 * ciclo que además pase por una condición de «antes» (A requiere aprobar B y B se cursa con A).
 */
object RequirementCycles {

    /**
     * Camino que sale de [start] y vuelve a él pasando por al menos una condición de «antes», o
     * `null` si no lo hay. Empieza y termina en [start] y sigue la cadena «requiere a»
     * (cursar a la vez se recorre en los dos sentidos).
     */
    fun through(start: String, edges: Collection<RequirementEdge>): List<String>? {
        val next = adjacency(edges)
        // Estados (asignatura, ya pasó por una condición de «antes»), en anchura: el camino más corto.
        val parent = mutableMapOf<Pair<String, Boolean>, Pair<String, Boolean>?>((start to false) to null)
        val queue = ArrayDeque(listOf(start to false))
        while (queue.isNotEmpty()) {
            val state = queue.removeFirst()
            val (node, ordered) = state
            for ((to, before) in next[node].orEmpty()) {
                val reached = to to (ordered || before)
                if (to == start && reached.second) return path(parent, state) + start
                if (to != start && reached !in parent) {
                    parent[reached] = state
                    queue += reached
                }
            }
        }
        return null
    }

    /** Asignaturas que forman parte de algún ciclo imposible. */
    fun members(edges: Collection<RequirementEdge>): Set<String> =
        edges.flatMap { listOf(it.target, it.required) }.toSet().filter { through(it, edges) != null }.toSet()

    /** Algún ciclo imposible (sin repetir la primera asignatura al final), o `null`. */
    fun any(edges: Collection<RequirementEdge>): List<String>? =
        edges.map { it.target }.distinct().firstNotNullOfOrNull { start -> through(start, edges)?.dropLast(1) }

    private fun adjacency(edges: Collection<RequirementEdge>): Map<String, List<Pair<String, Boolean>>> {
        val result = mutableMapOf<String, MutableList<Pair<String, Boolean>>>()
        for (edge in edges.distinct()) {
            if (edge.target == edge.required) continue
            val before = edge.kind != RequirementKind.CONCURRENT
            result.getOrPut(edge.target) { mutableListOf() } += edge.required to before
            if (!before) result.getOrPut(edge.required) { mutableListOf() } += edge.target to false
        }
        // Orden estable: el resultado no depende del orden de entrada.
        return result.mapValues { (_, list) -> list.distinct().sortedWith(compareBy({ it.first }, { it.second })) }
    }

    private fun path(parent: Map<Pair<String, Boolean>, Pair<String, Boolean>?>, end: Pair<String, Boolean>): List<String> {
        val nodes = mutableListOf<String>()
        var current: Pair<String, Boolean>? = end
        while (current != null) {
            nodes += current.first
            current = parent[current]
        }
        return nodes.reversed()
    }
}
