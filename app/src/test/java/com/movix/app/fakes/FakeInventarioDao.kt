package com.movix.app.fakes

import com.movix.app.database.ProductoDao
import com.movix.app.database.MovimientoDao
import com.movix.app.model.DatosEdicionProducto
import com.movix.app.model.Producto
import com.movix.app.model.MovimientoEntity
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun inventarioParaPruebas(productoDao: ProductoDao, movimientoDao: MovimientoDao): InventarioRepository {
    val mutex = Mutex()
    return InventarioRepository(productoDao, movimientoDao) { operacion -> mutex.withLock { operacion() } }
}

class FakeProductoDao(
    productosIniciales: List<Producto> = emptyList()
) : ProductoDao {

    private val productos = MutableStateFlow(productosIniciales)

    override fun obtenerTodos(): Flow<List<Producto>> =
        productos

    override suspend fun obtenerPorCodigo(
        codigo: String
    ): Producto? =
        productos.value.find { it.codigo == codigo }

    override suspend fun obtenerCodigos(): List<String> = productos.value.map { it.codigo }

    override suspend fun insertar(producto: Producto) {
        productos.update { lista ->
            check(lista.none { it.codigo == producto.codigo }) { "Código duplicado" }
            (lista + producto).sortedBy { it.codigo }
        }
    }

    override suspend fun actualizar(producto: Producto): Int {
        val anteriores = productos.getAndUpdate { lista ->
            lista.map {
                if (it.codigo == producto.codigo) producto
                else it
            }
        }
        return anteriores.count { it.codigo == producto.codigo }
    }

    override suspend fun actualizarFicha(datos: DatosEdicionProducto): Int {
        val anteriores = productos.getAndUpdate { lista ->
            lista.map { producto ->
                if (producto.codigo == datos.codigo) producto.copy(
                    nombre = datos.nombre,
                    descripcion = datos.descripcion,
                    categoria = datos.categoria,
                    tipo = datos.tipo,
                    precio = datos.precio,
                    detalle = datos.detalle
                ) else producto
            }
        }
        return anteriores.count { it.codigo == datos.codigo }
    }

    override suspend fun eliminar(producto: Producto) {
        productos.update { lista ->
            lista.filterNot { it.codigo == producto.codigo }
        }
    }
}

class FakeMovimientoDao : MovimientoDao {

    private val movimientos =
        MutableStateFlow<List<MovimientoEntity>>(emptyList())

    override fun obtenerMovimientos():
        Flow<List<MovimientoEntity>> = movimientos.map { it.asReversed() }

    override suspend fun tieneHistorial(codigo: String): Boolean =
        movimientos.value.any { it.codigoProducto == codigo }

    override suspend fun insertarMovimiento(
        movimiento: MovimientoEntity
    ) {
        movimientos.update { lista ->
            check(lista.none { it.id == movimiento.id }) { "Identificador de movimiento duplicado" }
            lista + movimiento
        }
    }
}
