package com.movix.app.repository

import com.google.gson.JsonParseException
import com.movix.app.model.PokemonDto
import com.movix.app.model.PokemonTypeDto
import com.movix.app.model.SpritesDto
import com.movix.app.remote.PokeApi
import java.io.EOFException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import retrofit2.HttpException

internal class RespuestaPokemonVacia : JsonParseException("La API devolvió una respuesta vacía.")

class PokemonRepository(private val api: PokeApi) {
    private val cache = ConcurrentHashMap<String, PokemonDto>()
    private val consultas = ConcurrentHashMap<String, CompletableDeferred<PokemonDto>>()

    suspend fun buscar(entrada: String): PokemonDto {
        val clave = entrada.trim().lowercase(Locale.ROOT)

        while (true) {
            currentCoroutineContext().ensureActive()
            cache[clave]?.let { return it }

            val pendiente = CompletableDeferred<PokemonDto>()
            val existente = consultas.putIfAbsent(clave, pendiente)
            if (existente != null) {
                try {
                    return existente.await()
                } catch (_: CancellationException) {
                    // Si solo se canceló quien inició la consulta, este consumidor puede retomarla.
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }

            try {
                val pokemon = cache[clave] ?: consultar(clave)
                currentCoroutineContext().ensureActive()
                cache[pokemon.name.lowercase(Locale.ROOT)] = pokemon
                cache[pokemon.id.toString()] = pokemon
                cache[clave] = pokemon
                pendiente.complete(pokemon)
                return pokemon
            } catch (error: Throwable) {
                consultas.remove(clave, pendiente)
                pendiente.completeExceptionally(error)
                throw error
            } finally {
                consultas.remove(clave, pendiente)
            }
        }
    }

    private suspend fun consultar(clave: String): PokemonDto {
        val respuesta = try {
            api.obtenerPokemon(clave)
        } catch (_: EOFException) {
            throw RespuestaPokemonVacia()
        }

        if (!respuesta.isSuccessful) {
            respuesta.errorBody()?.close()
            throw HttpException(respuesta)
        }

        val pokemon = respuesta.body() ?: throw RespuestaPokemonVacia()
        // Gson puede deserializar campos ausentes como null incluso en un DTO no anulable.
        val sprites: SpritesDto? = pokemon.sprites
        val tipos: List<PokemonTypeDto?>? = pokemon.types
        if (pokemon.id <= 0 || pokemon.name.isNullOrBlank() || sprites == null ||
            tipos.isNullOrEmpty() || tipos.any { it?.type?.name.isNullOrBlank() }
        ) throw JsonParseException("La respuesta de Pokémon está incompleta.")

        return pokemon
    }
}
