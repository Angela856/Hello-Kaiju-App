package com.movix.app.repository

import com.movix.app.model.Usuario
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.RetrofitClient
import com.movix.app.remote.TokenManager
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import retrofit2.HttpException
import retrofit2.Response
import java.util.Locale

internal const val ERROR_AUTOELIMINACION = "No puedes eliminar tu propia cuenta."

internal class ErrorAutenticacion(mensaje: String, val sinPermisos: Boolean = false) :
    IllegalStateException(mensaje)

class UsuarioRepository(api: UsuarioApi? = null) {
    private val servicio by lazy { api ?: RetrofitClient.usuarioApi }

    internal suspend fun autenticar(correo: String, contrasenia: String): EstadoSesion.Autenticada? {
        val respuesta = servicio.login(LoginRequest(correo.trim(), contrasenia))
        if (respuesta.code() == 401) {
            respuesta.errorBody()?.close()
            return null
        }
        if (!respuesta.isSuccessful) {
            respuesta.errorBody()?.close()
            throw ErrorAutenticacion(mensajeHttp(respuesta.code()))
        }

        val body = respuesta.body()
            ?: throw ErrorAutenticacion("El servidor devolvió una respuesta vacía.")
        val perfil = body.usuario
            ?: throw ErrorAutenticacion("El servidor no devolvió los datos de la cuenta.")
        validarPerfilActivo(perfil)

        val token = body.token?.trim()
        if (token.isNullOrEmpty() || token.any { it.code !in 0x21..0x7E }) {
            throw ErrorAutenticacion("El servidor devolvió un token de sesión inválido.")
        }

        val vigente = validarPerfilActivo(consultarSesion(token))
        if (vigente.id != perfil.id.toString()) {
            throw ErrorAutenticacion("El servidor devolvió una identidad de sesión distinta.")
        }
        return EstadoSesion.Autenticada(vigente, token)
    }

    // /me usa el token del intento exacto, incluso antes de publicar la sesión inicial.
    internal suspend fun revalidar(sesiones: TokenManager, inicial: EstadoSesion.Autenticada): Boolean {
        if (sesiones.estado.value !== inicial) return false
        val vigente = try {
            validarPerfilActivo(consultarSesion(inicial.token))
        } catch (error: ErrorAutenticacion) {
            sesiones.invalidar(inicial, sinPermisos = error.sinPermisos)
            throw error
        }
        if (vigente.id != inicial.usuario.id || vigente.rol != inicial.usuario.rol) {
            sesiones.invalidar(inicial, sinPermisos = vigente.id == inicial.usuario.id)
            return false
        }
        return sesiones.estado.value === inicial
    }

    private suspend fun consultarSesion(token: String): UsuarioResponseDto {
        val respuesta = servicio.consultarSesion("Bearer $token")
        if (respuesta.code() == 401 || respuesta.code() == 403) {
            respuesta.errorBody()?.close()
            throw ErrorAutenticacion(mensajeHttp(respuesta.code()), sinPermisos = respuesta.code() == 403)
        }
        return respuesta.exigirCuerpo("El servidor no devolvió los datos de la cuenta.")
    }

    suspend fun obtenerTodos(): List<Usuario> {
        val perfiles = try {
            servicio.listarUsuarios()
        } catch (error: HttpException) {
            error.response()?.errorBody()?.close()
            throw IllegalStateException(mensajeHttp(error.code()))
        }
        return perfiles.mapNotNull { dto -> rolKaiju(dto.rol)?.let { mapear(dto, it) } }
    }

    suspend fun obtenerPorId(id: String): Usuario {
        val dto = servicio.obtenerUsuario(idNumerico(id))
            .exigirCuerpo("No se recibieron los datos del usuario solicitado.")
        if (dto.id.toString() != id) {
            throw IllegalStateException("El servidor devolvió un usuario distinto al solicitado.")
        }
        return mapear(dto)
    }

    suspend fun crear(nombre: String, correo: String, contrasenia: String, rol: Usuario.Rol): Usuario {
        val request = UsuarioAltaRequest(nombre.trim(), correo.trim(), contrasenia, rol.canonico)
        return mapear(servicio.crearUsuario(request).exigirCuerpo("No se recibieron los datos del usuario creado."))
    }

