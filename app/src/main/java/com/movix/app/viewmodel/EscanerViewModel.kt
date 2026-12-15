package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.resolverCodigoProducto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class EscanerViewModel(
    private val repository: InventarioRepository
) : ViewModel() {


    private val _codigo = MutableStateFlow("")
    val codigo = _codigo.asStateFlow()

    val productoEncontrado = combine(
        repository.productos,
        _codigo
    ) { productos, codigo ->
        val encontrado = resolverCodigoProducto(codigo, productos.map { it.codigo })
        productos.find { it.codigo == encontrado }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    fun actualizarCodigo(codigo: String) {
        _codigo.value = codigo
    }

    fun onCodigoDetectado(codigo: String) {
        if (codigo.isNotBlank() && codigo != _codigo.value) {
            actualizarCodigo(codigo)
        }
    }

    fun simularEscaneo() {
        val codigos = listOf(
            "KJ-POL-01", "KJ-POL-02",
            "KJ-PLE-01", "KJ-BAG-01",
            "KJ-PLE-04", "PRD-9999"
        )
        actualizarCodigo(codigos.random())
    }

}
