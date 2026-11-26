package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Usuario
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GestionUsuariosEstado(
    val usuarios: List<Usuario> = emptyList(),
    val cargando: Boolean = false,
    val mensaje: String? = null,
    val error: String? = null,
    val mostrarDialogo: Boolean = false,
    val usuarioEditando: Usuario? = null,
    val nombreInput: String = "",
    val correoInput: String = "",
    val contraseniaInput: String = "",
    val rolInput: Usuario.Rol = Usuario.Rol.VENDEDOR
)

class GestionUsuariosViewModel(
    private val repository: UsuarioRepository = UsuarioRepository()
) : ViewModel() {

    private val _estado = MutableStateFlow(GestionUsuariosEstado())
    val estado: StateFlow<GestionUsuariosEstado> = _estado.asStateFlow()

    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    init {
        cargarUsuarios()
    }

    fun cargarUsuarios() {
        viewModelScope.launch {
            _estado.update { it.copy(cargando = true, error = null) }
            try {
                val lista = repository.obtenerTodos()
                _estado.update { it.copy(usuarios = lista, cargando = false) }
            } catch (e: Exception) {
                _estado.update {
                    it.copy(
                        cargando = false,
                        error = e.message ?: "Error al cargar usuarios desde el backend."
                    )
                }
            }
        }
    }

    fun abrirDialogoCrear() {
        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = null,
                nombreInput = "",
                correoInput = "",
                contraseniaInput = "",
                rolInput = Usuario.Rol.VENDEDOR,
                error = null
            )
        }
    }

    fun abrirDialogoEditar(usuario: Usuario) {
        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = usuario,
                nombreInput = usuario.nombre,
                correoInput = usuario.correo,
                contraseniaInput = "",
                rolInput = usuario.rol,
                error = null
            )
        }
    }

    fun cerrarDialogo() {
        _estado.update { it.copy(mostrarDialogo = false, usuarioEditando = null, error = null) }
    }

    fun onNombreChange(v: String) = _estado.update { it.copy(nombreInput = v, error = null) }
    fun onCorreoChange(v: String) = _estado.update { it.copy(correoInput = v, error = null) }
    fun onContraseniaChange(v: String) = _estado.update { it.copy(contraseniaInput = v, error = null) }
    fun onRolChange(r: Usuario.Rol) = _estado.update { it.copy(rolInput = r) }

    fun guardarUsuario() {
        val actual = _estado.value
        val nombre = actual.nombreInput.trim()
        val correo = actual.correoInput.trim()
        val pass = actual.contraseniaInput.trim()

        if (nombre.isBlank() || nombre.length > 100) {
            _estado.update { it.copy(error = "Ingresa un nombre válido (máx. 100 caracteres).") }
            return
        }
        if (!emailRegex.matches(correo)) {
            _estado.update { it.copy(error = "Ingresa un correo electrónico válido.") }
            return
        }
        if (actual.usuarioEditando == null && pass.length < 8) {
            _estado.update { it.copy(error = "La contraseña debe tener al menos 8 caracteres.") }
            return
        }

        viewModelScope.launch {
            _estado.update { it.copy(cargando = true, error = null) }
            try {
                if (actual.usuarioEditando == null) {
                    repository.crear(nombre, correo, pass, actual.rolInput)
                    _estado.update {
                        it.copy(
                            mostrarDialogo = false,
                            mensaje = "Usuario '$nombre' creado correctamente."
                        )
                    }
                } else {
                    repository.actualizar(actual.usuarioEditando.id, nombre, correo)
                    _estado.update {
                        it.copy(
                            mostrarDialogo = false,
                            mensaje = "Usuario '$nombre' actualizado correctamente."
                        )
                    }
                }
                cargarUsuarios()
            } catch (e: Exception) {
                _estado.update {
                    it.copy(
                        cargando = false,
                        error = e.message ?: "Error al guardar el usuario."
                    )
                }
            }
        }
    }

    fun eliminarUsuario(usuario: Usuario) {
        viewModelScope.launch {
            _estado.update { it.copy(cargando = true, error = null) }
            try {
                repository.eliminar(usuario.id)
                _estado.update {
                    it.copy(mensaje = "Usuario '${usuario.nombre}' desactivado.")
                }
                cargarUsuarios()
            } catch (e: Exception) {
                _estado.update {
                    it.copy(
                        cargando = false,
                        error = e.message ?: "Error al eliminar el usuario."
                    )
                }
            }
        }
    }
}