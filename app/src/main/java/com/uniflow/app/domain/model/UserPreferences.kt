package com.uniflow.app.domain.model

/**
 * Preferencias simples del usuario. No contiene datos académicos ni relacionales
 * (docs/ARCHITECTURE.md §6): esos viven en Room.
 *
 * @property onboardingCompleted si el usuario terminó el flujo de primer uso.
 * @property activeProgramId ID del último programa elegido como activo. Es solo una referencia
 * guardada: puede apuntar a un programa archivado o inexistente, y debe validarse contra Room
 * antes de usarse (caso de uso del programa activo, issue #11).
 */
data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val activeProgramId: String? = null,
) {
    companion object {
        /** Valores usados cuando no hay nada guardado o no se pueden leer las preferencias. */
        val DEFAULT = UserPreferences()
    }
}
