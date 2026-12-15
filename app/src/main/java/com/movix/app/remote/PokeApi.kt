package com.movix.app.remote

import com.movix.app.model.PokemonDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

interface PokeApi {
    @GET("pokemon/{nombre}")
    suspend fun obtenerPokemon(@Path("nombre") nombre: String): Response<PokemonDto>
}
