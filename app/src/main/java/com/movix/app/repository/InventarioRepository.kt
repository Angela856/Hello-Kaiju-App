package com.movix.app.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.movix.app.database.MovimientoDao
import com.movix.app.database.MovixDatabase
import com.movix.app.database.ProductoDao
import com.movix.app.model.DatosEdicionProducto
import com.movix.app.model.ERROR_PRECIO_PRODUCTO
import com.movix.app.model.Movimiento
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.model.Usuario
import com.movix.app.model.normalizarCodigoProducto
import com.movix.app.model.precioProductoValido
import com.movix.app.model.resolverCodigoProducto
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CodigoProductoDuplicado(cause: Throwable? = null) : Exception("El código ya está registrado.", cause)

class MovimientoInvalido(mensaje: String) : Exception(mensaje)

internal class ProductoInexistente : Exception("El producto ya no está disponible.")

class InventarioRepository internal constructor(
    private val productoDao: ProductoDao,
    private val movimientoDao: MovimientoDao,
    private val avisarStockMinimo: (Producto) -> Unit = {},
    private val enTransaccion: suspend (suspend () -> Unit) -> Unit
) {
    constructor(database: MovixDatabase, avisarStockMinimo: (Producto) -> Unit = {}) : this(
        database.productoDao(),
        database.movimientoDao(),
        avisarStockMinimo,
        { operacion -> database.withTransaction(operacion) }
    )

    val productos: Flow<List<Producto>> = productoDao.obtenerTodos()

    val movimientos: Flow<List<Movimiento>> = movimientoDao.obtenerMovimientos().map { entidades ->
        val formato = formatoFecha()
        entidades.map { entidad -> entidad to instanteDeMovimiento(entidad, formato) }
            .sortedByDescending { it.second }
            .map { (entity, _) ->
                Movimiento(
                    id = entity.id,
                    codigoProducto = entity.codigoProducto,
                    tipo = Movimiento.TipoMovimiento.valueOf(entity.tipo),
                    cantidad = entity.cantidad,
                    motivo = entity.motivo,
                    fecha = entity.fecha,
                    usuario = entity.usuario
                )
            }
    }

    suspend fun registrarMovimiento(
        codigoProducto: String,
        tipo: Movimiento.TipoMovimiento,
        cantidad: Int,
        motivo: String,
        usuario: String
    ) {
        if (!tipo.aceptaCantidad(cantidad)) {
            val mensaje = if (tipo == Movimiento.TipoMovimiento.AJUSTE) {
                "El saldo del ajuste debe ser cero o mayor."
            } else {
                "La cantidad debe ser mayor que cero."
            }
            throw MovimientoInvalido(mensaje)
        }
        if (tipo == Movimiento.TipoMovimiento.AJUSTE && motivo.isBlank()) {
            throw MovimientoInvalido("Todo ajuste exige indicar un motivo.")
        }

        var alerta: Producto? = null
        enTransaccion {
            val producto = obtenerProductoPorCodigo(codigoProducto)
                ?: throw MovimientoInvalido("El producto no existe.")
            val nuevoStock = when (tipo) {
                Movimiento.TipoMovimiento.ENTRADA -> producto.stockActual.toLong() + cantidad
                Movimiento.TipoMovimiento.SALIDA_VENTA,
                Movimiento.TipoMovimiento.SALIDA_CONSUMO -> {
                    if (cantidad > producto.stockActual) {
                        throw MovimientoInvalido("La cantidad a retirar supera el stock disponible.")
                    }
                    producto.stockActual.toLong() - cantidad
                }
                Movimiento.TipoMovimiento.AJUSTE -> cantidad.toLong()
            }
            if (nuevoStock !in 0L..Int.MAX_VALUE.toLong()) {
                throw MovimientoInvalido("El movimiento dejaría un stock fuera del rango permitido.")
            }

            val ahora = System.currentTimeMillis()
            movimientoDao.insertarMovimiento(
                MovimientoEntity(
                    id = "M$ahora-${UUID.randomUUID()}",
                    codigoProducto = producto.codigo,
                    tipo = tipo.name,
                    cantidad = cantidad,
                    motivo = motivo,
                    fecha = formatoFecha().format(Date(ahora)),
                    usuario = usuario
                )
            )
            val actualizado = producto.copy(stockActual = nuevoStock.toInt())
            actualizarProducto(actualizado)
            if (!producto.enAlerta && actualizado.enAlerta) alerta = actualizado
        }

        alerta?.let(avisarStockMinimo)
    }

    fun obtenerUsuarios(): List<Usuario> {
        return DatosDePrueba.usuarios
    }

    suspend fun obtenerProductoPorCodigo(codigo: String): Producto? {
        if (codigo.isBlank()) return null
        productoDao.obtenerPorCodigo(codigo)?.let { return it }
        val existente = resolverCodigoProducto(codigo, productoDao.obtenerCodigos()) ?: return null
        return productoDao.obtenerPorCodigo(existente)
    }

    suspend fun agregarProducto(nuevoProducto: Producto) {
        val codigo = normalizarCodigoProducto(nuevoProducto.codigo)
        require(codigo.isNotEmpty()) { "El código del producto es obligatorio." }
        require(precioProductoValido(nuevoProducto.precio)) { ERROR_PRECIO_PRODUCTO }
        validarStock(nuevoProducto)
        enTransaccion {
            if (productoDao.obtenerCodigos().any { normalizarCodigoProducto(it) == codigo }) {
                throw CodigoProductoDuplicado()
            }
            try {
                productoDao.insertar(nuevoProducto.copy(codigo = codigo))
            } catch (error: SQLiteConstraintException) {
                throw CodigoProductoDuplicado(error)
            }
        }
    }

    suspend fun actualizarProducto(producto: Producto) {
        validarStock(producto)
        check(productoDao.actualizar(producto) == 1) { "No se encontró la clave exacta del producto para actualizar." }
    }

    internal suspend fun obtenerProductoExacto(codigo: String): Producto? = productoDao.obtenerPorCodigo(codigo)

    internal suspend fun editarFichaProducto(datos: DatosEdicionProducto) {
        require(precioProductoValido(datos.precio)) { ERROR_PRECIO_PRODUCTO }
        if (productoDao.actualizarFicha(datos) == 0) throw ProductoInexistente()
    }

    suspend fun eliminarProducto(producto: Producto) {
        enTransaccion {
            check(!movimientoDao.tieneHistorial(producto.codigo)) { "El producto tiene movimientos registrados." }
            productoDao.eliminar(producto)
        }
    }

    private fun validarStock(producto: Producto) {
        require(producto.stockActual >= 0 && producto.stockMinimo >= 0) { "El stock debe ser cero o mayor." }
    }

    private fun formatoFecha() = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT).apply { isLenient = false }

    private fun instanteDeMovimiento(entidad: MovimientoEntity, formato: SimpleDateFormat): Long? {
        // Los IDs anteriores guardaban el instante en M<milisegundos>. Los nuevos añaden un UUID.
        val id = entidad.id
        val milisegundos = id.removePrefix("M").substringBefore('-')
        if (id.startsWith("M") && milisegundos.length == 13) {
            milisegundos.toLongOrNull()?.let { return it }
        }
        val posicion = ParsePosition(0)
        val fecha = formato.parse(entidad.fecha, posicion)
        return fecha?.time?.takeIf { posicion.index == entidad.fecha.length }
    }
}
