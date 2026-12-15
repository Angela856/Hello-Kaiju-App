package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.model.Producto
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.AlertasViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlertasViewModelTest {

    @Test
    fun muestraProductosConStockBajo() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        val producto = Producto(
            codigo = "PRD-1001",
            nombre = "Polera",
            descripcion = "Producto de prueba",
            categoria = "Anime",
            tipo = "Estándar",
            precio = 10000,
            stockActual = 2,
            stockMinimo = 5
        )

        val productos = listOf(
            producto,
            producto.copy(
                codigo = "PRD-1002",
                stockActual = 5
            ),
            producto.copy(
                codigo = "PRD-1003",
                stockActual = 20
            )
        )

        val repository = inventarioParaPruebas(
            FakeProductoDao(productos),
            FakeMovimientoDao()
        )

        val vm = AlertasViewModel(repository) { true }

        try {
            backgroundScope.launch(
                UnconfinedTestDispatcher(testScheduler)
            ) {
                vm.productosEnAlerta.collect()
            }

            runCurrent()

            assertEquals(
                listOf("PRD-1001", "PRD-1002"),
                vm.productosEnAlerta.value.map { it.codigo }
            )
        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
