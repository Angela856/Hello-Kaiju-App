package com.movix.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.AccesoKaiju
import com.movix.app.model.Movimiento.TipoMovimiento
import com.movix.app.model.PermisosKaiju
import com.movix.app.model.Producto
import com.movix.app.model.Usuario
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.AlertasViewModel
import com.movix.app.viewmodel.FormularioProductoViewModel
import com.movix.app.viewmodel.ModoFormularioProducto
import com.movix.app.viewmodel.MovimientoViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OperacionesInventarioPorRolTest {
    private val dispatcher = StandardTestDispatcher()
    private val viewModels = mutableListOf<ViewModel>()
    private val original = productoDePrueba(codigo = "PRD-ROL", stockActual = 10)
    private val otro = productoDePrueba(codigo = "PRD-OTRO", stockActual = 3)

    @Before
    fun configurarMain() = Dispatchers.setMain(dispatcher)

    @After
    fun liberarMain() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun `cada perfil solo registra sus tipos y los rechazos preservan productos stock e historial`() = runTest {
        val autorizados = mapOf(
            Usuario.Rol.ADMINISTRADOR to setOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE),
            Usuario.Rol.ENCARGADO_INVENTARIO to TipoMovimiento.entries.toSet(),
            Usuario.Rol.VENDEDOR to setOf(TipoMovimiento.SALIDA_VENTA)
        )
        for ((rol, permitidos) in autorizados) {
            val usuario = usuario(rol)
            for (tipo in TipoMovimiento.entries) {
                val repository = inventario()
                repository.registrarMovimiento(original.codigo, TipoMovimiento.ENTRADA, 1, "Historial inicial", "Operador")
                val productosAntes = repository.productos.first()
                val historialAntes = repository.movimientos.first()
                val saldo = productosAntes.single { it.codigo == original.codigo }.stockActual
                val vm = movimiento(repository) { PermisosKaiju.tiposMovimiento(usuario) }

                val (aceptado, error) = registrar(vm, tipo)

                val caso = "$rol / $tipo"
                assertEquals(caso, tipo in permitidos, aceptado)
                if (aceptado) {
                    val esperado = when (tipo) {
                        TipoMovimiento.ENTRADA -> saldo + 2
                        TipoMovimiento.SALIDA_VENTA, TipoMovimiento.SALIDA_CONSUMO -> saldo - 2
                        TipoMovimiento.AJUSTE -> 2
                    }
                    assertEquals(caso, esperado, repository.obtenerProductoPorCodigo(original.codigo)?.stockActual)
                    val historial = repository.movimientos.first()
                    assertEquals(caso, historialAntes.size + 1, historial.size)
                    assertEquals(caso, tipo, historial.first().tipo)
                    assertEquals(caso, historialAntes, historial.drop(1))
                    assertEquals(caso, otro, repository.obtenerProductoPorCodigo(otro.codigo))
                } else {
                    assertEquals(caso, "No tienes permiso para registrar este tipo de movimiento.", error)
                    assertEquals(caso, productosAntes, repository.productos.first())
                    assertEquals(caso, historialAntes, repository.movimientos.first())
                }
            }
        }
    }

    @Test
    fun `vendedor parte y vuelve a venta y cambiar el tipo por uno restringido no lo habilita`() = runTest {
        val repository = inventario()
        val vendedor = usuario(Usuario.Rol.VENDEDOR)
        val vm = movimiento(repository) { PermisosKaiju.tiposMovimiento(vendedor) }
        assertEquals(listOf(TipoMovimiento.SALIDA_VENTA), vm.tiposDisponibles)
        assertEquals(TipoMovimiento.SALIDA_VENTA, vm.estadoFormularioMovimiento.value.tipo)

        for (tipo in listOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE, TipoMovimiento.SALIDA_CONSUMO)) {
            vm.onTipoMovimientoChanged(tipo)
            assertEquals(TipoMovimiento.SALIDA_VENTA, vm.estadoFormularioMovimiento.value.tipo)
        }
        assertTrue(repository.movimientos.first().isEmpty())
        vm.onProductoMovimientoChanged(original.codigo)
        vm.onCantidadMovimientoChanged("2")
        val guardado = CompletableDeferred<Unit>()
        vm.procesarFormularioMovimiento("Usuario de prueba") { guardado.complete(Unit) }
        guardado.await()

        assertEquals(TipoMovimiento.SALIDA_VENTA, repository.movimientos.first().single().tipo)
        assertEquals(8, repository.obtenerProductoPorCodigo(original.codigo)?.stockActual)
        assertEquals(TipoMovimiento.SALIDA_VENTA, vm.estadoFormularioMovimiento.value.tipo)
    }

    @Test
    fun `un movimiento en espera vuelve a comprobar los permisos antes de escribir`() = runTest {
        val repository = inventario()
        var activo: Usuario? = usuario(Usuario.Rol.ENCARGADO_INVENTARIO)
        val vm = movimiento(repository) { PermisosKaiju.tiposMovimiento(activo) }
        val resultado = CompletableDeferred<Pair<Boolean, String?>>()
        val productos = repository.productos.first()
        vm.registrarMovimiento(original.codigo, TipoMovimiento.ENTRADA, 2, "Recepción", "Operador") { exito, mensaje ->
            resultado.complete(exito to mensaje)
        }
        activo = null
        runCurrent()

        assertEquals(false to "No tienes permiso para registrar este tipo de movimiento.", resultado.await())
        assertEquals(productos, repository.productos.first())
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun `solo administrador puede crear y editar incluso invocando directamente los formularios`() = runTest {
        for (rol in Usuario.Rol.entries) {
            val usuario = usuario(rol)
            val repository = inventario()
            val antes = repository.productos.first()
            val alta = FormularioProductoViewModel(repository, "PRD-NUEVO") {
                PermisosKaiju.permite(usuario, AccesoKaiju.CREAR_PRODUCTOS)
            }.also { viewModels.add(it) }
            val editar = FormularioProductoViewModel(repository, ModoFormularioProducto.Edicion(original.codigo), puedeEditar = {
                PermisosKaiju.permite(usuario, AccesoKaiju.EDITAR_PRODUCTOS)
            }).also { viewModels.add(it) }
            runCurrent()

            alta.onNombreChanged("Producto nuevo")
            alta.onPrecioChanged("1000")
            alta.onStockActualChanged("0")
            editar.onNombreChanged("Ficha editada")
            var guardados = 0
            alta.guardar { guardados++ }
            editar.guardar { guardados++ }
            runCurrent()

            if (rol == Usuario.Rol.ADMINISTRADOR) {
                assertEquals(2, guardados)
                assertEquals(3, repository.productos.first().size)
                assertNotNull(repository.obtenerProductoPorCodigo("PRD-NUEVO"))
                assertEquals("Ficha editada", repository.obtenerProductoPorCodigo(original.codigo)?.nombre)
            } else {
                assertEquals(0, guardados)
                assertEquals("Solo un administrador activo puede crear productos.", alta.estado.value.errorCarga)
                assertEquals("Solo un administrador activo puede editar productos.", editar.estado.value.errorCarga)
                assertEquals(antes, repository.productos.first())
            }
            assertEquals(original.stockActual, repository.obtenerProductoPorCodigo(original.codigo)?.stockActual)
            assertFalse(editar.estado.value.guardando)
            assertTrue(repository.movimientos.first().isEmpty())
        }
    }

    @Test
    fun `el vendedor no inicia una consulta de alertas aunque se invoque el viewmodel directamente`() = runTest {
        val agotado = original.copy(stockActual = 0)
        var consultas = 0
        val dao = object : ProductoDao by FakeProductoDao(listOf(agotado)) {
            override fun obtenerTodos(): Flow<List<Producto>> = flow {
                consultas++
                emit(listOf(agotado))
            }
        }
        val repository = inventarioParaPruebas(dao, FakeMovimientoDao())
        for (rol in Usuario.Rol.entries) {
            val autorizado = rol != Usuario.Rol.VENDEDOR
            val antes = consultas
            val vm = AlertasViewModel(repository) {
                PermisosKaiju.permite(usuario(rol), AccesoKaiju.CONSULTAR_ALERTAS)
            }.also { viewModels.add(it) }
            val observacion = backgroundScope.launch { vm.productosEnAlerta.collect {} }
            runCurrent()

            assertEquals(rol.name, if (autorizado) listOf(agotado) else emptyList(), vm.productosEnAlerta.value)
            assertEquals(rol.name, antes + if (autorizado) 1 else 0, consultas)
            observacion.cancel()
        }
    }

    private fun usuario(rol: Usuario.Rol) = Usuario("1", "Usuario de prueba", contrasenia = "", rol = rol)

    private fun inventario() = inventarioParaPruebas(FakeProductoDao(listOf(original, otro)), FakeMovimientoDao())

    private fun movimiento(repository: InventarioRepository, permitidos: () -> Set<TipoMovimiento>) =
        MovimientoViewModel(repository, permitidos).also { viewModels.add(it) }

    private suspend fun registrar(vm: MovimientoViewModel, tipo: TipoMovimiento): Pair<Boolean, String?> {
        val resultado = CompletableDeferred<Pair<Boolean, String?>>()
        vm.registrarMovimiento(original.codigo, tipo, 2, "Motivo de prueba", "Operador") { exito, mensaje ->
            resultado.complete(exito to mensaje)
        }
        return resultado.await()
    }
}
