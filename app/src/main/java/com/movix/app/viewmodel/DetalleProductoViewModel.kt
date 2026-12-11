package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DetalleProductoViewModel(
    repository: InventarioRepository,
    codigo: String
) : ViewModel() {

    val producto: StateFlow<Producto?> = repository.productos
        .map { productos ->
            productos.find { it.codigo == codigo }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
}
