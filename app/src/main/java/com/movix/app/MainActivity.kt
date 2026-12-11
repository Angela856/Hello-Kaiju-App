package com.movix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movix.app.database.MovixDatabase
import com.movix.app.navigation.AppNavHost
import com.movix.app.repository.InventarioRepository
import com.movix.app.ui.theme.MovixTheme
import com.movix.app.viewmodel.LoginViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = MovixDatabase.obtenerBaseDatos(applicationContext)
        val inventarioRepository = InventarioRepository(database.productoDao(),
        movimientoDao = database.movimientoDao())

        setContent {
            MovixTheme {
                val loginViewModel: LoginViewModel = viewModel()

                AppNavHost(
                    loginViewModel = loginViewModel,
                    inventarioRepository = inventarioRepository
                )
            }
        }
    }
}