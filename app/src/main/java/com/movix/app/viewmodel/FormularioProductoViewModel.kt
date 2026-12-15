package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.model.DatosEdicionProducto
import com.movix.app.model.ERROR_PRECIO_PRODUCTO
import com.movix.app.model.Producto
import com.movix.app.model.precioProductoValido
import com.movix.app.repository.CodigoProductoDuplicado
import com.movix.app.repository.InventarioRepository
import com.movix.app.repository.ProductoInexistente
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ModoFormularioProducto {
    data class Creacion(val codigoInicial: String = "") : ModoFormularioProducto
    data class Edicion(val codigo: String) : ModoFormularioProducto
}

data class ProductoFormularioUiState(
    val codigo: String = "",
    val nombre: String = "",
    val descripcion: String = "",
    val categoria: String = "Anime",
    val tipo: String = "Estándar",
    val detalle: String = "",
    val precio: String = "",
    val stockActual: String = "",
    val stockMinimo: String = "5",
    val cargando: Boolean = false,
    val guardando: Boolean = false,
    val error: String? = null,
    val errorCarga: String? = null
) {
    val puedeModificar: Boolean get() = !cargando && !guardando && errorCarga == null
}

class FormularioProductoViewModel(
    private val repository: InventarioRepository,
    private val modo: ModoFormularioProducto,
    private val puedeCrear: () -> Boolean = { false },
    private val puedeEditar: () -> Boolean = { false }
) : ViewModel() {
    constructor(repository: InventarioRepository, codigoInicial: String = "", puedeCrear: () -> Boolean = { false }) :
        this(repository, ModoFormularioProducto.Creacion(codigoInicial), puedeCrear = puedeCrear)

    val esEdicion = modo is ModoFormularioProducto.Edicion

    private val _estado = MutableStateFlow(
        when (modo) {
            is ModoFormularioProducto.Creacion -> ProductoFormularioUiState(codigo = modo.codigoInicial)
            is ModoFormularioProducto.Edicion -> ProductoFormularioUiState(codigo = modo.codigo, cargando = true)
        }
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

    init {
        if (modo is ModoFormularioProducto.Edicion) cargarProducto(modo.codigo)
    }

    private fun cargarProducto(codigo: String) {
        if (!puedeEditar()) {
            bloquearEdicion("Solo un administrador activo puede editar productos.")
            return
        }

        viewModelScope.launch {
            try {
                val producto = repository.obtenerProductoExacto(codigo) ?: throw ProductoInexistente()
                _estado.update {
                    it.copy(
                        nombre = producto.nombre,
                        descripcion = producto.descripcion,
                        categoria = producto.categoria,
                        tipo = producto.tipo,
                        detalle = producto.detalle,
                        precio = producto.precio.toString(),
                        cargando = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProductoInexistente) {
                bloquearEdicion(e.message.orEmpty())
            } catch (e: Exception) {
                bloquearEdicion("No fue posible cargar el producto.")
            }
        }
    }

    private fun bloquearEdicion(mensaje: String) {
        _estado.update { it.copy(cargando = false, error = null, errorCarga = mensaje) }
    }

    fun onCodigoChanged(valor: String) {
        if (!esEdicion) actualizar { it.copy(codigo = valor) }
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

    fun onTipoChanged(valor: String) {
        actualizar { it.copy(tipo = valor) }
    }

    fun onDetalleChanged(valor: String) {
        actualizar { it.copy(detalle = valor) }
    }

    fun onPrecioChanged(valor: String) {
        actualizar { it.copy(precio = valor) }
    }

    fun onStockActualChanged(valor: String) {
        if (!esEdicion) actualizar { it.copy(stockActual = valor) }
    }

    fun onStockMinimoChanged(valor: String) {
        if (!esEdicion) actualizar { it.copy(stockMinimo = valor) }
    }

    private fun actualizar(
        cambio: (ProductoFormularioUiState) -> ProductoFormularioUiState
    ) {
        _estado.update {
            if (!it.puedeModificar) it
            else cambio(it).copy(error = null)
        }
    }

    fun guardar(onExito: () -> Unit) {
        val formulario = _estado.value

        if (!formulario.puedeModificar) return
        if (esEdicion && !puedeEditar()) {
            bloquearEdicion("Solo un administrador activo puede editar productos.")
            return
        }
        if (!esEdicion && !puedeCrear()) {
            bloquearEdicion("Solo un administrador activo puede crear productos.")
            return
        }

        val precio = formulario.precio.toIntOrNull()
        val stock = formulario.stockActual.toIntOrNull()
        val minimo = formulario.stockMinimo.toIntOrNull()

        val error = when {
            formulario.nombre.isBlank() ->
                "Debe ingresar el nombre del producto."

            formulario.categoria.isBlank() ->
                "Debe seleccionar la categoría del producto."

            formulario.tipo.isBlank() ->
                "Debe ingresar el tipo del producto."

            !precioProductoValido(precio) -> ERROR_PRECIO_PRODUCTO

            !esEdicion && (stock == null || stock < 0) ->
                "Debe ingresar un stock válido."

            !esEdicion && (minimo == null || minimo < 0) ->
                "Debe ingresar un stock mínimo válido."

            else -> null
        }

        if (error != null) {
            _estado.update { it.copy(error = error) }
            return
        }

        if (!_estado.compareAndSet(formulario, formulario.copy(guardando = true, error = null))) return

        viewModelScope.launch {
            try {
                val ficha = DatosEdicionProducto(
                    codigo = formulario.codigo,
                    nombre = formulario.nombre.trim(),
                    descripcion = formulario.descripcion.trim(),
                    categoria = formulario.categoria,
                    tipo = formulario.tipo.trim(),
                    precio = requireNotNull(precio),
                    detalle = formulario.detalle.trim()
                )
                when (modo) {
                    is ModoFormularioProducto.Edicion -> {
                        if (!puedeEditar()) {
                            bloquearEdicion("Solo un administrador activo puede editar productos.")
                            return@launch
                        }
                        repository.editarFichaProducto(ficha.copy(codigo = modo.codigo))
                    }
                    is ModoFormularioProducto.Creacion -> {
                        if (!puedeCrear()) {
                            bloquearEdicion("Solo un administrador activo puede crear productos.")
                            return@launch
                        }
                        repository.agregarProducto(Producto(
                            codigo = ficha.codigo.trim().ifBlank { "PRD-${(1000..9999).random()}" },
                            nombre = ficha.nombre,
                            descripcion = ficha.descripcion,
                            categoria = ficha.categoria,
                            tipo = ficha.tipo,
                            precio = ficha.precio,
                            stockActual = requireNotNull(stock),
                            stockMinimo = requireNotNull(minimo),
                            detalle = ficha.detalle
                        ))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProductoInexistente) {
                bloquearEdicion(e.message.orEmpty())
                return@launch
            } catch (e: CodigoProductoDuplicado) {
                _estado.update { it.copy(error = e.message) }
                return@launch
            } catch (e: Exception) {
                _estado.update {
                    it.copy(
                        error = "No fue posible guardar el producto."
                    )
                }
                return@launch
            } finally {
                _estado.update {
                    it.copy(guardando = false)
                }
            }
            onExito()
        }
    }
}
