package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.CatalogoViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogoViewModelTest {

    @Test
    fun filtraProductosPorNombreCodigoYCategoria() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        val polera = Producto(
            codigo = "PRD-1001",
            nombre = "Polera",
            descripcion = "Producto de prueba",
            categoria = "Anime",
            tipo = "Estándar",
            precio = 10000,
            stockActual = 10,
            stockMinimo = 5
        )

        val bolso = polera.copy(
            codigo = "PRD-1002",
            nombre = "Bolso",
            categoria = "Accesorios"
        )

        val repository = InventarioRepository(
            FakeProductoDao(listOf(polera, bolso)),
            FakeMovimientoDao()
        )

        val vm = CatalogoViewModel(repository)

        try {
            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler)
            ) {
                vm.productosFiltrados.collect()
            }

            runCurrent()
            assertEquals(2, vm.productosFiltrados.value.size)

            vm.actualizarFiltroBusqueda("polera")
            runCurrent()
            assertEquals(listOf(polera), vm.productosFiltrados.value)

            vm.actualizarFiltroBusqueda("PRD-1002")
            runCurrent()
            assertEquals(listOf(bolso), vm.productosFiltrados.value)

            vm.actualizarFiltroBusqueda("")
            vm.seleccionarCategoria("Accesorios")
            runCurrent()
            assertEquals(listOf(bolso), vm.productosFiltrados.value)

            vm.actualizarFiltroBusqueda("Polera")
            runCurrent()
            assertEquals(emptyList<Producto>(), vm.productosFiltrados.value)

        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
