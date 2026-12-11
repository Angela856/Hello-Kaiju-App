package com.movix.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.movix.app.model.Usuario
import com.movix.app.remote.PokeApiClient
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
import com.movix.app.viewmodel.LoginViewModel
import com.movix.app.viewmodel.PokedexViewModel

@Composable
fun AppNavHost(
    loginViewModel: LoginViewModel,
    inventarioRepository: InventarioRepository
) {
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val rutaActual = navBackStackEntry?.destination?.route

    val estadoLogin by loginViewModel.estadoFormulario.collectAsStateWithLifecycle()
    val usuarioActivo = estadoLogin.usuarioSeleccionado
    val nombreUsuarioActivo = usuarioActivo?.nombre ?: "Usuario"
    val esAdmin = usuarioActivo?.rol == Usuario.Rol.ADMINISTRADOR

    Scaffold(
        bottomBar = {
            if (rutaActual != Rutas.Login.ruta && rutaActual != "bienvenida") {
                NavigationBar {
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Catálogo.ruta,
                        onClick = {
                            navController.navigate(Rutas.Catálogo.ruta) {
                                popUpTo(Rutas.Catálogo.ruta) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Catálogo") },
                        label = { Text("Catálogo") }
                    )
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Movimiento.ruta,
                        onClick = {
                            navController.navigate(Rutas.Movimiento.ruta) {
                                popUpTo(Rutas.Catálogo.ruta) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Refresh, contentDescription = "Movimientos") },
                        label = { Text("Movimientos") }
                    )
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Alertas.ruta,
                        onClick = {
                            navController.navigate(Rutas.Alertas.ruta) {
                                popUpTo(Rutas.Catálogo.ruta) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = "Alertas") },
                        label = { Text("Alertas") }
                    )
                    NavigationBarItem(
                        selected = rutaActual == Rutas.Pokedex.ruta,
                        onClick = {
                            navController.navigate(Rutas.Pokedex.ruta) {
                                popUpTo(Rutas.Catálogo.ruta) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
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
                                    popUpTo(Rutas.Catálogo.ruta) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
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
                PantallaLogin(
                    viewModel = loginViewModel,
                    onLoginExitoso = {
                        navController.navigate("bienvenida") {
                            popUpTo(Rutas.Login.ruta) { inclusive = true }
                        }
                    }
                )
            }

            composable("bienvenida") {
                PantallaBienvenida(
                    esAdmin = esAdmin,
                    onNavegarACatalogo = {
                        navController.navigate(Rutas.Catálogo.ruta)
                    },
                    onNavegarAAlertas = {
                        navController.navigate(Rutas.Alertas.ruta)
                    },
                    onNavegarAFormulario = {
                        navController.navigate(Rutas.FormularioProducto.ruta)
                    },
                    onNavegarAEscaner = {
                        navController.navigate(Rutas.Escaner.ruta)
                    },
                    onNavegarAGestionUsuarios = {
                        navController.navigate(Rutas.GestionUsuarios.ruta)
                    }
                )
            }

            composable(Rutas.GestionUsuarios.ruta) {
                if (esAdmin) {
                    PantallaGestionUsuarios(
                        onVolver = { navController.popBackStack() }
                    )
                }
            }

            composable(Rutas.Escaner.ruta) {
                val vm: EscanerViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            EscanerViewModel(inventarioRepository)
                        }
                    }
                )

                PantallaEscaner(
                    viewModel = vm,
                    onProductoClick = { producto ->
                        navController.navigate("${Rutas.DetalleProducto.ruta}/${producto.codigo}")
                    },
                    onAgregarProductoConCodigo = { codigo ->
                        navController.navigate("${Rutas.FormularioProducto.ruta}?codigo=$codigo")
                    },
                    onVolver = {
                        navController.popBackStack()
                    }
                )
            }

            composable(Rutas.Catálogo.ruta) {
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
                        navController.navigate("${Rutas.DetalleProducto.ruta}/${producto.codigo}")
                    },
                    onAgregarProductoClick = {
                        navController.navigate(Rutas.FormularioProducto.ruta)
                    }
                )
            }

            composable(Rutas.Movimiento.ruta) {
                val vm: MovimientoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            MovimientoViewModel(inventarioRepository)
                        }
                    }
                )

                PantallaMovimiento(
                    viewModel = vm,
                    usuarioActivoNombre = nombreUsuarioActivo
                )
            }

            composable(Rutas.Alertas.ruta) {
                val vm: AlertasViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            AlertasViewModel(inventarioRepository)
                        }
                    }
                )

                val productos by vm.productosEnAlerta.collectAsStateWithLifecycle()

                PantallaAlertas(
                    productosEnAlerta = productos
                )
            }

            composable(Rutas.Pokedex.ruta) {
                val pokedexViewModel: PokedexViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            PokedexViewModel(PokemonRepository(PokeApiClient.api))
                        }
                    }
                )
                PantallaPokedex(viewModel = pokedexViewModel)
            }

            composable(
                route = "${Rutas.DetalleProducto.ruta}/{codigoProducto}",
                arguments = listOf(navArgument("codigoProducto") { type = NavType.StringType })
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

                val resultado by vm.producto.collectAsStateWithLifecycle()
                val productoEncontrado = resultado

                if (productoEncontrado != null) {
                    PantallaDetalleProducto(
                        producto = productoEncontrado,
                        onVolver = { navController.popBackStack() }
                    )
                }
            }

            composable(
                route = "${Rutas.FormularioProducto.ruta}?codigo={codigo}",
                arguments = listOf(navArgument("codigo") {
                    type = NavType.StringType
                    defaultValue = ""
                })
            ) { backStackEntry ->
                val codigoInicial = backStackEntry.arguments?.getString("codigo") ?: ""
                val vm: FormularioProductoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            FormularioProductoViewModel(
                                inventarioRepository,
                                codigoInicial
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
        }
    }
}