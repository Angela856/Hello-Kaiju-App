package com.movix.app.remote

object TokenManager {
    var token: String? = null

    fun limpiar() {
        token = null
    }
}