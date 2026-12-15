
package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.FormularioLoginEstado
import com.movix.app.model.Usuario
import com.movix.app.model.correoUsuarioValido
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.TokenManager
import com.movix.app.repository.ErrorAutenticacion
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val usuarioRepository: UsuarioRepository = UsuarioRepository(),
    internal val tokenManager: TokenManager = TokenManager.compartido
) : ViewModel() {
    val sesion = tokenManager.estado
    private var autenticacion: Job? = null

    private val _estadoFormulario =
        MutableStateFlow(FormularioLoginEstado())

    val estadoFormulario: StateFlow<FormularioLoginEstado> =
        _estadoFormulario.asStateFlow()

    fun onCorreoChanged(nuevoCorreo: String) {
        _estadoFormulario.update {
            if (it.autenticando) it else it.copy(
                correo = nuevoCorreo,
                errorCorreo = null,
                errorCredenciales = null
            )
        }
    }

    fun onContraseniaChanged(nuevaContrasenia: String) {
        _estadoFormulario.update {
            if (it.autenticando) it else it.copy(
                contrasenia = nuevaContrasenia,
                errorContrasenia = null,
                errorCredenciales = null
            )
        }
    }

    fun validarEIniciarSesion() {
        val formulario = _estadoFormulario.value
        if (formulario.autenticando || sesion.value is EstadoSesion.Autenticada) return
        val entrada = formulario.correo.trim()
        val contrasenia = formulario.contrasenia

        // 1. Validar correo electrónico
        val errorCorreo = when {
            entrada.isBlank() ->
                "Ingresa tu correo electrónico."

            !correoUsuarioValido(entrada) ->
                "El formato del correo electrónico no es válido."

            else -> null
        }

        // 2. Validar contraseña
        val errorContrasenia = when {
            contrasenia.isBlank() ->
                "Ingresa tu contraseña."

            contrasenia.length < 4 ->
                "La contraseña debe tener al menos 4 caracteres."

            else -> null
        }

        // Mostrar errores de validación
        if (errorCorreo != null || errorContrasenia != null) {
            _estadoFormulario.update {
                it.copy(
                    errorCorreo = errorCorreo,
                    errorContrasenia = errorContrasenia,
                    errorCredenciales = null
                )
            }
            return
        }

        val ocupado = formulario.copy(autenticando = true, errorCorreo = null, errorContrasenia = null, errorCredenciales = null)
        if (!_estadoFormulario.compareAndSet(formulario, ocupado)) return

        val intento = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val tarea = coroutineContext[Job]
            try {
                val resultado = usuarioRepository.autenticar(entrada, contrasenia)
                coroutineContext.ensureActive()
                if (resultado == null) {
                    _estadoFormulario.update { it.copy(errorCredenciales = "Correo o contraseña incorrectos.") }
                } else {
                    _estadoFormulario.update { it.copy(contrasenia = "") }
                    tokenManager.iniciar(resultado)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorAutenticacion) {
                coroutineContext.ensureActive()
                _estadoFormulario.update { it.copy(errorCredenciales = e.message) }
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                _estadoFormulario.update { it.copy(errorCredenciales = "Error al conectar con el servidor.") }
            } finally {
                if (autenticacion === tarea) {
                    autenticacion = null
                    _estadoFormulario.update { it.copy(autenticando = false) }
                }
            }
        }
        autenticacion = intento
        intento.start()
    }

    internal suspend fun revalidarSesion(activa: EstadoSesion.Autenticada) {
        try {
            usuarioRepository.revalidar(tokenManager, activa)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Ante una verificación fallida, una cuenta administrativa debe volver a autenticarse.
            if (activa.usuario.rol == Usuario.Rol.ADMINISTRADOR) tokenManager.invalidar(activa)
        }
    }

    // 5. Cerrar sesión
    fun cerrarSesion() {
        val anterior = autenticacion
        autenticacion = null
        anterior?.cancel()
        tokenManager.limpiar()
        _estadoFormulario.value = FormularioLoginEstado()
    }
}
