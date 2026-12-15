package com.movix.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movix.app.database.MovixDatabase
import com.movix.app.model.Producto
import com.movix.app.navigation.AppNavHost
import com.movix.app.navigation.Rutas
import com.movix.app.navigation.rutaAltaConCodigo
import com.movix.app.navigation.rutaDetalleProducto
import com.movix.app.navigation.rutaEdicionProducto
import com.movix.app.remote.LoginRequest
import com.movix.app.remote.LoginResponse
import com.movix.app.remote.UsuarioAltaRequest
import com.movix.app.remote.UsuarioApi
import com.movix.app.remote.UsuarioResponseDto
import com.movix.app.remote.UsuarioUpdateRequest
import com.movix.app.repository.InventarioRepository
import com.movix.app.repository.UsuarioRepository
import com.movix.app.ui.theme.MovixTheme
import com.movix.app.viewmodel.LoginViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
class EdicionProductoInstrumentedTest {
    @get:Rule
    val regla = createComposeRule()

    private val mostrarApp = mutableStateOf(true)
    private lateinit var base: MovixDatabase
    private lateinit var navController: NavHostController
    private lateinit var login: LoginViewModel
    private val producto = Producto("SKU /?# +%2F Ñ", "Polera inicial", "Descripción", "Anime", "Polera", 1400, 7, 5)

