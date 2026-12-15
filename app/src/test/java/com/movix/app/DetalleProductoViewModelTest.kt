package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.model.Producto
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.DetalleProductoViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetalleProductoViewModelTest {

    @Test
    fun encuentraProductoPorCodigo() = runTest {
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

        val repository = inventarioParaPruebas(
            FakeProductoDao(listOf(producto)),
            FakeMovimientoDao()
        )

        val vm = DetalleProductoViewModel(
            repository,
            "PRD-1001"
        )

        val vmInexistente = DetalleProductoViewModel(
            repository,
            "PRD-9999"
        )

        try {
            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler)
            ) {
                vm.estado.collect()
            }

            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler)
            ) {
                vmInexistente.estado.collect()
            }

            runCurrent()

            assertEquals(producto, vm.estado.value.producto)
            assertFalse(vmInexistente.estado.value.cargando)
            assertNull(vmInexistente.estado.value.producto)

        } finally {
            vm.viewModelScope.cancel()
            vmInexistente.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
