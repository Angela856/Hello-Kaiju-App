package com.movix.app

import androidx.lifecycle.viewModelScope
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.model.Producto
import com.movix.app.model.Movimiento
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.viewmodel.MovimientoViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MovimientoViewModelTest {

    @Test
    fun registraMovimientosYValidaStock() = runTest {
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

        val vm = MovimientoViewModel(repository) { Movimiento.TipoMovimiento.entries.toSet() }

        suspend fun registrar(
            tipo: Movimiento.TipoMovimiento,
            cantidad: Int
        ): Boolean {
            val resultado = CompletableDeferred<Boolean>()

            vm.registrarMovimiento(
                codigoProducto = "PRD-1001",
                tipo = tipo,
                cantidad = cantidad,
                motivo = "Prueba unitaria",
                usuarioActual = "Charlie"
            ) { exito, _ ->
                resultado.complete(exito)
            }

            return resultado.await()
        }

        suspend fun stock(): Int? =
            repository.obtenerProductoPorCodigo(
                "PRD-1001"
            )?.stockActual

        try {
            assertTrue(
                registrar(Movimiento.TipoMovimiento.ENTRADA, 5)
            )
            assertEquals(15, stock())

            assertTrue(
                registrar(Movimiento.TipoMovimiento.SALIDA_VENTA, 3)
            )
            assertEquals(12, stock())

            assertTrue(
                registrar(Movimiento.TipoMovimiento.AJUSTE, 8)
            )
            assertEquals(8, stock())

            assertFalse(
                registrar(Movimiento.TipoMovimiento.SALIDA_CONSUMO, 20)
            )
            assertEquals(8, stock())

            assertFalse(
                registrar(Movimiento.TipoMovimiento.ENTRADA, 0)
            )
            assertEquals(8, stock())

        } finally {
            vm.viewModelScope.cancel()
            backgroundScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
