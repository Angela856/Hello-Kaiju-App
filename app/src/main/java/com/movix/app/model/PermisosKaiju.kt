package com.movix.app.model

import com.movix.app.model.Movimiento.TipoMovimiento

internal enum class AccesoKaiju {
    CONSULTAR_PRODUCTOS,
    CONSULTAR_ALERTAS,
    REGISTRAR_MOVIMIENTOS,
    CREAR_PRODUCTOS,
    EDITAR_PRODUCTOS,
    GESTION_USUARIOS,
    POKEDEX
}

internal object PermisosKaiju {
    fun permite(usuario: Usuario?, acceso: AccesoKaiju): Boolean {
        if (usuario?.activo != true) return false
        return when (acceso) {
            AccesoKaiju.CONSULTAR_PRODUCTOS, AccesoKaiju.POKEDEX -> true
            AccesoKaiju.CONSULTAR_ALERTAS -> usuario.rol != Usuario.Rol.VENDEDOR
            AccesoKaiju.REGISTRAR_MOVIMIENTOS -> tiposMovimiento(usuario).isNotEmpty()
            AccesoKaiju.CREAR_PRODUCTOS,
            AccesoKaiju.EDITAR_PRODUCTOS,
            AccesoKaiju.GESTION_USUARIOS -> usuario.rol == Usuario.Rol.ADMINISTRADOR
        }
    }

    fun tiposMovimiento(usuario: Usuario?): Set<TipoMovimiento> {
        if (usuario?.activo != true) return emptySet()
        return when (usuario.rol) {
            Usuario.Rol.ADMINISTRADOR -> setOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE)
            Usuario.Rol.ENCARGADO_INVENTARIO -> setOf(
                TipoMovimiento.ENTRADA, TipoMovimiento.SALIDA_VENTA, TipoMovimiento.SALIDA_CONSUMO, TipoMovimiento.AJUSTE
            )
            Usuario.Rol.VENDEDOR -> setOf(TipoMovimiento.SALIDA_VENTA)
        }
    }
}
