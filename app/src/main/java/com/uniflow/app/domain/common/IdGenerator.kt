package com.uniflow.app.domain.common

/** Genera identificadores estables y portables (UUID en texto; docs/DATABASE_SCHEMA.md §1.8). */
fun interface IdGenerator {
    fun newId(): String
}
