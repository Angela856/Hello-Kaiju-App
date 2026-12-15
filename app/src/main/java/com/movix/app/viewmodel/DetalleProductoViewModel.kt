package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DetalleProductoUiState(
    val producto: Producto? = null,
    val cargando: Boolean = true,
    val error: String? = null
)

class DetalleProductoViewModel(
    repository: InventarioRepository,
    codigo: String
) : ViewModel() {

    val estado: StateFlow<DetalleProductoUiState> = repository.productos
        .map { productos ->
            DetalleProductoUiState(producto = productos.find { it.codigo == codigo }, cargando = false)
        }
        .catch { emit(DetalleProductoUiState(cargando = false, error = "No fue posible cargar el producto.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DetalleProductoUiState()
        )
}
