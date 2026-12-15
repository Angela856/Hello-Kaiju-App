package com.movix.app.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
internal annotation class RequiereSesion

interface UsuarioApi {

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @GET("api/v1/auth/me")
    suspend fun consultarSesion(@Header("Authorization") autorizacion: String): Response<UsuarioResponseDto>

    @RequiereSesion
    @GET("api/v1/usuarios")
    suspend fun listarUsuarios(): List<UsuarioResponseDto>

    @RequiereSesion
    @GET("api/v1/usuarios/{id}")
    suspend fun obtenerUsuario(@Path("id") id: Long): Response<UsuarioResponseDto>

    @RequiereSesion
    @POST("api/v1/usuarios")
    suspend fun crearUsuario(@Body request: UsuarioAltaRequest): Response<UsuarioResponseDto>

    @RequiereSesion
    @PUT("api/v1/usuarios/{id}")
    suspend fun actualizarUsuario(
        @Path("id") id: Long,
        @Body request: UsuarioUpdateRequest
    ): Response<UsuarioResponseDto>

    @RequiereSesion
    @PATCH("api/v1/usuarios/{id}/desactivar")
    suspend fun desactivarUsuario(@Path("id") id: Long): Response<Unit>

    @RequiereSesion
    @DELETE("api/v1/usuarios/{id}")
    suspend fun eliminarUsuario(@Path("id") id: Long): Response<Unit>
}
