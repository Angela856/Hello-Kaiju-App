package com.movix.app.fakes

import com.movix.app.model.Producto

internal fun productoDePrueba(
    codigo: String = "PRD-PRUEBA",
    stockActual: Int = 7,
    stockMinimo: Int = 5
) = Producto(
    codigo = codigo,
    nombre = "Polera de prueba",
    descripcion = "Descripción de prueba",
    categoria = "Anime",
    tipo = "Estándar",
    precio = 1_000,
    stockActual = stockActual,
    stockMinimo = stockMinimo
)
