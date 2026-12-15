package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.database.MovimientoDao
import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.FormularioMovimientoEstado
import com.movix.app.model.Movimiento.TipoMovimiento
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.MovimientoViewModel
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlujoMovimientoInventarioTest {
    private val dispatcher = StandardTestDispatcher()
    private val producto = productoDePrueba()
    private val productos = FakeProductoDao(listOf(producto))
    private val historial = FakeMovimientoDao()
    private lateinit var viewModel: MovimientoViewModel

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun liberarMain() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `el formulario rechaza cantidades mal formadas y limpia los errores de cada campo al corregirlo`() = runTest {
        val repository = iniciar()
        viewModel.onTipoMovimientoChanged(TipoMovimiento.AJUSTE)
        viewModel.onCantidadMovimientoChanged("")
        viewModel.onMotivoMovimientoChanged("  ")
        viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Se guardó un formulario inválido") }

        val errores = viewModel.estadoFormularioMovimiento.value.errores
        assertEquals("Debe seleccionar un producto.", errores.productoError)
        assertEquals("El saldo del ajuste debe ser un número entero entre 0 y ${Int.MAX_VALUE}.", errores.cantidadError)
        assertEquals("Todo ajuste de inventario exige un motivo explícito.", errores.motivoError)

        viewModel.onProductoMovimientoChanged(producto.codigo)
        assertNull(viewModel.estadoFormularioMovimiento.value.errores.productoError)
        assertEquals(errores.motivoError, viewModel.estadoFormularioMovimiento.value.errores.motivoError)
        viewModel.onTipoMovimientoChanged(TipoMovimiento.ENTRADA)
        assertNull(viewModel.estadoFormularioMovimiento.value.errores.motivoError)

        for (cantidad in listOf("", " ", "abc", "1.5", "-1", "0", "2147483648")) {
            viewModel.onCantidadMovimientoChanged(cantidad)
            assertNull(viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
            viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Se aceptó la cantidad '$cantidad'") }
            assertEquals(cantidad, "La cantidad debe ser un número entero entre 1 y ${Int.MAX_VALUE}.", viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        }
        runCurrent()

        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun `el registro directo rechaza un ajuste sin motivo y una cantidad negativa`() = runTest {
        val repository = iniciar()
        val rechazoAjuste = registrar(TipoMovimiento.AJUSTE, 3, motivo = "  ")
        val rechazoCantidad = registrar(TipoMovimiento.ENTRADA, -1)

        assertEquals(false to "Todo ajuste exige indicar un motivo.", rechazoAjuste)
        assertEquals(false to "La cantidad debe ser mayor que cero.", rechazoCantidad)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun `entradas salidas y ajustes actualizan stock e historial y reinician el formulario`() = runTest {
        val repository = iniciar()
        backgroundScope.launch { viewModel.productos.collect {} }
        backgroundScope.launch { viewModel.movimientos.collect {} }
        runCurrent()

        val operaciones = listOf(
            Triple(TipoMovimiento.ENTRADA, Int.MAX_VALUE - producto.stockActual, Int.MAX_VALUE),
            Triple(TipoMovimiento.SALIDA_VENTA, Int.MAX_VALUE, 0),
            Triple(TipoMovimiento.AJUSTE, 6, 6),
            Triple(TipoMovimiento.SALIDA_CONSUMO, 2, 4)
        )
        operaciones.forEachIndexed { indice, (tipo, cantidad, stockEsperado) ->
            val motivo = "Motivo de prueba $indice"
            completarFormulario(tipo, cantidad.toString(), motivo)
            val completado = CompletableDeferred<Unit>()
            viewModel.procesarFormularioMovimiento("Operador de prueba") { completado.complete(Unit) }
            completado.await()
            runCurrent()

            assertEquals(FormularioMovimientoEstado(), viewModel.estadoFormularioMovimiento.value)
            assertEquals(stockEsperado, repository.obtenerProductoPorCodigo(producto.codigo)?.stockActual)
            assertEquals(stockEsperado, viewModel.productos.value.single().stockActual)
            assertEquals(indice + 1, viewModel.movimientos.value.size)
            val registro = viewModel.movimientos.value.single { it.tipo == tipo }
            assertEquals(producto.codigo, registro.codigoProducto)
            assertEquals(cantidad, registro.cantidad)
            assertEquals(motivo, registro.motivo)
            assertEquals("Operador de prueba", registro.usuario)
            assertTrue(registro.id.isNotBlank())
            assertNotNull(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).parse(registro.fecha))
        }
    }

    @Test
    fun `una salida sin producto o sin saldo conserva el borrador y no escribe historial`() = runTest {
        val repository = iniciar()
        completarFormulario(TipoMovimiento.SALIDA_CONSUMO, "8", "Consumo de prueba", codigo = "AUSENTE")
        viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Se registró un producto inexistente") }
        runCurrent()

        assertEquals("El producto no existe.", viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        assertEquals("AUSENTE", viewModel.estadoFormularioMovimiento.value.productoCodigo)

        viewModel.onProductoMovimientoChanged(producto.codigo)
        viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Se retiró más del saldo") }
        runCurrent()

        val estado = viewModel.estadoFormularioMovimiento.value
        assertEquals("La cantidad a retirar supera el stock disponible.", estado.errores.cantidadError)
        assertEquals("8", estado.cantidadText)
        assertEquals("Consumo de prueba", estado.motivo)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun `si falla insertar el historial el formulario permite reintentar sin cambiar el stock`() = runTest {
        val entradaAlDao = CompletableDeferred<Unit>()
        val respuestaDelDao = CompletableDeferred<Unit>()
        val primerIntento = AtomicBoolean(true)
        val daoControlado = object : MovimientoDao by historial {
            override suspend fun insertarMovimiento(movimiento: MovimientoEntity) {
                if (primerIntento.getAndSet(false)) {
                    entradaAlDao.complete(Unit)
                    respuestaDelDao.await()
                }
                historial.insertarMovimiento(movimiento)
            }
        }
        val repository = iniciar(movimientoDao = daoControlado)
        completarFormulario(TipoMovimiento.AJUSTE, "3", "Conteo físico")
        val exito = CompletableDeferred<Unit>()
        val tarea = observarEnvio {
            viewModel.procesarFormularioMovimiento("Operador de prueba") { exito.complete(Unit) }
        }
        entradaAlDao.await()

        assertFalse(exito.isCompleted)
        assertTrue(viewModel.estadoFormularioMovimiento.value.guardando)
        viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Se aceptó un envío repetido") }
        assertEquals(false to "Ya se está registrando un movimiento.", registrar(TipoMovimiento.ENTRADA, 3))
        assertNull(viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        respuestaDelDao.completeExceptionally(IOException("Fallo al escribir el historial"))
        tarea.join()

        assertFalse(exito.isCompleted)
        assertEquals("No fue posible completar el movimiento.", viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        assertEquals("Conteo físico", viewModel.estadoFormularioMovimiento.value.motivo)
        assertEquals("3", viewModel.estadoFormularioMovimiento.value.cantidadText)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())

        viewModel.onCantidadMovimientoChanged("4")
        assertNull(viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        assertEquals(producto.codigo, viewModel.estadoFormularioMovimiento.value.productoCodigo)
        viewModel.procesarFormularioMovimiento("Operador de prueba") { exito.complete(Unit) }
        exito.await()

        assertEquals(FormularioMovimientoEstado(), viewModel.estadoFormularioMovimiento.value)
        assertEquals(4, repository.obtenerProductoPorCodigo(producto.codigo)?.stockActual)
        assertEquals(4, repository.movimientos.first().single().cantidad)
    }

    @Test
    fun `un error al actualizar el saldo devuelve error al solicitante`() = runTest {
        val daoControlado = object : ProductoDao by productos {
            override suspend fun actualizar(producto: Producto): Int {
                throw IOException("Fallo al actualizar el saldo")
            }
        }
        val repository = iniciar(productoDao = daoControlado)

        val resultado = registrar(TipoMovimiento.ENTRADA, 2)

        assertEquals(false to "No fue posible completar el movimiento.", resultado)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
    }

    @Test
    fun `cancelar una escritura pendiente no informa exito ni error y no modifica el inventario`() = runTest {
        val entradaAlDao = CompletableDeferred<Unit>()
        val respuestaDelDao = CompletableDeferred<Unit>()
        val daoControlado = object : MovimientoDao by historial {
            override suspend fun insertarMovimiento(movimiento: MovimientoEntity) {
                entradaAlDao.complete(Unit)
                respuestaDelDao.await()
                historial.insertarMovimiento(movimiento)
            }
        }
        val repository = iniciar(movimientoDao = daoControlado)
        val resultado = CompletableDeferred<Pair<Boolean, String?>>()
        val tarea = observarEnvio {
            viewModel.registrarMovimiento(producto.codigo, TipoMovimiento.ENTRADA, 2, "", "Operador de prueba") { exito, error ->
                resultado.complete(exito to error)
            }
        }
        entradaAlDao.await()
        respuestaDelDao.cancel()
        tarea.join()

        assertTrue(tarea.isCancelled)
        assertFalse(resultado.isCompleted)
        assertFalse(viewModel.estadoFormularioMovimiento.value.guardando)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun `el ajuste absoluto a cero exige motivo y reinicia el formulario al guardarse`() = runTest {
        val repository = iniciar()
        completarFormulario(TipoMovimiento.AJUSTE, "0", "")
        viewModel.procesarFormularioMovimiento("Operador de prueba") { error("Ajuste sin motivo") }
        assertNull(viewModel.estadoFormularioMovimiento.value.errores.cantidadError)
        assertNotNull(viewModel.estadoFormularioMovimiento.value.errores.motivoError)

        viewModel.onMotivoMovimientoChanged("Conteo físico")
        val completado = CompletableDeferred<Unit>()
        viewModel.procesarFormularioMovimiento("Operador de prueba") { completado.complete(Unit) }
        completado.await()

        assertEquals(0, repository.obtenerProductoPorCodigo(producto.codigo)?.stockActual)
        val movimiento = repository.movimientos.first().single()
        assertEquals(TipoMovimiento.AJUSTE, movimiento.tipo)
        assertEquals(0, movimiento.cantidad)
        assertEquals("Conteo físico", movimiento.motivo)
        assertEquals(FormularioMovimientoEstado(), viewModel.estadoFormularioMovimiento.value)
    }

    @Test
    fun `la entrada que desborda y el ajuste negativo no modifican el stock ni el historial`() = runTest {
        val repository = iniciar()
        val desbordamiento = registrar(TipoMovimiento.ENTRADA, Int.MAX_VALUE)
        val ajusteNegativo = registrar(TipoMovimiento.AJUSTE, -1)

        assertEquals(false to "El movimiento dejaría un stock fuera del rango permitido.", desbordamiento)
        assertEquals(false to "El saldo del ajuste debe ser cero o mayor.", ajusteNegativo)
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    private fun iniciar(productoDao: ProductoDao = productos, movimientoDao: MovimientoDao = historial): InventarioRepository {
        val repository = inventarioParaPruebas(productoDao, movimientoDao)
        viewModel = MovimientoViewModel(repository) { TipoMovimiento.entries.toSet() }
        return repository
    }

    private fun completarFormulario(tipo: TipoMovimiento, cantidad: String, motivo: String, codigo: String = producto.codigo) {
        viewModel.onProductoMovimientoChanged(codigo)
        viewModel.onTipoMovimientoChanged(tipo)
        viewModel.onCantidadMovimientoChanged(cantidad)
        viewModel.onMotivoMovimientoChanged(motivo)
    }

    private fun observarEnvio(enviar: () -> Unit): Job {
        val padre = viewModel.viewModelScope.coroutineContext[Job]!!
        val tareasExistentes = padre.children.toSet()
        enviar()
        return padre.children.single { it !in tareasExistentes }
    }

    private suspend fun registrar(tipo: TipoMovimiento, cantidad: Int, motivo: String = "Conteo de prueba"): Pair<Boolean, String?> {
        val resultado = CompletableDeferred<Pair<Boolean, String?>>()
        viewModel.registrarMovimiento(producto.codigo, tipo, cantidad, motivo, "Operador de prueba") { exito, error ->
            resultado.complete(exito to error)
        }
        return resultado.await()
    }
}
