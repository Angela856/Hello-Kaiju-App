package com.movix.app

import androidx.lifecycle.viewModelScope
import com.google.gson.JsonParseException
import com.movix.app.model.PokemonDto
import com.movix.app.model.PokemonTypeDto
import com.movix.app.model.SpritesDto
import com.movix.app.model.TypeDto
import com.movix.app.remote.PokeApi
import com.movix.app.repository.PokemonRepository
import com.movix.app.repository.RespuestaPokemonVacia
import com.movix.app.viewmodel.PokedexViewModel
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ContratoPokeApiTest {
    @Test
    fun `Retrofit codifica la consulta y Gson decodifica la imagen principal`() = runBlocking {
        val peticiones = ConcurrentLinkedQueue<Request>()
        val imagen = "https://imagenes.test/pokemon/25.png"
        val api = crearApiSinRed { peticion ->
            peticiones.add(peticion)
            responder(peticion, cuerpo = pokemonJson(imagen))
        }

        val pokemon = api.obtenerPokemon("Pikachu/Ficticio #1").body()

        val esperado = PokemonDto(25, "pikachu", 4, 60, SpritesDto(imagen), listOf(PokemonTypeDto(1, TypeDto("electric"))))
        assertEquals(esperado, pokemon)
        val peticion = peticiones.single()
        assertEquals("GET", peticion.method)
        assertEquals(listOf("api", "v2", "pokemon", "Pikachu/Ficticio #1"), peticion.url.pathSegments)
        assertEquals("/api/v2/pokemon/Pikachu%2FFicticio%20%231", peticion.url.encodedPath)
    }

    @Test
    fun `una respuesta 204 se rechaza y un reintento valido carga el pokemon por id`() = runBlocking {
        val respuestas = ConcurrentLinkedQueue(listOf(204, 200))
        val rutas = ConcurrentLinkedQueue<String>()
        val repository = PokemonRepository(crearApiSinRed { peticion ->
            rutas.add(peticion.url.encodedPath)
            val codigo = respuestas.remove()
            responder(peticion, codigo, if (codigo == 204) "" else pokemonJson())
        })

        assertTrue(runCatching { repository.buscar("25") }.exceptionOrNull() is RespuestaPokemonVacia)
        val recuperado = repository.buscar("25")
        assertEquals(25, recuperado.id)
        assertEquals(SpritesDto(null), recuperado.sprites)
        assertEquals("pikachu", repository.buscar("pikachu").name)
        assertEquals(listOf("/api/v2/pokemon/25", "/api/v2/pokemon/25"), rutas.toList())
    }

    @Test
    fun `un JSON con estructura incorrecta se rechaza en la deserializacion`() = runBlocking {
        val repository = PokemonRepository(crearApiSinRed { peticion ->
            responder(peticion, cuerpo = "[]")
        })

        val error = runCatching { repository.buscar("pikachu") }.exceptionOrNull()

        assertTrue("Se esperaba un error JSON y se obtuvo $error", error is JsonParseException)
    }

    @Test
    fun `cuerpos vacios o null no se almacenan y una ficha correcta permite reintentar`() = runBlocking {
        for (cuerpo in listOf("", "null")) {
            val respuestas = ConcurrentLinkedQueue(listOf(cuerpo, pokemonJson()))
            val repository = PokemonRepository(crearApiSinRed { peticion ->
                responder(peticion, cuerpo = respuestas.remove())
            })

            assertTrue(runCatching { repository.buscar("25") }.exceptionOrNull() is RespuestaPokemonVacia)
            assertEquals("pikachu", repository.buscar("25").name)
            assertTrue(respuestas.isEmpty())
        }
    }

    @Test
    fun `un JSON parcial no llega a la cache ni a la ficha`() = runBlocking {
        val datosIncompletos = listOf(
            "{}",
            """{"id":25,"name":"pikachu","types":[{"slot":1,"type":{"name":"electric"}}]}""",
            """{"id":25,"name":"pikachu","sprites":{},"types":[{"slot":1,"type":null}]}"""
        )
        for (cuerpo in datosIncompletos) {
            val respuestas = ConcurrentLinkedQueue(listOf(cuerpo, pokemonJson()))
            val repository = PokemonRepository(crearApiSinRed { peticion ->
                responder(peticion, cuerpo = respuestas.remove())
            })

            assertTrue(runCatching { repository.buscar("pikachu") }.exceptionOrNull() is JsonParseException)
            assertEquals(25, repository.buscar("pikachu").id)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `un 404 de Retrofit muestra que no hay coincidencias y permite reintentar`() = runTest {
        val respuestas = ConcurrentLinkedQueue(listOf(404, 200))
        val rutas = ConcurrentLinkedQueue<String>()
        val api = crearApiSinRed { peticion ->
            rutas.add(peticion.url.encodedPath)
            val codigo = respuestas.remove()
            responder(peticion, codigo, if (codigo == 404) """{"detail":"Not found."}""" else pokemonJson())
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = PokedexViewModel(PokemonRepository(api))
        try {
            viewModel.actualizarConsulta("25")
            viewModel.buscar()

            val error = viewModel.uiState.first { !it.cargando && it.error != null }
            assertEquals("No encontré ese Pokémon. Revisa el nombre o número.", error.error)
            assertEquals(null, error.pokemon)

            viewModel.buscar()
            val recuperado = viewModel.uiState.first { !it.cargando && it.pokemon != null }
            assertEquals(25, recuperado.pokemon?.id)
            assertEquals(null, recuperado.error)
            assertEquals(listOf("/api/v2/pokemon/25", "/api/v2/pokemon/25"), rutas.toList())
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun crearApiSinRed(responder: (Request) -> Response): PokeApi = Retrofit.Builder()
        .baseUrl("https://pokeapi.test/api/v2/")
        .client(OkHttpClient.Builder().addInterceptor { chain -> responder(chain.request()) }.build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(PokeApi::class.java)

    private fun responder(peticion: Request, codigo: Int = 200, cuerpo: String): Response = Response.Builder()
        .request(peticion)
        .protocol(Protocol.HTTP_1_1)
        .code(codigo)
        .message(when (codigo) {
            204 -> "No Content"
            404 -> "Not Found"
            else -> "OK"
        })
        .body(cuerpo.toResponseBody("application/json".toMediaType()))
        .build()

    private fun pokemonJson(imagen: String? = null) = """
        {
          "id": 25,
          "name": "pikachu",
          "height": 4,
          "weight": 60,
          "sprites": { "front_default": ${imagen?.let { "\"$it\"" }} },
          "types": [{ "slot": 1, "type": { "name": "electric" } }]
        }
    """.trimIndent()
}
