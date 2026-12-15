
package com.movix.app.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movix.app.R
import com.movix.app.remote.EstadoSesion
import com.movix.app.viewmodel.LoginViewModel

@Composable
fun PantallaLogin(
    viewModel: LoginViewModel
) {
    val estado by viewModel.estadoFormulario.collectAsStateWithLifecycle()
    val sesion by viewModel.sesion.collectAsStateWithLifecycle()

    // Controlar la visibilidad de la contraseña
    var mostrarContrasenia by remember {
        mutableStateOf(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        // --- LOGO KAIJU ---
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

        Text(
            text = "Bienvenido a Kaiju",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        val avisoSesion = when (sesion) {
            EstadoSesion.Vencida -> "Tu sesión ya no está disponible. Vuelve a iniciar sesión."
            EstadoSesion.SinPermisos -> "Los permisos de tu cuenta cambiaron o fueron denegados. Vuelve a iniciar sesión."
            else -> null
        }
        if (avisoSesion != null) {
            Text(avisoSesion, color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(8.dp))
        }

        // --- CAMPO CORREO ELECTRÓNICO ---
        OutlinedTextField(
            value = estado.correo,
            onValueChange = viewModel::onCorreoChanged,
            enabled = !estado.autenticando,
            label = {
                Text("Correo electrónico")
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Person,
                    contentDescription = "Correo"
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            isError = estado.errorCorreo != null ||
                    estado.errorCredenciales != null,
            supportingText = {
                estado.errorCorreo?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // --- CAMPO CONTRASEÑA ---
        OutlinedTextField(
            value = estado.contrasenia,
            onValueChange = viewModel::onContraseniaChanged,
            enabled = !estado.autenticando,
            label = {
                Text("Contraseña")
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null
                )
            },

            // Mostrar u ocultar contraseña
            trailingIcon = {
                TextButton(
                    enabled = !estado.autenticando,
                    onClick = {
                        mostrarContrasenia = !mostrarContrasenia
                    }
                ) {
                    Text(
                        text = if (mostrarContrasenia) {
                            "Ocultar"
                        } else {
                            "Mostrar"
                        }
                    )
                }
            },

            visualTransformation = if (mostrarContrasenia) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },

            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),

            isError = estado.errorContrasenia != null ||
                    estado.errorCredenciales != null,

            supportingText = {
                estado.errorContrasenia?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // --- ERROR GENERAL DE CREDENCIALES ---
        estado.errorCredenciales?.let { error ->
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- BOTÓN INGRESAR ---
        Button(
            onClick = viewModel::validarEIniciarSesion,
            enabled = !estado.autenticando,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Black
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = if (estado.autenticando) "Ingresando…" else "Ingresar",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Kaiju · Gestión de inventarios",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
