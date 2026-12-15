package com.movix.app

import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.Movimiento
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.repository.CodigoProductoDuplicado
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventarioRepositoryTest {
    @Test
    fun `editar y eliminar un producto por codigo conserva los demas registros`() = runTest {
        val original = productoDePrueba(codigo = "PRD-001")
        val otro = productoDePrueba(codigo = "PRD-002")
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(otro)), FakeMovimientoDao())
        assertNull(repository.obtenerProductoPorCodigo(original.codigo))

        repository.agregarProducto(original)
        val actualizado = original.copy(nombre = "Polera editada", precio = 1_500, stockActual = 12, stockMinimo = 2)
        repository.actualizarProducto(actualizado)

        assertEquals(actualizado, repository.obtenerProductoPorCodigo(original.codigo))
        assertEquals(listOf(actualizado, otro), repository.productos.first())

        repository.eliminarProducto(actualizado)

        assertNull(repository.obtenerProductoPorCodigo(original.codigo))
        assertEquals(listOf(otro), repository.productos.first())
    }

    @Test
    fun `el historial traduce los tipos y conserva los datos de cada movimiento`() = runTest {
        val dao = FakeMovimientoDao()
        val repository = inventarioParaPruebas(FakeProductoDao(), dao)
        val esperado = listOf(
            Movimiento("M1", "PRD-001", Movimiento.TipoMovimiento.ENTRADA, 3, fecha = "30/11/2026 10:00", usuario = "Operador uno"),
            Movimiento("M2", "PRD-001", Movimiento.TipoMovimiento.SALIDA_VENTA, 1, "Venta", "14/12/2026 10:10", "Operador dos"),
            Movimiento("M3", "PRD-002", Movimiento.TipoMovimiento.SALIDA_CONSUMO, 1, "Consumo", "14/12/2026 10:20", "Operador dos"),
            Movimiento("M4", "PRD-002", Movimiento.TipoMovimiento.AJUSTE, 8, "Conteo", "14/12/2026 10:30", "Operador uno")
        )
        val filas = listOf(
            MovimientoEntity("M1", "PRD-001", "ENTRADA", 3, "", "30/11/2026 10:00", "Operador uno"),
            MovimientoEntity("M2", "PRD-001", "SALIDA_VENTA", 1, "Venta", "14/12/2026 10:10", "Operador dos"),
            MovimientoEntity("M3", "PRD-002", "SALIDA_CONSUMO", 1, "Consumo", "14/12/2026 10:20", "Operador dos"),
            MovimientoEntity("M4", "PRD-002", "AJUSTE", 8, "Conteo", "14/12/2026 10:30", "Operador uno")
        )
        filas.forEach { dao.insertarMovimiento(it) }
        val historial = repository.movimientos.first()
        assertEquals(esperado.size, historial.size)
        assertEquals(esperado.reversed(), historial)
    }

    @Test
    fun `el alta normaliza codigos nuevos y rechaza conflictos con claves historicas sin renombrarlas`() = runTest {
        val legado = productoDePrueba(codigo = "Prd-Legado")
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(legado)), FakeMovimientoDao())
        val colision = runCatching { repository.agregarProducto(legado.copy(codigo = " prd-legado ", stockActual = 20)) }
        assertTrue(colision.exceptionOrNull() is CodigoProductoDuplicado)
        assertEquals(legado, repository.obtenerProductoPorCodigo(" PRD-LEGADO "))

        val nuevo = productoDePrueba(codigo = " nuevo ")
        repository.agregarProducto(nuevo)
        assertEquals(nuevo.copy(codigo = "NUEVO"), repository.obtenerProductoPorCodigo("NUEVO"))
        assertEquals(setOf("NUEVO", "Prd-Legado"), repository.productos.first().map { it.codigo }.toSet())
    }

    @Test
    fun `una coincidencia canonica ambigua requiere la clave historica exacta`() = runTest {
        val primero = productoDePrueba(codigo = "Mixto", stockActual = 3)
        val segundo = productoDePrueba(codigo = "mixto", stockActual = 5)
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(primero, segundo)), FakeMovimientoDao())

        assertNull(repository.obtenerProductoPorCodigo("MIXTO"))
        assertEquals(primero, repository.obtenerProductoPorCodigo("Mixto"))
        assertEquals(segundo, repository.obtenerProductoPorCodigo("mixto"))
        assertTrue(runCatching { repository.actualizarProducto(primero.copy(codigo = "MIXTO")) }.isFailure)
        assertEquals(listOf(primero, segundo), repository.productos.first())
    }

    @Test
    fun `registrar movimientos genera ids distintos y protege la referencia del producto`() = runTest {
        val producto = productoDePrueba(codigo = "Prd-Legado")
        val repository = inventarioParaPruebas(FakeProductoDao(listOf(producto)), FakeMovimientoDao())
        repository.registrarMovimiento(" prd-legado ", Movimiento.TipoMovimiento.ENTRADA, 1, "Recepción", "Operador de prueba")
        repository.registrarMovimiento(producto.codigo, Movimiento.TipoMovimiento.AJUSTE, 3, "Conteo", "Operador de prueba")

        val movimientos = repository.movimientos.first()
        assertEquals(2, movimientos.map { it.id }.toSet().size)
        assertEquals(listOf(Movimiento.TipoMovimiento.AJUSTE, Movimiento.TipoMovimiento.ENTRADA), movimientos.map { it.tipo })
        assertTrue(movimientos.all { it.codigoProducto == producto.codigo })
        assertTrue(runCatching { repository.eliminarProducto(producto) }.isFailure)
        assertEquals(3, repository.obtenerProductoPorCodigo(producto.codigo)?.stockActual)
        assertEquals(movimientos, repository.movimientos.first())
    }

    @Test
    fun `una baja fallida conserva el producto y propaga el error de persistencia`() = runTest {
        val original = productoDePrueba()
        val fallo = IOException("No se pudo borrar el producto de prueba")
        val dao = object : ProductoDao by FakeProductoDao(listOf(original)) {
            override suspend fun eliminar(producto: Producto) {
                throw fallo
            }
        }
        val repository = inventarioParaPruebas(dao, FakeMovimientoDao())

        val resultado = runCatching { repository.eliminarProducto(original) }

        val error = resultado.exceptionOrNull()
        assertEquals(IOException::class.java, error?.javaClass)
        assertEquals(fallo.message, error?.message)
        // Stack trace recovery can copy the exception when it crosses Dispatchers.IO.
        assertTrue(error === fallo || error?.cause === fallo)
        assertEquals(original, repository.obtenerProductoPorCodigo(original.codigo))
        assertEquals(listOf(original), repository.productos.first())
    }
}
