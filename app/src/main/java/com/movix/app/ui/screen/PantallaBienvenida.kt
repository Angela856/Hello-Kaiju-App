package com.movix.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movix.app.ui.components.LogoAnimadoKaiju

@Composable
fun PantallaBienvenida(
    onNavegarACatalogo: () -> Unit,
    onNavegarAAlertas: (() -> Unit)?,
    onNavegarAFormulario: (() -> Unit)?,
    onNavegarAEscaner: () -> Unit,
    onNavegarAGestionUsuarios: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LogoAnimadoKaiju()

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "¡Bienvenido!",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Sistema de Gestión de Inventario y Control de Stock",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            Button(
                onClick = onNavegarACatalogo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Ver Catálogo de Productos")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onNavegarAEscaner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Escáner de Código de Barras")
            }

            listOf(
                "Alertas de Stock Bajo" to onNavegarAAlertas,
                "Agregar Nuevo Producto" to onNavegarAFormulario,
                "Gestión de Usuarios" to onNavegarAGestionUsuarios
            ).forEach { (titulo, navegar) ->
                if (navegar != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = navegar, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Text(titulo)
                    }
                }
            }
        }
    }
}
