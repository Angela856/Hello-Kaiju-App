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

    private val rolesPermitidos = setOf(
        "ADMIN",
        "ADMINISTRADOR",
        "VENDEDOR",
        "ENCARGADO",
        "ENCARGADO_INVENTARIO"
    )

    suspend fun autenticar(
        correo: String,
        contrasenia: String
    ): Usuario? {

        TokenManager.token = null

        val response = api.login(
            LoginRequest(
                correo = correo.trim(),
                password = contrasenia
            )
        )

        if (response.isSuccessful) {

            val body = response.body()
                ?: throw IllegalStateException(
                    "El servidor devolvió una respuesta vacía."
                )

            val rol = body.usuario.rol.trim().uppercase()

            if (rol !in rolesPermitidos) {
                throw IllegalStateException(
                    "Tu perfil no tiene acceso al sistema Kaiju."
                )
            }

            val usuario = mapearDtoAUsuario(body.usuario)

            TokenManager.token = body.token

            return usuario
        }

        if (response.code() == 401) {
            return null
        }

        throw IllegalStateException(
            mensajeError(response.code())
        )
    }

    suspend fun obtenerTodos(): List<Usuario> {

        return api.listarUsuarios()
            .filter {
                it.rol.trim().uppercase() in rolesPermitidos
            }
            .map {
                mapearDtoAUsuario(it)
            }
    }

    suspend fun crear(
        nombre: String,
        correo: String,
        contrasenia: String,
        rol: Usuario.Rol
    ): Usuario {

        val request = RegistroUsuarioRequest(
            nombre = nombre.trim(),
            correo = correo.trim(),
            password = contrasenia
        )

        val response = when (rol) {

            Usuario.Rol.ADMINISTRADOR ->
                api.registrarAdmin(request)

            Usuario.Rol.VENDEDOR ->
                throw IllegalArgumentException(
                    "El registro de vendedores aún no está disponible mediante la API."
                )

            Usuario.Rol.ENCARGADO_INVENTARIO ->
                throw IllegalArgumentException(
                    "El registro de encargados de inventario aún no está disponible mediante la API."
                )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                mensajeError(response.code())
            )
        }

        val body = response.body()
            ?: throw IllegalStateException(
                "No se recibieron los datos del usuario creado."
            )

        return mapearDtoAUsuario(body)
    }

    suspend fun actualizar(
        id: String,
        nombre: String,
        correo: String
    ): Usuario {

        val idUsuario = id.toLongOrNull()
            ?: throw IllegalArgumentException(
                "El identificador del usuario no es válido."
            )

        val request = UsuarioUpdateRequest(
            nombre = nombre.trim(),
            correo = correo.trim()
        )

        val response = api.actualizarUsuario(
            idUsuario,
            request
        )

        if (!response.isSuccessful) {
            throw IllegalStateException(
                mensajeError(response.code())
            )
        }

        val body = response.body()
            ?: throw IllegalStateException(
                "No se recibieron los datos actualizados."
            )

        return mapearDtoAUsuario(body)
    }

    suspend fun eliminar(id: String) {

        val idUsuario = id.toLongOrNull()
            ?: throw IllegalArgumentException(
                "El identificador del usuario no es válido."
            )

        val response = api.desactivarUsuario(idUsuario)

        if (!response.isSuccessful) {
            throw IllegalStateException(
                mensajeError(response.code())
            )
        }
    }

    private fun mapearDtoAUsuario(
        dto: UsuarioResponseDto
    ): Usuario {

        val rol = when (dto.rol.trim().uppercase()) {

            "ADMIN", "ADMINISTRADOR" ->
                Usuario.Rol.ADMINISTRADOR

            "VENDEDOR" ->
                Usuario.Rol.VENDEDOR

            "ENCARGADO", "ENCARGADO_INVENTARIO" ->
                Usuario.Rol.ENCARGADO_INVENTARIO

            else ->
                throw IllegalArgumentException(
                    "El perfil recibido no pertenece al sistema Kaiju."
                )
        }

        return Usuario(
            id = dto.id.toString(),
            nombre = dto.nombre,
            correo = dto.correo,
            contrasenia = "",
            rol = rol,
            activo = dto.activo
        )
    }

    private fun mensajeError(codigo: Int): String {

        return when (codigo) {

            400 ->
                "Los datos ingresados no son válidos."

            401 ->
                "Tu sesión no es válida. Vuelve a iniciar sesión."

            403 ->
                "No tienes permisos para realizar esta operación."

            404 ->
                "No se encontró el usuario solicitado."

            409 ->
                "Ya existe un registro con estos datos."

            422 ->
                "No se pudieron procesar los datos ingresados."

            in 500..599 ->
                "El servidor presenta problemas. Intenta más tarde."

            else ->
                "Ocurrió un error en la solicitud (HTTP $codigo)."
        }
    }
}