package com.movix.app.fakes

import com.movix.app.model.PokemonDto
import com.movix.app.model.PokemonTypeDto
import com.movix.app.model.SpritesDto
import com.movix.app.model.TypeDto
import com.movix.app.remote.PokeApi
import retrofit2.Response

internal class FakePokeApi(
    var responder: suspend (String) -> PokemonDto?
) : PokeApi {
    val consultas = mutableListOf<String>()

    override suspend fun obtenerPokemon(nombre: String): Response<PokemonDto> {
        consultas.add(nombre)
        return Response.success(responder(nombre))
    }
}

internal fun pokemonDePrueba(
    id: Int = 25,
    nombre: String = "pikachu",
    tipo: String = "electric"
) = PokemonDto(id, nombre, 4, 60, SpritesDto(null), listOf(PokemonTypeDto(1, TypeDto(tipo))))