    @Before
    fun prepararInventario() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        base = Room.inMemoryDatabaseBuilder(contexto, MovixDatabase::class.java).build()
        InventarioRepository(base).agregarProducto(producto)
    }

    @After
    fun cerrarInventario() {
        if (::navController.isInitialized) {
            regla.runOnIdle {
                mostrarApp.value = false
                login.cerrarSesion()
                login.viewModelScope.cancel()
            }
            regla.waitForIdle()
        }
        if (::base.isInitialized) base.close()
    }

    @Test
    fun administradorEditaDesdeDetalleConCodigoEspecialYPuedeCancelarOtraEdicion() {
        abrirConRol("ADMIN")
        regla.runOnIdle { navController.navigate(rutaDetalleProducto(producto.codigo)) }
        esperarTexto(producto.nombre)
        regla.onNodeWithContentDescription("Editar producto").performClick()
        esperarTexto("Guardar cambios")
        regla.onNode(hasSetTextAction() and hasText("Nombre")).performTextReplacement("Polera editada")
        regla.onNodeWithText("Guardar cambios").performScrollTo().performClick()
        esperarTexto("Polera editada")
        regla.onNodeWithText("Detalle del producto").assertIsDisplayed()

        regla.onNodeWithContentDescription("Editar producto").performClick()
        esperarTexto("Guardar cambios")
        regla.onNode(hasSetTextAction() and hasText("Nombre")).performTextReplacement("Borrador descartado")
        regla.onNodeWithText("Cancelar").performScrollTo().performClick()
        esperarTexto("Polera editada")
        regla.onNodeWithText("Borrador descartado").assertDoesNotExist()
    }

    @Test
    fun vendedorNoVeLaAccionYNavegarDirectoNoAbreElFormulario() = verificarAccesoDenegado("VENDEDOR")

    @Test
    fun encargadoNoVeLaAccionYNavegarDirectoNoAbreElFormulario() = verificarAccesoDenegado("ENCARGADO")

    @Test
    fun administradorCierraSesionSinVolverADestinosProtegidos() = verificarCierreSesion("ADMIN")

    @Test
    fun vendedorCierraSesionSinVolverADestinosProtegidos() = verificarCierreSesion("VENDEDOR")

    @Test
    fun encargadoCierraSesionSinVolverADestinosProtegidos() = verificarCierreSesion("ENCARGADO")

    @Test
    fun vendedorSoloVeSalidasPorVentaYNoPuedeNavegarAAlertasNiAlAlta() {
        abrirConRol("VENDEDOR")
        regla.onNodeWithText("Alertas de Stock Bajo").assertDoesNotExist()
        regla.onNodeWithText("Agregar Nuevo Producto").assertDoesNotExist()

        regla.runOnIdle { navController.navigate(Rutas.Movimiento.ruta) }
        esperarTexto("Salida por Venta")
        regla.onNodeWithText("Entrada (Llegada de mercadería)").assertDoesNotExist()
        regla.onNodeWithText("Salida por Consumo").assertDoesNotExist()
        regla.onNodeWithText("Ajuste de Inventario").assertDoesNotExist()

        regla.runOnIdle { navController.navigate(Rutas.Alertas.ruta) }
        esperarTexto("No tienes permisos para acceder a esta pantalla.")
        regla.runOnIdle { navController.navigate(rutaAltaConCodigo("CODIGO-ESCANEADO")) }
        esperarTexto("Solo un administrador activo puede crear productos.")
        regla.onNodeWithText("Guardar Producto").assertDoesNotExist()
    }

    @Test
    fun encargadoVeAlertasYLosCuatroMovimientosPeroElAltaDesdeEscanerQuedaRestringida() {
        abrirConRol("ENCARGADO")
        esperarTexto("Alertas de Stock Bajo")
        regla.onNodeWithText("Agregar Nuevo Producto").assertDoesNotExist()
        regla.runOnIdle { navController.navigate(Rutas.Movimiento.ruta) }
        esperarTexto("Entrada (Llegada de mercadería)")
        esperarTexto("Salida por Venta")
        esperarTexto("Salida por Consumo")
        esperarTexto("Ajuste de Inventario")

        regla.runOnIdle { navController.navigate(rutaAltaConCodigo("CODIGO-ESCANEADO")) }
        esperarTexto("Solo un administrador activo puede crear productos.")
        regla.onNodeWithText("Guardar Producto").assertDoesNotExist()
    }

    @Test
    fun administradorVeElAltaYAlertasPeroSoloEntradaYAjusteEnMovimientos() {
        abrirConRol("ADMIN")
        esperarTexto("Agregar Nuevo Producto")
        esperarTexto("Alertas de Stock Bajo")
        regla.runOnIdle { navController.navigate(Rutas.Movimiento.ruta) }
        esperarTexto("Entrada (Llegada de mercadería)")
        esperarTexto("Ajuste de Inventario")
        regla.onNodeWithText("Salida por Venta").assertDoesNotExist()
        regla.onNodeWithText("Salida por Consumo").assertDoesNotExist()
    }

    @Test
    fun elAltaDesdeEscanerConservaUnCodigoEspecialYLiteralesReservados() {
        abrirConRol("ADMIN")
        for (codigo in listOf(" NUEVO /?# +%2F Ñ ", "null")) {
            regla.runOnIdle { navController.navigate(rutaAltaConCodigo(codigo)) }
            esperarTexto(codigo)
            regla.onNode(hasSetTextAction() and hasText(codigo)).assertExists()
            regla.runOnIdle { navController.popBackStack() }
        }
    }

    private fun verificarAccesoDenegado(rol: String) {
        abrirConRol(rol)
        regla.runOnIdle { navController.navigate(rutaDetalleProducto(producto.codigo)) }
        esperarTexto(producto.nombre)
        regla.onNodeWithContentDescription("Editar producto").assertDoesNotExist()

        regla.runOnIdle { navController.navigate(rutaEdicionProducto(producto.codigo)) }
        esperarTexto("Solo un administrador activo puede editar productos.")
        regla.onNodeWithText("Guardar cambios").assertDoesNotExist()
    }

    private fun verificarCierreSesion(rol: String) {
        abrirConRol(rol)
        regla.runOnIdle { navController.navigate(rutaDetalleProducto(producto.codigo)) }
        esperarTexto(producto.nombre)
        regla.onNodeWithText("Cerrar sesión").performClick()
        esperarTexto("Inicio de Sesión")
        regla.runOnIdle {
            org.junit.Assert.assertEquals(Rutas.Login.ruta, navController.currentDestination?.route)
            org.junit.Assert.assertNull(navController.previousBackStackEntry)
            navController.navigate(rutaDetalleProducto(producto.codigo))
        }
        esperarTexto("Inicio de Sesión")
        regla.onNodeWithText(producto.nombre).assertDoesNotExist()
    }

    private fun abrirConRol(rol: String) {
        login = LoginViewModel(UsuarioRepository(ApiSesionDePrueba(rol)))
        val inventario = InventarioRepository(base)
        regla.setContent {
            if (mostrarApp.value) {
                navController = rememberNavController()
                MovixTheme { AppNavHost(login, inventario, navController) }
            }
        }
        regla.runOnIdle {
            login.onCorreoChanged("prueba@example.com")
            login.onContraseniaChanged("clave-de-prueba")
            login.validarEIniciarSesion()
        }
        esperarTexto("¡Bienvenido!")
    }

    private fun esperarTexto(texto: String) {
        regla.waitUntil(timeoutMillis = 5_000) {
            regla.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private class ApiSesionDePrueba(private val rol: String) : UsuarioApi {
        override suspend fun login(request: LoginRequest): Response<LoginResponse> = Response.success(
            LoginResponse("token-de-prueba", usuario = UsuarioResponseDto(1, "Usuario de prueba", request.correo, rol))
        )

        override suspend fun consultarSesion(autorizacion: String) =
            Response.success(UsuarioResponseDto(1, "Usuario de prueba", "prueba@example.com", rol))

        override suspend fun obtenerUsuario(id: Long) = error("Consulta inesperada")
        override suspend fun crearUsuario(request: UsuarioAltaRequest) = error("Registro inesperado")
        override suspend fun listarUsuarios() = error("Listado inesperado")
        override suspend fun actualizarUsuario(id: Long, request: UsuarioUpdateRequest) = error("Edición inesperada")
        override suspend fun desactivarUsuario(id: Long) = error("Desactivación inesperada")
        override suspend fun eliminarUsuario(id: Long) = error("Eliminación inesperada")
    }
}
