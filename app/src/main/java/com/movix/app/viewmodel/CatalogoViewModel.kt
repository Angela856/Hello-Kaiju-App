package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class CatalogoViewModel(
    private val repository: InventarioRepository
) : ViewModel() {

    private val _filtroBusqueda = MutableStateFlow("")
    val filtroBusqueda: StateFlow<String> = _filtroBusqueda.asStateFlow()

    private val _categoriaSeleccionada = MutableStateFlow("Todas")
    val categoriaSeleccionada: StateFlow<String> = _categoriaSeleccionada.asStateFlow()

    val productosFiltrados: StateFlow<List<Producto>> = combine(
        repository.productos,
        _filtroBusqueda,
        _categoriaSeleccionada
    ) { listaProductos, texto, categoria ->
        listaProductos.filter { producto ->
            val coincideTexto = producto.nombre.contains(texto, ignoreCase = true) ||
                    producto.codigo.contains(texto, ignoreCase = true)
            val coincideCategoria = categoria == "Todas" ||
                    producto.categoria.equals(categoria, ignoreCase = true)

            coincideTexto && coincideCategoria
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun actualizarFiltroBusqueda(query: String) {
        _filtroBusqueda.value = query
    }

    fun seleccionarCategoria(categoria: String) {
        _categoriaSeleccionada.value = categoria
    }


}
