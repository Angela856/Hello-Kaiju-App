package com.movix.app.model

private val segmentoCorreo = "[\\p{L}\\p{N}!#\$%&'*+/=?^_`{|}~-]+"
private val formatoCorreo = Regex(
    "$segmentoCorreo(?:\\.$segmentoCorreo)*@" +
        "(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}"
)

internal fun correoUsuarioValido(correo: String): Boolean =
    correo.length <= 254 && correo.indexOf('@') in 1..64 && formatoCorreo.matches(correo)

data class Usuario(
    val id: String,
    val nombre: String,
    val correo: String = "",
    val contrasenia: String,
    val rol: Rol,
    val activo: Boolean = true
) {
    enum class Rol {
        ADMINISTRADOR,
        VENDEDOR,
        ENCARGADO_INVENTARIO
    }
}
