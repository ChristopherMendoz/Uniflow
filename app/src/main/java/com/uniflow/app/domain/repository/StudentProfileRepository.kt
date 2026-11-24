package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.StudentProfile
import kotlinx.coroutines.flow.Flow

/**
 * Acceso al perfil local. La validación de datos y la generación de identificadores
 * corresponden a los casos de uso, no a esta interfaz.
 */
interface StudentProfileRepository {

    /** Emite el perfil local, o `null` mientras no se haya creado. */
    fun observeProfile(): Flow<StudentProfile?>

    suspend fun getProfile(): StudentProfile?

    /** Inserta un perfil nuevo. Falla si ya existe uno con el mismo `id`. */
    suspend fun createProfile(profile: StudentProfile)

    /** Actualiza un perfil existente. Devuelve `false` si no existía. */
    suspend fun updateProfile(profile: StudentProfile): Boolean
}
