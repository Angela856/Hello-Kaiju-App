package com.movix.app

import com.movix.app.fakes.FakePokeApi
import com.movix.app.fakes.pokemonDePrueba
import com.movix.app.model.PokemonDto
import com.movix.app.repository.PokemonRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PokemonRepositoryTest {
    @Test
    fun `normaliza el nombre y reutiliza el resultado por nombre e identificador`() = runTest {
        val pikachu = pokemonDePrueba()
        val api = FakePokeApi { pikachu }
        val repository = PokemonRepository(api)

        assertEquals(pikachu, repository.buscar("  PIKACHU  "))
        assertEquals(pikachu, repository.buscar("pikachu"))
        assertEquals(pikachu, repository.buscar(" 25 "))
        assertEquals(listOf("pikachu"), api.consultas)
    }

    @Test
    fun `una busqueda por identificador tambien permite reutilizar el nombre canonico`() = runTest {
        val nihilego = pokemonDePrueba(793, "nihilego", "rock")
        val api = FakePokeApi { nihilego }
        val repository = PokemonRepository(api)

        assertEquals(nihilego, repository.buscar(" 793 "))
        assertEquals(nihilego, repository.buscar("NIHILEGO"))
        assertEquals(listOf("793"), api.consultas)
    }

    @Test
    fun `un error de conexion no se cachea y el resultado del reintento si`() = runTest {
        val fallo = IOException("Conexión de prueba interrumpida")
        val pikachu = pokemonDePrueba()
        val api = FakePokeApi { throw fallo }
        val repository = PokemonRepository(api)

        assertSame(fallo, runCatching { repository.buscar("pikachu") }.exceptionOrNull())
        api.responder = { pikachu }

        assertEquals(pikachu, repository.buscar("pikachu"))
        assertEquals(pikachu, repository.buscar("25"))
        assertEquals(listOf("pikachu", "pikachu"), api.consultas)
    }

    @Test
    fun `cancelar una consulta pendiente permite solicitar el mismo pokemon otra vez`() = runTest {
        val pendiente = CompletableDeferred<Unit>()
        val pikachu = pokemonDePrueba()
        val api = FakePokeApi {
            pendiente.await()
            pikachu
        }
        val repository = PokemonRepository(api)
        val primera = async { repository.buscar("pikachu") }
        runCurrent()
        assertEquals(listOf("pikachu"), api.consultas)
        assertFalse(primera.isCompleted)

        primera.cancelAndJoin()
        api.responder = { pikachu }

        assertEquals(pikachu, repository.buscar("pikachu"))
        assertEquals(pikachu, repository.buscar("25"))
        assertEquals(listOf("pikachu", "pikachu"), api.consultas)
    }

    @Test
    fun `consultas simultaneas con la misma clave normalizada comparten la peticion`() = runTest {
        val respuesta = CompletableDeferred<PokemonDto>()
        val api = FakePokeApi { respuesta.await() }
        val repository = PokemonRepository(api)
        val primera = async { repository.buscar(" PIKACHU ") }
        val segunda = async { repository.buscar("pikachu") }
        runCurrent()

        assertEquals(listOf("pikachu"), api.consultas)
        val pikachu = pokemonDePrueba()
        respuesta.complete(pikachu)
        assertEquals(pikachu, primera.await())
        assertEquals(pikachu, segunda.await())
        assertEquals(pikachu, repository.buscar("25"))
    }

    @Test
    fun `cancelar una consulta compartida deja continuar a un consumidor activo`() = runTest {
        val primeraRespuesta = CompletableDeferred<PokemonDto>()
        val pikachu = pokemonDePrueba()
        val api = FakePokeApi { primeraRespuesta.await() }
        val repository = PokemonRepository(api)
        val primera = async { repository.buscar("pikachu") }
        val segunda = async { repository.buscar("pikachu") }
        runCurrent()
        assertEquals(listOf("pikachu"), api.consultas)

        api.responder = { pikachu }
        primera.cancelAndJoin()

        assertEquals(pikachu, segunda.await())
        assertEquals(listOf("pikachu", "pikachu"), api.consultas)
    }

    @Test
    fun `consultas concurrentes de pokemon distintos conservan sus resultados y alias`() = runTest {
        val pikachu = pokemonDePrueba()
        val nihilego = pokemonDePrueba(793, "nihilego", "rock")
        val respuestaPikachu = CompletableDeferred<PokemonDto>()
        val respuestaNihilego = CompletableDeferred<PokemonDto>()
        val api = FakePokeApi { consulta ->
            when (consulta) {
                "pikachu" -> respuestaPikachu.await()
                "793" -> respuestaNihilego.await()
                else -> error("Consulta inesperada: $consulta")
            }
        }
        val repository = PokemonRepository(api)
        val primera = async { repository.buscar("pikachu") }
        val segunda = async { repository.buscar("793") }
        runCurrent()

        respuestaNihilego.complete(nihilego)
        assertEquals(nihilego, segunda.await())
        assertFalse(primera.isCompleted)
        respuestaPikachu.complete(pikachu)
        assertEquals(pikachu, primera.await())

        assertEquals(pikachu, repository.buscar("25"))
        assertEquals(nihilego, repository.buscar("nihilego"))
        assertEquals(listOf("pikachu", "793"), api.consultas)
    }
}
