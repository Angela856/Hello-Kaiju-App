package com.movix.app

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movix.app.database.MovixDatabase
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.repository.DatosDePrueba
import com.movix.app.repository.InventarioRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompatibilidadRoomInstrumentedTest {
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val nombre = "compat-room-${UUID.randomUUID()}.db"

    private val producto = Producto(
        "Hist/ñ-01", "Figura legacy", "Caja original", "Figuras", "Edición antigua", 24990, 7, 3, "Lote B"
    )
    private val otroProducto = Producto(
        "Hist-02", "Llavero legacy", "Metal", "Accesorios", "Estándar", 3990, 2, 2, ""
    )
    private val entrada = MovimientoEntity(
        "HIST-10", producto.codigo, "ENTRADA", 9, "Recepción anterior", "11/11/2026 10:00", "Marta Torres"
    )
    private val salida = MovimientoEntity(
        "HIST-11", producto.codigo, "SALIDA_VENTA", 2, "Venta anterior", "11/11/2026 12:00", "Charlie Gonzalez"
    )
    private val ajuste = MovimientoEntity(
        "HIST-12", otroProducto.codigo, "AJUSTE", 2, "Recuento anterior", "12/11/2026 09:00", "Angela Anhuaman"
    )

    @After
    fun eliminarSoloLaBaseAislada() {
        contexto.deleteDatabase(nombre)
    }

    @Test
    fun migrarDeV2AV3YReabrirConservaLosDatosSinEjecutarLaPrecarga() = runBlocking {
        crearBaseHistorica()

        repeat(2) {
            conRoom { base ->
                comprobarEsquema({ sql -> base.openHelper.writableDatabase.query(sql) }, version = 3)

                val productos = base.productoDao().obtenerTodos().first()
                assertEquals(listOf(otroProducto, producto), productos)
                val dao = base.movimientoDao()
                val movimientos = dao.obtenerMovimientos().first()
                assertEquals(listOf(ajuste, salida, entrada), movimientos)

                val productosPorCodigo = productos.associateBy { it.codigo }
                movimientos.forEach { movimiento ->
                    assertEquals(productosPorCodigo.getValue(movimiento.codigoProducto),
                        base.productoDao().obtenerPorCodigo(movimiento.codigoProducto))
                }
                assertTrue(dao.tieneHistorial(producto.codigo))
                assertTrue(dao.tieneHistorial(otroProducto.codigo))
                assertFalse(dao.tieneHistorial("SIN-HISTORIAL"))
            }
        }
    }

    @Test
    fun unaBaseNuevaV3CreaElIndiceYEjecutaLaPrecargaUnaSolaVez() = runBlocking {
        repeat(2) {
            conRoom { base ->
                comprobarEsquema({ sql -> base.openHelper.writableDatabase.query(sql) }, version = 3)
                val inventario = InventarioRepository(base)
                assertEquals(DatosDePrueba.productosIniciales.sortedBy { it.codigo }, inventario.productos.first())
                assertEquals(DatosDePrueba.movimientosIniciales.reversed(), inventario.movimientos.first())
                val codigoConHistorial = DatosDePrueba.movimientosIniciales.first().codigoProducto
                assertTrue(base.movimientoDao().tieneHistorial(codigoConHistorial))
                assertFalse(base.movimientoDao().tieneHistorial("SIN-HISTORIAL"))
            }
        }
    }

    @Test
    fun unaVersionSinRutaSeRechazaSinEliminarLosDatosAislados() {
        crearBaseHistorica(version = VERSION_DE_PRUEBA_SIN_RUTA)

        val fallo = runCatching {
            conRoom { base -> base.openHelper.writableDatabase }
        }.exceptionOrNull()
        assertTrue(fallo is IllegalStateException)
        assertTrue(fallo?.message.orEmpty().contains("migration from $VERSION_DE_PRUEBA_SIN_RUTA to 3"))

        SQLiteDatabase.openDatabase(
            contexto.getDatabasePath(nombre).path, null, SQLiteDatabase.OPEN_READONLY
        ).use { base ->
            comprobarEsquema({ sql -> base.rawQuery(sql, null) }, version = VERSION_DE_PRUEBA_SIN_RUTA)
            assertEquals(listOf("Hist-02", "Hist/ñ-01"),
                leer({ base.rawQuery(it, null) }, "SELECT codigo FROM productos ORDER BY codigo", 1).map { it.single() })
            assertEquals(listOf("HIST-10", "HIST-11", "HIST-12"),
                leer({ base.rawQuery(it, null) }, "SELECT id FROM movimientos ORDER BY id", 1).map { it.single() })
        }
    }

    private inline fun <T> conRoom(operacion: (MovixDatabase) -> T): T {
        val base = MovixDatabase.construirBaseDatos(contexto, nombre)
        return try {
            operacion(base)
        } finally {
            base.close()
        }
    }

    private fun crearBaseHistorica(version: Int = 2) {
        val archivo = contexto.getDatabasePath(nombre)
        check(!archivo.exists())
        archivo.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { base ->
            // DDL y huella del APK versionado en 0645a6f, independientes del esquema que genere Room hoy.
            base.execSQL("""
                CREATE TABLE IF NOT EXISTS productos (
                    codigo TEXT NOT NULL, nombre TEXT NOT NULL, descripcion TEXT NOT NULL,
                    categoria TEXT NOT NULL, tipo TEXT NOT NULL, precio INTEGER NOT NULL,
                    stockActual INTEGER NOT NULL, stockMinimo INTEGER NOT NULL, detalle TEXT NOT NULL,
                    PRIMARY KEY(codigo)
                )
            """.trimIndent())
            base.execSQL("""
                CREATE TABLE IF NOT EXISTS movimientos (
                    id TEXT NOT NULL, codigoProducto TEXT NOT NULL, tipo TEXT NOT NULL,
                    cantidad INTEGER NOT NULL, motivo TEXT NOT NULL, fecha TEXT NOT NULL,
                    usuario TEXT NOT NULL, PRIMARY KEY(id)
                )
            """.trimIndent())
            base.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            base.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, ?)", arrayOf(HUELLA_V2))
            listOf(producto, otroProducto).forEach { ficha ->
                base.execSQL(
                    "INSERT INTO productos (codigo,nombre,descripcion,categoria,tipo,precio,stockActual,stockMinimo,detalle) VALUES (?,?,?,?,?,?,?,?,?)",
                    arrayOf(ficha.codigo, ficha.nombre, ficha.descripcion, ficha.categoria, ficha.tipo,
                        ficha.precio, ficha.stockActual, ficha.stockMinimo, ficha.detalle)
                )
            }
            listOf(entrada, salida, ajuste).forEach { registro ->
                base.execSQL(
                    "INSERT INTO movimientos (id,codigoProducto,tipo,cantidad,motivo,fecha,usuario) VALUES (?,?,?,?,?,?,?)",
                    arrayOf(registro.id, registro.codigoProducto, registro.tipo, registro.cantidad,
                        registro.motivo, registro.fecha, registro.usuario)
                )
            }
            base.version = version
            comprobarEsquema({ sql -> base.rawQuery(sql, null) }, version)
        }
    }

    private fun comprobarEsquema(consultar: (String) -> Cursor, version: Int) {
        assertEquals(listOf(listOf(version.toString())), leer(consultar, "PRAGMA user_version", 1))
        val huella = leer(consultar, "SELECT identity_hash FROM room_master_table WHERE id = 42", 1)
            .single().single()
        if (version == 3) {
            assertTrue(huella.orEmpty().matches(Regex("[0-9a-f]{32}")))
            assertFalse(huella == HUELLA_V2)
        } else {
            assertEquals(HUELLA_V2, huella)
        }
        assertEquals(listOf("movimientos", "productos", "room_master_table"), leer(consultar, """
            SELECT name FROM sqlite_master
            WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'
            ORDER BY name
        """.trimIndent(), 1).map { it.single() })

        val columnas = mapOf(
            "productos" to listOf("codigo","nombre","descripcion","categoria","tipo","precio","stockActual","stockMinimo","detalle"),
            "movimientos" to listOf("id","codigoProducto","tipo","cantidad","motivo","fecha","usuario")
        )
        val enteros = setOf("precio", "stockActual", "stockMinimo", "cantidad")
        columnas.forEach { (tabla, nombres) ->
            val esperado = nombres.mapIndexed { indice, columna ->
                listOf(indice.toString(), columna, if (columna in enteros) "INTEGER" else "TEXT",
                    "1", null, if (indice == 0) "1" else "0")
            }
            assertEquals(esperado, leer(consultar, "PRAGMA table_info($tabla)", 6))
            assertTrue(leer(consultar, "PRAGMA foreign_key_list($tabla)", 1).isEmpty())
            val indices = leer(consultar, "PRAGMA index_list($tabla)", 5).associateBy { it[1] }
            val clavePrimaria = "sqlite_autoindex_${tabla}_1"
            val columnasIndice = mutableMapOf(clavePrimaria to nombres.first())
            val atributosIndice = mutableMapOf(clavePrimaria to listOf("1", "pk", "0"))
            if (tabla == "movimientos" && version == 3) {
                columnasIndice[INDICE_MOVIMIENTOS] = "codigoProducto"
                atributosIndice[INDICE_MOVIMIENTOS] = listOf("0", "c", "0")
            }

            assertEquals(atributosIndice, indices.mapValues { (_, fila) -> fila.drop(2) })
            columnasIndice.forEach { (nombre, columna) ->
                val esperadoIndice = listOf("0", nombres.indexOf(columna).toString(), columna)
                assertEquals(listOf(esperadoIndice), leer(consultar, "PRAGMA index_info($nombre)", 3))
            }
        }
    }

    private fun leer(consultar: (String) -> Cursor, sql: String, columnas: Int): List<List<String?>> =
        consultar(sql).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(List(columnas) { cursor.getString(it) })
            }
        }

    private companion object {
        const val HUELLA_V2 = "20699d629817e6aa9837e2972abd1fd3"
        const val INDICE_MOVIMIENTOS = "index_movimientos_codigoProducto"
        // Valor sintético para comprobar el rechazo de una versión sin ruta.
        const val VERSION_DE_PRUEBA_SIN_RUTA = 32767
    }
}
