package com.movix.app.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface UsuarioApi {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/auth/registro")
    suspend fun registrarCliente(@Body request: RegistroUsuarioRequest): Response<UsuarioResponseDto>

    @POST("api/auth/admin/registro")
    suspend fun registrarAdmin(@Body request: RegistroUsuarioRequest): Response<UsuarioResponseDto>

    @GET("api/usuarios")
    suspend fun listarUsuarios(): List<UsuarioResponseDto>

    @PUT("api/usuarios/{id}")
    suspend fun actualizarUsuario(
        @Path("id") id: Long,
        @Body request: UsuarioUpdateRequest
    ): Response<UsuarioResponseDto>

    @PATCH("api/usuarios/{id}/desactivar")
    suspend fun desactivarUsuario(@Path("id") id: Long): Response<Unit>
}