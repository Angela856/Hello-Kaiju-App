package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Usuario
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import retrofit2.HttpException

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
    val rolInput: Usuario.Rol = Usuario.Rol.ADMINISTRADOR,
    val busqueda: String = "",
    val filtroRol: Usuario.Rol? = null,
    val filtroActivo: Boolean? = null,
    val usuarioAEliminar: Usuario? = null
) {

    val perfilesDisponibles: List<Usuario.Rol>
        get() = Usuario.Rol.values().toList()

    val perfilesCreables: List<Usuario.Rol>
        get() = listOf(
            Usuario.Rol.ADMINISTRADOR
        )

    val totalUsuarios: Int
        get() = usuarios.size

    val totalActivos: Int
        get() = usuarios.count { it.activo }

    val totalInactivos: Int
        get() = usuarios.count { !it.activo }

    val usuariosFiltrados: List<Usuario>
        get() {
            val consulta = busqueda.trim()

            return usuarios.filter { usuario ->

                val coincideBusqueda =
                    consulta.isBlank() ||
                            usuario.nombre.contains(
                                consulta,
                                ignoreCase = true
                            ) ||
                            usuario.correo.contains(
                                consulta,
                                ignoreCase = true
                            ) ||
                            usuario.id.contains(
                                consulta,
                                ignoreCase = true
                            )

                val coincideRol =
                    filtroRol == null ||
                            usuario.rol == filtroRol

                val coincideEstado =
                    filtroActivo == null ||
                            usuario.activo == filtroActivo

                coincideBusqueda &&
                        coincideRol &&
                        coincideEstado
            }
        }

    val totalResultados: Int
        get() = usuariosFiltrados.size

    val hayFiltros: Boolean
        get() = busqueda.isNotBlank() ||
                filtroRol != null ||
                filtroActivo != null

    val esEdicion: Boolean
        get() = usuarioEditando != null
}

