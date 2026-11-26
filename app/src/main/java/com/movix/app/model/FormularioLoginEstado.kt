package com.movix.app.model

data class FormularioLoginEstado(
    val correo: String = "",
    val contrasenia: String = "",
    val errorCorreo: String? = null,
    val errorContrasenia: String? = null,
    val errorCredenciales: String? = null,
    val usuarioSeleccionado: Usuario? = null
)



