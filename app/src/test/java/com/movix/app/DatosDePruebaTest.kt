package com.movix.app

import com.movix.app.model.Movimiento.TipoMovimiento
import com.movix.app.repository.DatosDePrueba
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatosDePruebaTest {
    @Test
    fun `el catalogo de precarga conserva codigos unicos para escaneo y cantidades validas`() {
        val catalogo = DatosDePrueba.productosIniciales
        val codigosNormalizados = catalogo.map { it.codigo.trim().uppercase(Locale.ROOT) }

        assertTrue(catalogo.isNotEmpty())
        assertEquals("El escáner debe distinguir todos los códigos", catalogo.size, codigosNormalizados.toSet().size)
        catalogo.forEach { producto ->
            assertTrue("Código inválido: ${producto.codigo}", producto.codigo.isNotBlank() && producto.codigo == producto.codigo.trim())
            assertTrue("Nombre o categoría vacíos: ${producto.codigo}", producto.nombre.isNotBlank() && producto.categoria.isNotBlank())
            assertTrue("Precio o existencias negativos: ${producto.codigo}", producto.precio >= 0 && producto.stockActual >= 0 && producto.stockMinimo >= 0)
        }
    }

    @Test
    fun `el historial de precarga referencia productos reales y tiene identificadores y fechas validos`() {
        val codigos = DatosDePrueba.productosIniciales.map { it.codigo }.toSet()
        val historial = DatosDePrueba.movimientosIniciales
        val formato = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT).apply { isLenient = false }

        assertTrue(historial.isNotEmpty())
        assertEquals(historial.size, historial.map { it.id }.toSet().size)
        historial.forEach { movimiento ->
            assertTrue("Código huérfano: ${movimiento.id}", movimiento.codigoProducto in codigos)
            assertTrue(movimiento.id.isNotBlank() && movimiento.usuario.isNotBlank())
            if (movimiento.tipo == TipoMovimiento.AJUSTE) {
                assertTrue(movimiento.motivo.isNotBlank() && movimiento.cantidad >= 0)
            } else {
                assertTrue(movimiento.cantidad > 0)
            }
            val posicion = ParsePosition(0)
            assertNotNull(movimiento.fecha, formato.parse(movimiento.fecha, posicion))
            assertEquals(movimiento.fecha, movimiento.fecha.length, posicion.index)
        }
    }

    @Test
    fun `el saldo de los productos con movimientos de ejemplo coincide con el historial inicial`() {
        val formato = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT).apply { isLenient = false }
        val stockPorCodigo = DatosDePrueba.productosIniciales.associate { it.codigo to it.stockActual.toLong() }
        val historialPorCodigo = DatosDePrueba.movimientosIniciales.groupBy { it.codigoProducto }

        assertTrue(historialPorCodigo.isNotEmpty())
        historialPorCodigo.forEach { (codigo, historial) ->
            val cronologico = historial.sortedBy { formato.parse(it.fecha) }
            assertTrue(cronologico.first().tipo in setOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE))
            var saldo = 0L
            cronologico.forEach { movimiento ->
                saldo = when (movimiento.tipo) {
                    TipoMovimiento.ENTRADA -> saldo + movimiento.cantidad
                    TipoMovimiento.SALIDA_VENTA, TipoMovimiento.SALIDA_CONSUMO -> saldo - movimiento.cantidad
                    TipoMovimiento.AJUSTE -> movimiento.cantidad.toLong()
                }
                assertTrue("Saldo negativo para $codigo en ${movimiento.id}", saldo >= 0)
            }
            assertEquals("Existencias iniciales de $codigo", stockPorCodigo[codigo], saldo)
        }
    }
}
