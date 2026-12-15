package com.movix.app

import com.movix.app.fakes.FakeUsuarioApi
import com.movix.app.fakes.respuestaHttpFallida
import com.movix.app.model.Usuario
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.TokenManager
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.LoginResponse
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import com.movix.app.repository.UsuarioRepository
import com.movix.app.repository.ErrorAutenticacion
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class UsuarioRepositoryTest {

    @Test
    fun `autenticar devuelve el usuario y el JWT juntos y mapea ADMIN a ADMINISTRADOR`() = runBlocking {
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

            override suspend fun consultarSesion(autorizacion: String) =
                Response.success(usuarioDto(nombre = "Angela Anhuaman (Admin)"))

            override suspend fun obtenerUsuario(id: Long) = error("Consulta inesperada")

            override suspend fun crearUsuario(request: UsuarioAltaRequest) =
                throw NotImplementedError()

            override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()

            override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) =
                throw NotImplementedError()

            override suspend fun desactivarUsuario(id: Long) =
                throw NotImplementedError()

            override suspend fun eliminarUsuario(id: Long) =
                error("Eliminación inesperada")
        }

        val repository = UsuarioRepository(api = fakeApi)
        val sesion = repository.autenticar("admin@kaiju.com", "clave-ficticia-unitaria-02")
        val usuario = sesion?.usuario

        assertNotNull(usuario)
        assertEquals("1", usuario?.id)
        assertEquals("Angela Anhuaman (Admin)", usuario?.nombre)
        assertEquals(Usuario.Rol.ADMINISTRADOR, usuario?.rol)
        assertEquals("jwt-token-de-prueba-123", sesion?.token)
    }

    @Test
    fun `autenticar con 401 retorna null sin publicar credenciales de sesion`() = runBlocking {
        val fakeApi = object : UsuarioApi {
            override suspend fun login(request: LoginRequest): Response<LoginResponse> {
                val errorBody = """{"error":"Credenciales inválidas"}"""
                    .toResponseBody("application/json".toMediaType())
                return Response.error(401, errorBody)
            }

            override suspend fun consultarSesion(autorizacion: String) =
                Response.success(usuarioDto(nombre = "Angela Anhuaman (Admin)"))

            override suspend fun obtenerUsuario(id: Long) = error("Consulta inesperada")

            override suspend fun crearUsuario(request: UsuarioAltaRequest) =
                throw NotImplementedError()

            override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()

            override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) =
                throw NotImplementedError()

            override suspend fun desactivarUsuario(id: Long) =
                throw NotImplementedError()

            override suspend fun eliminarUsuario(id: Long) =
                error("Eliminación inesperada")
        }

        val repository = UsuarioRepository(api = fakeApi)
        val usuario = repository.autenticar("mal@kaiju.com", "wrongpass")

        assertNull(usuario)
    }

    @Test
    fun `obtenerTodos filtra perfiles ajenos y conserva cuentas inactivas de Kaiju`() = runBlocking {
        val fakeApi = FakeUsuarioApi().apply {
            alListar = {
                listOf(
                    usuarioDto(2, rol = "VENDEDOR"),
                    usuarioDto(3, rol = " encargado "),
                    usuarioDto(4, rol = "CLIENTE", activo = false),
                    usuarioDto(5, rol = "CLIENTE", activo = true),
                    usuarioDto(6, rol = " administrador ", activo = false),
                    usuarioDto(7, rol = "RECEPCIONISTA"),
                    usuarioDto(8, rol = "DESCONOCIDO")
                )
            }
        }
        val usuarios = UsuarioRepository(fakeApi).obtenerTodos()

        assertEquals(listOf("2", "3", "6"), usuarios.map { it.id })
        assertEquals(
            listOf(Usuario.Rol.VENDEDOR, Usuario.Rol.ENCARGADO_INVENTARIO, Usuario.Rol.ADMINISTRADOR),
            usuarios.map { it.rol }
        )
        assertEquals(listOf(true, true, false), usuarios.map { it.activo })
    }

    @Test
    fun `autenticar normaliza el correo y los alias de rol y conserva la contrasenia`() = runBlocking {
        val perfiles = mapOf(
            " vendedor " to Usuario.Rol.VENDEDOR,
            " ENCARGADO_INVENTARIO " to Usuario.Rol.ENCARGADO_INVENTARIO,
            " administrador " to Usuario.Rol.ADMINISTRADOR
        )
        val fakeApi = FakeUsuarioApi()
        val repository = UsuarioRepository(fakeApi)

        perfiles.forEach { (rolRemoto, rolEsperado) ->
            val token = "token-${rolEsperado.name}"
            fakeApi.alIniciarSesion = {
                Response.success(LoginResponse(token, usuario = usuarioDto(rol = rolRemoto)))
            }
            val sesion = repository.autenticar("  prueba@example.com  ", " clave-ficticia ")

            assertEquals(rolEsperado, sesion?.usuario?.rol)
            assertEquals("", sesion?.usuario?.contrasenia)
            assertEquals(token, sesion?.token)
        }
        assertEquals(List(perfiles.size) { LoginRequest("prueba@example.com", " clave-ficticia ") }, fakeApi.logins)
    }

    @Test
    fun `autenticar rechaza perfiles ajenos y un cuerpo vacio sin alterar la sesion vigente`() = runBlocking {
        val fakeApi = FakeUsuarioApi()
        val repository = UsuarioRepository(fakeApi)
        val anterior = EstadoSesion.Autenticada(Usuario("1", "Admin de prueba", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR), "token-anterior")
        val sesiones = TokenManager.compartido
        val casos = listOf(
            Response.success(LoginResponse("token-no-aceptado", usuario = usuarioDto(rol = "CLIENTE"))) to
                "Tu perfil no tiene acceso al sistema Kaiju.",
            Response.success<LoginResponse>(null) to "El servidor devolvió una respuesta vacía."
        )

        sesiones.iniciar(anterior)
        try {
            casos.forEach { (respuesta, mensaje) ->
                fakeApi.alIniciarSesion = { respuesta }
                val error = runCatching { repository.autenticar("prueba@example.com", "clave-ficticia") }.exceptionOrNull()

                assertTrue(error is ErrorAutenticacion)
                assertEquals(mensaje, error?.message)
                assertSame(anterior, sesiones.estado.value)
            }
        } finally {
            sesiones.limpiar()
        }
    }

    @Test
    fun `autenticar propaga un fallo de red sin interferir con el estado de sesion`() = runBlocking {
        val fallo = IOException("Sin conexión en la prueba")
        val fakeApi = FakeUsuarioApi().apply { alIniciarSesion = { throw fallo } }
        val antes = TokenManager.compartido.estado.value
        val error = runCatching { UsuarioRepository(fakeApi).autenticar("prueba@example.com", "clave-ficticia") }.exceptionOrNull()
        assertSame(fallo, error)
        assertSame(antes, TokenManager.compartido.estado.value)
    }

    @Test
    fun `crear administrador normaliza los datos y conserva la contrasenia enviada`() = runBlocking {
        val fakeApi = FakeUsuarioApi().apply {
            alRegistrar = { request -> Response.success(201, usuarioDto(nombre = request.nombre, correo = request.correo)) }
        }

        val usuario = UsuarioRepository(fakeApi).crear(
            "  Ana Prueba  ", " prueba@example.com ", " clave-ficticia ", Usuario.Rol.ADMINISTRADOR
        )

        assertEquals(UsuarioAltaRequest("Ana Prueba", "prueba@example.com", " clave-ficticia ", "ADMIN"), fakeApi.registros.single())
        assertEquals(Usuario("1", "Ana Prueba", "prueba@example.com", "", Usuario.Rol.ADMINISTRADOR), usuario)
    }

    @Test
    fun `crear y cambiar el perfil envian los tres roles canonicos`() = runBlocking {
        val fakeApi = FakeUsuarioApi().apply {
            alRegistrar = { datos -> Response.success(201, usuarioDto(rol = datos.rol)) }
            alActualizar = { id, datos -> Response.success(usuarioDto(id, rol = requireNotNull(datos.rol))) }
        }
        val repository = UsuarioRepository(fakeApi)
        val roles = mapOf(
            Usuario.Rol.ADMINISTRADOR to "ADMIN",
            Usuario.Rol.VENDEDOR to "VENDEDOR",
            Usuario.Rol.ENCARGADO_INVENTARIO to "ENCARGADO"
        )

        roles.forEach { (rol, canonico) ->
            assertEquals(rol, repository.crear("Ana", "prueba@example.com", "clave-ficticia", rol).rol)
            assertEquals(canonico, fakeApi.registros.last().rol)
            assertEquals(rol, repository.actualizar("1", "Ana", "prueba@example.com", rol).rol)
            assertEquals(canonico, fakeApi.actualizaciones.last().second.rol)
        }
    }

    @Test
    fun `actualizar y desactivar envian el id numerico y los datos esperados`() = runBlocking {
        val fakeApi = FakeUsuarioApi().apply {
            alActualizar = { id, datos -> Response.success(usuarioDto(id, datos.nombre, datos.correo, "VENDEDOR")) }
            alDesactivar = { Response.success<Unit>(204, null) }
        }
        val repository = UsuarioRepository(fakeApi)

        val actualizado = repository.actualizar("42", "  Nombre nuevo ", " nuevo@example.com  ")
        repository.desactivar("42")

        assertEquals(42L to UsuarioUpdateRequest("Nombre nuevo", "nuevo@example.com"), fakeApi.actualizaciones.single())
        assertEquals(Usuario("42", "Nombre nuevo", "nuevo@example.com", "", Usuario.Rol.VENDEDOR), actualizado)
        assertEquals(listOf(42L), fakeApi.desactivaciones)
    }

    @Test
    fun `actualizar y desactivar rechazan ids invalidos antes de llamar a la API`() = runBlocking {
        val fakeApi = FakeUsuarioApi()
        val repository = UsuarioRepository(fakeApi)
        val errores = listOf(
            runCatching { repository.actualizar("fuera-de-rango", "Ana", "prueba@example.com") }.exceptionOrNull(),
            runCatching { repository.desactivar("9223372036854775808") }.exceptionOrNull()
        )

        errores.forEach { error ->
            assertEquals(IllegalArgumentException::class.java, error?.javaClass)
            assertEquals("El identificador del usuario no es válido.", error?.message)
        }
        assertTrue(fakeApi.actualizaciones.isEmpty())
        assertTrue(fakeApi.desactivaciones.isEmpty())
    }

    @Test
    fun `crear y actualizar rechazan respuestas exitosas sin usuario y perfiles invalidos`() = runBlocking {
        val fakeApi = FakeUsuarioApi().apply {
            alRegistrar = { Response.success<UsuarioResponseDto>(201, null) }
            alActualizar = { _, _ -> Response.success(null) }
        }
        val repository = UsuarioRepository(fakeApi)
        val errorAlta = runCatching {
            repository.crear("Ana", "prueba@example.com", "clave-ficticia", Usuario.Rol.ADMINISTRADOR)
        }.exceptionOrNull()
        val errorEdicion = runCatching { repository.actualizar("1", "Ana", "prueba@example.com") }.exceptionOrNull()

        assertEquals(IllegalStateException::class.java, errorAlta?.javaClass)
        assertEquals("No se recibieron los datos del usuario creado.", errorAlta?.message)
        assertEquals(IllegalStateException::class.java, errorEdicion?.javaClass)
        assertEquals("No se recibieron los datos actualizados.", errorEdicion?.message)

        fakeApi.alActualizar = { _, _ -> Response.success(usuarioDto(rol = "DESCONOCIDO")) }
        val errorRol = runCatching { repository.actualizar("1", "Ana", "prueba@example.com") }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class.java, errorRol?.javaClass)
        assertEquals("El perfil recibido no pertenece al sistema Kaiju.", errorRol?.message)
    }

    @Test
    fun `las mutaciones comunican errores HTTP con el mensaje correspondiente`() = runBlocking {
        val fakeApi = FakeUsuarioApi()
        val repository = UsuarioRepository(fakeApi)
        val erroresAlta = mapOf(
            400 to "Los datos ingresados no son válidos.",
            409 to "Hay un conflicto con los datos de la cuenta. El correo podría estar registrado.",
            422 to "No se pudieron procesar los datos ingresados."
        )
        val erroresEdicion = mapOf(
            401 to "Tu sesión no es válida. Vuelve a iniciar sesión.",
            403 to "No tienes permisos para realizar esta operación."
        )
        val erroresDesactivacion = mapOf(
            404 to "No se encontró el usuario solicitado.",
            418 to "Ocurrió un error en la solicitud (HTTP 418).",
            500 to "El servidor presenta problemas. Intenta más tarde.",
            599 to "El servidor presenta problemas. Intenta más tarde."
        )

        erroresAlta.forEach { (codigo, mensaje) ->
            fakeApi.alRegistrar = { respuestaHttpFallida(codigo) }
            val error = runCatching {
                repository.crear("Ana", "prueba@example.com", "clave-ficticia", Usuario.Rol.ADMINISTRADOR)
            }.exceptionOrNull()
            assertEquals("HTTP $codigo", IllegalStateException::class.java, error?.javaClass)
            assertEquals("HTTP $codigo", mensaje, error?.message)
        }
        erroresEdicion.forEach { (codigo, mensaje) ->
            fakeApi.alActualizar = { _, _ -> respuestaHttpFallida(codigo) }
            val error = runCatching { repository.actualizar("1", "Ana", "prueba@example.com") }.exceptionOrNull()
            assertEquals("HTTP $codigo", IllegalStateException::class.java, error?.javaClass)
            assertEquals("HTTP $codigo", mensaje, error?.message)
        }
        erroresDesactivacion.forEach { (codigo, mensaje) ->
            fakeApi.alDesactivar = { respuestaHttpFallida(codigo) }
            val error = runCatching { repository.desactivar("1") }.exceptionOrNull()
            assertEquals("HTTP $codigo", IllegalStateException::class.java, error?.javaClass)
            assertEquals("HTTP $codigo", mensaje, error?.message)
        }
    }

    @Test
    fun `una cuenta ajena o que ya no existe queda excluida incluso si se intenta modificar por id`() = runBlocking {
        val fake = FakeUsuarioApi()
        val repository = UsuarioRepository(fake)
        for (rol in listOf("CLIENTE", "RECEPCIONISTA", "DESCONOCIDO")) {
            fake.alObtener = { Response.success(usuarioDto(it, rol = rol)) }
            assertTrue(runCatching { repository.actualizar("42", "Ana", "ana@example.test", Usuario.Rol.VENDEDOR) }.isFailure)
            assertTrue(runCatching { repository.desactivar("42") }.isFailure)
        }
        fake.alObtener = { respuestaHttpFallida(404) }
        assertEquals("No se encontró el usuario solicitado.", runCatching { repository.desactivar("42") }.exceptionOrNull()?.message)
        assertTrue(fake.actualizaciones.isEmpty())
        assertTrue(fake.desactivaciones.isEmpty())
    }

    @Test
    fun `eliminar impide modificar cuentas ajenas y la del administrador`() = runBlocking {
        val api = FakeUsuarioApi().apply {
            alObtener = { id -> Response.success(usuarioDto(id, rol = "CLIENTE")) }
        }
        val repository = UsuarioRepository(api)

        val propia = runCatching { repository.eliminar("01", "1") }.exceptionOrNull()
        assertEquals("No puedes eliminar tu propia cuenta.", propia?.message)
        assertTrue(api.consultasPorId.isEmpty())

        val ajena = runCatching { repository.eliminar("42", "1") }.exceptionOrNull()
        assertEquals("El perfil recibido no pertenece al sistema Kaiju.", ajena?.message)
        assertEquals(listOf(42L), api.consultasPorId)
        assertTrue(api.eliminaciones.isEmpty())
        assertTrue(api.desactivaciones.isEmpty())
    }

    @Test
    fun `eliminar exige confirmacion 204 y vuelve a comprobar el permiso antes del delete`() = runBlocking {
        val api = FakeUsuarioApi().apply {
            alObtener = { id -> Response.success(usuarioDto(id, rol = "VENDEDOR", activo = false)) }
            alEliminar = { Response.success(202, Unit) }
        }
        val repository = UsuarioRepository(api)
        val revocacion = runCatching {
            repository.eliminar("42", "1") { error("Permiso revocado") }
        }.exceptionOrNull()
        assertEquals("Permiso revocado", revocacion?.message)
        assertTrue(api.eliminaciones.isEmpty())

        val aceptada = runCatching { repository.eliminar("42", "1") }.exceptionOrNull()
        assertEquals("El servidor no confirmó la eliminación de la cuenta.", aceptada?.message)
        assertEquals(listOf(42L), api.eliminaciones)
        assertTrue(api.desactivaciones.isEmpty())
    }

    @Test
    fun `login rechaza el perfil activo de otra cuenta devuelto por me`() = runBlocking {
        val api = FakeUsuarioApi().apply {
            alIniciarSesion = {
                Response.success(LoginResponse("token-de-prueba", usuario = usuarioDto(1, rol = "ADMIN")))
            }
            alConsultarSesion = { Response.success(usuarioDto(2, rol = "ADMIN")) }
        }
        val fallo = runCatching {
            UsuarioRepository(api).autenticar("cuenta@example.test", "clave-ficticia-unitaria")
        }.exceptionOrNull()

        assertTrue(fallo is ErrorAutenticacion)
        assertEquals("El servidor devolvió una identidad de sesión distinta.", fallo?.message)
        assertEquals(listOf("Bearer token-de-prueba"), api.verificaciones)
        assertEquals(0, api.consultas)
    }

    @Test
    fun `si la consulta por id devuelve otra cuenta se bloquean todas las mutaciones`() = runBlocking {
        val api = FakeUsuarioApi().apply {
            alObtener = { Response.success(usuarioDto(43, rol = "VENDEDOR")) }
        }
        val repositorio = UsuarioRepository(api)
        val acciones: List<suspend () -> Unit> = listOf(
            { repositorio.actualizar("42", "Nombre de prueba", "ficha@example.test") },
            { repositorio.desactivar("42") },
            { repositorio.eliminar("42", "1") }
        )

        for (accion in acciones) {
            val fallo = runCatching { accion() }.exceptionOrNull()
            assertTrue(fallo is IllegalStateException)
            assertEquals("El servidor devolvió un usuario distinto al solicitado.", fallo?.message)
        }

        assertEquals(listOf(42L, 42L, 42L), api.consultasPorId)
        assertTrue(api.actualizaciones.isEmpty())
        assertTrue(api.desactivaciones.isEmpty())
        assertTrue(api.eliminaciones.isEmpty())
    }

    private fun usuarioDto(
        id: Long = 1,
        nombre: String = "Ana Prueba",
        correo: String = "prueba@example.com",
        rol: String = "ADMIN",
        activo: Boolean = true
    ) = UsuarioResponseDto(id, nombre, correo, rol, activo)
}
