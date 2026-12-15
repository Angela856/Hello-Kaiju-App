package com.movix.app.remote

import com.movix.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.Request
import retrofit2.Invocation
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

object RetrofitClient {

    private val interceptorSesion = InterceptorSesion(TokenManager.compartido)
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(interceptorSesion)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    val usuarioApi: UsuarioApi by lazy {
        check(BuildConfig.KAIJU_BASE_URL.isNotBlank()) {
            "Falta configurar la URL HTTPS del servidor Kaiju."
        }
        Retrofit.Builder()
            .baseUrl(BuildConfig.KAIJU_BASE_URL)
            .callFactory(interceptorSesion.asociarSesion(okHttpClient))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(UsuarioApi::class.java)
    }
}

internal class InterceptorSesion(private val sesiones: TokenManager) : Interceptor {
    fun asociarSesion(cliente: Call.Factory): Call.Factory = Call.Factory { solicitud ->
        val activa = sesiones.estado.value as? EstadoSesion.Autenticada
        val identificada = if (solicitud.requiereSesion() && activa != null) {
            solicitud.newBuilder().tag(EstadoSesion.Autenticada::class.java, activa).build()
        } else solicitud
        cliente.newCall(identificada)
    }

    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val solicitud = chain.request()
        if (!solicitud.requiereSesion()) return chain.proceed(solicitud)
        val sesion = solicitud.tag(EstadoSesion.Autenticada::class.java)
        if (sesion == null || sesiones.estado.value !== sesion) {
            throw IOException("No hay una sesión activa para esta solicitud.")
        }

        val respuesta = chain.proceed(solicitud.newBuilder().header("Authorization", "Bearer ${sesion.token}").build())
        if (respuesta.code == 401 || respuesta.code == 403) {
            sesiones.invalidar(sesion, sinPermisos = respuesta.code == 403)
        }
        return respuesta
    }

    private fun Request.requiereSesion(): Boolean =
        tag(Invocation::class.java)?.method()?.isAnnotationPresent(RequiereSesion::class.java) == true
}
