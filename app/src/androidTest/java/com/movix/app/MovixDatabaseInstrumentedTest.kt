package com.movix.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movix.app.database.MovixDatabase
import com.movix.app.model.DatosEdicionProducto
import com.movix.app.model.Movimiento
import com.movix.app.model.MovimientoEntity
import com.movix.app.model.Producto
import com.movix.app.repository.CodigoProductoDuplicado
import com.movix.app.repository.DatosDePrueba
import com.movix.app.repository.InventarioRepository
import com.movix.app.repository.MovimientoInvalido
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MovixDatabaseInstrumentedTest {
    private lateinit var base: MovixDatabase
    private lateinit var repository: InventarioRepository

    @Before
    fun abrirBase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        base = Room.inMemoryDatabaseBuilder(context, MovixDatabase::class.java).build()
        repository = InventarioRepository(base)
    }

    @After
    fun cerrarBase() {
        if (::base.isInitialized) base.close()
    }

    @Test
    fun guardarYActualizarUnProductoConservaElRestoDelCatalogo() = runBlocking {
        val original = producto("PRD-002", stock = 8)
        val otro = producto("PRD-001", stock = 2)
        repository.agregarProducto(original)
        repository.agregarProducto(otro)
        assertEquals(listOf(otro, original), repository.productos.first())

        val actualizado = original.copy(stockActual = 11)
        repository.actualizarProducto(actualizado)
        assertEquals(actualizado, repository.obtenerProductoPorCodigo(original.codigo))
        assertEquals(listOf(otro, actualizado), repository.productos.first())

        repository.eliminarProducto(actualizado)
        assertNull(repository.obtenerProductoPorCodigo(original.codigo))
        assertEquals(listOf(otro), repository.productos.first())
    }

    @Test
    fun persistirHistorialConservaLosDatosYOrdenaHorasDentroDelMismoDia() = runBlocking {
        val producto = producto("PRD-001", stock = 4)
        repository.agregarProducto(producto)
        val primero = Movimiento("H1", producto.codigo, Movimiento.TipoMovimiento.ENTRADA, 5, "Recepción", "14/12/2026 08:15", "Operador de prueba")
        val segundo = Movimiento("H2", producto.codigo, Movimiento.TipoMovimiento.SALIDA_VENTA, 1, "Venta", "14/12/2026 10:20", "Operador de prueba")

        listOf(segundo, primero).forEach { movimiento ->
            base.movimientoDao().insertarMovimiento(
                MovimientoEntity(movimiento.id, movimiento.codigoProducto, movimiento.tipo.name,
                    movimiento.cantidad, movimiento.motivo, movimiento.fecha, movimiento.usuario)
            )
        }

        val historial = repository.movimientos.first()
        assertEquals(listOf(segundo, primero), historial)
        assertEquals(producto, repository.obtenerProductoPorCodigo(historial.first().codigoProducto))
    }

    @Test
    fun elFlujoDeProduccionRevierteElHistorialSiFallaLaActualizacionDeStock() = runBlocking {
        val original = producto("PRD-001", stock = 4)
        repository.agregarProducto(original)
        base.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER fallar_actualizacion BEFORE UPDATE ON productos
            WHEN EXISTS (SELECT 1 FROM movimientos WHERE codigoProducto = OLD.codigo)
            BEGIN SELECT RAISE(ABORT, 'Fallo de stock inyectado'); END
            """.trimIndent()
        )

        val resultado = runCatching {
            repository.registrarMovimiento(original.codigo, Movimiento.TipoMovimiento.SALIDA_VENTA, 1, "Venta", "Operador de prueba")
        }

        val error = resultado.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("Fallo de stock inyectado"))
        assertEquals(original, repository.obtenerProductoPorCodigo(original.codigo))
        assertTrue(repository.movimientos.first().isEmpty())
    }

    @Test
    fun dosSalidasConcurrentesNoPuedenConsumirElMismoSaldo() = runBlocking {
        val original = producto("PRD-001", stock = 4)
        repository.agregarProducto(original)
        val segundoRepository = InventarioRepository(base)
        val inicio = CompletableDeferred<Unit>()
        val intentos = listOf(repository, segundoRepository).map { repositorio ->
            async {
                inicio.await()
                runCatching {
                    repositorio.registrarMovimiento(original.codigo, Movimiento.TipoMovimiento.SALIDA_VENTA, 4, "Venta", "Operador de prueba")
                }
            }
        }
        inicio.complete(Unit)
        val resultados = intentos.map { it.await() }

        assertEquals(1, resultados.count { it.isSuccess })
        assertTrue(resultados.single { it.isFailure }.exceptionOrNull() is MovimientoInvalido)
        assertEquals(0, repository.obtenerProductoPorCodigo(original.codigo)?.stockActual)
        assertEquals(4, repository.movimientos.first().single().cantidad)
    }

    @Test
    fun altasConcurrentesConElMismoCodigoCanonicoConservanUnaSolaFicha() = runBlocking {
        val inicio = CompletableDeferred<Unit>()
        val propuestas = listOf(producto("PRD-001", stock = 4), producto(" prd-001 ", stock = 7))
        val intentos = propuestas.map { ficha ->
            async {
                inicio.await()
                runCatching { InventarioRepository(base).agregarProducto(ficha) }
            }
        }
        inicio.complete(Unit)
        val resultados = intentos.map { it.await() }
        val indiceGanador = resultados.indexOfFirst { it.isSuccess }

        assertEquals(1, resultados.count { it.isSuccess })
        assertTrue(resultados.single { it.isFailure }.exceptionOrNull() is CodigoProductoDuplicado)
        assertEquals(propuestas[indiceGanador].copy(codigo = "PRD-001"), repository.productos.first().single())
    }

    @Test
    fun elHistorialNoSeSobrescribeYProtegeElProductoHistorico() = runBlocking {
        val original = producto("PRD-001", stock = 4)
        repository.agregarProducto(original)
        repository.registrarMovimiento(original.codigo, Movimiento.TipoMovimiento.ENTRADA, 1, "Recepción", "Operador de prueba")
        val registro = base.movimientoDao().obtenerMovimientos().first().single()

        val reemplazo = runCatching { base.movimientoDao().insertarMovimiento(registro.copy(cantidad = 99)) }
        val baja = runCatching { repository.eliminarProducto(original) }

        assertTrue(reemplazo.isFailure)
        assertTrue(baja.isFailure)
        assertEquals(registro, base.movimientoDao().obtenerMovimientos().first().single())
        assertEquals(5, repository.obtenerProductoPorCodigo(original.codigo)?.stockActual)
    }

    @Test
    fun laPrecargaDeProduccionEstaCompletaEnLaPrimeraLectura() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val nuevaBase = Room.inMemoryDatabaseBuilder(context, MovixDatabase::class.java)
            .addCallback(MovixDatabase.precargaInicial)
            .build()
        try {
            val inventario = InventarioRepository(nuevaBase)
            assertEquals(DatosDePrueba.productosIniciales.sortedBy { it.codigo }, inventario.productos.first())
            assertEquals(DatosDePrueba.movimientosIniciales.reversed(), inventario.movimientos.first())
        } finally {
            nuevaBase.close()
        }
    }

    @Test
    fun editarUnaFichaCargadaAntesDeUnMovimientoConservaElSaldoYElHistorial() = runBlocking {
        val original = producto("PRD-001", stock = 9)
        repository.agregarProducto(original)
        val borrador = DatosEdicionProducto(original.codigo, "Ficha nueva", original.descripcion,
            original.categoria, original.tipo, 2200, original.detalle)

        repository.registrarMovimiento(original.codigo, Movimiento.TipoMovimiento.SALIDA_VENTA, 2, "Venta", "Operador")
        val historial = repository.movimientos.first()
        repository.editarFichaProducto(borrador)

        assertEquals(listOf(original.copy(nombre = "Ficha nueva", precio = 2200, stockActual = 7)), repository.productos.first())
        assertEquals(historial, repository.movimientos.first())
    }

    private fun producto(codigo: String, stock: Int) = Producto(
        codigo = codigo,
        nombre = "Producto de prueba",
        descripcion = "Prueba en memoria",
        categoria = "Anime",
        tipo = "Estándar",
        precio = 1_000,
        stockActual = stock,
        stockMinimo = 2
    )
}
