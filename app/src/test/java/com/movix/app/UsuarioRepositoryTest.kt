package com.movix.app

import com.movix.app.model.Usuario
import com.movix.app.remote.TokenManager
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.LoginResponse
import com.movix.app.remote.RegistroUsuarioRequest
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class UsuarioRepositoryTest {

    @Before
    fun setUp() {
        TokenManager.limpiar()
    }

    @Test
    fun `autenticar exitoso guarda el token JWT y mapea ADMIN a ADMINISTRADOR`() = runBlocking {
        val fakeApi = object : UsuarioApi {
            override suspend fun login(request: LoginRequest): Response<LoginResponse> {
                val dto = UsuarioResponseDto(
                    id = 1L,
                    nombre = "Angela Anhuaman (Admin)",
                    correo = request.correo,
                    rol = "ADMIN",
                    activo = true
                )
                return Response.success(
                    LoginResponse(
                        token = "jwt-token-de-prueba-123",
                        tipo = "Bearer",
                        usuario = dto
                    )
                )
            }

            override suspend fun registrarCliente(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun registrarAdmin(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()

            override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) =
                throw NotImplementedError()

            override suspend fun desactivarUsuario(id: Long) =
                throw NotImplementedError()
        }

        val repository = UsuarioRepository(api = fakeApi)
        val usuario = repository.autenticar("admin@kaiju.com", "admin123")

        assertNotNull(usuario)
        assertEquals("1", usuario?.id)
        assertEquals("Angela Anhuaman (Admin)", usuario?.nombre)
        assertEquals(Usuario.Rol.ADMINISTRADOR, usuario?.rol)
        assertEquals("jwt-token-de-prueba-123", TokenManager.token)
    }

    @Test
    fun `autenticar con 401 retorna null y limpia el token`() = runBlocking {
        TokenManager.token = "token-viejo"

        val fakeApi = object : UsuarioApi {
            override suspend fun login(request: LoginRequest): Response<LoginResponse> {
                val errorBody = """{"error":"Credenciales inválidas"}"""
                    .toResponseBody("application/json".toMediaType())
                return Response.error(401, errorBody)
            }

            override suspend fun registrarCliente(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun registrarAdmin(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()

            override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) =
                throw NotImplementedError()

            override suspend fun desactivarUsuario(id: Long) =
                throw NotImplementedError()
        }

        val repository = UsuarioRepository(api = fakeApi)
        val usuario = repository.autenticar("mal@kaiju.com", "wrongpass")

        assertNull(usuario)
        assertNull(TokenManager.token)
    }

    @Test
    fun `obtenerTodos filtra inactivos y mapea roles de Kaiju`() = runBlocking {
        val fakeApi = object : UsuarioApi {
            override suspend fun login(request: LoginRequest) = throw NotImplementedError()
            override suspend fun registrarCliente(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun registrarAdmin(request: RegistroUsuarioRequest) =
                throw NotImplementedError()

            override suspend fun listarUsuarios(): List<UsuarioResponseDto> = listOf(
                UsuarioResponseDto(2L, "Charlie Gonzalez (Ventas)", "ventas@kaiju.com", "CLIENTE", activo = true),
                UsuarioResponseDto(3L, "Marta Torres (Bodega)", "bodega@kaiju.com", "ENCARGADO_INVENTARIO", activo = true),
                UsuarioResponseDto(4L, "Inactivo", "inactivo@kaiju.com", "CLIENTE", activo = false)
            )

            override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) =
                throw NotImplementedError()

            override suspend fun desactivarUsuario(id: Long) =
                throw NotImplementedError()
        }

        val repository = UsuarioRepository(api = fakeApi)
        val lista = repository.obtenerTodos()

        assertEquals(2, lista.size)
        assertEquals(Usuario.Rol.VENDEDOR, lista[0].rol)
        assertEquals(Usuario.Rol.ENCARGADO_INVENTARIO, lista[1].rol)
    }
}