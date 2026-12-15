package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.FormularioProductoViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuardarProductoViewModelTest {

    @Test
    fun guardaProductoValido() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        val repository = inventarioParaPruebas(
            FakeProductoDao(),
            FakeMovimientoDao()
        )

        val vm = FormularioProductoViewModel(repository, puedeCrear = { true })

        try {
            vm.onCodigoChanged("PRD-1001")
            vm.onNombreChanged("Polera")
            vm.onDescripcionChanged("Producto de prueba")
            vm.onCategoriaChanged("Anime")
            vm.onPrecioChanged("10000")
            vm.onStockActualChanged("10")
            vm.onStockMinimoChanged("5")

            val resultado = CompletableDeferred<Unit>()

            vm.guardar {
                resultado.complete(Unit)
            }

            resultado.await()

            val producto =
                repository.obtenerProductoPorCodigo("PRD-1001")

            assertNotNull(producto)
            assertEquals("Polera", producto?.nombre)
            assertEquals(10000, producto?.precio)
            assertEquals(10, producto?.stockActual)
            assertEquals(5, producto?.stockMinimo)
            assertNull(vm.estado.value.error)

        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
