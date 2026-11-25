package com.uniflow.app.domain.model

/**
 * Programa con el que trabaja la app (docs/ARCHITECTURE.md §7: contexto explícito y validado).
 * El ID guardado en preferencias solo es una referencia; este estado ya está validado contra Room.
 */
sealed interface ActiveProgramState {

    /** Programa elegido, existente, del perfil local y no archivado. */
    data class Selected(val program: StudentProgram) : ActiveProgramState

    /** Hay programas activos pero ninguno elegido válido: el usuario debe elegir uno. */
    data class NeedsSelection(val reason: Reason) : ActiveProgramState

    /** No hay programas activos que elegir. */
    data object NoActivePrograms : ActiveProgramState

    enum class Reason {
        /** Todavía no se eligió ninguno. */
        NONE_SELECTED,

        /** El programa elegido se archivó. */
        ARCHIVED,

        /** El programa elegido ya no existe o no pertenece al perfil. */
        MISSING,
    }
}
