package com.movix.app.model

data class DatosEdicionProducto(
    val codigo: String,
    val nombre: String,
    val descripcion: String,
    val categoria: String,
    val tipo: String,
    val precio: Int,
    val detalle: String
)

internal fun Usuario?.puedeEditarProducto(): Boolean =
    PermisosKaiju.permite(this, AccesoKaiju.EDITAR_PRODUCTOS)
