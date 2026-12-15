package com.movix.app.remote

import com.movix.app.model.Usuario
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface EstadoSesion {
    data object SinSesion : EstadoSesion
    data object Vencida : EstadoSesion
    data object SinPermisos : EstadoSesion

    class Autenticada internal constructor(val usuario: Usuario, internal val token: String) : EstadoSesion
}

internal val EstadoSesion.usuarioActivo: Usuario?
    get() = (this as? EstadoSesion.Autenticada)?.usuario

class TokenManager {
    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion)
    val estado = _estado.asStateFlow()

    internal fun iniciar(sesion: EstadoSesion.Autenticada) {
        _estado.value = sesion
    }

    internal fun invalidar(sesion: EstadoSesion.Autenticada, sinPermisos: Boolean = false) {
        // Una respuesta tardía solo puede invalidar la sesión que firmó esa solicitud.
        _estado.compareAndSet(sesion, if (sinPermisos) EstadoSesion.SinPermisos else EstadoSesion.Vencida)
    }

    fun limpiar() {
        _estado.value = EstadoSesion.SinSesion
    }

    companion object {
        internal val compartido = TokenManager()
    }
}
