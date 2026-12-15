package com.movix.app

import androidx.lifecycle.viewModelScope
import com.google.gson.JsonSyntaxException
import com.movix.app.fakes.FakePokeApi
import com.movix.app.fakes.pokemonDePrueba
import com.movix.app.fakes.respuestaHttpFallida
import com.movix.app.model.PokemonDto
import com.movix.app.repository.PokemonRepository
import com.movix.app.viewmodel.PokedexUiState
import com.movix.app.viewmodel.PokedexViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException

@OptIn(ExperimentalCoroutinesApi::class)
class PokedexViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var viewModel: PokedexViewModel

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun liberarMain() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `buscar un nombre normalizado muestra el resultado y al editar se limpia la ficha anterior`() = runTest {
        val pikachu = pokemonDePrueba()
        val api = FakePokeApi { pikachu }
        iniciar(api)
        assertEquals(PokedexUiState(consulta = "pikachu"), viewModel.uiState.value)

        viewModel.actualizarConsulta("  PIKACHU  ")
        viewModel.buscar()
        assertTrue(viewModel.uiState.value.cargando)
        assertNull(viewModel.uiState.value.pokemon)
        runCurrent()

        assertEquals(listOf("pikachu"), api.consultas)
        assertEquals(PokedexUiState(consulta = "  PIKACHU  ", pokemon = pikachu), viewModel.uiState.value)
        viewModel.actualizarConsulta("793")
        assertEquals(PokedexUiState(consulta = "793"), viewModel.uiState.value)
    }

    @Test
    fun `consultas vacias y de solo espacios se validan sin llamar a la API`() = runTest {
        val api = FakePokeApi { error("Una consulta vacía llegó a la API") }
        iniciar(api)

        for (consulta in listOf("", " \t ")) {
            viewModel.actualizarConsulta(consulta)
            assertNull(viewModel.uiState.value.error)
            viewModel.buscar()
            runCurrent()

            assertEquals(PokedexUiState(consulta = consulta, error = "Escribe un nombre o número."), viewModel.uiState.value)
        }
        assertTrue(api.consultas.isEmpty())
    }

    @Test
    fun `mientras carga conserva la consulta y bloquea envios repetidos y el easter egg`() = runTest {
        val respuesta = CompletableDeferred<PokemonDto>()
        val api = FakePokeApi { respuesta.await() }
        iniciar(api)

        viewModel.actualizarConsulta("25")
        viewModel.buscar()
        runCurrent()
        viewModel.buscar()
        viewModel.actualizarConsulta("otra consulta")
        viewModel.activarEasterEgg()
        runCurrent()

        assertEquals(listOf("25"), api.consultas)
        assertEquals(PokedexUiState(consulta = "25", cargando = true), viewModel.uiState.value)

        val pikachu = pokemonDePrueba()
        respuesta.complete(pikachu)
        runCurrent()
        assertEquals(PokedexUiState(consulta = "25", pokemon = pikachu), viewModel.uiState.value)
    }

    @Test
    fun `el easter egg busca y muestra a Nihilego por su identificador`() = runTest {
        val nihilego = pokemonDePrueba(793, "nihilego", "rock")
        val api = FakePokeApi { nihilego }
        iniciar(api)

        viewModel.activarEasterEgg()
        assertEquals(PokedexUiState(consulta = "793", cargando = true), viewModel.uiState.value)
        runCurrent()

        assertEquals(listOf("793"), api.consultas)
        assertEquals(PokedexUiState(consulta = "793", pokemon = nihilego), viewModel.uiState.value)
    }

    @Test
    fun `los errores HTTP red y JSON se muestran sin resultado y permiten reintentar`() = runTest {
        val api = FakePokeApi { error("Falta simular la respuesta") }
        iniciar(api)
        viewModel.actualizarConsulta("025")
        val errores = listOf(
            HttpException(respuestaHttpFallida<Unit>(404)) to "No encontré ese Pokémon. Revisa el nombre o número.",
            HttpException(respuestaHttpFallida<Unit>(503)) to "El servidor respondió con error 503. Intenta nuevamente.",
            IOException("Red de prueba interrumpida") to "No fue posible conectar con el servidor. Revisa tu conexión a internet e intenta nuevamente.",
            JsonSyntaxException("JSON de prueba inválido") to "La respuesta no tiene el formato esperado."
        )

        errores.forEach { (error, mensaje) ->
            api.responder = { throw error }
            viewModel.buscar()
            assertTrue(viewModel.uiState.value.cargando)
            assertNull(viewModel.uiState.value.error)
            runCurrent()
            assertEquals(PokedexUiState(consulta = "025", error = mensaje), viewModel.uiState.value)
        }

        val pikachu = pokemonDePrueba()
        api.responder = { pikachu }
        viewModel.buscar()
        runCurrent()

        assertEquals(PokedexUiState(consulta = "025", pokemon = pikachu), viewModel.uiState.value)
        assertEquals(List(errores.size + 1) { "025" }, api.consultas)
    }

    @Test
    fun `al cerrar el viewmodel se cancela la peticion pendiente y no se publica un resultado`() = runTest {
        val respuesta = CompletableDeferred<PokemonDto>()
        val peticionTerminada = CompletableDeferred<Unit>()
        val api = FakePokeApi {
            try {
                respuesta.await()
            } finally {
                peticionTerminada.complete(Unit)
            }
        }
        iniciar(api)
        viewModel.buscar()
        runCurrent()
        val peticion = viewModel.viewModelScope.coroutineContext[Job]!!.children.single()
        assertFalse(peticionTerminada.isCompleted)

        viewModel.viewModelScope.cancel()
        runCurrent()
        respuesta.complete(pokemonDePrueba())
        runCurrent()

        assertTrue(peticionTerminada.isCompleted)
        assertTrue(peticion.isCancelled)
        assertEquals(listOf("pikachu"), api.consultas)
        assertNull(viewModel.uiState.value.pokemon)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `una respuesta vacia presenta error y permite reintentar la misma consulta`() = runTest {
        val api = FakePokeApi { null }
        iniciar(api)
        viewModel.buscar()
        runCurrent()

        assertFalse(viewModel.uiState.value.cargando)
        assertNull(viewModel.uiState.value.pokemon)
        assertEquals("El servidor no devolvió datos del Pokémon. Intenta nuevamente.", viewModel.uiState.value.error)

        val pikachu = pokemonDePrueba()
        api.responder = { pikachu }
        viewModel.buscar()
        runCurrent()
        assertEquals(PokedexUiState(consulta = "pikachu", pokemon = pikachu), viewModel.uiState.value)
    }

    @Test
    fun `cancelar una busqueda libera la carga sin cerrar el viewmodel`() = runTest {
        val pendiente = CompletableDeferred<PokemonDto>()
        val api = FakePokeApi { pendiente.await() }
        iniciar(api)
        viewModel.buscar()
        runCurrent()

        viewModel.viewModelScope.coroutineContext[Job]!!.children.single().cancel()
        runCurrent()
        assertEquals(PokedexUiState(consulta = "pikachu"), viewModel.uiState.value)

        val pikachu = pokemonDePrueba()
        api.responder = { pikachu }
        viewModel.buscar()
        runCurrent()
        assertEquals(PokedexUiState(consulta = "pikachu", pokemon = pikachu), viewModel.uiState.value)
    }

    private fun iniciar(api: FakePokeApi) {
        viewModel = PokedexViewModel(PokemonRepository(api))
    }
}
