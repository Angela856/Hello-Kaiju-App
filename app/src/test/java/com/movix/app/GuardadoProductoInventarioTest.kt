package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.Producto
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.FormularioProductoViewModel
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuardadoProductoInventarioTest {
    private val dispatcher = StandardTestDispatcher()
    private val productos = FakeProductoDao()
    private lateinit var viewModel: FormularioProductoViewModel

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
    fun `un codigo existente incluso con espacios no sobrescribe la ficha original`() = runTest {
        val original = productoDePrueba()
        val repository = iniciar(FakeProductoDao(listOf(original)), codigoInicial = " ${original.codigo} ")
        completarFormulario(nombre = "Ficha distinta")
        viewModel.guardar { error("Un alta duplicada informó éxito") }
        runCurrent()

        assertEquals("El código ya está registrado.", viewModel.estado.value.error)
        assertEquals("Ficha distinta", viewModel.estado.value.nombre)
        assertFalse(viewModel.estado.value.guardando)
        assertEquals(listOf(original), repository.productos.first())
        viewModel.onCodigoChanged("OTRO-CODIGO")
        assertNull(viewModel.estado.value.error)
    }

    @Test
    fun `el formulario diferencia los errores de nombre precio stock inicial y stock minimo`() = runTest {
        val repository = iniciar(codigoInicial = "CODIGO-DE-PRUEBA")
        completarFormulario(nombre = "  ")
        viewModel.guardar { error("Se aceptó un nombre vacío") }
        assertEquals("Debe ingresar el nombre del producto.", viewModel.estado.value.error)
        viewModel.onNombreChanged("Producto de prueba")

        for (precio in listOf("", "9.5", "-1", "0", "2147483648")) {
            viewModel.onPrecioChanged(precio)
            viewModel.guardar { error("Se aceptó un precio inválido") }
            assertEquals(precio, "El precio debe ser un número entero mayor que cero.", viewModel.estado.value.error)
        }
        viewModel.onPrecioChanged("1000")

        for (stock in listOf("", "dos", "-1", "2147483648")) {
            viewModel.onStockActualChanged(stock)
            viewModel.guardar { error("Se aceptó un stock inicial inválido") }
            assertEquals(stock, "Debe ingresar un stock válido.", viewModel.estado.value.error)
        }
        viewModel.onStockActualChanged("10")

        for (minimo in listOf("", "1.5", "-1", "2147483648")) {
            viewModel.onStockMinimoChanged(minimo)
            viewModel.guardar { error("Se aceptó un stock mínimo inválido") }
            assertEquals(minimo, "Debe ingresar un stock mínimo válido.", viewModel.estado.value.error)
        }
        runCurrent()

        assertFalse(viewModel.estado.value.guardando)
        assertTrue(repository.productos.first().isEmpty())
    }

    @Test
    fun `el producto sin codigo recibe uno utilizable y acepta un precio de uno y los limites de stock`() = runTest {
        val repository = iniciar()
        completarFormulario(nombre = "  Producto de prueba  ", precio = "1", stock = "0", minimo = Int.MAX_VALUE.toString())
        viewModel.onDescripcionChanged(" Descripción de prueba ")
        viewModel.onCategoriaChanged("Insumos")
        val guardado = CompletableDeferred<Unit>()
        viewModel.guardar { guardado.complete(Unit) }
        guardado.await()

        val producto = repository.productos.first().single()
        assertTrue(producto.codigo.matches(Regex("PRD-[1-9][0-9]{3}")))
        assertEquals(producto, repository.obtenerProductoPorCodigo(producto.codigo))
        assertEquals("Producto de prueba", producto.nombre)
        assertEquals("Descripción de prueba", producto.descripcion)
        assertEquals("Insumos", producto.categoria)
        assertEquals(1, producto.precio)
        assertEquals(0, producto.stockActual)
        assertEquals(Int.MAX_VALUE, producto.stockMinimo)
        assertNull(viewModel.estado.value.error)
        assertFalse(viewModel.estado.value.guardando)
    }

    @Test
    fun `el alta admite el precio maximo representable`() = runTest {
        val repository = iniciar(codigoInicial = "MAXIMO")
        completarFormulario(precio = Int.MAX_VALUE.toString())
        val guardado = CompletableDeferred<Unit>()
        viewModel.guardar { guardado.complete(Unit) }
        guardado.await()
        assertEquals(Int.MAX_VALUE, repository.productos.first().single().precio)
    }

    @Test
    fun `durante el guardado se conserva el borrador y se descarta un segundo envio del mismo formulario`() = runTest {
        val entradaAlDao = CompletableDeferred<Producto>()
        val permisoDeEscritura = CompletableDeferred<Unit>()
        val intentos = AtomicInteger()
        val daoControlado = object : ProductoDao by productos {
            override suspend fun insertar(producto: Producto) {
                intentos.incrementAndGet()
                entradaAlDao.complete(producto)
                permisoDeEscritura.await()
                productos.insertar(producto)
            }
        }
        val repository = iniciar(daoControlado, codigoInicial = "PENDIENTE")
        completarFormulario()
        val guardado = CompletableDeferred<Unit>()
        viewModel.guardar { guardado.complete(Unit) }
        val pendiente = entradaAlDao.await()

        viewModel.guardar { error("El segundo envío informó éxito") }
        viewModel.onNombreChanged("Edición durante el guardado")
        viewModel.onStockActualChanged("99")
        runCurrent()

        assertTrue(viewModel.estado.value.guardando)
        assertFalse(guardado.isCompleted)
        assertEquals(1, intentos.get())
        assertEquals(pendiente.nombre, viewModel.estado.value.nombre)
        assertEquals(pendiente.stockActual.toString(), viewModel.estado.value.stockActual)
        assertNull(repository.obtenerProductoPorCodigo(pendiente.codigo))

        permisoDeEscritura.complete(Unit)
        guardado.await()
        assertEquals(pendiente, repository.productos.first().single())
        assertFalse(viewModel.estado.value.guardando)
        assertNull(viewModel.estado.value.error)
    }

    @Test
    fun `si falla el guardado se libera el formulario y el usuario puede reintentar`() = runTest {
        val intentos = AtomicInteger()
        val daoControlado = object : ProductoDao by productos {
            override suspend fun insertar(producto: Producto) {
                if (intentos.getAndIncrement() == 0) throw IOException("Base de prueba no disponible")
                productos.insertar(producto)
            }
        }
        val repository = iniciar(daoControlado, codigoInicial = "RECUPERABLE")
        completarFormulario()
        viewModel.guardar { error("El guardado fallido informó éxito") }
        viewModel.viewModelScope.coroutineContext[Job]!!.children.single().join()

        assertEquals("No fue posible guardar el producto.", viewModel.estado.value.error)
        assertFalse(viewModel.estado.value.guardando)
        assertEquals("RECUPERABLE", viewModel.estado.value.codigo)
        assertTrue(repository.productos.first().isEmpty())

        val guardado = CompletableDeferred<Unit>()
        viewModel.guardar { guardado.complete(Unit) }
        guardado.await()

        assertEquals(2, intentos.get())
        assertEquals("RECUPERABLE", repository.productos.first().single().codigo)
        assertNull(viewModel.estado.value.error)
        assertFalse(viewModel.estado.value.guardando)
    }

    @Test
    fun `cancelar un guardado pendiente libera el formulario sin reportar exito ni error`() = runTest {
        val entradaAlDao = CompletableDeferred<Unit>()
        val permisoDeEscritura = CompletableDeferred<Unit>()
        val daoControlado = object : ProductoDao by productos {
            override suspend fun insertar(producto: Producto) {
                entradaAlDao.complete(Unit)
                permisoDeEscritura.await()
                productos.insertar(producto)
            }
        }
        val repository = iniciar(daoControlado, codigoInicial = "CANCELADO")
        completarFormulario()
        viewModel.guardar { error("El guardado cancelado informó éxito") }
        val tarea = viewModel.viewModelScope.coroutineContext[Job]!!.children.single()
        entradaAlDao.await()
        permisoDeEscritura.cancel()
        tarea.join()

        assertTrue(tarea.isCancelled)
        assertFalse(viewModel.estado.value.guardando)
        assertNull(viewModel.estado.value.error)
        assertEquals("CANCELADO", viewModel.estado.value.codigo)
        assertTrue(repository.productos.first().isEmpty())
    }

    @Test
    fun `perder el permiso con el alta encolada evita insertar productos o movimientos`() = runTest {
        val original = productoDePrueba()
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(original)), FakeMovimientoDao())
        var autorizado = true
        viewModel = FormularioProductoViewModel(repository, "ALTA-ENCOLADA", puedeCrear = { autorizado })
        completarFormulario()

        viewModel.guardar { error("Un alta sin permiso informó éxito") }
        assertTrue(viewModel.estado.value.guardando)
        autorizado = false
        runCurrent()

        assertEquals("Solo un administrador activo puede crear productos.", viewModel.estado.value.errorCarga)
        assertFalse(viewModel.estado.value.guardando)
        assertFalse(viewModel.estado.value.puedeModificar)
        assertEquals(listOf(original), repository.productos.first())
        assertTrue(repository.movimientos.first().isEmpty())
    }

    private fun iniciar(dao: ProductoDao = productos, codigoInicial: String = ""): InventarioRepository {
        val repository = inventarioParaPruebas(dao, FakeMovimientoDao())
        viewModel = FormularioProductoViewModel(repository, codigoInicial, puedeCrear = { true })
        return repository
    }

    private fun completarFormulario(nombre: String = "Producto de prueba", precio: String = "1000", stock: String = "10", minimo: String = "5") {
        viewModel.onNombreChanged(nombre)
        viewModel.onPrecioChanged(precio)
        viewModel.onStockActualChanged(stock)
        viewModel.onStockMinimoChanged(minimo)
    }
}
