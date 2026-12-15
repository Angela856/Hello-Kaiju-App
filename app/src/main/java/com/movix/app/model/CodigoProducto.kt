package com.movix.app.model

import java.util.Locale

internal fun normalizarCodigoProducto(codigo: String): String = codigo.trim().uppercase(Locale.ROOT)

internal fun resolverCodigoProducto(entrada: String, codigos: Iterable<String>): String? {
    val normalizado = normalizarCodigoProducto(entrada)
    if (normalizado.isEmpty()) return null
    // La coincidencia exacta permite seguir usando claves históricas ambiguas sin renombrarlas.
    return codigos.firstOrNull { it == entrada }
        ?: codigos.singleOrNull { normalizarCodigoProducto(it) == normalizado }
}
