package com.movix.app

import com.movix.app.model.Usuario
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.InterceptorSesion
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.RetrofitClient
import com.movix.app.remote.TokenManager
import com.movix.app.remote.UsuarioApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

class InterceptorSesionTest {
    @Test
    fun `solo se envia bearer en recursos protegidos y su 401 vence la sesion`() = runBlocking {
        val sesiones = TokenManager()
        val anterior = sesion("token-inicial")
        sesiones.iniciar(anterior)
        val api = api(sesiones) { solicitud ->
            if (solicitud.url.encodedPath == "/api/v1/auth/login") {
                assertNull(solicitud.header("Authorization"))
            } else {
                assertEquals("Bearer token-inicial", solicitud.header("Authorization"))
            }
            401
        }

        assertEquals(401, api.login(LoginRequest("prueba@example.com", "clave-ficticia")).code())
        assertSame(anterior, sesiones.estado.value)
        val rechazo = runCatching { api.listarUsuarios() }.exceptionOrNull() as? HttpException
        assertEquals(401, rechazo?.code())
        assertEquals(EstadoSesion.Vencida, sesiones.estado.value)
    }

    @Test
    fun `un 403 de un recurso administrativo revoca la sesion local`() = runBlocking {
        val sesiones = TokenManager()
        val anterior = sesion("token-inicial")
        sesiones.iniciar(anterior)
        val api = api(sesiones) { solicitud ->
            assertEquals("Bearer token-inicial", solicitud.header("Authorization"))
            403
        }

        assertEquals(403, api.desactivarUsuario(42).code())
        assertEquals(EstadoSesion.SinPermisos, sesiones.estado.value)
    }

    @Test
    fun `el 401 de una peticion anterior no invalida una nueva sesion con el mismo token`() = runBlocking {
        val sesiones = TokenManager()
        sesiones.iniciar(sesion("mismo-token"))
        val nueva = sesion("mismo-token")
        val api = api(sesiones) { solicitud ->
            assertEquals("Bearer mismo-token", solicitud.header("Authorization"))
            sesiones.limpiar()
            sesiones.iniciar(nueva)
            401
        }

        assertEquals(401, api.desactivarUsuario(42).code())
        assertSame(nueva, sesiones.estado.value)
    }

    @Test
    fun `delete exige bearer y 401 o 403 revocan la sesion del administrador`() = runBlocking {
        val sesiones = TokenManager()
        for ((codigo, motivo) in listOf(401 to EstadoSesion.Vencida, 403 to EstadoSesion.SinPermisos)) {
            sesiones.iniciar(sesion("token-prueba"))
            val api = api(sesiones) { solicitud ->
                assertEquals("DELETE", solicitud.method)
                assertEquals("/api/v1/usuarios/42", solicitud.url.encodedPath)
                assertEquals("Bearer token-prueba", solicitud.header("Authorization"))
                codigo
            }

            assertEquals(codigo, api.eliminarUsuario(42).code())
            assertEquals(motivo, sesiones.estado.value)
        }
    }

    @Test
    fun `la API configurada rechaza consultas administrativas sin sesion antes del transporte`() = runBlocking {
        assertEquals(EstadoSesion.SinSesion, TokenManager.compartido.estado.value)

        val rechazo = runCatching { RetrofitClient.usuarioApi.listarUsuarios() }.exceptionOrNull()

        assertEquals(IOException::class.java, rechazo?.javaClass)
        assertEquals("No hay una sesión activa para esta solicitud.", rechazo?.message)
        assertEquals(EstadoSesion.SinSesion, TokenManager.compartido.estado.value)
    }

    private fun sesion(token: String) = EstadoSesion.Autenticada(
        Usuario("1", "Admin de prueba", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR), token
    )

    @Test
    fun `una peticion en cola no toma el token de la cuenta que inicio sesion despues`() = runBlocking {
        val sesiones = TokenManager()
        sesiones.iniciar(sesion("token-viejo"))
        val nueva = sesion("token-nuevo")
        val api = api(sesiones, antesDeEnviar = { sesiones.iniciar(nueva) }) {
            error("Una solicitud de una sesión anterior no debe enviarse")
        }

        val error = runCatching { api.desactivarUsuario(42) }.exceptionOrNull()
        assertEquals(IOException::class.java, error?.javaClass)
        assertEquals("No hay una sesión activa para esta solicitud.", error?.message)
        assertSame(nueva, sesiones.estado.value)
    }

    private fun api(sesiones: TokenManager, antesDeEnviar: () -> Unit = {}, codigo: (Request) -> Int): UsuarioApi {
        val interceptor = InterceptorSesion(sesiones)
        val cliente = OkHttpClient.Builder()
            .addInterceptor { chain ->
                antesDeEnviar()
                chain.proceed(chain.request())
            }
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                val solicitud = chain.request()
                Response.Builder()
                    .request(solicitud)
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigo(solicitud))
                    .message("Respuesta de prueba")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://kaiju.test/")
            .callFactory(interceptor.asociarSesion(cliente))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(UsuarioApi::class.java)
    }
}
