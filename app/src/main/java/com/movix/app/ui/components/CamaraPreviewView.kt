package com.movix.app.ui.components

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@OptIn(ExperimentalGetImage::class)
@Composable
internal fun CamaraPreviewView(
    onCodigoDetectado: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val contexto = LocalContext.current
    val propietario = LocalLifecycleOwner.current
    val alDetectarCodigo by rememberUpdatedState(onCodigoDetectado)
    val visor = remember(contexto) {
        PreviewView(contexto).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    var errorCamara by remember(contexto, propietario) { mutableStateOf(false) }

    DisposableEffect(visor, propietario) {
        val principal = ContextCompat.getMainExecutor(contexto)
        val trabajador = Executors.newSingleThreadExecutor()
        val vistaPrevia = Preview.Builder().build().apply { setSurfaceProvider(visor.surfaceProvider) }
        val analisis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        var proveedor: ProcessCameraProvider? = null
        var lector: BarcodeScanner? = null
        val ciclo = CicloAnalisisCamara {
            try {
                proveedor?.unbind(vistaPrevia, analisis)
            } catch (error: RuntimeException) {
                Log.w("CamaraPreviewView", "No se pudieron desvincular los casos de uso de cámara.", error)
            } finally {
                try {
                    lector?.close()
                } catch (error: RuntimeException) {
                    Log.w("CamaraPreviewView", "No se pudo cerrar el lector de códigos.", error)
                } finally {
                    trabajador.shutdown()
                }
            }
        }

        fun liberarCamara() {
            try {
                analisis.clearAnalyzer()
            } catch (error: RuntimeException) {
                Log.w("CamaraPreviewView", "No se pudo detener el análisis de cámara.", error)
            } finally {
                ciclo.cerrar()
            }
        }

        fun mostrarError(error: Exception) {
            Log.w("CamaraPreviewView", "No se pudo iniciar la cámara.", error)
            errorCamara = true
            liberarCamara()
        }

        try {
            val futuro = ProcessCameraProvider.getInstance(contexto)
            futuro.addListener({
                if (!ciclo.activo || propietario.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                    liberarCamara()
                    return@addListener
                }

                try {
                    val camara = futuro.get() // El listener se ejecuta con el resultado listo.
                    proveedor = camara
                    val selector = when {
                        camara.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        camara.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> error("El dispositivo no tiene una cámara compatible.")
                    }

                    val escaner = BarcodeScanning.getClient(
                        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build()
                    )
                    lector = escaner

                    analisis.setAnalyzer(principal) { imagen ->
                        val terminar = ciclo.registrarImagen(imagen::close) ?: return@setAnalyzer
                        try {
                            trabajador.execute tarea@{
                                try {
                                    val medio = imagen.image
                                    if (medio == null) {
                                        principal.execute(terminar)
                                        return@tarea
                                    }

                                    val entrada = InputImage.fromMediaImage(medio, imagen.imageInfo.rotationDegrees)
                                    escaner.process(entrada).addOnCompleteListener(principal) { tarea ->
                                        try {
                                            if (tarea.isSuccessful && ciclo.activo &&
                                                propietario.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                                            ) {
                                                tarea.result.firstNotNullOfOrNull { codigo ->
                                                    (codigo.rawValue ?: codigo.displayValue)?.takeIf { it.isNotBlank() }
                                                }?.let(alDetectarCodigo)
                                            }
                                        } finally {
                                            terminar()
                                        }
                                    }
                                } catch (_: RuntimeException) {
                                    principal.execute(terminar)
                                }
                            }
                        } catch (_: RuntimeException) {
                            terminar()
                        }
                    }
                    camara.bindToLifecycle(propietario, selector, vistaPrevia, analisis)
                } catch (error: Exception) {
                    mostrarError(error)
                }
            }, principal)
        } catch (error: RuntimeException) {
            mostrarError(error)
        }

        onDispose { liberarCamara() }
    }

    Box(modifier) {
        AndroidView(factory = { visor }, modifier = Modifier.matchParentSize())
        if (errorCamara) {
            Text(
                "Cámara no disponible. Puedes ingresar el código manualmente.",
                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                color = Color.White
            )
        }
    }
}
