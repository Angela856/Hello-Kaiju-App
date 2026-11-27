package com.movix.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movix.app.model.Usuario
import com.movix.app.viewmodel.GestionUsuariosViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaGestionUsuarios(
    onVolver: () -> Unit,
    viewModel: GestionUsuariosViewModel = viewModel()
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Gestión de Usuarios",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::cargarUsuarios,
                        enabled = !estado.cargando
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Recargar"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (!estado.cargando) {
                FloatingActionButton(
                    onClick = viewModel::abrirDialogoCrear,
                    containerColor = Color.Black,
                    contentColor = Color.White
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Nuevo usuario"
                    )
                }
            }
        }
    ) { padding ->

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 90.dp
            )
        ) {

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TarjetaContadorUsuario(
                        titulo = "Total",
                        cantidad = estado.totalUsuarios,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )

                    TarjetaContadorUsuario(
                        titulo = "Activos",
                        cantidad = estado.totalActivos,
                        color = Color(0xFF2E7D32),
                        modifier = Modifier.weight(1f)
                    )

                    TarjetaContadorUsuario(
                        titulo = "Inactivos",
                        cantidad = estado.totalInactivos,
                        color = Color(0xFFC62828),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = estado.busqueda,
                    onValueChange = viewModel::onBusquedaChange,
                    label = {
                        Text("Buscar usuarios")
                    },
                    placeholder = {
                        Text("Nombre, correo o ID")
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (estado.busqueda.isNotEmpty()) {
                            IconButton(
                                onClick = viewModel::limpiarBusqueda
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Limpiar búsqueda"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Text(
                    text = "Filtrar por perfil",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = estado.filtroRol == null,
                            onClick = {
                                viewModel.onFiltroRolChange(null)
                            },
                            label = {
                                Text("Todos")
                            }
                        )
                    }

                    items(estado.perfilesDisponibles) { rol ->
                        FilterChip(
                            selected = estado.filtroRol == rol,
                            onClick = {
                                viewModel.alternarFiltroRol(rol)
                            },
                            label = {
                                Text(nombrePerfilUsuario(rol))
                            }
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Filtrar por estado",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = estado.filtroActivo == null,
                            onClick = {
                                viewModel.onFiltroActivoChange(null)
                            },
                            label = {
                                Text("Todos")
                            }
                        )
                    }

                    item {
                        FilterChip(
                            selected = estado.filtroActivo == true,
                            onClick = {
                                viewModel.onFiltroActivoChange(true)
                            },
                            label = {
                                Text("Activos")
                            }
                        )
                    }

                    item {
                        FilterChip(
                            selected = estado.filtroActivo == false,
                            onClick = {
                                viewModel.onFiltroActivoChange(false)
                            },
                            label = {
                                Text("Inactivos")
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${estado.totalResultados} de " +
                                "${estado.totalUsuarios} usuarios",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (estado.hayFiltros) {
                        TextButton(
                            onClick = viewModel::limpiarFiltros
                        ) {
                            Text("Limpiar filtros")
                        }
                    }
                }

                HorizontalDivider()
            }

            estado.mensaje?.let { mensaje ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFE8F5E9)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = mensaje,
                            color = Color(0xFF2E7D32),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (!estado.mostrarDialogo) {
                estado.error?.let { error ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor =
                                    MaterialTheme.colorScheme.errorContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = error,
                                color =
                                    MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            if (estado.cargando) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (
                estado.usuariosFiltrados.isEmpty() &&
                !estado.cargando
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = when {
                                estado.error != null &&
                                        estado.usuarios.isEmpty() ->
                                    "No se pudo cargar el listado"

                                estado.usuarios.isEmpty() ->
                                    "No hay usuarios disponibles"

                                else ->
                                    "No se encontraron usuarios"
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        if (estado.hayFiltros) {
                            Text(
                                text = "Prueba con otros filtros.",
                                style = MaterialTheme.typography.bodyMedium
                            )

                            TextButton(
                                onClick = viewModel::limpiarFiltros
                            ) {
                                Text("Limpiar filtros")
                            }
                        } else {
                            TextButton(
                                onClick = viewModel::cargarUsuarios
                            ) {
                                Text("Recargar usuarios")
                            }
                        }
                    }
                }
            }

            items(
                items = estado.usuariosFiltrados,
                key = { it.id }
            ) { usuario ->

                TarjetaGestionUsuario(
                    usuario = usuario,
                    cargando = estado.cargando,
                    onEditar = {
                        viewModel.abrirDialogoEditar(usuario)
                    },
                    onDesactivar = {
                        viewModel.solicitarDesactivacion(usuario)
                    }
                )
            }
        }
    }

    if (estado.mostrarDialogo) {

        DialogoGestionUsuario(
            esEdicion = estado.esEdicion,
            nombre = estado.nombreInput,
            correo = estado.correoInput,
            contrasenia = estado.contraseniaInput,
            rolSeleccionado = estado.rolInput,
            perfilesDisponibles = estado.perfilesDisponibles,
            perfilesCreables = estado.perfilesCreables,
            cargando = estado.cargando,
            error = estado.error,
            onNombreChange = viewModel::onNombreChange,
            onCorreoChange = viewModel::onCorreoChange,
            onContraseniaChange = viewModel::onContraseniaChange,
            onRolChange = viewModel::onRolChange,
            onGuardar = viewModel::guardarUsuario,
            onCancelar = viewModel::cerrarDialogo
        )
    }

    estado.usuarioAEliminar?.let { usuario ->

        DialogoDesactivarUsuario(
            nombreUsuario = usuario.nombre,
            cargando = estado.cargando,
            onConfirmar = viewModel::confirmarDesactivacion,
            onCancelar = viewModel::cancelarDesactivacion
        )
    }
}

@Composable
private fun DialogoGestionUsuario(
    esEdicion: Boolean,
    nombre: String,
    correo: String,
    contrasenia: String,
    rolSeleccionado: Usuario.Rol,
    perfilesDisponibles: List<Usuario.Rol>,
    perfilesCreables: List<Usuario.Rol>,
    cargando: Boolean,
    error: String?,
    onNombreChange: (String) -> Unit,
    onCorreoChange: (String) -> Unit,
    onContraseniaChange: (String) -> Unit,
    onRolChange: (Usuario.Rol) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = {
            Text(
                if (esEdicion) {
                    "Editar Usuario"
                } else {
                    "Crear Usuario"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = onNombreChange,
                    enabled = !cargando,
                    label = {
                        Text("Nombre completo")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = correo,
                    onValueChange = onCorreoChange,
                    enabled = !cargando,
                    label = {
                        Text("Correo electrónico")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!esEdicion) {

                    OutlinedTextField(
                        value = contrasenia,
                        onValueChange = onContraseniaChange,
                        enabled = !cargando,
                        label = {
                            Text("Contraseña (mín. 8 caracteres)")
                        },
                        visualTransformation =
                            PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Perfil:",
                        fontWeight = FontWeight.SemiBold
                    )

                    perfilesDisponibles.forEach { rol ->

                        val habilitado = rol in perfilesCreables

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = rolSeleccionado == rol,
                                onClick = {
                                    onRolChange(rol)
                                },
                                enabled = !cargando && habilitado
                            )

                            Column {
                                Text(
                                    text = nombrePerfilUsuario(rol),
                                    color = if (habilitado) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                            .copy(alpha = 0.38f)
                                    }
                                )

                                if (!habilitado) {
                                    Text(
                                        text = "Registro no disponible",
                                        style =
                                            MaterialTheme.typography.labelSmall,
                                        color =
                                            MaterialTheme.colorScheme
                                                .onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {

                    Text(
                        text = "Perfil: " +
                                nombrePerfilUsuario(rolSeleccionado),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGuardar,
                enabled = !cargando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Black,
                    contentColor = Color.White
                )
            ) {
                Text(
                    when {
                        cargando -> "Guardando..."
                        esEdicion -> "Guardar cambios"
                        else -> "Crear"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelar,
                enabled = !cargando
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun DialogoDesactivarUsuario(
    nombreUsuario: String,
    cargando: Boolean,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        icon = {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text("Desactivar usuario")
        },
        text = {
            Column {
                Text(
                    "¿Deseas desactivar la cuenta de $nombreUsuario?"
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Su cuenta quedará inactiva, " +
                            "pero su registro se conservará.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmar,
                enabled = !cargando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Desactivar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelar,
                enabled = !cargando
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun TarjetaContadorUsuario(
    titulo: String,
    cantidad: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    vertical = 16.dp,
                    horizontal = 4.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = cantidad.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = titulo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TarjetaGestionUsuario(
    usuario: Usuario,
    cargando: Boolean,
    onEditar: () -> Unit,
    onDesactivar: () -> Unit
) {
    val colorEstado = if (usuario.activo) {
        Color(0xFF2E7D32)
    } else {
        Color(0xFFC62828)
    }

    val fondoEstado = if (usuario.activo) {
        Color(0xFFE8F5E9)
    } else {
        Color(0xFFFFEBEE)
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF212121)
                ) {
                    Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = usuario.nombre
                                .trim()
                                .take(1)
                                .uppercase()
                                .ifBlank { "?" },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = usuario.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = usuario.correo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "ID: ${usuario.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.weight(
                        1f,
                        fill = false
                    ),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = nombrePerfilUsuario(usuario.rol),
                        modifier = Modifier.padding(
                            horizontal = 10.dp,
                            vertical = 6.dp
                        ),
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = fondoEstado
                ) {
                    Text(
                        text = if (usuario.activo) {
                            "Activo"
                        } else {
                            "Inactivo"
                        },
                        color = colorEstado,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(
                            horizontal = 10.dp,
                            vertical = 6.dp
                        ),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEditar,
                    enabled = !cargando
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Text("Editar")
                }

                TextButton(
                    onClick = onDesactivar,
                    enabled = !cargando && usuario.activo,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Text(
                        if (usuario.activo) {
                            "Desactivar"
                        } else {
                            "Desactivado"
                        }
                    )
                }
            }
        }
    }
}

private fun nombrePerfilUsuario(
    rol: Usuario.Rol
): String {
    return when (rol) {
        Usuario.Rol.ADMINISTRADOR ->
            "Administrador"

        Usuario.Rol.VENDEDOR ->
            "Vendedor"

        Usuario.Rol.ENCARGADO_INVENTARIO ->
            "Encargado de inventario"
    }
}