package com.movix.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonParseException
import com.movix.app.repository.PokemonRepository
import com.movix.app.repository.RespuestaPokemonVacia
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

class PokedexViewModel(private val repository: PokemonRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(PokedexUiState())
    val uiState = _uiState.asStateFlow()

    fun actualizarConsulta(valor: String) {
        _uiState.update {
            if (it.cargando) it else it.copy(consulta = valor, error = null, pokemon = null)
        }
    }

    fun buscar() {
        val estado = _uiState.value
        if (estado.cargando) return
        val consulta = estado.consulta.trim()
        if (consulta.isBlank()) {
            _uiState.compareAndSet(estado, estado.copy(error = "Escribe un nombre o número.", pokemon = null))
            return
        }
        ejecutarBusqueda(estado, consulta)
    }

    // --- EASTER EGG: Triple tap busca automáticamente a Nihilego (#793) ---
    fun activarEasterEgg() {
        val estado = _uiState.value
        if (estado.cargando) return
        ejecutarBusqueda(estado, "793", consultaVisible = "793")
    }

    private fun ejecutarBusqueda(anterior: PokedexUiState, consulta: String, consultaVisible: String = anterior.consulta) {
        val cargando = anterior.copy(consulta = consultaVisible, cargando = true, error = null, pokemon = null)
        if (!_uiState.compareAndSet(anterior, cargando)) return

        viewModelScope.launch {
            try {
                val pokemon = repository.buscar(consulta)
                coroutineContext.ensureActive()
                _uiState.update { it.copy(cargando = false, pokemon = pokemon) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(cargando = false) }
                throw e
            } catch (e: HttpException) {
                mostrarError(
                    if (e.code() == 404) "No encontré ese Pokémon. Revisa el nombre o número."
                    else "El servidor respondió con error ${e.code()}. Intenta nuevamente."
                )
            } catch (e: IOException) {
                mostrarError("No fue posible conectar con el servidor. Revisa tu conexión a internet e intenta nuevamente.")
            } catch (e: RespuestaPokemonVacia) {
                mostrarError("El servidor no devolvió datos del Pokémon. Intenta nuevamente.")
            } catch (e: JsonParseException) {
                mostrarError("La respuesta no tiene el formato esperado.")
            }
        }
    }

    private fun mostrarError(mensaje: String) {
        _uiState.update { it.copy(cargando = false, pokemon = null, error = mensaje) }
    }
}
