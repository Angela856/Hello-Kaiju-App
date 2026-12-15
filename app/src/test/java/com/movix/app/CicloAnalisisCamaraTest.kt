package com.movix.app

import com.movix.app.ui.components.CicloAnalisisCamara
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CicloAnalisisCamaraTest {
    @Test
    fun `cerrar espera la imagen en curso y libera cada recurso una sola vez`() {
        val eventos = mutableListOf<String>()
        val ciclo = CicloAnalisisCamara { eventos.add("recursos") }
        val terminar = requireNotNull(ciclo.registrarImagen { eventos.add("imagen") })

        ciclo.cerrar()
        ciclo.cerrar()
        assertFalse(ciclo.activo)
        assertTrue(eventos.isEmpty())

        terminar()
        terminar()
        assertEquals(listOf("imagen", "recursos"), eventos)
    }

    @Test
    fun `una imagen tardia se libera sin iniciar trabajo tras salir de la camara`() {
        val eventos = mutableListOf<String>()
        val ciclo = CicloAnalisisCamara { eventos.add("recursos") }

        ciclo.cerrar()
        val tarea = ciclo.registrarImagen { eventos.add("imagen tardía") }

        assertNull(tarea)
        assertEquals(listOf("recursos", "imagen tardía"), eventos)
    }

    @Test
    fun `completar el analisis libera el fotograma y permite procesar otro`() {
        val eventos = mutableListOf<String>()
        val ciclo = CicloAnalisisCamara { eventos.add("recursos") }

        requireNotNull(ciclo.registrarImagen { eventos.add("primera") }).invoke()
        val segunda = requireNotNull(ciclo.registrarImagen { eventos.add("segunda") })
        assertTrue(ciclo.activo)
        assertEquals(listOf("primera"), eventos)

        segunda()
        ciclo.cerrar()
        assertEquals(listOf("primera", "segunda", "recursos"), eventos)
    }
}
