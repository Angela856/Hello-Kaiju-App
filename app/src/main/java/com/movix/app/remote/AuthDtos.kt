package com.movix.app.remote

data class LoginRequest(
    val correo: String,
    val password: String
)

data class LoginResponse(
    val token: String,
    val tipo: String? = null,
    val usuario: UsuarioResponseDto
)

data class RegistroUsuarioRequest(
    val nombre: String,
    val correo: String,
    val password: String
)

data class UsuarioUpdateRequest(
    val nombre: String,
    val correo: String
)

data class UsuarioResponseDto(
    val id: Long,
    val nombre: String,
    val correo: String,
    val rol: String,
    val activo: Boolean = true,
    val fechaCreacion: String? = null
)