package com.movix.app.model
import androidx.room.Entity
import androidx.room.PrimaryKey

internal const val ERROR_PRECIO_PRODUCTO = "El precio debe ser un número entero mayor que cero."

internal fun precioProductoValido(precio: Int?): Boolean = precio != null && precio > 0

@Entity(tableName = "productos")
data class Producto(
    @PrimaryKey
    val codigo: String,
    val nombre: String,
    val descripcion: String,
    val categoria: String,
    val tipo: String,
    val precio: Int,
    val stockActual: Int,
    val stockMinimo: Int,
    val detalle: String = ""
) {
    val enAlerta: Boolean
        get() = stockActual <= stockMinimo
}
