package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class AlertasViewModel(
    private val repository: InventarioRepository,
    private val puedeConsultar: () -> Boolean = { false }
) : ViewModel() {

    val productosEnAlerta: StateFlow<List<Producto>> = flow {
        if (!puedeConsultar()) return@flow
        repository.productos.collect { productos ->
            emit(if (puedeConsultar()) productos.filter { it.enAlerta } else emptyList())
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )


}
