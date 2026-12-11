package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.Producto
import com.movix.app.repository.InventarioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductoFormularioUiState(
    val codigo: String = "",
    val nombre: String = "",
    val descripcion: String = "",
    val categoria: String = "Anime",
    val precio: String = "",
    val stockActual: String = "",
    val stockMinimo: String = "5",
    val guardando: Boolean = false,
    val error: String? = null
)

class FormularioProductoViewModel(
    private val repository: InventarioRepository,
    codigoInicial: String = ""
) : ViewModel() {

    private val _estado = MutableStateFlow(
        ProductoFormularioUiState(codigo = codigoInicial)
    )

    val estado = _estado.asStateFlow()

    val categorias = listOf(
        "Anime",
        "Deportes Anime",
        "Cultura Pop",
        "Accesorios",
        "Exclusivos",
        "Insumos"
    )


    fun onCodigoChanged(valor: String) {
        actualizar { it.copy(codigo = valor) }
    }

    fun onNombreChanged(valor: String) {
        actualizar { it.copy(nombre = valor) }
    }

    fun onDescripcionChanged(valor: String) {
        actualizar { it.copy(descripcion = valor) }
    }

    fun onCategoriaChanged(valor: String) {
        actualizar { it.copy(categoria = valor) }
    }

    fun onPrecioChanged(valor: String) {
        actualizar { it.copy(precio = valor) }
    }

    fun onStockActualChanged(valor: String) {
        actualizar { it.copy(stockActual = valor) }
    }

    fun onStockMinimoChanged(valor: String) {
        actualizar { it.copy(stockMinimo = valor) }
    }

    private fun actualizar(
        cambio: (ProductoFormularioUiState) -> ProductoFormularioUiState
    ) {
        _estado.update {
            if (it.guardando) it
            else cambio(it).copy(error = null)
        }
    }

    fun guardar(onExito: () -> Unit) {
        val formulario = _estado.value

        if (formulario.guardando) return

        val precio = formulario.precio.toIntOrNull()
        val stock = formulario.stockActual.toIntOrNull()
        val minimo = formulario.stockMinimo.toIntOrNull()

        val error = when {
            formulario.nombre.isBlank() ->
                "Debe ingresar el nombre del producto."

            precio == null || precio < 0 ->
                "Debe ingresar un precio válido."

            stock == null || stock < 0 ->
                "Debe ingresar un stock válido."

            minimo == null || minimo < 0 ->
                "Debe ingresar un stock mínimo válido."

            else -> null
        }

        if (error != null) {
            _estado.update { it.copy(error = error) }
            return
        }

        _estado.update {
            it.copy(guardando = true, error = null)
        }

        viewModelScope.launch {
            try {
                val codigo = formulario.codigo.trim().ifBlank {
                    "PRD-${(1000..9999).random()}"
                }

                if (repository.obtenerProductoPorCodigo(codigo) != null) {
                    _estado.update {
                        it.copy(error = "El código ya está registrado.")
                    }
                    return@launch
                }

                val producto = Producto(
                    codigo = codigo,
                    nombre = formulario.nombre.trim(),
                    descripcion = formulario.descripcion.trim(),
                    categoria = formulario.categoria,
                    tipo = "Estándar",
                    precio = precio!!,
                    stockActual = stock!!,
                    stockMinimo = minimo!!
                )

                repository.agregarProducto(producto)

                onExito()

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estado.update {
                    it.copy(
                        error = "No fue posible guardar el producto."
                    )
                }
            } finally {
                _estado.update {
                    it.copy(guardando = false)
                }
            }
        }
    }
}
