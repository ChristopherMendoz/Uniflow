package com.uniflow.app.domain.common

/** Resultado de un borrado en la capa de datos. [BLOCKED]: una restricción de la base lo impidió. */
enum class DeleteOutcome { DELETED, NOT_FOUND, BLOCKED }
