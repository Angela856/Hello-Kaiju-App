package com.movix.app

import com.movix.app.model.AccesoKaiju
import com.movix.app.model.Movimiento.TipoMovimiento
import com.movix.app.model.PermisosKaiju
import com.movix.app.model.Usuario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermisosKaijuTest {
    @Test
    fun `la matriz permite unicamente las pantallas y operaciones autorizadas por perfil`() {
        val comunes = setOf(AccesoKaiju.CONSULTAR_PRODUCTOS, AccesoKaiju.REGISTRAR_MOVIMIENTOS, AccesoKaiju.POKEDEX)
        val esperados = mapOf(
            Usuario.Rol.ADMINISTRADOR to comunes + setOf(
                AccesoKaiju.CONSULTAR_ALERTAS, AccesoKaiju.CREAR_PRODUCTOS, AccesoKaiju.EDITAR_PRODUCTOS,
                AccesoKaiju.GESTION_USUARIOS
            ),
            Usuario.Rol.VENDEDOR to comunes,
            Usuario.Rol.ENCARGADO_INVENTARIO to comunes + AccesoKaiju.CONSULTAR_ALERTAS
        )
        esperados.forEach { (rol, permitidos) ->
            assertEquals(rol.name, permitidos, AccesoKaiju.entries.filter { PermisosKaiju.permite(usuario(rol), it) }.toSet())
        }
    }

    @Test
    fun `cada perfil tiene su conjunto exacto de tipos de movimiento`() {
        val esperados = mapOf(
            Usuario.Rol.ADMINISTRADOR to setOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE),
            Usuario.Rol.VENDEDOR to setOf(TipoMovimiento.SALIDA_VENTA),
            Usuario.Rol.ENCARGADO_INVENTARIO to TipoMovimiento.entries.toSet()
        )
        esperados.forEach { (rol, permitidos) ->
            assertEquals(rol.name, permitidos, PermisosKaiju.tiposMovimiento(usuario(rol)))
        }
    }

    @Test
    fun `una sesion ausente o una cuenta inactiva no habilitan ninguna operacion`() {
        val usuarios = Usuario.Rol.entries.map { Usuario("1", "Inactivo", contrasenia = "", rol = it, activo = false) }
        assertTrue((usuarios + null).all { usuario -> AccesoKaiju.entries.none { PermisosKaiju.permite(usuario, it) } })
        assertTrue((usuarios + null).all { PermisosKaiju.tiposMovimiento(it).isEmpty() })
    }

    private fun usuario(rol: Usuario.Rol) = Usuario("1", "Usuario de prueba", contrasenia = "", rol = rol)
}
