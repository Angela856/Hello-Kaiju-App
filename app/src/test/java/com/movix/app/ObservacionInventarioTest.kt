package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.productoDePrueba
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.AlertasViewModel
import com.movix.app.viewmodel.EscanerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObservacionInventarioTest {
    @Test
    fun `el escaner actualiza el producto al cambiar el catalogo sin volver a leer el codigo`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val producto = productoDePrueba()
        val repository = inventarioParaPruebas(FakeProductoDao(), FakeMovimientoDao())
        val viewModel = EscanerViewModel(repository)

        try {
            backgroundScope.launch { viewModel.productoEncontrado.collect {} }
            val lectura = "  prd-prueba  "
            viewModel.onCodigoDetectado(lectura)
            runCurrent()
            assertNull(viewModel.productoEncontrado.value)
            assertEquals(lectura, viewModel.codigo.value)

            repository.agregarProducto(producto)
            runCurrent()
            assertEquals(producto, viewModel.productoEncontrado.value)

            val editado = producto.copy(nombre = "Nueva ficha", stockActual = 2)
            repository.actualizarProducto(editado)
            runCurrent()
            assertEquals(editado, viewModel.productoEncontrado.value)

            repository.eliminarProducto(editado)
            runCurrent()
            assertNull(viewModel.productoEncontrado.value)
            assertEquals(lectura, viewModel.codigo.value)
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `el escaneo simulado selecciona un codigo de demostracion y lo consulta en el catalogo`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val codigosDelCatalogo = listOf("KJ-POL-01", "KJ-POL-02", "KJ-PLE-01", "KJ-BAG-01", "KJ-PLE-04")
        val catalogo = codigosDelCatalogo.associateWith { productoDePrueba(codigo = it) }
        val repository = inventarioParaPruebas(FakeProductoDao(catalogo.values.toList()), FakeMovimientoDao())
        val viewModel = EscanerViewModel(repository)

        try {
            backgroundScope.launch { viewModel.productoEncontrado.collect {} }
            viewModel.simularEscaneo()
            runCurrent()

            val codigo = viewModel.codigo.value
            assertTrue(codigo in codigosDelCatalogo || codigo == "PRD-9999")
            assertEquals(catalogo[codigo], viewModel.productoEncontrado.value)
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `las alertas incorporan el producto al llegar al minimo y lo retiran cuando se recupera`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val producto = productoDePrueba(stockActual = 6, stockMinimo = 5)
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(producto)), FakeMovimientoDao())
        val viewModel = AlertasViewModel(repository) { true }

        try {
            backgroundScope.launch { viewModel.productosEnAlerta.collect {} }
            runCurrent()
            assertTrue(viewModel.productosEnAlerta.value.isEmpty())

            val enElMinimo = producto.copy(stockActual = 5)
            repository.actualizarProducto(enElMinimo)
            runCurrent()
            assertEquals(listOf(enElMinimo), viewModel.productosEnAlerta.value)

            val inferiorAlMinimo = producto.copy(stockActual = 4)
            repository.actualizarProducto(inferiorAlMinimo)
            runCurrent()
            assertEquals(listOf(inferiorAlMinimo), viewModel.productosEnAlerta.value)

            repository.actualizarProducto(producto)
            runCurrent()
            assertTrue(viewModel.productosEnAlerta.value.isEmpty())
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
