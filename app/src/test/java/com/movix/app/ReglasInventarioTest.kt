package com.movix.app

import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.FormularioMovimientoEstado
import com.movix.app.model.FormularioProductoEstado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasInventarioTest {
    @Test
    fun `el producto alerta con stock inferior o igual al minimo y deja de alertar al superarlo`() {
        val enElMinimo = productoDePrueba(stockActual = 5, stockMinimo = 5)

        assertTrue(enElMinimo.copy(stockActual = 4).enAlerta)
        assertTrue(enElMinimo.enAlerta)
        assertFalse(enElMinimo.copy(stockActual = 6).enAlerta)
        assertTrue(enElMinimo.copy(stockActual = 0, stockMinimo = 0).enAlerta)
    }

    @Test
    fun `un error independiente del formulario de movimiento impide considerar valido el borrador`() {
        val sinErrores = FormularioMovimientoEstado.Errores()

        assertFalse(sinErrores.tieneErrores)
        assertTrue(sinErrores.copy(productoError = "Producto obligatorio").tieneErrores)
        assertTrue(sinErrores.copy(cantidadError = "Cantidad inválida").tieneErrores)
        assertTrue(sinErrores.copy(motivoError = "Motivo obligatorio").tieneErrores)
    }

    @Test
    fun `el estado de producto conserva los datos del borrador al editar precio y umbral`() {
        val borrador = FormularioProductoEstado(codigo = "PRD-001", nombre = "Polera", detalle = "Talla M")
        val editado = borrador.copy(precioText = "1500", stockMinimoText = "0")

        assertEquals("5", borrador.stockMinimoText)
        assertEquals("", borrador.precioText)
        assertEquals("PRD-001", editado.codigo)
        assertEquals("Polera", editado.nombre)
        assertEquals("Talla M", editado.detalle)
        assertEquals("1500", editado.precioText)
        assertEquals("0", editado.stockMinimoText)
    }

    @Test
    fun `el estado de errores del producto detecta cualquier campo invalido de forma independiente`() {
        val sinErrores = FormularioProductoEstado.Errores()

        assertFalse(sinErrores.tieneErrores)
        assertTrue(sinErrores.copy(codigoError = "Código duplicado").tieneErrores)
        assertTrue(sinErrores.copy(nombreError = "Nombre obligatorio").tieneErrores)
        assertTrue(sinErrores.copy(precioError = "Precio inválido").tieneErrores)
        assertTrue(sinErrores.copy(stockMinimoError = "Umbral inválido").tieneErrores)
    }
}
