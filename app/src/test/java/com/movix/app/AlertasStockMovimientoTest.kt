package com.movix.app

import com.movix.app.database.MovimientoDao
import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.Movimiento.TipoMovimiento
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertasStockMovimientoTest {
    private val producto = productoDePrueba().copy(stockActual = 10, stockMinimo = 3)
    private val productos = FakeProductoDao(listOf(producto))
    private val movimientos = FakeMovimientoDao()
    private val alertas = mutableListOf<Producto>()

    @Test
    fun `la alerta se entrega despues de confirmar ambos cambios y solo al cruzar el minimo`() = runTest {
        var confirmada = false
        val repository = InventarioRepository(productos, movimientos, {
            assertTrue(confirmada)
            alertas.add(it)
        }) { operacion ->
            confirmada = false
            operacion()
            assertTrue(alertas.isEmpty())
            assertEquals(3, productos.obtenerPorCodigo(producto.codigo)?.stockActual)
            assertEquals(1, movimientos.obtenerMovimientos().first().size)
            confirmada = true
        }

        repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 7, "", "Operador")
        assertEquals(listOf(producto.copy(stockActual = 3)), alertas)
    }

    @Test
    fun `un descenso sostenido avisa una vez y reponer stock permite una alerta nueva`() = runTest {
        val repository = InventarioRepository(productos, movimientos, { alertas.add(it) }) { it() }
        fun stocksNotificados() = alertas.map { it.stockActual }

        repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 2, "", "Operador")
        assertTrue(alertas.isEmpty())

        repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_CONSUMO, 6, "", "Operador")
        repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 1, "", "Operador")
        repository.registrarMovimiento(producto.codigo, TipoMovimiento.ENTRADA, 2, "", "Operador")
        assertEquals(listOf(2), stocksNotificados())

        repository.registrarMovimiento(producto.codigo, TipoMovimiento.ENTRADA, 5, "", "Operador")
        repository.registrarMovimiento(producto.codigo, TipoMovimiento.AJUSTE, 0, "Conteo físico", "Operador")
        assertEquals(listOf(2, 0), stocksNotificados())
    }

    @Test
    fun `operaciones rechazadas y fallos de insercion actualizacion o commit no emiten alertas`() = runTest {
        val normal = InventarioRepository(productos, movimientos, { alertas.add(it) }) { it() }
        assertTrue(runCatching {
            normal.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 11, "", "Operador")
        }.isFailure)
        assertTrue(runCatching {
            normal.registrarMovimiento(producto.codigo, TipoMovimiento.AJUSTE, 0, "", "Operador")
        }.isFailure)
        assertTrue(runCatching {
            normal.registrarMovimiento("inexistente", TipoMovimiento.SALIDA_VENTA, 2, "", "Operador")
        }.isFailure)

        val daoInsercionFallida = object : MovimientoDao by movimientos {
            override suspend fun insertarMovimiento(movimiento: MovimientoEntity) = error("Inserción fallida")
        }
        val daoActualizacionFallida = object : ProductoDao by productos {
            override suspend fun actualizar(producto: Producto): Int = error("Actualización fallida")
        }
        val fallos = listOf(
            InventarioRepository(productos, daoInsercionFallida, { alertas.add(it) }) { it() },
            InventarioRepository(daoActualizacionFallida, movimientos, { alertas.add(it) }) { it() },
            InventarioRepository(productos, movimientos, { alertas.add(it) }) { operacion ->
                operacion()
                error("Commit rechazado")
            }
        )

        fallos.forEach { repository ->
            assertTrue(runCatching {
                repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 7, "", "Operador")
            }.isFailure)
        }
        assertTrue(alertas.isEmpty())
    }

    @Test
    fun `dos salidas concurrentes notifican solo la transaccion que cruza el minimo`() = runTest {
        val mutex = Mutex()
        val repository = InventarioRepository(productos, movimientos, { alertas.add(it) }) { operacion ->
            mutex.withLock { operacion() }
        }
        val primera = async {
            repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_VENTA, 7, "", "Operador")
        }
        val segunda = async {
            repository.registrarMovimiento(producto.codigo, TipoMovimiento.SALIDA_CONSUMO, 1, "", "Operador")
        }
        primera.await()
        segunda.await()

        assertTrue(alertas.single().stockActual in 2..3)
        assertEquals(2, productos.obtenerPorCodigo(producto.codigo)?.stockActual)
        assertEquals(2, movimientos.obtenerMovimientos().first().size)
    }
}
