package com.uniflow.app.domain.common

/**
 * Ejecuta un bloque como una sola transacción de la base local: o se aplican todas sus
 * escrituras, o ninguna. Para operaciones de dominio que abarcan varios repositorios.
 */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
