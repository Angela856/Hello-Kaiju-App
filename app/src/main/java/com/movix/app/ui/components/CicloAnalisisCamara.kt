package com.movix.app.ui.components

// Se accede desde el hilo principal. El escáner conserva el fotograma hasta completar ML Kit.
internal class CicloAnalisisCamara(private val liberarRecursos: () -> Unit) {
    var activo = true
        private set
    private var pendientes = 0

    fun registrarImagen(liberarImagen: () -> Unit): (() -> Unit)? {
        if (!activo) {
            liberarImagen()
            return null
        }

        pendientes++
        var pendiente = true
        return {
            if (pendiente) {
                pendiente = false
                try {
                    liberarImagen()
                } finally {
                    pendientes--
                    if (!activo && pendientes == 0) liberarRecursos()
                }
            }
        }
    }

    fun cerrar() {
        if (!activo) return
        activo = false
        if (pendientes == 0) liberarRecursos()
    }
}
