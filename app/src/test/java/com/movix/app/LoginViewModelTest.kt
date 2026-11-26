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
import com.movix.app.viewmodel.LoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        TokenManager.limpiar()
        LoginViewModel.SesionActual.usuarioLogueado = null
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

        override suspend fun registrarCliente(request: RegistroUsuarioRequest) = throw NotImplementedError()
        override suspend fun registrarAdmin(request: RegistroUsuarioRequest) = throw NotImplementedError()
        override suspend fun listarUsuarios(): List<UsuarioResponseDto> = emptyList()
        override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) = throw NotImplementedError()
        override suspend fun desactivarUsuario(id: Long) = throw NotImplementedError()
    }

    @Test
    fun `validarEIniciarSesion con campos vacios marca errores en formulario`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(usuarioRepository = repo)

        viewModel.validarEIniciarSesion()

        val estado = viewModel.estadoFormulario.value
        assertNotNull(estado.errorCorreo)
        assertNotNull(estado.errorContrasenia)
        assertNull(LoginViewModel.SesionActual.usuarioLogueado)
    }

    @Test
    fun `validarEIniciarSesion con formato de correo invalido muestra error de formato`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(usuarioRepository = repo)

        viewModel.onCorreoChanged("correo-sin-dominio@")
        viewModel.onContraseniaChanged("admin123")
        viewModel.validarEIniciarSesion()

        val estado = viewModel.estadoFormulario.value
        assertEquals("El formato del correo electrónico no es válido.", estado.errorCorreo)
        assertNull(estado.usuarioSeleccionado)
    }

    @Test
    fun `validarEIniciarSesion exitoso guarda sesion y cerrarSesion la limpia`() = runTest {
        val repo = UsuarioRepository(api = crearFakeApiExitoso())
        val viewModel = LoginViewModel(usuarioRepository = repo)

        viewModel.onCorreoChanged("admin@kaiju.com")
        viewModel.onContraseniaChanged("admin123")
        viewModel.validarEIniciarSesion()
        advanceUntilIdle()

        val estadoLogueado = viewModel.estadoFormulario.value
        assertEquals(Usuario.Rol.ADMINISTRADOR, estadoLogueado.usuarioSeleccionado?.rol)
        assertEquals("Angela Anhuaman (Admin)", LoginViewModel.SesionActual.usuarioLogueado?.nombre)
        assertEquals("token-viewmodel-test", TokenManager.token)

        viewModel.cerrarSesion()
        assertNull(LoginViewModel.SesionActual.usuarioLogueado)
        assertNull(TokenManager.token)
        assertNull(viewModel.estadoFormulario.value.usuarioSeleccionado)
    }
}