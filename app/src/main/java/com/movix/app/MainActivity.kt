package com.movix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.movix.app.database.MovixDatabase
import com.movix.app.navigation.AppNavHost
import com.movix.app.remote.EstadoSesion
import com.movix.app.repository.InventarioRepository
import com.movix.app.ui.theme.MovixTheme
import com.movix.app.ui.utils.NotificacionHelper
import com.movix.app.viewmodel.LoginViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val loginViewModel: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val contextoApp = applicationContext
        val database = MovixDatabase.obtenerBaseDatos(contextoApp)
        val inventarioRepository = InventarioRepository(database) { producto ->
            NotificacionHelper.mostrarAlertaStock(contextoApp, producto)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                loginViewModel.sesion.collectLatest { activa ->
                    if (activa !is EstadoSesion.Autenticada) return@collectLatest
                    while (loginViewModel.sesion.value === activa) {
                        loginViewModel.revalidarSesion(activa)
                        delay(60_000)
                    }
                }
            }
        }

        setContent {
            MovixTheme {
                AppNavHost(
                    loginViewModel = loginViewModel,
                    inventarioRepository = inventarioRepository
                )
            }
        }
    }
}
