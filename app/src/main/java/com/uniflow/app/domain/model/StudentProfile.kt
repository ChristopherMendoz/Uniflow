package com.uniflow.app.domain.model

import java.time.Instant

/**
 * Perfil local del estudiante (docs/DATABASE_SCHEMA.md §3.1).
 *
 * No contiene email, contraseña ni identificadores de proveedores remotos: UniFlow no exige cuenta.
 * En UniFlow 0.1 cada instalación gestiona un único perfil local.
 */
data class StudentProfile(
    val id: String,
    val displayName: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
