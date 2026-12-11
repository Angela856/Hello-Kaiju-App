package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class AlertasViewModel(
    private val repository: InventarioRepository
) : ViewModel() {

    val productosEnAlerta: StateFlow<List<Producto>> = repository.productos
        .map { listaProductos ->
            listaProductos.filter { it.stockActual <= it.stockMinimo }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )


}
