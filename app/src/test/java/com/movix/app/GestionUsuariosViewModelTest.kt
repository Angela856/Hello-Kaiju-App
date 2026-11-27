package com.movix.app

import com.movix.app.remote.LoginRequest
import com.movix.app.remote.RegistroUsuarioRequest
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import com.movix.app.repository.UsuarioRepository
import com.movix.app.viewmodel.GestionUsuariosViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class GestionUsuariosViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `guardar una vez conserva la contrasenia y espera la recarga`() = runTest {
        val api = UsuarioApiParaPrueba()
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api))
        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals(1, api.consultas)

        viewModel.abrirDialogoCrear()
        viewModel.onNombreChange("Ana")
        viewModel.onCorreoChange("ana@example.com")
        viewModel.onContraseniaChange("  clave123  ")
        viewModel.guardarUsuario()
        viewModel.guardarUsuario()
        runCurrent()

        viewModel.guardarUsuario()
        viewModel.cerrarDialogo()
        viewModel.abrirDialogoCrear()
        runCurrent()

        assertTrue(viewModel.estado.value.mostrarDialogo)
        assertEquals("Ana", viewModel.estado.value.nombreInput)
        assertEquals(listOf("  clave123  "), api.contraseniasEnviadas)

        api.guardado.complete(Unit)
        runCurrent()
        assertFalse(viewModel.estado.value.mostrarDialogo)
        assertEquals("", viewModel.estado.value.contraseniaInput)
        assertTrue(viewModel.estado.value.cargando)

        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals(2, api.consultas)

        api.recarga.complete(Unit)
        runCurrent()
        assertFalse(viewModel.estado.value.cargando)
        assertEquals("Ana", viewModel.estado.value.usuarios.single().nombre)
    }

    @Test
    fun `una contrasenia en blanco se rechaza y cancelar limpia el campo`() = runTest {
        val api = UsuarioApiParaPrueba()
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api))
        runCurrent()

        viewModel.abrirDialogoCrear()
        viewModel.onNombreChange("Ana")
        viewModel.onCorreoChange("ana@example.com")
        viewModel.onContraseniaChange("        ")
        viewModel.guardarUsuario()
        runCurrent()

        assertTrue(api.contraseniasEnviadas.isEmpty())
        assertTrue(viewModel.estado.value.error.orEmpty().isNotEmpty())

        viewModel.cerrarDialogo()
        assertEquals("", viewModel.estado.value.contraseniaInput)
    }

    private class UsuarioApiParaPrueba : UsuarioApi {
        val guardado = CompletableDeferred<Unit>()
        val recarga = CompletableDeferred<Unit>()
        val contraseniasEnviadas = mutableListOf<String>()
        var consultas = 0
            private set
        private val usuario = UsuarioResponseDto(1L, "Ana", "ana@example.com", "CLIENTE", true)

        override suspend fun listarUsuarios(): List<UsuarioResponseDto> {
            consultas++
            if (consultas == 1) return emptyList()
            recarga.await()
            return listOf(usuario)
        }

        override suspend fun registrarCliente(request: RegistroUsuarioRequest): Response<UsuarioResponseDto> {
            contraseniasEnviadas.add(request.password)
            guardado.await()
            return Response.success(usuario)
        }

        override suspend fun login(request: LoginRequest) = throw NotImplementedError()
        override suspend fun registrarAdmin(request: RegistroUsuarioRequest) = throw NotImplementedError()
        override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) = throw NotImplementedError()
        override suspend fun desactivarUsuario(id: Long) = throw NotImplementedError()
    }
}
