package com.movix.app.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.movix.app.model.MovimientoEntity

@Dao
interface MovimientoDao {
    // La inserción más reciente desempata fechas con la misma precisión.
    @Query("SELECT * FROM movimientos ORDER BY rowid DESC")
    fun obtenerMovimientos(): kotlinx.coroutines.flow.Flow<List<MovimientoEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM movimientos WHERE codigoProducto = :codigo)")
    suspend fun tieneHistorial(codigo: String): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarMovimiento(movimiento: MovimientoEntity)
}
