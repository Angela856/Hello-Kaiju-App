package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.FormularioProductoViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FormularioProductoViewModelTest {

    @Test
    fun actualizaCamposYValidaFormulario() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        val repository = inventarioParaPruebas(
            FakeProductoDao(),
            FakeMovimientoDao()
        )

        val vm = FormularioProductoViewModel(repository, puedeCrear = { true })

        try {
            var guardado = false

            vm.guardar { guardado = true }
            runCurrent()

            assertFalse(guardado)
            assertNotNull(vm.estado.value.error)

            vm.onCodigoChanged("PRD-1001")
            vm.onNombreChanged("Polera")
            vm.onDescripcionChanged("Producto de prueba")
            vm.onCategoriaChanged("Anime")
            vm.onPrecioChanged("10000")
            vm.onStockActualChanged("10")
            vm.onStockMinimoChanged("5")

            val estado = vm.estado.value

            assertEquals("PRD-1001", estado.codigo)
            assertEquals("Polera", estado.nombre)
            assertEquals("Producto de prueba", estado.descripcion)
            assertEquals("Anime", estado.categoria)
            assertEquals("10000", estado.precio)
            assertEquals("10", estado.stockActual)
            assertEquals("5", estado.stockMinimo)

            vm.onPrecioChanged("-100")
            vm.guardar { guardado = true }
            runCurrent()

            assertFalse(guardado)
            assertNotNull(vm.estado.value.error)

            vm.onPrecioChanged("10000")
            vm.onStockActualChanged("-1")
            vm.guardar { guardado = true }
            runCurrent()

            assertFalse(guardado)
            assertNotNull(vm.estado.value.error)

            assertNull(
                repository.obtenerProductoPorCodigo("PRD-1001")
            )

        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
