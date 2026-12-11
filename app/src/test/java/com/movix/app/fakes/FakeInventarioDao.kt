package com.movix.app.fakes

import com.movix.app.database.ProductoDao
import com.movix.app.database.MovimientoDao
import com.movix.app.model.Producto
import com.movix.app.model.MovimientoEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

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

    override suspend fun insertar(producto: Producto) {
        productos.update { lista ->
            (lista.filterNot { it.codigo == producto.codigo } +
                producto).sortedBy { it.codigo }
        }
    }

    override suspend fun actualizar(producto: Producto) {
        productos.update { lista ->
            lista.map {
                if (it.codigo == producto.codigo) producto
                else it
            }
        }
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
        Flow<List<MovimientoEntity>> = movimientos

    override suspend fun insertarMovimiento(
        movimiento: MovimientoEntity
    ) {
        movimientos.update { it + movimiento }
    }
}
