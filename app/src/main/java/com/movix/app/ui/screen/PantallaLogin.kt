package com.movix.app.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movix.app.R
import com.movix.app.viewmodel.LoginViewModel

@Composable
fun PantallaLogin(
    viewModel: LoginViewModel,
    onLoginExitoso: () -> Unit
) {
    val estado by viewModel.estadoFormulario.collectAsStateWithLifecycle()

    LaunchedEffect(estado.usuarioSeleccionado) {
        if (estado.usuarioSeleccionado != null) {
            onLoginExitoso()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // --- LOGO KAIJU (Recuerda guardar el archivo en minúsculas: kaijuicon.png en res/drawable) ---
        Image(
            painter = painterResource(id = R.drawable.logo_kaiju),
            contentDescription = "Logo Kaiju",
            modifier = Modifier
                .size(160.dp)
                .padding(bottom = 8.dp),
            contentScale = ContentScale.Fit
        )

        // --- TÍTULO ---
        Text(
            text = "Inicio de Sesión",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            ),
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        // --- CAMPO CORREO / USUARIO / ID ---
        OutlinedTextField(
            value = estado.correo,
            onValueChange = { viewModel.onCorreoChanged(it) },
            label = { Text("Correo, Usuario o ID") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = "Correo o Usuario") },
            isError = estado.errorCorreo != null || estado.errorCredenciales != null,
            supportingText = {
                if (estado.errorCorreo != null) {
                    Text(
                        text = estado.errorCorreo!!,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // --- CAMPO CONTRASEÑA ---
        OutlinedTextField(
            value = estado.contrasenia,
            onValueChange = { viewModel.onContraseniaChanged(it) },
            label = { Text("Contraseña") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = "Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            isError = estado.errorContrasenia != null || estado.errorCredenciales != null,
            supportingText = {
                if (estado.errorContrasenia != null) {
                    Text(
                        text = estado.errorContrasenia!!,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // --- ERROR GENERAL DE CREDENCIALES ---
        if (estado.errorCredenciales != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = estado.errorCredenciales!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- BOTÓN INGRESAR ---
        Button(
            onClick = { viewModel.validarEIniciarSesion() },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(
                text = "Ingresar",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}