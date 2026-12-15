package com.movix.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.movix.app.model.AccesoKaiju
import com.movix.app.model.PermisosKaiju
import com.movix.app.model.Usuario
import com.movix.app.model.puedeEditarProducto
import com.movix.app.remote.PokeApiClient
import com.movix.app.remote.usuarioActivo
import com.movix.app.repository.PokemonRepository
import com.movix.app.ui.screen.PantallaAlertas
import com.movix.app.ui.screen.PantallaBienvenida
import com.movix.app.ui.screen.PantallaCatalogo
import com.movix.app.ui.screen.PantallaDetalleProducto
import com.movix.app.ui.screen.PantallaEscaner
import com.movix.app.ui.screen.PantallaFormularioProducto
import com.movix.app.ui.screen.PantallaGestionUsuarios
import com.movix.app.ui.screen.PantallaLogin
import com.movix.app.ui.screen.PantallaMovimiento
import com.movix.app.ui.screen.PantallaPokedex
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.CatalogoViewModel
import com.movix.app.viewmodel.MovimientoViewModel
import com.movix.app.viewmodel.AlertasViewModel
import com.movix.app.viewmodel.DetalleProductoViewModel
import com.movix.app.viewmodel.EscanerViewModel
import com.movix.app.viewmodel.FormularioProductoViewModel
import com.movix.app.viewmodel.GestionUsuariosViewModel
import com.movix.app.viewmodel.ModoFormularioProducto
import com.movix.app.viewmodel.LoginViewModel
import com.movix.app.viewmodel.PokedexViewModel

