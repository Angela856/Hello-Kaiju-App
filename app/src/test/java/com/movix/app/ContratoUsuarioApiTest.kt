package com.movix.app

import com.google.gson.JsonParser
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.UsuarioUpdateRequest
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ContratoUsuarioApiTest {
    @Test
    fun `retrofit usa las rutas v1 y serializa los campos requeridos y opcionales`() = runBlocking {
        val solicitudes = mutableListOf<Request>()
        val perfil = """{"id":42,"nombre":"Ana","correo":"ana@example.test","rol":"ENCARGADO","activo":false}"""
        val cliente = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            solicitudes.add(request)
            val respuesta = when {
                request.url.encodedPath.endsWith("/auth/login") ->
                    """{"token":"ficticio","tipo":"Bearer","usuario":$perfil}"""
                request.method == "GET" && request.url.encodedPath.endsWith("/usuarios") -> "[$perfil]"
                else -> perfil
            }
            val codigo = when (request.method) {
                "PATCH", "DELETE" -> 204
                "POST" -> if (request.url.encodedPath.endsWith("/usuarios")) 201 else 200
                else -> 200
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(codigo).message("Respuesta de prueba")
                .body((if (codigo == 204) "" else respuesta).toResponseBody())
                .build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://kaiju.test/").client(cliente)
            .addConverterFactory(GsonConverterFactory.create()).build().create(UsuarioApi::class.java)

        val login = api.login(LoginRequest("ana@example.test", "clave-ficticia")).body()
        assertEquals("Bearer", login?.tipo)
        assertEquals(false, login?.usuario?.activo)
        assertEquals("ENCARGADO", api.consultarSesion("Bearer ficticio").body()?.rol)
        assertEquals(42L, api.listarUsuarios().single().id)
        assertEquals(42L, api.obtenerUsuario(42).body()?.id)
        assertEquals(201, api.crearUsuario(UsuarioAltaRequest("Ana", "ana@example.test", "clave-ficticia", "VENDEDOR")).code())
        api.actualizarUsuario(42, UsuarioUpdateRequest("Ana", "ana@example.test", "ENCARGADO"))
        api.actualizarUsuario(42, UsuarioUpdateRequest("Ana", "ana@example.test"))
        assertEquals(204, api.desactivarUsuario(42).code())
        val eliminacion = api.eliminarUsuario(42)
        assertEquals(204, eliminacion.code())
        assertNull(eliminacion.body())

        assertEquals(listOf(
            "POST /api/v1/auth/login", "GET /api/v1/auth/me", "GET /api/v1/usuarios",
            "GET /api/v1/usuarios/42", "POST /api/v1/usuarios", "PUT /api/v1/usuarios/42",
            "PUT /api/v1/usuarios/42", "PATCH /api/v1/usuarios/42/desactivar", "DELETE /api/v1/usuarios/42"
        ), solicitudes.map { "${it.method} ${it.url.encodedPath}" })
        assertNull(solicitudes[0].header("Authorization"))
        assertEquals("Bearer ficticio", solicitudes[1].header("Authorization"))
        assertEquals(setOf("correo", "password"), json(solicitudes[0]).keySet())

        val alta = json(solicitudes[4])
        assertEquals(setOf("nombre", "correo", "password", "rol"), alta.keySet())
        assertEquals("VENDEDOR", alta["rol"].asString)

        val edicion = json(solicitudes[5])
        assertEquals(setOf("nombre", "correo", "rol"), edicion.keySet())
        assertEquals("ENCARGADO", edicion["rol"].asString)
        assertFalse(edicion.has("password"))
        assertEquals(setOf("nombre", "correo"), json(solicitudes[6]).keySet())
        assertNull(solicitudes.last().body)
        assertNull(solicitudes.last().url.query)
    }

    private fun json(request: Request) = Buffer().let { buffer ->
        requireNotNull(request.body).writeTo(buffer)
        JsonParser.parseString(buffer.readUtf8()).asJsonObject
    }
}
