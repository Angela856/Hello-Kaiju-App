package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.FormularioMovimientoEstado
import com.movix.app.model.Movimiento
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import com.movix.app.repository.MovimientoInvalido
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

class MovimientoViewModel(
    private val repository: InventarioRepository,
    private val movimientosPermitidos: () -> Set<Movimiento.TipoMovimiento> = { emptySet() }
) : ViewModel() {
    val tiposDisponibles: List<Movimiento.TipoMovimiento>
        get() = movimientosPermitidos().toList()

    private fun formularioInicial() = FormularioMovimientoEstado(
        tipo = tiposDisponibles.firstOrNull() ?: Movimiento.TipoMovimiento.ENTRADA
    )

    private val _estadoFormularioMovimiento = MutableStateFlow(formularioInicial())
    val estadoFormularioMovimiento: StateFlow<FormularioMovimientoEstado> = _estadoFormularioMovimiento.asStateFlow()

    val productos: StateFlow<List<Producto>> = repository.productos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val movimientos: StateFlow<List<Movimiento>> = repository.movimientos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun onProductoMovimientoChanged(codigo: String) {
        actualizarFormulario {
            it.copy(
                productoCodigo = codigo,
                errores = it.errores.copy(productoError = null)
            )
        }
    }

    fun onTipoMovimientoChanged(nuevoTipo: Movimiento.TipoMovimiento) {
        if (nuevoTipo !in movimientosPermitidos()) return
        actualizarFormulario {
            it.copy(
                tipo = nuevoTipo,
                errores = it.errores.copy(motivoError = null)
            )
        }
    }

    fun onCantidadMovimientoChanged(cantidad: String) {
        actualizarFormulario {
            it.copy(
                cantidadText = cantidad,
                errores = it.errores.copy(cantidadError = null)
            )
        }
    }

    fun onMotivoMovimientoChanged(motivo: String) {
        actualizarFormulario {
            it.copy(
                motivo = motivo,
                errores = it.errores.copy(motivoError = null)
            )
        }
    }

    private fun actualizarFormulario(cambio: (FormularioMovimientoEstado) -> FormularioMovimientoEstado) {
        _estadoFormularioMovimiento.update { if (it.guardando) it else cambio(it) }
    }

    fun procesarFormularioMovimiento(usuarioActual: String, onExito: () -> Unit) {
        val estado = _estadoFormularioMovimiento.value
        if (estado.guardando) return
        val cantidadInt = estado.cantidadText.toIntOrNull()

        var errProducto: String? = null
        var errCantidad: String? = null
        var errMotivo: String? = null

        if (estado.productoCodigo.isBlank()) {
            errProducto = "Debe seleccionar un producto."
        }

        if (cantidadInt == null || !estado.tipo.aceptaCantidad(cantidadInt)) {
            errCantidad = if (estado.tipo == Movimiento.TipoMovimiento.AJUSTE) {
                "El saldo del ajuste debe ser un número entero entre 0 y ${Int.MAX_VALUE}."
            } else {
                "La cantidad debe ser un número entero entre 1 y ${Int.MAX_VALUE}."
            }
        }

        if (estado.tipo == Movimiento.TipoMovimiento.AJUSTE && estado.motivo.isBlank()) {
            errMotivo = "Todo ajuste de inventario exige un motivo explícito."
        }

        val nuevosErrores = FormularioMovimientoEstado.Errores(
            productoError = errProducto,
            cantidadError = errCantidad,
            motivoError = errMotivo
        )

        if (nuevosErrores.tieneErrores) {
            actualizarFormulario { it.copy(errores = nuevosErrores) }
            return
        }

        registrarMovimiento(
            codigoProducto = estado.productoCodigo,
            tipo = estado.tipo,
            cantidad = cantidadInt!!,
            motivo = estado.motivo,
            usuarioActual = usuarioActual
        ) { exito, mensajeError ->
            if (exito) {
                _estadoFormularioMovimiento.value = formularioInicial()
                onExito()
            } else {
                _estadoFormularioMovimiento.update {
                    it.copy(errores = it.errores.copy(cantidadError = mensajeError))
                }
            }
        }
    }

    fun registrarMovimiento(
        codigoProducto: String,
        tipo: Movimiento.TipoMovimiento,
        cantidad: Int,
        motivo: String,
        usuarioActual: String,
        onResultado: (exito: Boolean, mensaje: String?) -> Unit
    ) {
        if (tipo !in movimientosPermitidos()) {
            onResultado(false, "No tienes permiso para registrar este tipo de movimiento.")
            return
        }
        val anterior = _estadoFormularioMovimiento.getAndUpdate {
            if (it.guardando) it else it.copy(guardando = true, errores = FormularioMovimientoEstado.Errores())
        }
        if (anterior.guardando) {
            onResultado(false, "Ya se está registrando un movimiento.")
            return
        }

        viewModelScope.launch {
            val error = try {
                if (tipo !in movimientosPermitidos()) {
                    throw MovimientoInvalido("No tienes permiso para registrar este tipo de movimiento.")
                }
                repository.registrarMovimiento(codigoProducto, tipo, cantidad, motivo, usuarioActual)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: MovimientoInvalido) {
                e.message
            } catch (e: Exception) {
                "No fue posible completar el movimiento."
            } finally {
                _estadoFormularioMovimiento.update { it.copy(guardando = false) }
            }
            onResultado(error == null, error)
        }
    }


}
