package com.movix.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movix.app.database.ProductoDao
import com.movix.app.fakes.FakeMovimientoDao
import com.movix.app.fakes.FakeProductoDao
import com.movix.app.fakes.inventarioParaPruebas
import com.movix.app.fakes.productoDePrueba
import com.movix.app.model.DatosEdicionProducto
import com.movix.app.model.Movimiento
import com.movix.app.model.Producto
import com.movix.app.model.Usuario
import com.movix.app.model.puedeEditarProducto
import com.movix.app.repository.InventarioRepository
import com.movix.app.viewmodel.CatalogoViewModel
import com.movix.app.viewmodel.DetalleProductoViewModel
import com.movix.app.viewmodel.FormularioProductoViewModel
import com.movix.app.viewmodel.ModoFormularioProducto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
class EdicionProductoViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val viewModels = mutableListOf<ViewModel>()
    private val original = productoDePrueba(codigo = "Prd /#? %2F ñ").copy(detalle = "Detalle original")
    private val administrador = Usuario("1", "Admin", contrasenia = "", rol = Usuario.Rol.ADMINISTRADOR)
    private val productos = FakeProductoDao(listOf(original))
    private val movimientos = FakeMovimientoDao()
    private val inventario = inventarioParaPruebas(productos, movimientos)

    @Before
    fun configurarMain() = Dispatchers.setMain(dispatcher)

    @After
    fun liberarMain() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun `carga la ficha y refleja la edicion en catalogo y detalle sin pisar el movimiento ni el stock minimo`() = runTest {
        val editor = editor()
        val catalogo = CatalogoViewModel(inventario).also { viewModels.add(it) }
        val detalle = DetalleProductoViewModel(inventario, original.codigo).also { viewModels.add(it) }
        backgroundScope.launch { catalogo.productosFiltrados.collect {} }
        backgroundScope.launch { detalle.estado.collect {} }

        assertTrue(editor.estado.value.cargando)
        editor.guardar { error("No se puede guardar antes de cargar") }
        runCurrent()
        val cargado = editor.estado.value
        assertEquals(original.codigo, cargado.codigo)
        assertEquals(original.nombre, cargado.nombre)
        assertEquals(original.descripcion, cargado.descripcion)
        assertEquals(original.categoria, cargado.categoria)
        assertEquals(original.tipo, cargado.tipo)
        assertEquals(original.precio.toString(), cargado.precio)
        assertEquals(original.detalle, cargado.detalle)

        editor.onCodigoChanged("NO-REEMPLAZAR")
        editor.onStockActualChanged("1000")
        editor.onStockMinimoChanged("1000")
        editor.onNombreChanged("  Ficha nueva  ")
        editor.onDescripcionChanged("  Descripción nueva  ")
        editor.onCategoriaChanged("Insumos")
        editor.onTipoChanged(" Personalizado ")
        editor.onPrecioChanged("1250")
        editor.onDetalleChanged(" Nuevo detalle ")

        inventario.registrarMovimiento(original.codigo, Movimiento.TipoMovimiento.SALIDA_VENTA, 3, "Venta de prueba", "Operador")
        val historial = inventario.movimientos.first()
        var guardados = 0
        editor.guardar { guardados++ }
        runCurrent()

        val esperado = original.copy(
            nombre = "Ficha nueva", descripcion = "Descripción nueva", categoria = "Insumos",
            tipo = "Personalizado", precio = 1250, detalle = "Nuevo detalle", stockActual = original.stockActual - 3
        )
        assertEquals(1, guardados)
        assertEquals(esperado, inventario.productos.first().single())
        assertEquals(esperado, detalle.estado.value.producto)
        assertEquals(listOf(esperado), catalogo.productosFiltrados.value)
        assertEquals(historial, inventario.movimientos.first())
        assertEquals(original.codigo, editor.estado.value.codigo)
    }

    @Test
    fun `vendedor encargado administrador inactivo y visitante no pueden leer ni guardar la edicion`() = runTest {
        val dao = object : ProductoDao by productos {
            override suspend fun obtenerPorCodigo(codigo: String) = error("No debe leer la ficha restringida")
            override suspend fun actualizarFicha(datos: DatosEdicionProducto) = error("No debe editar la ficha")
        }
        val repositorio = inventarioParaPruebas(dao, movimientos)
        val usuarios = listOf(
            administrador.copy(rol = Usuario.Rol.VENDEDOR),
            administrador.copy(rol = Usuario.Rol.ENCARGADO_INVENTARIO),
            administrador.copy(activo = false),
            null
        )

        usuarios.forEach { usuario ->
            val editor = editor(repositorio = repositorio, permiso = { usuario.puedeEditarProducto() })
            runCurrent()
            editor.onNombreChanged("Cambio no autorizado")
            editor.guardar { error("No debe guardar") }
            assertFalse(editor.estado.value.puedeModificar)
            assertEquals("Solo un administrador activo puede editar productos.", editor.estado.value.errorCarga)
        }
        assertEquals(original, inventario.productos.first().single())
    }

    @Test
    fun `si cambia el permiso antes de ejecutar el guardado se descarta el envio`() = runTest {
        var usuario = administrador
        val editor = editor(permiso = { usuario.puedeEditarProducto() })
        runCurrent()
        editor.onNombreChanged("Borrador")
        editor.guardar { error("Se perdió el permiso antes de escribir") }
        usuario = administrador.copy(rol = Usuario.Rol.VENDEDOR)
        runCurrent()

        assertEquals("Solo un administrador activo puede editar productos.", editor.estado.value.errorCarga)
        assertFalse(editor.estado.value.guardando)
        assertEquals(original, inventario.productos.first().single())
    }

    @Test
    fun `un codigo inexistente o solo equivalente por mayusculas no abre otra ficha`() = runTest {
        for (codigo in listOf("AUSENTE", original.codigo.uppercase())) {
            val editor = editor(codigo = codigo)
            runCurrent()
            assertEquals("El producto ya no está disponible.", editor.estado.value.errorCarga)
            assertFalse(editor.estado.value.cargando)
            editor.guardar { error("No debe guardar un producto inexistente") }
        }
        assertEquals(listOf(original), inventario.productos.first())
    }

    @Test
    fun `si eliminan el producto mientras se edita no se crea otro registro`() = runTest {
        val editor = editor()
        runCurrent()
        editor.onNombreChanged("Nombre nuevo")
        inventario.eliminarProducto(original)
        editor.guardar { error("No debe recrear el producto") }
        runCurrent()

        assertEquals("El producto ya no está disponible.", editor.estado.value.errorCarga)
        assertTrue(inventario.productos.first().isEmpty())
    }

    @Test
    fun `la edicion valida nombre categoria tipo y rechaza precios invalidos`() = runTest {
        val editor = editor()
        runCurrent()
        editor.onNombreChanged("  ")
        editor.guardar { error("Nombre inválido") }
        assertEquals("Debe ingresar el nombre del producto.", editor.estado.value.error)
        editor.onNombreChanged(original.nombre)
        editor.onCategoriaChanged(" ")
        editor.guardar { error("Categoría inválida") }
        assertEquals("Debe seleccionar la categoría del producto.", editor.estado.value.error)
        editor.onCategoriaChanged(original.categoria)
        editor.onTipoChanged("")
        editor.guardar { error("Tipo inválido") }
        assertEquals("Debe ingresar el tipo del producto.", editor.estado.value.error)
        editor.onTipoChanged(original.tipo)
        for (precio in listOf("", "-1", "0", "1.5", "2147483648")) {
            editor.onPrecioChanged(precio)
            editor.guardar { error("Precio inválido: $precio") }
            assertEquals("El precio debe ser un número entero mayor que cero.", editor.estado.value.error)
        }
        assertEquals(original, inventario.productos.first().single())
        for (precio in listOf(1, Int.MAX_VALUE)) {
            editor.onPrecioChanged(precio.toString())
            var guardado = false
            editor.guardar { guardado = true }
            runCurrent()
            assertTrue(guardado)
            assertEquals(precio, inventario.productos.first().single().precio)
        }
    }

    @Test
    fun `un fallo de guardado conserva el borrador y rechaza envios repetidos durante el reintento`() = runTest {
        var intentos = 0
        val permitir = CompletableDeferred<Unit>()
        val dao = object : ProductoDao by productos {
            override suspend fun actualizarFicha(datos: DatosEdicionProducto): Int {
                intentos++
                if (intentos == 1) throw IOException("Fallo simulado")
                permitir.await()
                return productos.actualizarFicha(datos)
            }
        }
        val editor = editor(repositorio = inventarioParaPruebas(dao, movimientos))
        runCurrent()
        editor.onNombreChanged("Borrador conservado")
        editor.guardar { error("Debe informar un fallo") }
        runCurrent()
        assertEquals("No fue posible guardar el producto.", editor.estado.value.error)
        assertEquals("Borrador conservado", editor.estado.value.nombre)
        assertFalse(editor.estado.value.guardando)
        assertEquals(original, inventario.productos.first().single())

        var guardados = 0
        editor.guardar { guardados++ }
        editor.guardar { error("Envío repetido") }
        runCurrent()
        assertTrue(editor.estado.value.guardando)
        assertEquals(2, intentos)
        assertEquals(0, guardados)
        permitir.complete(Unit)
        runCurrent()

        assertEquals(1, guardados)
        assertEquals("Borrador conservado", inventario.productos.first().single().nombre)
        assertNull(editor.estado.value.error)
    }

    @Test
    fun `al cancelar sin guardar una nueva edicion recupera los datos persistidos`() = runTest {
        val primerEditor = editor()
        runCurrent()
        primerEditor.onNombreChanged("Cambio descartado")
        primerEditor.viewModelScope.cancel()

        val segundoEditor = editor()
        runCurrent()
        assertEquals(original.nombre, segundoEditor.estado.value.nombre)
        assertEquals(original, inventario.productos.first().single())
    }

    @Test
    fun `perder el permiso despues de cargar una ficha bloquea el guardado antes de encolarlo`() = runTest {
        var usuario = administrador
        val editor = editor(permiso = { usuario.puedeEditarProducto() })
        runCurrent()
        editor.onNombreChanged("Edición sin permiso")
        usuario = administrador.copy(activo = false)

        editor.guardar { error("Una edición sin permiso informó éxito") }
        runCurrent()

        assertEquals("Solo un administrador activo puede editar productos.", editor.estado.value.errorCarga)
        assertFalse(editor.estado.value.puedeModificar)
        assertFalse(editor.estado.value.guardando)
        assertEquals(listOf(original), inventario.productos.first())
        assertTrue(inventario.movimientos.first().isEmpty())
    }

    @Test
    fun `un fallo de lectura de ficha bloquea la edicion y conserva el inventario`() = runTest {
        val dao = object : ProductoDao by productos {
            override suspend fun obtenerPorCodigo(codigo: String) = throw IOException("Lectura de prueba fallida")
        }
        val repositorio = inventarioParaPruebas(dao, movimientos)
        val editor = editor(repositorio = repositorio)
        runCurrent()

        assertEquals("No fue posible cargar el producto.", editor.estado.value.errorCarga)
        assertFalse(editor.estado.value.cargando)
        assertFalse(editor.estado.value.puedeModificar)
        editor.guardar { error("Se guardó una ficha que no fue leída") }
        runCurrent()

        assertEquals(listOf(original), repositorio.productos.first())
        assertTrue(repositorio.movimientos.first().isEmpty())
    }

    @Test
    fun `cerrar el editor cancela la lectura pendiente sin cargar datos ni informar un error`() = runTest {
        val lectura = CompletableDeferred<Unit>()
        val lecturaTerminada = CompletableDeferred<Unit>()
        val dao = object : ProductoDao by productos {
            override suspend fun obtenerPorCodigo(codigo: String): Producto? {
                try {
                    lectura.await()
                    return productos.obtenerPorCodigo(codigo)
                } finally {
                    lecturaTerminada.complete(Unit)
                }
            }
        }
        val repositorio = inventarioParaPruebas(dao, movimientos)
        val editor = editor(repositorio = repositorio)
        runCurrent()
        val carga = editor.viewModelScope.coroutineContext[Job]!!.children.single()
        assertTrue(editor.estado.value.cargando)
        assertFalse(lecturaTerminada.isCompleted)

        editor.viewModelScope.cancel()
        carga.join()
        lectura.complete(Unit)
        runCurrent()

        assertTrue(carga.isCancelled)
        assertTrue(lecturaTerminada.isCompleted)
        assertTrue(editor.estado.value.nombre.isEmpty())
        assertNull(editor.estado.value.errorCarga)
        assertEquals(listOf(original), repositorio.productos.first())
        assertTrue(repositorio.movimientos.first().isEmpty())
    }

    private fun editor(
        codigo: String = original.codigo,
        repositorio: InventarioRepository = inventario,
        permiso: () -> Boolean = { administrador.puedeEditarProducto() }
    ) = FormularioProductoViewModel(repositorio, ModoFormularioProducto.Edicion(codigo), puedeEditar = permiso)
        .also { viewModels.add(it) }
}
