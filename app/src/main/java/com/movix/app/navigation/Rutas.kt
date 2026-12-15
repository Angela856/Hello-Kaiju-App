package com.movix.app.navigation

import android.os.Bundle
import androidx.navigation.NavType

sealed class Rutas(val ruta: String) {
    object Login : Rutas("login")
    object Catálogo : Rutas("catalogo")
    object Movimiento : Rutas("movimiento")
    object Alertas : Rutas("alertas")
    object FormularioProducto : Rutas("formulario_producto")
    object DetalleProducto : Rutas("detalle_producto")
    object EdicionProducto : Rutas("editar_producto")
    object Escaner : Rutas("escaner")
    object Pokedex : Rutas("pokedex")

    object GestionUsuarios : Rutas("gestion_usuarios")
}

// Navigation ya decodifica el URI. El código literal "null" también es una clave válida.
internal object CodigoProductoNavType : NavType<String>(isNullableAllowed = false) {
    override fun get(bundle: Bundle, key: String): String? = bundle.getString(key)
    override fun put(bundle: Bundle, key: String, value: String) = bundle.putString(key, value)
    override fun parseValue(value: String): String = value
    override fun serializeAsValue(value: String): String = NavType.StringType.serializeAsValue(value)
}

internal fun rutaDetalleProducto(codigo: String): String =
    "${Rutas.DetalleProducto.ruta}/${CodigoProductoNavType.serializeAsValue(codigo)}"

internal fun rutaEdicionProducto(codigo: String): String =
    "${Rutas.EdicionProducto.ruta}/${CodigoProductoNavType.serializeAsValue(codigo)}"

internal fun rutaAltaConCodigo(codigo: String): String =
    "${Rutas.FormularioProducto.ruta}?codigo=${CodigoProductoNavType.serializeAsValue(codigo)}"