class GestionUsuariosViewModel(
    private val repository: UsuarioRepository = UsuarioRepository()
) : ViewModel() {

    private val _estado =
        MutableStateFlow(GestionUsuariosEstado())

    val estado: StateFlow<GestionUsuariosEstado> =
        _estado.asStateFlow()

    private val emailRegex =
        Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    init {
        cargarUsuarios()
    }

    fun cargarUsuarios() {

        if (_estado.value.mostrarDialogo) return

        ejecutarOperacion {

            _estado.update {
                it.copy(mensaje = null)
            }

            actualizarListado()
        }
    }

    fun onBusquedaChange(valor: String) {
        _estado.update {
            it.copy(busqueda = valor)
        }
    }

    fun onFiltroRolChange(rol: Usuario.Rol?) {
        _estado.update {
            it.copy(filtroRol = rol)
        }
    }

    fun alternarFiltroRol(rol: Usuario.Rol) {
        _estado.update {
            it.copy(
                filtroRol = if (it.filtroRol == rol) {
                    null
                } else {
                    rol
                }
            )
        }
    }

    fun onFiltroActivoChange(activo: Boolean?) {
        _estado.update {
            it.copy(filtroActivo = activo)
        }
    }

    fun limpiarBusqueda() {
        _estado.update {
            it.copy(busqueda = "")
        }
    }

    fun limpiarFiltros() {
        _estado.update {
            it.copy(
                busqueda = "",
                filtroRol = null,
                filtroActivo = null
            )
        }
    }

    fun abrirDialogoCrear() {

        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = null,
                usuarioAEliminar = null,
                nombreInput = "",
                correoInput = "",
                contraseniaInput = "",
                rolInput = Usuario.Rol.ADMINISTRADOR,
                error = null,
                mensaje = null
            )
        }
    }

    fun abrirDialogoEditar(usuario: Usuario) {

        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = usuario,
                usuarioAEliminar = null,
                nombreInput = usuario.nombre,
                correoInput = usuario.correo,
                contraseniaInput = "",
                rolInput = usuario.rol,
                error = null,
                mensaje = null
            )
        }
    }

    fun cerrarDialogo() {

        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                mostrarDialogo = false,
                usuarioEditando = null,
                nombreInput = "",
                correoInput = "",
                contraseniaInput = "",
                rolInput = Usuario.Rol.ADMINISTRADOR,
                error = null
            )
        }
    }

    fun onNombreChange(valor: String) {
        _estado.update {
            it.copy(
                nombreInput = valor,
                error = null
            )
        }
    }

    fun onCorreoChange(valor: String) {
        _estado.update {
            it.copy(
                correoInput = valor,
                error = null
            )
        }
    }

    fun onContraseniaChange(valor: String) {
        _estado.update {
            it.copy(
                contraseniaInput = valor,
                error = null
            )
        }
    }

    fun onRolChange(rol: Usuario.Rol) {

        val actual = _estado.value

        if (
            actual.cargando ||
            actual.esEdicion ||
            !actual.mostrarDialogo
        ) return

        if (rol !in actual.perfilesCreables) {

            _estado.update {
                it.copy(
                    error = "Este perfil aún no se puede registrar mediante la API."
                )
            }

            return
        }

        _estado.update {
            it.copy(
                rolInput = rol,
                error = null
            )
        }
    }

    fun guardarUsuario() {

        val actual = _estado.value

        if (
            actual.cargando ||
            !actual.mostrarDialogo
        ) return

        val nombre = actual.nombreInput.trim()
        val correo = actual.correoInput.trim()
        val pass = actual.contraseniaInput

        if (nombre.isBlank() || nombre.length > 100) {

            _estado.update {
                it.copy(
                    error = "Ingresa un nombre válido (máx. 100 caracteres)."
                )
            }

            return
        }

        if (!emailRegex.matches(correo)) {

            _estado.update {
                it.copy(
                    error = "Ingresa un correo electrónico válido."
                )
            }

            return
        }

        if (
            !actual.esEdicion &&
            (pass.isBlank() || pass.length < 8)
        ) {

            _estado.update {
                it.copy(
                    error = "Ingresa una contraseña válida de al menos 8 caracteres."
                )
            }

            return
        }

        if (
            !actual.esEdicion &&
            actual.rolInput !in actual.perfilesCreables
        ) {

            _estado.update {
                it.copy(
                    error = "El perfil seleccionado no está disponible para registro."
                )
            }

            return
        }

        cambiarUsuarios("Error al guardar el usuario.") {

            val editando = actual.usuarioEditando

            val usuarioGuardado = if (editando == null) {

                repository.crear(
                    nombre,
                    correo,
                    pass,
                    actual.rolInput
                )

            } else {

                repository.actualizar(
                    editando.id,
                    nombre,
                    correo
                )
            }

            val mensaje = if (editando == null) {
                "Usuario '$nombre' creado correctamente."
            } else {
                "Usuario '$nombre' actualizado correctamente."
            }

            _estado.update { estadoActual ->

                val usuariosActualizados = (
                        estadoActual.usuarios.filterNot {
                            it.id == usuarioGuardado.id
                        } + usuarioGuardado
                        ).sortedBy {
                        it.nombre.lowercase()
                    }

                estadoActual.copy(
                    usuarios = usuariosActualizados,
                    mostrarDialogo = false,
                    usuarioEditando = null,
                    nombreInput = "",
                    correoInput = "",
                    contraseniaInput = "",
                    rolInput = Usuario.Rol.ADMINISTRADOR,
                    mensaje = mensaje,
                    error = null
                )
            }
        }
    }

    fun solicitarDesactivacion(usuario: Usuario) {

        val actual = _estado.value

        if (
            actual.cargando ||
            actual.mostrarDialogo ||
            !usuario.activo
        ) return

        _estado.update {
            it.copy(
                usuarioAEliminar = usuario,
                mensaje = null,
                error = null
            )
        }
    }

    fun cancelarDesactivacion() {

        if (_estado.value.cargando) return

        _estado.update {
            it.copy(usuarioAEliminar = null)
        }
    }

    fun confirmarDesactivacion() {

        val actual = _estado.value

        val usuario = actual.usuarioAEliminar ?: return

        if (
            actual.cargando ||
            actual.mostrarDialogo
        ) return

        _estado.update {
            it.copy(usuarioAEliminar = null)
        }

        eliminarUsuario(usuario)
    }

    fun eliminarUsuario(usuario: Usuario) {

        if (
            _estado.value.mostrarDialogo ||
            _estado.value.cargando
        ) return

        val usuarioActual = _estado.value.usuarios
            .find { it.id == usuario.id } ?: usuario

        if (!usuarioActual.activo) {

            _estado.update {
                it.copy(
                    mensaje = null,
                    error = "Este usuario ya se encuentra inactivo."
                )
            }

            return
        }

        cambiarUsuarios("Error al desactivar el usuario.") {

            repository.eliminar(usuario.id)

            _estado.update { estadoActual ->

                estadoActual.copy(
                    usuarios = estadoActual.usuarios.map {

                        if (it.id == usuario.id) {
                            it.copy(activo = false)
                        } else {
                            it
                        }
                    },
                    usuarioAEliminar = null,
                    mensaje = "Usuario '${usuario.nombre}' desactivado.",
                    error = null
                )
            }
        }
    }

    fun limpiarMensajes() {

        _estado.update {
            it.copy(
                mensaje = null,
                error = null
            )
        }
    }

    private fun cambiarUsuarios(
        mensajeError: String,
        cambio: suspend () -> Unit
    ) {

        ejecutarOperacion {

            _estado.update {
                it.copy(mensaje = null)
            }

            try {

                cambio()

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                _estado.update {
                    it.copy(
                        error = obtenerMensajeError(
                            e,
                            mensajeError
                        )
                    )
                }

                return@ejecutarOperacion
            }

            actualizarListado()
        }
    }

    private suspend fun actualizarListado() {

        try {

            val usuarios = repository.obtenerTodos()

            _estado.update {
                it.copy(
                    usuarios = usuarios.sortedBy {
                            usuario -> usuario.nombre.lowercase()
                    },
                    error = null
                )
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            _estado.update {
                it.copy(
                    error = obtenerMensajeError(
                        e,
                        "No se pudo actualizar el listado de usuarios."
                    )
                )
            }
        }
    }

    private fun ejecutarOperacion(
        operacion: suspend () -> Unit
    ) {

        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                cargando = true,
                error = null
            )
        }

        viewModelScope.launch {

            try {

                operacion()

            } finally {

                _estado.update {
                    it.copy(cargando = false)
                }
            }
        }
    }

    private fun obtenerMensajeError(
        error: Exception,
        mensajePredeterminado: String
    ): String {

        return when (error) {

            is IOException ->
                "No se pudo conectar con el servidor. Intenta más tarde."

            is HttpException -> when (error.code()) {

                401 ->
                    "Tu sesión no es válida. Vuelve a iniciar sesión."

                403 ->
                    "No tienes permisos para realizar esta operación."

                404 ->
                    "No se encontró el recurso solicitado."

                409 ->
                    "Existe un conflicto con los datos registrados."

                in 500..599 ->
                    "El servidor presenta problemas. Intenta más tarde."

                else ->
                    mensajePredeterminado
            }

            is IllegalStateException,
            is IllegalArgumentException ->
                error.message ?: mensajePredeterminado

            else ->
                mensajePredeterminado
        }
    }
}