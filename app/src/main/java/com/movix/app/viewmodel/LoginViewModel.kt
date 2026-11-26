package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.FormularioLoginEstado
import com.movix.app.model.Usuario
import com.movix.app.remote.TokenManager
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val usuarioRepository: UsuarioRepository = UsuarioRepository()
) : ViewModel() {

    object SesionActual {
        var usuarioLogueado: Usuario? = null
    }

    private val _estadoFormulario = MutableStateFlow(FormularioLoginEstado())
    val estadoFormulario: StateFlow<FormularioLoginEstado> = _estadoFormulario.asStateFlow()

    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun onCorreoChanged(nuevoCorreo: String) {
        _estadoFormulario.update {
            it.copy(
                correo = nuevoCorreo,
                errorCorreo = null,
                errorCredenciales = null
            )
        }
    }

    fun onContraseniaChanged(nuevaContrasenia: String) {
        _estadoFormulario.update {
            it.copy(
                contrasenia = nuevaContrasenia,
                errorContrasenia = null,
                errorCredenciales = null
            )
        }
    }

    fun validarEIniciarSesion() {
        val entrada = _estadoFormulario.value.correo.trim()
        val contrasenia = _estadoFormulario.value.contrasenia.trim()

        // 1. Validar cada campo individualmente
        val errorCorreo = when {
            entrada.isBlank() -> "Ingresa tu correo, usuario o ID."
            entrada.contains("@") && !emailRegex.matches(entrada) ->
                "El formato del correo electrónico no es válido."
            else -> null
        }

        val errorContrasenia = when {
            contrasenia.isBlank() -> "Ingresa tu contraseña."
            contrasenia.length < 4 -> "La contraseña debe tener al menos 4 caracteres."
            else -> null
        }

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

        // 2. Autenticar contra el backend (con respaldo automático en DatosDePrueba)
        viewModelScope.launch {
            try {
                val usuarioEncontrado = usuarioRepository.autenticar(entrada, contrasenia)

                if (usuarioEncontrado == null) {
                    _estadoFormulario.update {
                        it.copy(
                            errorCorreo = null,
                            errorContrasenia = null,
                            errorCredenciales = "Correo/usuario o contraseña incorrectos."
                        )
                    }
                    return@launch
                }

                // 3. Autenticación exitosa
                SesionActual.usuarioLogueado = usuarioEncontrado

                _estadoFormulario.update {
                    it.copy(
                        usuarioSeleccionado = usuarioEncontrado,
                        errorCorreo = null,
                        errorContrasenia = null,
                        errorCredenciales = null
                    )
                }
            } catch (e: Exception) {
                _estadoFormulario.update {
                    it.copy(
                        errorCredenciales = e.message ?: "Error al conectar con el servidor."
                    )
                }
            }
        }
    }

    fun cerrarSesion() {
        TokenManager.limpiar()
        SesionActual.usuarioLogueado = null
        _estadoFormulario.value = FormularioLoginEstado()
    }
}