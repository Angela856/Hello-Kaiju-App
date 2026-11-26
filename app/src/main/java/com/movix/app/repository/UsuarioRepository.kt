package com.movix.app.repository

import com.movix.app.model.Usuario
import com.movix.app.remote.RetrofitClient
import com.movix.app.remote.TokenManager
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.RegistroUsuarioRequest
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest

class UsuarioRepository(
    private val api: UsuarioApi = RetrofitClient.usuarioApi
) {

    suspend fun autenticar(correo: String, contrasenia: String): Usuario? {
        val response = api.login(LoginRequest(correo.trim(), contrasenia.trim()))
        if (response.isSuccessful && response.body() != null) {
            val body = response.body()!!
            TokenManager.token = body.token
            return mapearDtoAUsuario(body.usuario)
        }
        TokenManager.limpiar()
        return null
    }

    suspend fun obtenerTodos(): List<Usuario> {
        return api.listarUsuarios()
            .filter { it.activo }
            .map { mapearDtoAUsuario(it) }
    }

    suspend fun crear(nombre: String, correo: String, contrasenia: String, rol: Usuario.Rol): Usuario {
        val request = RegistroUsuarioRequest(
            nombre = nombre.trim(),
            correo = correo.trim(),
            password = contrasenia.trim()
        )
        val response = if (rol == Usuario.Rol.ADMINISTRADOR) {
            api.registrarAdmin(request)
        } else {
            api.registrarCliente(request)
        }
        if (response.isSuccessful && response.body() != null) {
            return mapearDtoAUsuario(response.body()!!)
        }
        throw IllegalStateException("No se pudo crear el usuario (HTTP ${response.code()})")
    }

    suspend fun actualizar(id: String, nombre: String, correo: String): Usuario {
        val idLong = id.toLongOrNull() ?: throw IllegalArgumentException("ID inválido")
        val response = api.actualizarUsuario(
            id = idLong,
            request = UsuarioUpdateRequest(
                nombre = nombre.trim(),
                correo = correo.trim()
            )
        )
        if (response.isSuccessful && response.body() != null) {
            return mapearDtoAUsuario(response.body()!!)
        }
        throw IllegalStateException("No se pudo actualizar el usuario (HTTP ${response.code()})")
    }

    suspend fun eliminar(id: String) {
        val idLong = id.toLongOrNull() ?: throw IllegalArgumentException("ID inválido")
        val response = api.desactivarUsuario(idLong)
        if (!response.isSuccessful) {
            throw IllegalStateException("No se pudo eliminar el usuario (HTTP ${response.code()})")
        }
    }

    private fun mapearDtoAUsuario(dto: UsuarioResponseDto): Usuario {
        val rolApp = when (dto.rol.uppercase()) {
            "ADMIN", "ADMINISTRADOR" -> Usuario.Rol.ADMINISTRADOR
            "ENCARGADO_INVENTARIO" -> Usuario.Rol.ENCARGADO_INVENTARIO
            else -> Usuario.Rol.VENDEDOR
        }
        return Usuario(
            id = dto.id.toString(),
            nombre = dto.nombre,
            correo = dto.correo,
            contrasenia = "",
            rol = rolApp
        )
    }
}