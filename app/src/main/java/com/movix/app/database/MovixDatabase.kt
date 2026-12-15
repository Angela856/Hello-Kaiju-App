package com.movix.app.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.repository.DatosDePrueba

@Database(
    entities = [Producto::class, MovimientoEntity::class],
    version = 3,
    exportSchema = true
)
abstract class MovixDatabase : RoomDatabase() {

    abstract fun productoDao(): ProductoDao
    abstract fun movimientoDao(): MovimientoDao

    companion object {
        @Volatile
        private var INSTANCE: MovixDatabase? = null

        fun obtenerBaseDatos(context: Context): MovixDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: construirBaseDatos(context, "movix_database").also { INSTANCE = it }
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_movimientos_codigoProducto ON movimientos(codigoProducto)")
            }
        }

        internal fun construirBaseDatos(context: Context, nombre: String): MovixDatabase =
            Room.databaseBuilder(context.applicationContext, MovixDatabase::class.java, nombre)
                .addMigrations(MIGRATION_2_3)
                .addCallback(precargaInicial)
                .build()

        internal val precargaInicial: RoomDatabase.Callback = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                // SQLite ejecuta la creación dentro de su transacción de apertura.
                DatosDePrueba.productosIniciales.forEach { producto ->
                    db.insert("productos", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                        put("codigo", producto.codigo)
                        put("nombre", producto.nombre)
                        put("descripcion", producto.descripcion)
                        put("categoria", producto.categoria)
                        put("tipo", producto.tipo)
                        put("precio", producto.precio)
                        put("stockActual", producto.stockActual)
                        put("stockMinimo", producto.stockMinimo)
                        put("detalle", producto.detalle)
                    })
                }

                DatosDePrueba.movimientosIniciales.forEach { movimiento ->
                    db.insert("movimientos", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                        put("id", movimiento.id)
                        put("codigoProducto", movimiento.codigoProducto)
                        put("tipo", movimiento.tipo.name)
                        put("cantidad", movimiento.cantidad)
                        put("motivo", movimiento.motivo)
                        put("fecha", movimiento.fecha)
                        put("usuario", movimiento.usuario)
                    })
                }
            }
        }
    }
}
