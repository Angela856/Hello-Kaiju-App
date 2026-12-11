package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.EscanerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EscanerViewModelTest {

    @Test
    fun validaCodigosDelEscaner() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        val producto = Producto(
            codigo = "PRD-1001",
            nombre = "Polera",
            descripcion = "Producto de prueba",
            categoria = "Anime",
            tipo = "Estándar",
            precio = 10000,
            stockActual = 10,
            stockMinimo = 5
        )

        val repository = InventarioRepository(
            FakeProductoDao(listOf(producto)),
            FakeMovimientoDao()
        )

        val vm = EscanerViewModel(repository)

        try {
            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler)
            ) {
                vm.productoEncontrado.collect()
            }

            runCurrent()
            assertNull(vm.productoEncontrado.value)

            vm.onCodigoDetectado("PRD-1001")
            runCurrent()
            assertEquals(producto, vm.productoEncontrado.value)

            vm.onCodigoDetectado("")
            runCurrent()
            assertEquals("PRD-1001", vm.codigo.value)

            vm.onCodigoDetectado("PRD-1001")
            runCurrent()
            assertEquals(producto, vm.productoEncontrado.value)

            vm.actualizarCodigo("prd-1001")
            runCurrent()
            assertEquals(producto, vm.productoEncontrado.value)

            vm.actualizarCodigo("PRD-9999")
            runCurrent()
            assertNull(vm.productoEncontrado.value)

            vm.actualizarCodigo("")
            runCurrent()
            assertEquals("", vm.codigo.value)
            assertNull(vm.productoEncontrado.value)

        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
