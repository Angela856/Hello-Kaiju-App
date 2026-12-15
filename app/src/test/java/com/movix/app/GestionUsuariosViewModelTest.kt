package com.movix.app

import com.movix.app.fakes.FakeUsuarioApi
import com.movix.app.fakes.respuestaHttpFallida
import com.movix.app.model.Usuario
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.TokenManager
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.UsuarioAltaRequest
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class GestionUsuariosViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sesiones = TokenManager()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        sesiones.iniciar(EstadoSesion.Autenticada(Usuario("1", "Admin de prueba", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR), "token-prueba"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `guardar una vez conserva la contrasenia y espera la recarga`() = runTest {
        val api = UsuarioApiParaPrueba()
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals(1, api.consultas)

        viewModel.abrirDialogoCrear()
        viewModel.onNombreChange("Ana")
        viewModel.onCorreoChange("ana@example.com")
        viewModel.onContraseniaChange("  clave123  ")
        viewModel.onRolChange(Usuario.Rol.ADMINISTRADOR)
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
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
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

    @Test
    fun `el listado ordena por nombre y combina busqueda perfil y estado`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = {
                listOf(
                    usuarioDto(104, "Zoe Soto", "ventas@example.com", "VENDEDOR"),
                    usuarioDto(53, "marta Ruiz", "bodega@example.com", "ENCARGADO"),
                    usuarioDto(22, "Ana Ruiz", "ventas-baja@example.com", "VENDEDOR", activo = false)
                )
            }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()

        assertEquals(listOf("22", "53", "104"), viewModel.estado.value.usuarios.map { it.id })
        assertEquals(3, viewModel.estado.value.totalUsuarios)
        assertEquals(2, viewModel.estado.value.totalActivos)
        assertEquals(1, viewModel.estado.value.totalInactivos)
        assertEquals(Usuario.Rol.entries.toList(), viewModel.estado.value.perfilesDisponibles)
        assertFalse(viewModel.estado.value.hayFiltros)

        viewModel.onBusquedaChange("  rUiZ  ")
        assertEquals(listOf("22", "53"), viewModel.estado.value.usuariosFiltrados.map { it.id })
        viewModel.onBusquedaChange("ventas")
        assertEquals(listOf("22", "104"), viewModel.estado.value.usuariosFiltrados.map { it.id })
        viewModel.onBusquedaChange("53")
        assertEquals("53", viewModel.estado.value.usuariosFiltrados.single().id)

        viewModel.onBusquedaChange("ruiz")
        viewModel.onFiltroRolChange(Usuario.Rol.VENDEDOR)
        viewModel.onFiltroActivoChange(false)
        assertEquals("22", viewModel.estado.value.usuariosFiltrados.single().id)
        viewModel.onFiltroActivoChange(true)
        assertEquals(0, viewModel.estado.value.totalResultados)
        viewModel.limpiarBusqueda()
        assertTrue(viewModel.estado.value.hayFiltros)
        assertEquals("104", viewModel.estado.value.usuariosFiltrados.single().id)
        viewModel.alternarFiltroRol(Usuario.Rol.VENDEDOR)
        assertNull(viewModel.estado.value.filtroRol)
        assertEquals(2, viewModel.estado.value.totalResultados)
        viewModel.alternarFiltroRol(Usuario.Rol.ENCARGADO_INVENTARIO)
        assertEquals("53", viewModel.estado.value.usuariosFiltrados.single().id)
        viewModel.limpiarFiltros()
        assertFalse(viewModel.estado.value.hayFiltros)
        assertEquals(3, viewModel.estado.value.totalResultados)
    }

    @Test
    fun `el alta valida nombre correo y contrasenia antes de aceptar los valores limite`() = runTest {
        var usuarios = emptyList<UsuarioResponseDto>()
        val api = FakeUsuarioApi().apply {
            alListar = { usuarios }
            alRegistrar = { request ->
                val creado = usuarioDto(1, request.nombre, request.correo, "ADMIN")
                usuarios = listOf(creado)
                Response.success(201, creado)
            }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        viewModel.abrirDialogoCrear()

        for (nombreInvalido in listOf("   ", "A".repeat(101))) {
            viewModel.onNombreChange(nombreInvalido)
            viewModel.guardarUsuario()
            assertEquals("Ingresa un nombre válido (máx. 100 caracteres).", viewModel.estado.value.error)
            assertTrue(viewModel.estado.value.mostrarDialogo)
        }

        val nombreLimite = "A".repeat(100)
        viewModel.onNombreChange(" $nombreLimite ")
        assertNull(viewModel.estado.value.error)
        val correoLimite = "${"a".repeat(64)}@${"b".repeat(63)}.${"c".repeat(63)}.${"d".repeat(58)}.cl"
        assertEquals(254, correoLimite.length)
        for (correoInvalido in listOf(" ", "prueba@example", correoLimite + "l")) {
            viewModel.onCorreoChange(correoInvalido)
            viewModel.guardarUsuario()
            assertEquals("Ingresa un correo electrónico válido (máx. 254 caracteres).", viewModel.estado.value.error)
        }

        viewModel.onCorreoChange(" $correoLimite ")
        viewModel.onContraseniaChange("1234567")
        viewModel.guardarUsuario()
        runCurrent()
        assertEquals("Ingresa una contraseña válida de al menos 8 caracteres.", viewModel.estado.value.error)
        assertTrue(api.registros.isEmpty())
        assertFalse(viewModel.estado.value.cargando)

        val claveLimite = "á".repeat(36)
        viewModel.onContraseniaChange(claveLimite + "a")
        viewModel.guardarUsuario()
        assertEquals("La contraseña admite hasta 72 bytes en UTF-8.", viewModel.estado.value.error)

        viewModel.onContraseniaChange(claveLimite)
        viewModel.guardarUsuario()
        assertEquals("Selecciona un perfil.", viewModel.estado.value.error)
        assertTrue(api.registros.isEmpty())

        viewModel.onRolChange(Usuario.Rol.ADMINISTRADOR)
        viewModel.guardarUsuario()
        runCurrent()

        assertEquals(UsuarioAltaRequest(nombreLimite, correoLimite, claveLimite, "ADMIN"), api.registros.single())
        assertEquals("Usuario '$nombreLimite' creado correctamente.", viewModel.estado.value.mensaje)
        assertEquals(nombreLimite, viewModel.estado.value.usuarios.single().nombre)
        assertFalse(viewModel.estado.value.mostrarDialogo)
        assertNull(viewModel.estado.value.error)
    }

    @Test
    fun `crear exige seleccionar perfil y editar carga el perfil existente`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(usuarioDto(8, "Luis Pérez", "vendedor@example.com", "VENDEDOR")) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val vendedor = viewModel.estado.value.usuarios.single()

        viewModel.onRolChange(Usuario.Rol.VENDEDOR)
        viewModel.guardarUsuario()
        assertNull(viewModel.estado.value.error)
        viewModel.abrirDialogoCrear()
        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals(1, api.consultas)
        assertNull(viewModel.estado.value.rolInput)
        viewModel.onRolChange(Usuario.Rol.VENDEDOR)
        assertEquals(Usuario.Rol.VENDEDOR, viewModel.estado.value.rolInput)
        assertNull(viewModel.estado.value.error)

        viewModel.abrirDialogoEditar(vendedor)
        assertTrue(viewModel.estado.value.esEdicion)
        assertEquals(vendedor.nombre, viewModel.estado.value.nombreInput)
        assertEquals(vendedor.correo, viewModel.estado.value.correoInput)
        assertEquals(Usuario.Rol.VENDEDOR, viewModel.estado.value.rolInput)
        viewModel.onRolChange(Usuario.Rol.ADMINISTRADOR)
        assertEquals(Usuario.Rol.ADMINISTRADOR, viewModel.estado.value.rolInput)
        viewModel.onNombreChange("Borrador descartado")
        viewModel.cerrarDialogo()
        runCurrent()

        assertFalse(viewModel.estado.value.mostrarDialogo)
        assertFalse(viewModel.estado.value.esEdicion)
        assertEquals("", viewModel.estado.value.nombreInput)
        assertEquals("", viewModel.estado.value.correoInput)
        assertEquals(vendedor, viewModel.estado.value.usuarios.single())
        assertTrue(api.registros.isEmpty())
        assertTrue(api.actualizaciones.isEmpty())
    }

    @Test
    fun `editar actualiza la cuenta sin contrasenia y conserva el exito si falla la recarga`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = {
                listOf(
                    usuarioDto(3, "Zoe Prueba", "antes@example.com", "VENDEDOR"),
                    usuarioDto(2, "Beatriz Prueba", "beatriz@example.com", "ADMIN")
                )
            }
            alActualizar = { id, request -> Response.success(usuarioDto(id, request.nombre, request.correo, "VENDEDOR")) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val recarga = CompletableDeferred<List<UsuarioResponseDto>>()
        api.alListar = { recarga.await() }

        viewModel.abrirDialogoEditar(viewModel.estado.value.usuarios.first { it.id == "3" })
        viewModel.onNombreChange("  Ana Prueba ")
        viewModel.onCorreoChange(" nueva@example.com ")
        viewModel.guardarUsuario()
        assertTrue(viewModel.estado.value.cargando)
        runCurrent()

        assertEquals(3L to UsuarioUpdateRequest("Ana Prueba", "nueva@example.com"), api.actualizaciones.single())
        assertEquals(listOf("Ana Prueba", "Beatriz Prueba"), viewModel.estado.value.usuarios.map { it.nombre })
        assertFalse(viewModel.estado.value.mostrarDialogo)
        assertTrue(viewModel.estado.value.cargando)
        recarga.completeExceptionally(IOException("Red de prueba interrumpida"))
        runCurrent()

        assertFalse(viewModel.estado.value.cargando)
        assertEquals("Usuario 'Ana Prueba' actualizado correctamente.", viewModel.estado.value.mensaje)
        assertEquals("No se pudo conectar con el servidor. Intenta más tarde.", viewModel.estado.value.error)
        assertEquals("nueva@example.com", viewModel.estado.value.usuarios.first().correo)
        viewModel.limpiarMensajes()
        assertNull(viewModel.estado.value.mensaje)
        assertNull(viewModel.estado.value.error)
    }

    @Test
    fun `un conflicto al editar conserva el borrador y la cuenta original sin recargar`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(usuarioDto(1, "Ana Prueba", "antes@example.com", "VENDEDOR")) }
            alActualizar = { _, _ -> respuestaHttpFallida(409) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val original = viewModel.estado.value.usuarios.single()

        viewModel.abrirDialogoEditar(original)
        viewModel.onCorreoChange("en-uso@example.com")
        viewModel.guardarUsuario()
        runCurrent()

        val estado = viewModel.estado.value
        assertEquals("Hay un conflicto con los datos de la cuenta. El correo podría estar registrado.", estado.error)
        assertEquals("en-uso@example.com", estado.correoInput)
        assertEquals(original, estado.usuarioEditando)
        assertEquals(original, estado.usuarios.single())
        assertTrue(estado.mostrarDialogo)
        assertFalse(estado.cargando)
        assertNull(estado.mensaje)
        assertEquals(1, api.consultas)
    }

    @Test
    fun `desactivar requiere confirmacion y solo cambia el estado de la cuenta elegida`() = runTest {
        var usuarios = listOf(
            usuarioDto(2, "Ana Prueba", "ana@example.com", "VENDEDOR"),
            usuarioDto(1, "Beto Prueba", "beto@example.com", "ADMIN")
        )
        val api = FakeUsuarioApi().apply {
            alListar = { usuarios }
            alDesactivar = { id ->
                usuarios = usuarios.map { if (it.id == id) it.copy(activo = false) else it }
                Response.success<Unit>(204, null)
            }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val usuario = viewModel.estado.value.usuarios.first()

        viewModel.solicitarDesactivacion(usuario)
        assertEquals(usuario, viewModel.estado.value.confirmacionCuenta?.usuario)
        viewModel.cancelarAccionCuenta()
        viewModel.confirmarAccionCuenta()
        runCurrent()
        assertNull(viewModel.estado.value.confirmacionCuenta?.usuario)
        assertTrue(api.desactivaciones.isEmpty())

        viewModel.solicitarDesactivacion(usuario)
        viewModel.confirmarAccionCuenta()
        viewModel.confirmarAccionCuenta()
        runCurrent()

        assertEquals(listOf(2L), api.desactivaciones)
        assertEquals(2, api.consultas)
        assertEquals(listOf(false, true), viewModel.estado.value.usuarios.map { it.activo })
        assertEquals("Usuario 'Ana Prueba' desactivado.", viewModel.estado.value.mensaje)
        assertNull(viewModel.estado.value.confirmacionCuenta?.usuario)
        assertNull(viewModel.estado.value.error)
        assertFalse(viewModel.estado.value.cargando)

        viewModel.solicitarDesactivacion(viewModel.estado.value.usuarios.first())
        assertNull(viewModel.estado.value.confirmacionCuenta?.usuario)
        viewModel.desactivarUsuario(usuario)
        assertEquals("Este usuario ya se encuentra inactivo.", viewModel.estado.value.error)
        assertEquals(listOf(2L), api.desactivaciones)
    }

    @Test
    fun `si falla desactivar la cuenta sigue activa y la app informa la falta de permisos`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(usuarioDto(1, "Ana Prueba", "ana@example.com", "ADMIN")) }
            alDesactivar = { respuestaHttpFallida(403) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val usuario = viewModel.estado.value.usuarios.single()

        viewModel.solicitarDesactivacion(usuario)
        viewModel.confirmarAccionCuenta()
        runCurrent()

        assertEquals(listOf(1L), api.desactivaciones)
        assertEquals(1, api.consultas)
        assertTrue(viewModel.estado.value.usuarios.single().activo)
        assertEquals("No tienes permisos para realizar esta operación.", viewModel.estado.value.error)
        assertNull(viewModel.estado.value.mensaje)
        assertFalse(viewModel.estado.value.cargando)
    }

    @Test
    fun `una carga en curso conserva un solo listado y bloquea la apertura de formularios`() = runTest {
        val carga = CompletableDeferred<List<UsuarioResponseDto>>()
        val api = FakeUsuarioApi().apply { alListar = { carga.await() } }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()

        viewModel.cargarUsuarios()
        viewModel.abrirDialogoCrear()
        runCurrent()
        assertEquals(1, api.consultas)
        assertTrue(viewModel.estado.value.cargando)
        assertFalse(viewModel.estado.value.mostrarDialogo)

        carga.complete(emptyList())
        runCurrent()
        assertFalse(viewModel.estado.value.cargando)
        assertTrue(viewModel.estado.value.usuarios.isEmpty())
        assertNull(viewModel.estado.value.error)
        viewModel.abrirDialogoCrear()
        assertTrue(viewModel.estado.value.mostrarDialogo)
    }

    @Test
    fun `errores HTTP durante el listado conservan los resultados y permiten reintentar`() = runTest {
        val inicial = usuarioDto(1, "Ana Prueba", "ana@example.com", "ADMIN")
        val api = FakeUsuarioApi().apply { alListar = { listOf(inicial) } }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val mensajes = mapOf(
            401 to "Tu sesión no es válida. Vuelve a iniciar sesión.",
            403 to "No tienes permisos para realizar esta operación.",
            400 to "Los datos ingresados no son válidos.",
            404 to "No se encontró el usuario solicitado.",
            409 to "Hay un conflicto con los datos de la cuenta. El correo podría estar registrado.",
            422 to "No se pudieron procesar los datos ingresados.",
            503 to "El servidor presenta problemas. Intenta más tarde."
        )

        mensajes.forEach { (codigo, mensaje) ->
            api.alListar = { throw HttpException(respuestaHttpFallida<Unit>(codigo)) }
            viewModel.cargarUsuarios()
            assertTrue(viewModel.estado.value.cargando)
            runCurrent()

            assertEquals("HTTP $codigo", mensaje, viewModel.estado.value.error)
            assertEquals(inicial.nombre, viewModel.estado.value.usuarios.single().nombre)
            assertFalse(viewModel.estado.value.cargando)
        }

        api.alListar = { listOf(inicial.copy(nombre = "Ana actualizada")) }
        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals("Ana actualizada", viewModel.estado.value.usuarios.single().nombre)
        assertNull(viewModel.estado.value.error)
        assertEquals(mensajes.size + 2, api.consultas)
    }

    @Test
    fun `cancelar la carga inicial libera el indicador y permite una nueva consulta`() = runTest {
        val carga = CompletableDeferred<List<UsuarioResponseDto>>()
        val api = FakeUsuarioApi().apply { alListar = { carga.await() } }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        assertTrue(viewModel.estado.value.cargando)

        carga.cancel()
        runCurrent()
        assertFalse(viewModel.estado.value.cargando)
        assertNull(viewModel.estado.value.error)

        api.alListar = { listOf(usuarioDto(1, "Ana Prueba", "ana@example.com", "ADMIN")) }
        viewModel.cargarUsuarios()
        runCurrent()
        assertEquals("1", viewModel.estado.value.usuarios.single().id)
        assertEquals(2, api.consultas)
    }

    @Test
    fun `vendedor y encargado no pueden listar ni modificar cuentas desde el viewmodel`() = runTest {
        for (rol in listOf(Usuario.Rol.VENDEDOR, Usuario.Rol.ENCARGADO_INVENTARIO)) {
            val usuario = Usuario("2", "Perfil no administrativo", contrasenia = "", rol = rol)
            sesiones.iniciar(EstadoSesion.Autenticada(usuario, "token-prueba"))
            val api = FakeUsuarioApi()
            val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
            viewModel.cargarUsuarios()
            viewModel.abrirDialogoCrear()
            viewModel.abrirDialogoEditar(usuario)
            viewModel.guardarUsuario()
            viewModel.solicitarDesactivacion(usuario)
            viewModel.confirmarAccionCuenta()
            viewModel.desactivarUsuario(usuario)
            viewModel.solicitarEliminacion(usuario)
            viewModel.confirmarAccionCuenta()
            runCurrent()

            assertEquals(0, api.consultas)
            assertTrue(api.registros.isEmpty())
            assertTrue(api.actualizaciones.isEmpty())
            assertTrue(api.desactivaciones.isEmpty())
            assertTrue(api.eliminaciones.isEmpty())
            assertFalse(viewModel.estado.value.mostrarDialogo)
            assertNull(viewModel.estado.value.confirmacionCuenta?.usuario)
            assertEquals("No tienes permisos para gestionar usuarios.", viewModel.estado.value.error)
        }
    }

    @Test
    fun `el administrador puede guardar el cambio de rol sin contrasenia`() = runTest {
        var cuenta = usuarioDto(2, "Ana Prueba", "ana@example.com", "VENDEDOR")
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(cuenta) }
            alActualizar = { id, datos ->
                assertEquals(cuenta.id, id)
                cuenta = cuenta.copy(rol = requireNotNull(datos.rol))
                Response.success(cuenta)
            }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()

        viewModel.abrirDialogoEditar(viewModel.estado.value.usuarios.single())
        viewModel.onRolChange(Usuario.Rol.ENCARGADO_INVENTARIO)
        viewModel.guardarUsuario()
        runCurrent()

        assertEquals(2L to UsuarioUpdateRequest("Ana Prueba", "ana@example.com", "ENCARGADO"),
            api.actualizaciones.single())
        assertEquals(Usuario.Rol.ENCARGADO_INVENTARIO, viewModel.estado.value.usuarios.single().rol)
        assertFalse(viewModel.estado.value.mostrarDialogo)
    }

    @Test
    fun `un administrador degradado antes de guardar pierde acceso y se limpia su borrador`() = runTest {
        val api = FakeUsuarioApi()
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        viewModel.abrirDialogoCrear()
        viewModel.onNombreChange("Ana")
        viewModel.onCorreoChange("ana@example.com")
        viewModel.onContraseniaChange("clave-ficticia")
        viewModel.onRolChange(Usuario.Rol.VENDEDOR)
        api.alConsultarSesion = { Response.success(usuarioDto(1, "Admin", "admin@example.com", "VENDEDOR")) }

        viewModel.guardarUsuario()
        runCurrent()

        assertEquals(EstadoSesion.SinPermisos, sesiones.estado.value)
        assertTrue(api.registros.isEmpty())
        assertTrue(viewModel.estado.value.usuarios.isEmpty())
        assertEquals("", viewModel.estado.value.contraseniaInput)
        assertFalse(viewModel.estado.value.mostrarDialogo)
    }

    @Test
    fun `editar el propio rol invalida inmediatamente la sesion anterior`() = runTest {
        val admin = usuarioDto(1, "Admin", "admin@example.com", "ADMIN")
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(admin) }
            alActualizar = { _, datos -> Response.success(admin.copy(rol = requireNotNull(datos.rol))) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        viewModel.abrirDialogoEditar(viewModel.estado.value.usuarios.single())
        viewModel.onRolChange(Usuario.Rol.VENDEDOR)
        viewModel.guardarUsuario()
        runCurrent()

        assertEquals("VENDEDOR", api.actualizaciones.single().second.rol)
        assertEquals(EstadoSesion.SinPermisos, sesiones.estado.value)
        assertTrue(viewModel.estado.value.usuarios.isEmpty())
        assertEquals(1, api.consultas)
    }

    @Test
    fun `eliminar archiva una cuenta inactiva y actualiza el listado solo despues del 204`() = runTest {
        val objetivo = usuarioDto(42, "Ana Prueba", "ana@example.com", "VENDEDOR", activo = false)
        val valida = usuarioDto(43, "Beto Prueba", "beto@example.com", "ENCARGADO")
        val eliminacion = CompletableDeferred<Response<Unit>>()
        val recarga = CompletableDeferred<List<UsuarioResponseDto>>()
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(objetivo, valida) }
            alEliminar = { eliminacion.await() }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val usuario = viewModel.estado.value.usuarios.first()
        api.alListar = { recarga.await() }

        assertTrue(viewModel.puedeEliminar(usuario))
        viewModel.solicitarEliminacion(usuario)
        assertEquals(usuario, viewModel.estado.value.confirmacionCuenta?.usuario)
        viewModel.confirmarAccionCuenta()
        viewModel.confirmarAccionCuenta()
        runCurrent()
        viewModel.solicitarEliminacion(usuario)
        viewModel.confirmarAccionCuenta()

        assertEquals(listOf(42L), api.eliminaciones)
        assertTrue(api.desactivaciones.isEmpty())
        assertEquals(1, api.consultas)
        assertTrue(viewModel.estado.value.cargando)
        assertEquals(listOf("42", "43"), viewModel.estado.value.usuarios.map { it.id })
        assertNull(viewModel.estado.value.mensaje)

        eliminacion.complete(Response.success<Unit>(204, null))
        runCurrent()
        assertEquals(listOf("43"), viewModel.estado.value.usuarios.map { it.id })
        assertEquals("Cuenta de 'Ana Prueba' eliminada.", viewModel.estado.value.mensaje)
        assertEquals(2, api.consultas)

        recarga.complete(listOf(valida))
        runCurrent()
        assertEquals(listOf("43"), viewModel.estado.value.usuarios.map { it.id })
        assertFalse(viewModel.estado.value.cargando)
        assertNull(viewModel.estado.value.error)
    }

    @Test
    fun `cancelar la confirmacion o seleccionar la cuenta propia impide el delete`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = {
                listOf(
                    usuarioDto(2, "Ana", "ana@example.com", "VENDEDOR"),
                    usuarioDto(1, "Propia", "propia@example.com", "ADMIN")
                )
            }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val (otra, propia) = viewModel.estado.value.usuarios

        viewModel.solicitarEliminacion(otra)
        viewModel.cancelarAccionCuenta()
        viewModel.confirmarAccionCuenta()

        assertFalse(viewModel.puedeEliminar(propia))
        viewModel.solicitarEliminacion(propia)
        viewModel.confirmarAccionCuenta()
        runCurrent()

        assertEquals("No puedes eliminar tu propia cuenta.", viewModel.estado.value.error)
        assertNull(viewModel.estado.value.confirmacionCuenta)
        assertTrue(api.eliminaciones.isEmpty())
        assertTrue(api.desactivaciones.isEmpty())
        assertEquals(1, api.consultas)
        assertEquals(listOf("2", "1"), viewModel.estado.value.usuarios.map { it.id })
    }

    @Test
    fun `errores de delete dejan el listado intacto e indican el motivo`() = runTest {
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(usuarioDto(42, "Ana Prueba", "ana@example.com", "VENDEDOR")) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val usuario = viewModel.estado.value.usuarios.single()
        val errores = mapOf(
            401 to "Tu sesión no es válida. Vuelve a iniciar sesión.",
            403 to "No tienes permisos para realizar esta operación.",
            404 to "No se encontró el usuario solicitado.",
            409 to "No puedes eliminar tu propia cuenta."
        )

        errores.forEach { (codigo, mensaje) ->
            api.alEliminar = { respuestaHttpFallida(codigo) }
            viewModel.solicitarEliminacion(usuario)
            viewModel.confirmarAccionCuenta()
            runCurrent()
            assertEquals("HTTP $codigo", mensaje, viewModel.estado.value.error)
            assertEquals(listOf(usuario), viewModel.estado.value.usuarios)
            assertFalse(viewModel.estado.value.cargando)
        }

        api.alEliminar = { throw IOException("Sin conexión") }
        viewModel.solicitarEliminacion(usuario)
        viewModel.confirmarAccionCuenta()
        runCurrent()

        assertEquals("No se pudo conectar con el servidor. Intenta más tarde.", viewModel.estado.value.error)
        assertEquals(listOf(usuario), viewModel.estado.value.usuarios)
        assertNull(viewModel.estado.value.mensaje)
        assertFalse(viewModel.estado.value.cargando)
        assertEquals(1, api.consultas)
        assertEquals(List(5) { 42L }, api.eliminaciones)
        assertTrue(api.desactivaciones.isEmpty())
    }

    @Test
    fun `si falla recargar tras el 204 se conserva la baja confirmada y se informa el fallo`() = runTest {
        val objetivo = usuarioDto(42, "Ana", "ana@example.com", "VENDEDOR")
        val otra = usuarioDto(43, "Beto", "beto@example.com", "VENDEDOR")
        val api = FakeUsuarioApi().apply {
            alListar = { listOf(objetivo, otra) }
            alEliminar = { Response.success<Unit>(204, null) }
        }
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        api.alListar = { throw IOException("No se pudo recargar") }

        viewModel.solicitarEliminacion(viewModel.estado.value.usuarios.first())
        viewModel.confirmarAccionCuenta()
        runCurrent()

        assertEquals(listOf("43"), viewModel.estado.value.usuarios.map { it.id })
        assertEquals("Cuenta de 'Ana' eliminada.", viewModel.estado.value.mensaje)
        assertEquals("No se pudo conectar con el servidor. Intenta más tarde.", viewModel.estado.value.error)
        assertEquals(2, api.consultas)
    }

    @Test
    fun `un fallo de red al revalidar la sesion bloquea la eliminacion y conserva el listado`() = runTest {
        val objetivo = usuarioDto(42, "Ana", "ana@example.test", "VENDEDOR")
        val api = FakeUsuarioApi().apply { alListar = { listOf(objetivo) } }
        val sesion = sesiones.estado.value
        val viewModel = GestionUsuariosViewModel(UsuarioRepository(api), sesiones)
        runCurrent()
        val usuarios = viewModel.estado.value.usuarios
        assertEquals(1, usuarios.size)
        api.alConsultarSesion = { throw IOException("Revalidación de prueba interrumpida") }

        viewModel.solicitarEliminacion(usuarios.single())
        viewModel.confirmarAccionCuenta()
        assertTrue(viewModel.estado.value.cargando)
        runCurrent()

        assertEquals("No se pudo conectar con el servidor. Intenta más tarde.", viewModel.estado.value.error)
        assertFalse(viewModel.estado.value.cargando)
        assertNull(viewModel.estado.value.mensaje)
        assertEquals(usuarios, viewModel.estado.value.usuarios)
        assertSame(sesion, sesiones.estado.value)
        assertEquals(2, api.verificaciones.size)
        assertEquals(1, api.consultas)
        assertTrue(api.consultasPorId.isEmpty())
        assertTrue(api.eliminaciones.isEmpty())
    }

    private fun usuarioDto(
        id: Long,
        nombre: String,
        correo: String,
        rol: String,
        activo: Boolean = true
    ) = UsuarioResponseDto(id, nombre, correo, rol, activo)

    private class UsuarioApiParaPrueba : UsuarioApi {
        val guardado = CompletableDeferred<Unit>()
        val recarga = CompletableDeferred<Unit>()
        val contraseniasEnviadas = mutableListOf<String>()
        var consultas = 0
            private set
        private val usuario = UsuarioResponseDto(1L, "Ana", "ana@example.com", "ADMIN", true)

        override suspend fun listarUsuarios(): List<UsuarioResponseDto> {
            consultas++
            if (consultas == 1) return emptyList()
            recarga.await()
            return listOf(usuario)
        }

        override suspend fun crearUsuario(request: UsuarioAltaRequest): Response<UsuarioResponseDto> {
            contraseniasEnviadas.add(request.password)
            guardado.await()
            return Response.success(usuario)
        }

        override suspend fun login(request: LoginRequest) = throw NotImplementedError()
        override suspend fun consultarSesion(autorizacion: String) = Response.success(usuario)
        override suspend fun obtenerUsuario(id: Long) = error("Consulta inesperada")
        override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) = throw NotImplementedError()
        override suspend fun desactivarUsuario(id: Long) = throw NotImplementedError()
        override suspend fun eliminarUsuario(id: Long) = error("Eliminación inesperada")
    }
}
