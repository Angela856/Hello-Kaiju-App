package com.movix.app.repository

import com.movix.app.model.PokemonDto
import com.movix.app.remote.PokeApi
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class PokemonRepository(private val api: PokeApi) {
    private val cache = ConcurrentHashMap<String, PokemonDto>()

    suspend fun buscar(entrada: String): PokemonDto {
        val clave = entrada.trim().lowercase(Locale.ROOT)
        cache[clave]?.let { return it }

        val pokemon = api.obtenerPokemon(nombre = clave)
        cache[clave] = pokemon
        cache[pokemon.name] = pokemon
        cache[pokemon.id.toString()] = pokemon
        return pokemon
    }
}