    suspend fun actualizar(
        id: String,
        nombre: String,
        correo: String,
        rol: Usuario.Rol? = null,
        verificarPermiso: () -> Unit = {}
    ): Usuario {
        obtenerPorId(id)
        verificarPermiso()
        val request = UsuarioUpdateRequest(nombre.trim(), correo.trim(), rol?.canonico)
        return mapear(servicio.actualizarUsuario(idNumerico(id), request)
            .exigirCuerpo("No se recibieron los datos actualizados."))
    }

    suspend fun desactivar(id: String, verificarPermiso: () -> Unit = {}) {
        val usuario = obtenerPorId(id)
        check(usuario.activo) { "Este usuario ya se encuentra inactivo." }
        verificarPermiso()
        servicio.desactivarUsuario(idNumerico(id)).exigirExito()
    }

    suspend fun eliminar(id: String, idAdministrador: String, verificarPermiso: () -> Unit = {}) {
        val destino = idNumerico(id)
        require(destino != idNumerico(idAdministrador)) { ERROR_AUTOELIMINACION }
        obtenerPorId(id)
        verificarPermiso()

        val respuesta = servicio.eliminarUsuario(destino)
        respuesta.exigirExito(mensajeConflicto = ERROR_AUTOELIMINACION)
        check(respuesta.code() == 204) { "El servidor no confirmó la eliminación de la cuenta." }
    }

    private fun idNumerico(id: String): Long =
        id.toLongOrNull() ?: throw IllegalArgumentException("El identificador del usuario no es válido.")

    private fun validarPerfilActivo(dto: UsuarioResponseDto): Usuario {
        val rol = rolKaiju(dto.rol)
            ?: throw ErrorAutenticacion("Tu perfil no tiene acceso al sistema Kaiju.", sinPermisos = true)
        if (!dto.activo) throw ErrorAutenticacion("Tu cuenta está inactiva.", sinPermisos = true)
        return mapear(dto, rol)
    }

    private fun rolKaiju(rol: String?): Usuario.Rol? = when (rol?.trim()?.uppercase(Locale.ROOT)) {
        "ADMIN", "ADMINISTRADOR" -> Usuario.Rol.ADMINISTRADOR
        "VENDEDOR" -> Usuario.Rol.VENDEDOR
        "ENCARGADO", "ENCARGADO_INVENTARIO" -> Usuario.Rol.ENCARGADO_INVENTARIO
        else -> null
    }

    private val Usuario.Rol.canonico: String
        get() = when (this) {
            Usuario.Rol.ADMINISTRADOR -> "ADMIN"
            Usuario.Rol.VENDEDOR -> "VENDEDOR"
            Usuario.Rol.ENCARGADO_INVENTARIO -> "ENCARGADO"
        }

    private fun mapear(
        dto: UsuarioResponseDto,
        rol: Usuario.Rol = rolKaiju(dto.rol)
            ?: throw IllegalArgumentException("El perfil recibido no pertenece al sistema Kaiju.")
    ): Usuario = Usuario(dto.id.toString(), dto.nombre, dto.correo, "", rol, dto.activo)

    private fun <T> Response<T>.exigirCuerpo(mensaje: String): T {
        exigirExito()
        return body() ?: throw IllegalStateException(mensaje)
    }

    private fun Response<*>.exigirExito(mensajeConflicto: String? = null) {
        if (!isSuccessful) {
            errorBody()?.close()
            val mensaje = if (code() == 409 && mensajeConflicto != null) mensajeConflicto else mensajeHttp(code())
            throw IllegalStateException(mensaje)
        }
    }

    private fun mensajeHttp(codigo: Int): String = when (codigo) {
        400 -> "Los datos ingresados no son válidos."
        401 -> "Tu sesión no es válida. Vuelve a iniciar sesión."
        403 -> "No tienes permisos para realizar esta operación."
        404 -> "No se encontró el usuario solicitado."
        409 -> "Hay un conflicto con los datos de la cuenta. El correo podría estar registrado."
        422 -> "No se pudieron procesar los datos ingresados."
        in 500..599 -> "El servidor presenta problemas. Intenta más tarde."
        else -> "Ocurrió un error en la solicitud (HTTP $codigo)."
    }
}
