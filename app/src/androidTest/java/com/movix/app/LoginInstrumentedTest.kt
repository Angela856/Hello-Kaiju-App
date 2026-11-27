
package com.movix.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginInstrumentedTest {

    @get:Rule
    val composeTestRule =
        createAndroidComposeRule<MainActivity>()

    // PRUEBA 1: Verificar los elementos del login
    @Test
    fun pantallaLoginMuestraElementos() {

        composeTestRule
            .onNodeWithText("Inicio de Sesión")
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("Correo electrónico")
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("Contraseña")
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("Ingresar")
            .performScrollTo()
            .assertIsDisplayed()
    }

    // PRUEBA 2: Validar campos vacíos
    @Test
    fun loginConCamposVaciosMuestraErrores() {

        composeTestRule
            .onNodeWithText("Ingresar")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText("Ingresa tu correo electrónico.")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("Ingresa tu contraseña.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    // PRUEBA 3: Validar correo electrónico incorrecto
    @Test
    fun loginConCorreoInvalidoMuestraError() {

        composeTestRule
            .onNodeWithText("Correo electrónico")
            .performTextInput("correo-invalido@")

        composeTestRule
            .onNodeWithText("Ingresar")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(
                "El formato del correo electrónico no es válido."
            )
            .performScrollTo()
            .assertIsDisplayed()
    }

    // PRUEBA 4: Comprobar el control de visibilidad
    @Test
    fun permiteMostrarYOcultarContrasenia() {

        composeTestRule
            .onNodeWithText("Contraseña")
            .performTextInput("Kaiju123")

        composeTestRule
            .onNodeWithText("Mostrar")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Ocultar")
            .assertIsDisplayed()
            .performClick()

        composeTestRule
            .onNodeWithText("Mostrar")
            .assertIsDisplayed()
    }

    // PRUEBA 5: Rechazar nombres de usuario sin correo
    @Test
    fun loginConNombreDeUsuarioMuestraError() {

        composeTestRule
            .onNodeWithText("Correo electrónico")
            .performTextInput("administrador")

        composeTestRule
            .onNodeWithText("Ingresar")
            .performScrollTo()
            .performClick()

        composeTestRule
            .onNodeWithText(
                "El formato del correo electrónico no es válido."
            )
            .performScrollTo()
            .assertIsDisplayed()
    }
}
