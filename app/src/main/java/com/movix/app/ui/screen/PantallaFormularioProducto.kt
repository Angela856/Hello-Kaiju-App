package com.movix.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movix.app.viewmodel.FormularioProductoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaFormularioProducto(
    viewModel: FormularioProductoViewModel,
    onProductoGuardado: () -> Unit,
    onVolver: () -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val categorias = viewModel.categorias
    val esEdicion = viewModel.esEdicion
    var dropdownCategoriasExpandido by remember { mutableStateOf(false) }
    BackHandler(enabled = estado.guardando) {}

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (esEdicion) "Editar producto" else "Agregar Producto") },
                navigationIcon = {
                    IconButton(onClick = onVolver, enabled = !estado.guardando) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val errorCarga = estado.errorCarga
            if (estado.cargando) {
                CircularProgressIndicator()
                return@Column
            }
            if (errorCarga != null) {
                Text(errorCarga, color = MaterialTheme.colorScheme.error)
                return@Column
            }

            OutlinedTextField(
                value = estado.codigo,
                onValueChange = viewModel::onCodigoChanged,
                label = { Text("Código de Producto") },
                readOnly = esEdicion,
                enabled = !estado.guardando,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = estado.nombre,
                onValueChange = viewModel::onNombreChanged,
                label = { Text("Nombre") },
                enabled = estado.puedeModificar,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = estado.descripcion,
                onValueChange = viewModel::onDescripcionChanged,
                label = { Text("Descripción") },
                enabled = estado.puedeModificar,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = dropdownCategoriasExpandido && estado.puedeModificar,
                onExpandedChange = { if (estado.puedeModificar) dropdownCategoriasExpandido = it }
            ) {
                OutlinedTextField(
                    value = estado.categoria,
                    onValueChange = {},
                    readOnly = true,
                    enabled = estado.puedeModificar,
                    label = { Text("Categoría") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownCategoriasExpandido) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )

                ExposedDropdownMenu(
                    expanded = dropdownCategoriasExpandido && estado.puedeModificar,
                    onDismissRequest = { dropdownCategoriasExpandido = false }
                ) {
                    categorias.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat) },
                            onClick = {
                                viewModel.onCategoriaChanged(cat)
                                dropdownCategoriasExpandido = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = estado.precio,
                onValueChange = viewModel::onPrecioChanged,
                label = { Text("Precio") },
                enabled = estado.puedeModificar,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            if (esEdicion) {
                OutlinedTextField(
                    value = estado.tipo,
                    onValueChange = viewModel::onTipoChanged,
                    label = { Text("Tipo") },
                    enabled = estado.puedeModificar,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = estado.detalle,
                    onValueChange = viewModel::onDetalleChanged,
                    label = { Text("Detalle adicional") },
                    enabled = estado.puedeModificar,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = estado.stockActual,
                    onValueChange = viewModel::onStockActualChanged,
                    label = { Text("Stock Actual") },
                    enabled = estado.puedeModificar,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = estado.stockMinimo,
                    onValueChange = viewModel::onStockMinimoChanged,
                    label = { Text("Stock Mínimo") },
                    enabled = estado.puedeModificar,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            estado.error?.let { mensaje ->
                Text(
                    text = mensaje,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    viewModel.guardar(onProductoGuardado)
                },
                enabled = estado.puedeModificar,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (esEdicion) "Guardar cambios" else "Guardar Producto")
            }
            if (esEdicion) {
                OutlinedButton(onClick = onVolver, enabled = !estado.guardando, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancelar")
                }
            }
        }
    }
}
