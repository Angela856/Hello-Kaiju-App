package com.movix.app.ui.utils

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.movix.app.model.Producto

object NotificacionHelper {
    private const val CHANNEL_ID = "canal_inventario_movix"
    private const val CHANNEL_NAME = "Alertas de Inventario"

    fun tienePermiso(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun mostrarAlertaStock(context: Context, producto: Producto) {
        mostrarNotificacion(
            context,
            "Stock bajo: ${producto.nombre}",
            "Stock actual: ${producto.stockActual}. Stock mínimo: ${producto.stockMinimo}.",
            etiqueta = producto.codigo
        )
    }

    @SuppressLint("MissingPermission")
    fun mostrarNotificacion(context: Context, titulo: String, mensaje: String, etiqueta: String? = null): Boolean {
        if (!tienePermiso(context)) return false
        return try {
            val notificaciones = NotificationManagerCompat.from(context)
            if (!notificaciones.areNotificationsEnabled()) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notificaciones.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Canal para avisos de stock mínimo en HelloKaiju"
                    }
                )
                if (notificaciones.getNotificationChannel(CHANNEL_ID)?.importance ==
                    NotificationManager.IMPORTANCE_NONE
                ) return false
            }

            val notificacion = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(titulo)
                .setContentText(mensaje)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            notificaciones.notify(etiqueta, 1, notificacion)
            true
        } catch (error: RuntimeException) {
            // El acceso puede revocarse entre la comprobación y la publicación.
            Log.w("NotificacionHelper", "No se pudo publicar el aviso de inventario.", error)
            false
        }
    }
}
