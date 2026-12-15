package com.movix.app.fakes

import com.movix.app.remote.LoginRequest
import com.movix.app.remote.LoginResponse
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

internal class FakeUsuarioApi : UsuarioApi {
    val logins = mutableListOf<LoginRequest>()
    val registros = mutableListOf<UsuarioAltaRequest>()
    val actualizaciones = mutableListOf<Pair<Long, UsuarioUpdateRequest>>()
    val desactivaciones = mutableListOf<Long>()
    val eliminaciones = mutableListOf<Long>()
    val verificaciones = mutableListOf<String>()
    val consultasPorId = mutableListOf<Long>()
    private var perfilLogin: UsuarioResponseDto? = null
    private var ultimoListado = emptyList<UsuarioResponseDto>()
    var consultas = 0
        private set

    var alIniciarSesion: suspend (LoginRequest) -> Response<LoginResponse> = {
        throw AssertionError("Solicitud de login inesperada")
    }
    var alConsultarSesion: suspend (String) -> Response<UsuarioResponseDto> = {
        Response.success(perfilLogin ?: perfil(1))
    }
    var alObtener: suspend (Long) -> Response<UsuarioResponseDto> = { id ->
        Response.success(ultimoListado.find { it.id == id } ?: perfil(id))
    }
    var alListar: suspend () -> List<UsuarioResponseDto> = { emptyList() }
    var alRegistrar: suspend (UsuarioAltaRequest) -> Response<UsuarioResponseDto> = {
        throw AssertionError("Solicitud de registro inesperada")
    }
    var alActualizar: suspend (Long, UsuarioUpdateRequest) -> Response<UsuarioResponseDto> = { _, _ ->
        throw AssertionError("Solicitud de edición inesperada")
    }
    var alDesactivar: suspend (Long) -> Response<Unit> = {
        throw AssertionError("Solicitud de desactivación inesperada")
    }

    var alEliminar: suspend (Long) -> Response<Unit> = {
        throw AssertionError("Solicitud de eliminación inesperada")
    }

    override suspend fun login(request: LoginRequest): Response<LoginResponse> {
        logins.add(request)
        return alIniciarSesion(request).also { perfilLogin = it.body()?.usuario }
    }

    override suspend fun consultarSesion(autorizacion: String): Response<UsuarioResponseDto> {
        verificaciones.add(autorizacion)
        return alConsultarSesion(autorizacion)
    }

    override suspend fun obtenerUsuario(id: Long): Response<UsuarioResponseDto> {
        consultasPorId.add(id)
        return alObtener(id)
    }

    override suspend fun listarUsuarios(): List<UsuarioResponseDto> {
        consultas++
        return alListar().also { ultimoListado = it }
    }

    override suspend fun crearUsuario(request: UsuarioAltaRequest): Response<UsuarioResponseDto> {
        registros.add(request)
        return alRegistrar(request)
    }

    override suspend fun actualizarUsuario(
        id: Long,
        request: UsuarioUpdateRequest
    ): Response<UsuarioResponseDto> {
        actualizaciones.add(id to request)
        return alActualizar(id, request)
    }

    override suspend fun desactivarUsuario(id: Long): Response<Unit> {
        desactivaciones.add(id)
        return alDesactivar(id)
    }

    override suspend fun eliminarUsuario(id: Long): Response<Unit> {
        eliminaciones.add(id)
        return alEliminar(id)
    }

    private fun perfil(id: Long) = UsuarioResponseDto(id, "Cuenta de prueba", "prueba@example.com", "ADMIN")
}

internal fun <T> respuestaHttpFallida(codigo: Int): Response<T> =
    Response.error(codigo, "{}".toResponseBody())