@Composable
fun AppNavHost(
    loginViewModel: LoginViewModel,
    inventarioRepository: InventarioRepository,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val rutaActual = navBackStackEntry?.destination?.route

    val sesion by loginViewModel.sesion.collectAsStateWithLifecycle()
    val usuarioActivo = sesion.usuarioActivo
    val esAdmin = PermisosKaiju.permite(usuarioActivo, AccesoKaiju.GESTION_USUARIOS)

    fun permisoParaEstaSesion(acceso: AccesoKaiju): () -> Boolean {
        val inicial = loginViewModel.sesion.value
        return { loginViewModel.sesion.value === inicial && PermisosKaiju.permite(inicial.usuarioActivo, acceso) }
    }

    fun enlaceProtegido(usuario: Usuario?, acceso: AccesoKaiju, ruta: Rutas): (() -> Unit)? {
        if (!PermisosKaiju.permite(usuario, acceso)) return null
        val permitido = permisoParaEstaSesion(acceso)
        return { if (permitido()) navController.navigate(ruta.ruta) }
    }

    LaunchedEffect(usuarioActivo, rutaActual) {
        if (rutaActual == null) return@LaunchedEffect
        val destino = when {
            usuarioActivo == null && rutaActual != Rutas.Login.ruta -> Rutas.Login.ruta
            usuarioActivo != null && rutaActual == Rutas.Login.ruta -> "bienvenida"
            else -> return@LaunchedEffect
        }
        navController.navigate(destino) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun NavGraphBuilder.protegido(
        ruta: String,
        arguments: List<NamedNavArgument> = emptyList(),
        acceso: AccesoKaiju = AccesoKaiju.CONSULTAR_PRODUCTOS,
        mensajeDenegado: String = "No tienes permisos para acceder a esta pantalla.",
        contenido: @Composable (NavBackStackEntry) -> Unit
    ) {
        composable(ruta, arguments = arguments) { entry ->
            val usuario = sesion.usuarioActivo
            if (PermisosKaiju.permite(usuario, acceso)) {
                contenido(entry)
            } else if (usuario != null) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(mensajeDenegado)
                    Button(onClick = { navController.popBackStack() }) { Text("Volver") }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            if (usuarioActivo != null && rutaActual != Rutas.Login.ruta) {
                Row(Modifier.fillMaxWidth().statusBarsPadding(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = loginViewModel::cerrarSesion) { Text("Cerrar sesión") }
                }
            }
        },
        bottomBar = {
            if (usuarioActivo != null && rutaActual != Rutas.Login.ruta && rutaActual != "bienvenida" &&
                rutaActual != "${Rutas.EdicionProducto.ruta}/{codigoProducto}"
            ) {
                NavigationBar {
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Catálogo.ruta,
                        onClick = {
                            navController.navigate(Rutas.Catálogo.ruta) {
                                popUpTo(Rutas.Catálogo.ruta)
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Catálogo") },
                        label = { Text("Catálogo") }
                    )
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Movimiento.ruta,
                        onClick = {
                            navController.navigate(Rutas.Movimiento.ruta) {
                                popUpTo(Rutas.Catálogo.ruta)
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.Refresh, contentDescription = "Movimientos") },
                        label = { Text("Movimientos") }
                    )
                    if (PermisosKaiju.permite(usuarioActivo, AccesoKaiju.CONSULTAR_ALERTAS)) {
                        NavigationBarItem(
                            selected = rutaActual == Rutas.Alertas.ruta,
                            onClick = {
                                navController.navigate(Rutas.Alertas.ruta) {
                                    popUpTo(Rutas.Catálogo.ruta)
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(Icons.Default.Notifications, contentDescription = "Alertas") },
                            label = { Text("Alertas") }
                        )
                    }
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Pokedex.ruta,
                        onClick = {
                            navController.navigate(Rutas.Pokedex.ruta) {
                                popUpTo(Rutas.Catálogo.ruta)
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(Icons.Default.Info, contentDescription = "Pokédex") },
                        label = { Text("Pokédex") }
                    )
                    if (esAdmin) {
                        NavigationBarItem(
                            selected = rutaActual == Rutas.GestionUsuarios.ruta,
                            onClick = {
                                navController.navigate(Rutas.GestionUsuarios.ruta) {
                                    popUpTo(Rutas.Catálogo.ruta)
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(Icons.Default.Person, contentDescription = "Usuarios") },
                            label = { Text("Usuarios") }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Rutas.Login.ruta,
            modifier = Modifier.padding(innerPadding)
        ) {

            composable(Rutas.Login.ruta) {
                PantallaLogin(viewModel = loginViewModel)
            }

            protegido("bienvenida") {
                val usuario = sesion.usuarioActivo
                PantallaBienvenida(
                    onNavegarACatalogo = {
                        navController.navigate(Rutas.Catálogo.ruta)
                    },
                    onNavegarAAlertas = enlaceProtegido(usuario, AccesoKaiju.CONSULTAR_ALERTAS, Rutas.Alertas),
                    onNavegarAFormulario = enlaceProtegido(usuario, AccesoKaiju.CREAR_PRODUCTOS, Rutas.FormularioProducto),
                    onNavegarAEscaner = {
                        navController.navigate(Rutas.Escaner.ruta)
                    },
                    onNavegarAGestionUsuarios = enlaceProtegido(usuario, AccesoKaiju.GESTION_USUARIOS, Rutas.GestionUsuarios)
                )
            }

            protegido(Rutas.GestionUsuarios.ruta, acceso = AccesoKaiju.GESTION_USUARIOS) {
                val vm: GestionUsuariosViewModel = viewModel(factory = viewModelFactory {
                    initializer { GestionUsuariosViewModel(sesiones = loginViewModel.tokenManager) }
                })
                PantallaGestionUsuarios(onVolver = { navController.popBackStack() }, viewModel = vm)
            }

            protegido(Rutas.Escaner.ruta) {
                val vm: EscanerViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            EscanerViewModel(inventarioRepository)
                        }
                    }
                )

                val puedeCrear = permisoParaEstaSesion(AccesoKaiju.CREAR_PRODUCTOS)
                val onAltaConCodigo: ((String) -> Unit)? = if (puedeCrear()) {
                    { codigo -> if (puedeCrear()) navController.navigate(rutaAltaConCodigo(codigo)) }
                } else null

                PantallaEscaner(
                    viewModel = vm,
                    onProductoClick = { producto ->
                        navController.navigate(rutaDetalleProducto(producto.codigo))
                    },
                    onAgregarProductoConCodigo = onAltaConCodigo,
                    onVolver = {
                        navController.popBackStack()
                    }
                )
            }

            protegido(Rutas.Catálogo.ruta) {
                val vm: CatalogoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            CatalogoViewModel(inventarioRepository)
                        }
                    }
                )

                PantallaCatalogo(
                    viewModel = vm,
                    onProductoClick = { producto ->
                        navController.navigate(rutaDetalleProducto(producto.codigo))
                    },
                    onAgregarProductoClick = enlaceProtegido(
                        sesion.usuarioActivo, AccesoKaiju.CREAR_PRODUCTOS, Rutas.FormularioProducto
                    )
                )
            }

            protegido(Rutas.Movimiento.ruta, acceso = AccesoKaiju.REGISTRAR_MOVIMIENTOS) {
                val vm: MovimientoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val inicial = loginViewModel.sesion.value
                            MovimientoViewModel(inventarioRepository) {
                                if (loginViewModel.sesion.value === inicial) {
                                    PermisosKaiju.tiposMovimiento(inicial.usuarioActivo)
                                } else emptySet()
                            }
                        }
                    }
                )

                PantallaMovimiento(
                    viewModel = vm,
                    usuarioActivoNombre = sesion.usuarioActivo?.nombre.orEmpty()
                )
            }

            protegido(Rutas.Alertas.ruta, acceso = AccesoKaiju.CONSULTAR_ALERTAS) {
                val vm: AlertasViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            AlertasViewModel(inventarioRepository, permisoParaEstaSesion(AccesoKaiju.CONSULTAR_ALERTAS))
                        }
                    }
                )

                val productos by vm.productosEnAlerta.collectAsStateWithLifecycle()

                PantallaAlertas(
                    productosEnAlerta = productos
                )
            }

            protegido(Rutas.Pokedex.ruta, acceso = AccesoKaiju.POKEDEX) {
                val pokedexViewModel: PokedexViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            PokedexViewModel(PokemonRepository(PokeApiClient.api))
                        }
                    }
                )
                PantallaPokedex(viewModel = pokedexViewModel)
            }

            protegido(
                ruta = "${Rutas.DetalleProducto.ruta}/{codigoProducto}",
                arguments = listOf(navArgument("codigoProducto") { type = CodigoProductoNavType })
            ) { backStackEntry ->
                val codigoProducto = backStackEntry.arguments?.getString("codigoProducto")
                val vm: DetalleProductoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DetalleProductoViewModel(
                                inventarioRepository,
                                codigoProducto.orEmpty()
                            )
                        }
                    }
                )

                val estado by vm.estado.collectAsStateWithLifecycle()
                val codigoEditable = estado.producto?.codigo
                val onEditar: (() -> Unit)? = if (sesion.usuarioActivo.puedeEditarProducto() && codigoEditable != null) {
                    {
                        if (loginViewModel.sesion.value.usuarioActivo.puedeEditarProducto()) {
                            navController.navigate(rutaEdicionProducto(codigoEditable)) { launchSingleTop = true }
                        }
                    }
                } else null
                PantallaDetalleProducto(
                    estado = estado,
                    onVolver = { navController.popBackStack() },
                    onEditar = onEditar
                )
            }

            protegido(
                ruta = "${Rutas.FormularioProducto.ruta}?codigo={codigo}",
                arguments = listOf(navArgument("codigo") {
                    type = CodigoProductoNavType
                    defaultValue = ""
                }),
                acceso = AccesoKaiju.CREAR_PRODUCTOS,
                mensajeDenegado = "Solo un administrador activo puede crear productos."
            ) { backStackEntry ->
                val codigoInicial = backStackEntry.arguments?.getString("codigo") ?: ""
                val vm: FormularioProductoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            FormularioProductoViewModel(
                                inventarioRepository,
                                codigoInicial,
                                permisoParaEstaSesion(AccesoKaiju.CREAR_PRODUCTOS)
                            )
                        }
                    }
                )

                PantallaFormularioProducto(
                    viewModel = vm,
                    onProductoGuardado = {
                        navController.popBackStack()
                    },
                    onVolver = {
                        navController.popBackStack()
                    }
                )
            }

            protegido(
                ruta = "${Rutas.EdicionProducto.ruta}/{codigoProducto}",
                arguments = listOf(navArgument("codigoProducto") { type = CodigoProductoNavType }),
                acceso = AccesoKaiju.EDITAR_PRODUCTOS,
                mensajeDenegado = "Solo un administrador activo puede editar productos."
            ) { backStackEntry ->
                val codigo = backStackEntry.arguments?.getString("codigoProducto").orEmpty()
                val vm: FormularioProductoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            FormularioProductoViewModel(
                                inventarioRepository,
                                ModoFormularioProducto.Edicion(codigo),
                                puedeEditar = permisoParaEstaSesion(AccesoKaiju.EDITAR_PRODUCTOS)
                            )
                        }
                    }
                )
                PantallaFormularioProducto(
                    viewModel = vm,
                    onProductoGuardado = { navController.popBackStack() },
                    onVolver = { navController.popBackStack() }
                )
            }
        }
    }
}
