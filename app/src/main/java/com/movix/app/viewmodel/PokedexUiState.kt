package com.movix.app.viewmodel

import com.movix.app.model.PokemonDto

data class PokedexUiState(
    val consulta: String = "pikachu",
    val cargando: Boolean = false,
    val pokemon: PokemonDto? = null,
    val error: String? = null
)