package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.AccesoKaiju
import com.movix.app.model.PermisosKaiju
import com.movix.app.model.Usuario
import com.movix.app.model.correoUsuarioValido
import com.movix.app.remote.EstadoSesion
import com.movix.app.remote.TokenManager
import com.movix.app.repository.ERROR_AUTOELIMINACION
import com.movix.app.repository.UsuarioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

enum class AccionCuenta { DESACTIVAR, ELIMINAR }

data class ConfirmacionCuenta(val usuario: Usuario, val accion: AccionCuenta)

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
    val rolInput: Usuario.Rol? = null,
    val busqueda: String = "",
    val filtroRol: Usuario.Rol? = null,
    val filtroActivo: Boolean? = null,
    val confirmacionCuenta: ConfirmacionCuenta? = null
) {

    val perfilesDisponibles: List<Usuario.Rol>
        get() = Usuario.Rol.values().toList()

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
    private val repository: UsuarioRepository = UsuarioRepository(),
    private val sesiones: TokenManager = TokenManager.compartido
) : ViewModel() {

    private val _estado =
        MutableStateFlow(GestionUsuariosEstado())

    val estado: StateFlow<GestionUsuariosEstado> =
        _estado.asStateFlow()

    private val sesionGestion = sesiones.estado.value as? EstadoSesion.Autenticada

    init {
        viewModelScope.launch {
            sesiones.estado.collect { autorizarGestion() }
        }
        cargarUsuarios()
    }

    fun cargarUsuarios() {

        val actual = _estado.value
        if (actual.mostrarDialogo || actual.confirmacionCuenta != null) return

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
        if (!autorizarGestion()) return
        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = null,
                confirmacionCuenta = null,
                nombreInput = "",
                correoInput = "",
                contraseniaInput = "",
                rolInput = null,
                error = null,
                mensaje = null
            )
        }
    }

    fun abrirDialogoEditar(usuario: Usuario) {
        if (!autorizarGestion()) return
        if (_estado.value.cargando) return

        _estado.update {
            it.copy(
                mostrarDialogo = true,
                usuarioEditando = usuario,
                confirmacionCuenta = null,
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
                rolInput = null,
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
        if (!autorizarGestion()) return
        _estado.update {
            if (it.cargando || !it.mostrarDialogo) it else it.copy(rolInput = rol, error = null)
        }
    }

    fun guardarUsuario() {
        if (!autorizarGestion()) return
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

        if (!correoUsuarioValido(correo)) {

            _estado.update {
                it.copy(
                    error = "Ingresa un correo electrónico válido (máx. 254 caracteres)."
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

        if (!actual.esEdicion && pass.toByteArray(Charsets.UTF_8).size > 72) {
            _estado.update { it.copy(error = "La contraseña admite hasta 72 bytes en UTF-8.") }
            return
        }

        val rol = actual.rolInput
        if (rol == null) {
            _estado.update { it.copy(error = "Selecciona un perfil.") }
            return
        }

        cambiarUsuarios("Error al guardar el usuario.") {

            val editando = actual.usuarioEditando

            val usuarioGuardado = if (editando == null) {

                repository.crear(
                    nombre,
                    correo,
                    pass,
                    rol
                )

            } else {

                repository.actualizar(
                    editando.id,
                    nombre,
                    correo,
                    rol.takeUnless { it == editando.rol },
                    ::exigirPermiso
                )
            }

            if (sesionGestion != null && usuarioGuardado.id == sesionGestion.usuario.id &&
                (!usuarioGuardado.activo || usuarioGuardado.rol != sesionGestion.usuario.rol)
            ) {
                sesiones.invalidar(sesionGestion, sinPermisos = true)
            }
            if (!autorizarGestion()) return@cambiarUsuarios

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
                    rolInput = null,
                    mensaje = mensaje,
                    error = null
                )
            }
        }
    }

    fun puedeEliminar(usuario: Usuario): Boolean =
        tienePermisoGestion() && usuario.id != sesionGestion?.usuario?.id

    fun solicitarDesactivacion(usuario: Usuario) = solicitarAccion(usuario, AccionCuenta.DESACTIVAR)

    fun solicitarEliminacion(usuario: Usuario) = solicitarAccion(usuario, AccionCuenta.ELIMINAR)

    private fun solicitarAccion(usuario: Usuario, accion: AccionCuenta) {
        if (!autorizarGestion()) return
        val actual = _estado.value
        if (actual.cargando || actual.mostrarDialogo || actual.confirmacionCuenta != null) return

        when (accion) {
            AccionCuenta.DESACTIVAR -> if (!usuario.activo) return
            AccionCuenta.ELIMINAR -> if (!puedeEliminar(usuario)) {
                _estado.update { it.copy(mensaje = null, error = ERROR_AUTOELIMINACION) }
                return
            }
        }

        _estado.compareAndSet(actual, actual.copy(
            confirmacionCuenta = ConfirmacionCuenta(usuario, accion),
            mensaje = null,
            error = null
        ))
    }

    fun cancelarAccionCuenta() {
        _estado.update { if (it.cargando) it else it.copy(confirmacionCuenta = null) }
    }

    fun confirmarAccionCuenta() {
        if (!autorizarGestion()) return
        val actual = _estado.value
        val confirmacion = actual.confirmacionCuenta ?: return
        if (actual.cargando || actual.mostrarDialogo) return
        if (!_estado.compareAndSet(actual, actual.copy(confirmacionCuenta = null))) return

        when (confirmacion.accion) {
            AccionCuenta.DESACTIVAR -> desactivarUsuario(confirmacion.usuario)
            AccionCuenta.ELIMINAR -> eliminarUsuario(confirmacion.usuario)
        }
    }

    fun desactivarUsuario(usuario: Usuario) {
        if (!autorizarGestion()) return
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

            repository.desactivar(usuario.id, ::exigirPermiso)
            if (sesionGestion != null && usuario.id == sesionGestion.usuario.id) {
                sesiones.invalidar(sesionGestion, sinPermisos = true)
            }
            if (!autorizarGestion()) return@cambiarUsuarios

            _estado.update { estadoActual ->

                estadoActual.copy(
                    usuarios = estadoActual.usuarios.map {

                        if (it.id == usuario.id) {
                            it.copy(activo = false)
                        } else {
                            it
                        }
                    },
                    confirmacionCuenta = null,
                    mensaje = "Usuario '${usuario.nombre}' desactivado.",
                    error = null
                )
            }
        }
    }

    private fun eliminarUsuario(usuario: Usuario) {
        val administrador = sesionGestion?.usuario ?: return
        if (!puedeEliminar(usuario)) {
            _estado.update { it.copy(mensaje = null, error = ERROR_AUTOELIMINACION) }
            return
        }

        cambiarUsuarios("Error al eliminar la cuenta.") {
            repository.eliminar(usuario.id, administrador.id, ::exigirPermiso)
            if (!autorizarGestion()) return@cambiarUsuarios

            _estado.update { actual ->
                actual.copy(
                    usuarios = actual.usuarios.filterNot { it.id == usuario.id },
                    mensaje = "Cuenta de '${usuario.nombre}' eliminada.",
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

                if (!autorizarGestion()) return@ejecutarOperacion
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
        if (!autorizarGestion()) return
        try {

            val usuarios = repository.obtenerTodos()
            if (!autorizarGestion()) return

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

            if (!autorizarGestion()) return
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

        if (!autorizarGestion()) return
        val sesionInicial = sesionGestion ?: return
        val actual = _estado.value
        if (actual.cargando || !_estado.compareAndSet(actual, actual.copy(cargando = true, error = null))) return

        viewModelScope.launch {

            try {

                if (repository.revalidar(sesiones, sesionInicial) && autorizarGestion()) operacion()

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (autorizarGestion()) {
                    _estado.update {
                        it.copy(error = obtenerMensajeError(error, "No se pudo verificar tu sesión."))
                    }
                }
            } finally {

                _estado.update {
                    it.copy(cargando = false)
                }
            }
        }
    }

    private fun tienePermisoGestion(): Boolean =
        sesiones.estado.value === sesionGestion &&
            PermisosKaiju.permite(sesionGestion?.usuario, AccesoKaiju.GESTION_USUARIOS)

    private fun autorizarGestion(): Boolean {
        if (tienePermisoGestion()) return true
        _estado.value = GestionUsuariosEstado(error = "No tienes permisos para gestionar usuarios.")
        return false
    }

    private fun exigirPermiso() {
        check(autorizarGestion()) { "No tienes permisos para gestionar usuarios." }
    }

    private fun obtenerMensajeError(
        error: Exception,
        mensajePredeterminado: String
    ): String {

        return when (error) {

            is IOException ->
                "No se pudo conectar con el servidor. Intenta más tarde."

            is IllegalStateException,
            is IllegalArgumentException ->
                error.message ?: mensajePredeterminado

            else ->
                mensajePredeterminado
        }
    }
}
