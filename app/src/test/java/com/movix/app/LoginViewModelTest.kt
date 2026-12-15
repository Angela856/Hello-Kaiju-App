package com.movix.app

import com.movix.app.fakes.FakeUsuarioApi
import com.movix.app.fakes.respuestaHttpFallida
import com.movix.app.model.Usuario
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.TokenManager
import com.movix.app.remote.usuarioActivo
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.LoginResponse
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import com.movix.app.repository.UsuarioRepository
import com.movix.app.viewmodel.LoginViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val sesiones = TokenManager()
    private val token get() = (sesiones.estado.value as? EstadoSesion.Autenticada)?.token

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

    }

    @After
    fun tearDown() {

        Dispatchers.resetMain()
    }

    private fun crearFakeApiExitoso(): UsuarioApi = object : UsuarioApi {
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
                    token = "token-viewmodel-test",
                    tipo = "Bearer",
                    usuario = dto
                )
            )
        }

        override suspend fun consultarSesion(autorizacion: String) =
            Response.success(UsuarioResponseDto(1, "Angela Anhuaman (Admin)", "admin@kaiju.com", "ADMIN"))

        override suspend fun obtenerUsuario(id: Long) = error("Consulta inesperada")
        override suspend fun crearUsuario(request: UsuarioAltaRequest) = throw NotImplementedError()
        override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()
        override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) = throw NotImplementedError()
        override suspend fun desactivarUsuario(id: Long) = throw NotImplementedError()
        override suspend fun eliminarUsuario(id: Long) = error("Eliminación inesperada")
    }

    @Test
    fun `validarEIniciarSesion con campos vacios marca errores en formulario`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(repo, sesiones)

        viewModel.validarEIniciarSesion()

        val estado = viewModel.estadoFormulario.value
        assertNotNull(estado.errorCorreo)
        assertNotNull(estado.errorContrasenia)
        assertNull(sesiones.estado.value.usuarioActivo)
    }

    @Test
    fun `validarEIniciarSesion con formato de correo invalido muestra error de formato`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(repo, sesiones)

        viewModel.onCorreoChanged("correo-sin-dominio@")
        viewModel.onContraseniaChanged("clave-ficticia-unitaria-01")
        viewModel.validarEIniciarSesion()

        val estado = viewModel.estadoFormulario.value
        assertEquals("El formato del correo electrónico no es válido.", estado.errorCorreo)
        assertNull(viewModel.sesion.value.usuarioActivo)
    }

    @Test
    fun `validarEIniciarSesion exitoso guarda sesion y cerrarSesion la limpia`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(repo, sesiones)

        viewModel.onCorreoChanged("admin@kaiju.com")
        viewModel.onContraseniaChanged("clave-ficticia-unitaria-01")
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        assertEquals("", viewModel.estadoFormulario.value.contrasenia)
        assertEquals(Usuario.Rol.ADMINISTRADOR, viewModel.sesion.value.usuarioActivo?.rol)
        assertEquals("Angela Anhuaman (Admin)", sesiones.estado.value.usuarioActivo?.nombre)
        assertEquals("token-viewmodel-test", token)

        viewModel.cerrarSesion()
        assertNull(sesiones.estado.value.usuarioActivo)
        assertNull(token)
        assertNull(viewModel.sesion.value.usuarioActivo)
    }

    @Test
    fun `la contrasenia de tres caracteres impide el login y cuatro permiten enviarlo`() = runTest {
        val fakeApi = FakeUsuarioApi().apply {
            alIniciarSesion = { request ->
                Response.success(LoginResponse("token-limite", usuario = usuarioDto(request.correo, "VENDEDOR")))
            }
        }
        val viewModel = LoginViewModel(UsuarioRepository(fakeApi), sesiones)
        viewModel.onCorreoChanged("  prueba@example.com  ")
        viewModel.onContraseniaChanged("abc")
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        assertTrue(fakeApi.logins.isEmpty())
        assertNull(viewModel.estadoFormulario.value.errorCorreo)
        assertEquals("La contraseña debe tener al menos 4 caracteres.", viewModel.estadoFormulario.value.errorContrasenia)
        assertNull(token)

        viewModel.onContraseniaChanged("abcd")
        assertNull(viewModel.estadoFormulario.value.errorContrasenia)
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        assertEquals(LoginRequest("prueba@example.com", "abcd"), fakeApi.logins.single())
        assertEquals(Usuario.Rol.VENDEDOR, viewModel.sesion.value.usuarioActivo?.rol)
        assertEquals("token-limite", token)
    }

    @Test
    fun `credenciales incorrectas dejan el formulario sin sesion y pueden corregirse`() = runTest {
        val fakeApi = FakeUsuarioApi().apply { alIniciarSesion = { respuestaHttpFallida(401) } }
        val viewModel = LoginViewModel(UsuarioRepository(fakeApi), sesiones)


        enviarCredenciales(viewModel)
        advanceUntilIdle()

        val rechazado = viewModel.estadoFormulario.value
        assertEquals("Correo o contraseña incorrectos.", rechazado.errorCredenciales)
        assertNull(rechazado.errorCorreo)
        assertNull(rechazado.errorContrasenia)
        assertNull(viewModel.sesion.value.usuarioActivo)
        assertNull(sesiones.estado.value.usuarioActivo)
        assertNull(token)

        viewModel.onCorreoChanged("corregido@example.com")
        assertNull(viewModel.estadoFormulario.value.errorCredenciales)
        fakeApi.alIniciarSesion = { request ->
            Response.success(LoginResponse("token-reintento", usuario = usuarioDto(request.correo, "ADMIN")))
        }
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        assertEquals(listOf("prueba@example.com", "corregido@example.com"), fakeApi.logins.map { it.correo })
        assertEquals("corregido@example.com", viewModel.sesion.value.usuarioActivo?.correo)
        assertEquals("token-reintento", token)
    }

    @Test
    fun `el login presenta el mismo mensaje seguro de red con o sin detalle tecnico`() = runTest {
        val fakeApi = FakeUsuarioApi().apply { alIniciarSesion = { throw IOException("Red no disponible") } }
        val viewModel = LoginViewModel(UsuarioRepository(fakeApi), sesiones)

        enviarCredenciales(viewModel)
        advanceUntilIdle()
        assertEquals("Error al conectar con el servidor.", viewModel.estadoFormulario.value.errorCredenciales)
        assertNull(viewModel.sesion.value.usuarioActivo)

        fakeApi.alIniciarSesion = { throw IOException() }
        viewModel.onContraseniaChanged("otra-clave-ficticia")
        assertNull(viewModel.estadoFormulario.value.errorCredenciales)
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        assertEquals("Error al conectar con el servidor.", viewModel.estadoFormulario.value.errorCredenciales)
        assertEquals(2, fakeApi.logins.size)
        assertNull(sesiones.estado.value.usuarioActivo)
        assertNull(token)
    }

    @Test
    fun `el login muestra los rechazos del servidor para roles ajenos y errores HTTP`() = runTest {
        val fakeApi = FakeUsuarioApi()
        val viewModel = LoginViewModel(UsuarioRepository(fakeApi), sesiones)
        val casos = listOf(
            Response.success(LoginResponse("token-cliente", usuario = usuarioDto("prueba@example.com", "CLIENTE"))) to
                "Tu perfil no tiene acceso al sistema Kaiju.",
            respuestaHttpFallida<LoginResponse>(503) to "El servidor presenta problemas. Intenta más tarde."
        )

        casos.forEach { (respuesta, mensaje) ->
            fakeApi.alIniciarSesion = { respuesta }
            enviarCredenciales(viewModel)
            advanceUntilIdle()

            assertEquals(mensaje, viewModel.estadoFormulario.value.errorCredenciales)
            assertNull(viewModel.sesion.value.usuarioActivo)
            assertNull(sesiones.estado.value.usuarioActivo)
            assertNull(token)
        }
        assertEquals(casos.size, fakeApi.logins.size)
    }

    @Test
    fun `un token vacio o una cuenta inactiva no abre sesion`() = runTest {
        val api = FakeUsuarioApi()
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        val cuenta = usuarioDto("prueba@example.com", "ADMIN")
        val casos = listOf(
            LoginResponse("", usuario = cuenta) to "El servidor devolvió un token de sesión inválido.",
            LoginResponse(" \t ", usuario = cuenta) to "El servidor devolvió un token de sesión inválido.",
            LoginResponse(null, usuario = cuenta) to "El servidor devolvió un token de sesión inválido.",
            LoginResponse("ficticio", usuario = cuenta.copy(activo = false)) to "Tu cuenta está inactiva.",
            LoginResponse("ficticio", usuario = null) to "El servidor no devolvió los datos de la cuenta."
        )
        casos.forEach { (respuesta, mensaje) ->
            api.alIniciarSesion = { Response.success(respuesta) }
            enviarCredenciales(viewModel)
            advanceUntilIdle()

            assertEquals(EstadoSesion.SinSesion, viewModel.sesion.value)
            assertFalse(viewModel.estadoFormulario.value.autenticando)
            assertEquals(mensaje, viewModel.estadoFormulario.value.errorCredenciales)
        }
        assertEquals(casos.size, api.logins.size)
    }

    @Test
    fun `mientras autentica admite un solo intento y borra la contrasenia al iniciar sesion`() = runTest {
        val respuesta = CompletableDeferred<Response<LoginResponse>>()
        val api = FakeUsuarioApi().apply { alIniciarSesion = { respuesta.await() } }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)

        enviarCredenciales(viewModel)
        viewModel.validarEIniciarSesion()
        runCurrent()
        viewModel.validarEIniciarSesion()
        assertEquals(1, api.logins.size)
        assertTrue(viewModel.estadoFormulario.value.autenticando)
        assertEquals(EstadoSesion.SinSesion, viewModel.sesion.value)

        respuesta.complete(Response.success(LoginResponse("jwt-prueba", usuario = usuarioDto("prueba@example.com", "ADMIN"))))
        advanceUntilIdle()

        assertEquals("jwt-prueba", token)
        assertEquals("prueba@example.com", viewModel.sesion.value.usuarioActivo?.correo)
        assertEquals("", viewModel.estadoFormulario.value.contrasenia)
        assertFalse(viewModel.estadoFormulario.value.autenticando)
    }

    @Test
    fun `cerrar sesion cancela un intento pendiente y una respuesta tardia no reemplaza la nueva sesion`() = runTest {
        val retrasada = CompletableDeferred<Unit>()
        val api = FakeUsuarioApi().apply {
            alIniciarSesion = {
                withContext(NonCancellable) {
                    retrasada.await()
                    Response.success(LoginResponse("token-tardio", usuario = usuarioDto("viejo@example.com", "ADMIN")))
                }
            }
        }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        enviarCredenciales(viewModel)
        runCurrent()
        assertTrue(viewModel.estadoFormulario.value.autenticando)

        viewModel.cerrarSesion()
        assertEquals(EstadoSesion.SinSesion, viewModel.sesion.value)
        assertEquals("", viewModel.estadoFormulario.value.contrasenia)
        api.alIniciarSesion = { Response.success(LoginResponse("token-nuevo", usuario = usuarioDto("nuevo@example.com", "VENDEDOR"))) }
        enviarCredenciales(viewModel)
        runCurrent()
        retrasada.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, api.logins.size)
        assertEquals("nuevo@example.com", viewModel.sesion.value.usuarioActivo?.correo)
        assertEquals("token-nuevo", token)
        assertNull(viewModel.estadoFormulario.value.errorCredenciales)
    }

    @Test
    fun `un intento cancelado libera el formulario sin mostrar un error de credenciales`() = runTest {
        val api = FakeUsuarioApi().apply { alIniciarSesion = { throw CancellationException("Cancelación de prueba") } }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        enviarCredenciales(viewModel)
        advanceUntilIdle()

        assertEquals(EstadoSesion.SinSesion, viewModel.sesion.value)
        assertFalse(viewModel.estadoFormulario.value.autenticando)
        assertNull(viewModel.estadoFormulario.value.errorCredenciales)

        api.alIniciarSesion = { Response.success(LoginResponse("token-reintento", usuario = usuarioDto("prueba@example.com", "ENCARGADO"))) }
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()
        assertEquals(Usuario.Rol.ENCARGADO_INVENTARIO, viewModel.sesion.value.usuarioActivo?.rol)
    }

    @Test
    fun `login espera a me y aplica los permisos vigentes`() = runTest {
        val perfil = CompletableDeferred<Response<UsuarioResponseDto>>()
        val api = FakeUsuarioApi().apply {
            alIniciarSesion = { Response.success(LoginResponse("token-prueba", usuario = usuarioDto(it.correo, "ADMIN"))) }
            alConsultarSesion = { perfil.await() }
        }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)

        enviarCredenciales(viewModel)
        runCurrent()
        assertTrue(viewModel.estadoFormulario.value.autenticando)
        assertEquals(EstadoSesion.SinSesion, sesiones.estado.value)
        assertEquals(listOf("Bearer token-prueba"), api.verificaciones)

        perfil.complete(Response.success(usuarioDto("prueba@example.com", "VENDEDOR")))
        advanceUntilIdle()
        assertEquals(Usuario.Rol.VENDEDOR, sesiones.estado.value.usuarioActivo?.rol)
    }

    @Test
    fun `revalidar cierra una sesion vencida o con permisos distintos y conserva la sesion vigente`() = runTest {
        val api = FakeUsuarioApi()
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        val admin = usuarioDto("prueba@example.com", "ADMIN")
        val perfil = Usuario("1", admin.nombre, admin.correo, "", Usuario.Rol.ADMINISTRADOR)
        val casos = listOf(
            respuestaHttpFallida<UsuarioResponseDto>(401) to EstadoSesion.Vencida,
            respuestaHttpFallida<UsuarioResponseDto>(403) to EstadoSesion.SinPermisos,
            Response.success(admin.copy(rol = "VENDEDOR")) to EstadoSesion.SinPermisos,
            Response.success(admin.copy(rol = "CLIENTE")) to EstadoSesion.SinPermisos,
            Response.success(admin.copy(rol = "RECEPCIONISTA")) to EstadoSesion.SinPermisos,
            Response.success(admin.copy(activo = false)) to EstadoSesion.SinPermisos,
            Response.success(admin.copy(id = 42)) to EstadoSesion.Vencida
        )

        for ((respuesta, esperado) in casos) {
            val activa = EstadoSesion.Autenticada(perfil, "token-prueba")
            sesiones.iniciar(activa)
            api.alConsultarSesion = { respuesta }
            viewModel.revalidarSesion(activa)
            assertEquals(esperado, sesiones.estado.value)
        }

        val vigente = EstadoSesion.Autenticada(perfil, "token-prueba")
        sesiones.iniciar(vigente)
        api.alConsultarSesion = { Response.success(admin) }
        viewModel.revalidarSesion(vigente)
        assertSame(vigente, sesiones.estado.value)
        api.alConsultarSesion = { throw IOException("Servicio no disponible") }
        viewModel.revalidarSesion(vigente)
        assertEquals(EstadoSesion.Vencida, sesiones.estado.value)
    }

    @Test
    fun `el 401 tardio de me pertenece solo a la sesion consultada`() = runTest {
        val respuesta = CompletableDeferred<Response<UsuarioResponseDto>>()
        val api = FakeUsuarioApi().apply { alConsultarSesion = { respuesta.await() } }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        val perfil = Usuario("1", "Admin", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR)
        val anterior = EstadoSesion.Autenticada(perfil, "token-prueba")
        sesiones.iniciar(anterior)
        val revision = launch { viewModel.revalidarSesion(anterior) }
        runCurrent()

        val nueva = EstadoSesion.Autenticada(perfil, "token-prueba")
        sesiones.iniciar(nueva)
        respuesta.complete(respuestaHttpFallida(401))
        revision.join()

        assertSame(nueva, sesiones.estado.value)
    }

    @Test
    fun `una revalidacion cancelada se propaga y conserva la sesion activa`() = runTest {
        val cancelacion = CancellationException("Se abandonó la revalidación")
        val api = FakeUsuarioApi().apply { alConsultarSesion = { throw cancelacion } }
        val viewModel = LoginViewModel(UsuarioRepository(api), sesiones)
        val perfil = Usuario("1", "Admin de prueba", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR)
        val activa = EstadoSesion.Autenticada(perfil, "token-ficticio")
        sesiones.iniciar(activa)

        val error = runCatching { viewModel.revalidarSesion(activa) }.exceptionOrNull()

        assertSame(cancelacion, error)
        assertSame(activa, sesiones.estado.value)
        assertEquals(listOf("Bearer token-ficticio"), api.verificaciones)
    }

    private fun enviarCredenciales(viewModel: LoginViewModel) {
        viewModel.onCorreoChanged("prueba@example.com")
        viewModel.onContraseniaChanged("clave-ficticia")
        viewModel.validarEIniciarSesion()
    }

    private fun usuarioDto(correo: String, rol: String) = UsuarioResponseDto(1L, "Ana Prueba", correo, rol)
}
