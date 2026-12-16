# Hello Kaiju · EFT DSY1105

Hello Kaiju es una aplicación Android para gestionar productos, existencias y usuarios. El backend se encarga de la autenticación y de las cuentas. El inventario y sus movimientos se guardan en el dispositivo.

| Integrante | Correo institucional |
|---|---|
| Angela Anhuaman Solon | an.anhuaman@duocuc.cl |
| Almendra González Aedo | alm.gonzaleza@duocuc.cl |

Proyecto académico de Duoc UC.

## Funcionalidades

- Inicio de sesión con JWT, revalidación de la identidad y los permisos con `/api/v1/auth/me` y cierre de sesión.
- Administración de cuentas con alta, edición de nombre, correo y rol, desactivación y eliminación. El listado incluye búsqueda, filtros por perfil y estado, y contadores.
- Catálogo con búsqueda y filtros por categoría, fichas de productos, alta y edición. Las entradas, salidas y ajustes se validan antes de actualizar el stock y registrar el movimiento.
- Alertas de stock bajo. La notificación automática se emite tras guardar con éxito un movimiento que deja el stock en el mínimo o por debajo, cuando antes estaba por encima.
- Pokédex con búsqueda por nombre o número, ficha, estados de carga y error, reintento y un Easter Egg al pulsar tres veces el título.

### Matriz de permisos

La matriz se aplica a cuentas activas con un perfil autorizado.

| Operación | Administrador (`ADMIN`) | Vendedor (`VENDEDOR`) | Encargado de inventario (`ENCARGADO`) |
|---|---|---|---|
| Consultar catálogo y fichas | Sí | Sí | Sí |
| Consultar alertas de stock | Sí | — | Sí |
| Crear y editar productos | Sí | — | — |
| Registrar entradas y ajustes | Sí | — | Sí |
| Registrar salidas por venta | — | Sí | Sí |
| Registrar salidas por consumo | — | — | Sí |
| Gestionar usuarios | Sí | — | — |
| Consultar Pokédex | Sí | Sí | Sí |

`CLIENTE` y `RECEPCIONISTA` son roles del backend compartido sin acceso a Hello Kaiju. El módulo administrativo opera sobre perfiles Kaiju.

## Arquitectura MVVM

| Componente | Responsabilidad |
|---|---|
| Compose, Material 3 y navegación | Representar el estado, recibir acciones y controlar el acceso a pantallas. |
| ViewModels | Mantener el estado, validar formularios y coordinar operaciones asíncronas con corrutinas. |
| Modelos y repositorios | Aplicar reglas de negocio y coordinar el acceso local y remoto. |
| Room y DAO | Almacenar productos y movimientos en SQLite. |
| Retrofit, OkHttp y Gson | Consumir el backend y PokéAPI. |

### Migración Room de 2 a 3

`MIGRATION_2_3` crea el índice no único `index_movimientos_codigoProducto` sobre `movimientos(codigoProducto)` para las consultas del historial por producto. La migración conserva las filas existentes, sus identificadores y responsables. Los esquemas exportados se conservan en [app/schemas](app/schemas). Las tres pruebas instrumentadas de compatibilidad ya realizadas fueron exitosas. En el Samsung se verificó la migración automática y se conservaron los 10 productos y 3 movimientos originales de la comparación.

### Recursos nativos

- Cámara con CameraX y ML Kit para leer códigos QR y de barras, con solicitud de permiso y búsqueda manual disponible.
- Notificaciones de inventario con canal nativo y botón de prueba. En Android 13 y posteriores se solicita permiso y se informa si está desactivado.

## Backend y PokéAPI

El [backend Spring Boot](https://github.com/DavidMiranda816/Caso-DSY1104-Fullstack-Veterinaria-San-Marco-Backend) utiliza MySQL, JWT y Flyway. La URL de origen de Kaiju se configura por variante desde Gradle.

| Método | Ruta del backend | Uso |
|---|---|---|
| POST | `/api/v1/auth/login` | Autenticar. |
| GET | `/api/v1/auth/me` | Consultar la identidad y revalidar la sesión. |
| GET | `/api/v1/usuarios` | Listar cuentas. |
| GET | `/api/v1/usuarios/{id}` | Consultar una cuenta. |
| POST | `/api/v1/usuarios` | Crear una cuenta con uno de los tres roles Kaiju. |
| PUT | `/api/v1/usuarios/{id}` | Actualizar nombre, correo y rol opcional. |
| PATCH | `/api/v1/usuarios/{id}/desactivar` | Dejar la cuenta inactiva y conservar su ficha en el listado. |
| DELETE | `/api/v1/usuarios/{id}` | Archivar y anonimizar la cuenta. |

Desactivar y eliminar requieren confirmaciones separadas. La eliminación exige una sesión administrativa, bloquea la autoeliminación y actualiza el listado después de un `204`. El historial en el servidor y los movimientos locales se conservan.

La [PokéAPI](https://pokeapi.co/) se consulta directamente por HTTPS con `GET https://pokeapi.co/api/v2/pokemon/{nombre_o_id}`. La ficha muestra el identificador, el nombre, la imagen, los tipos, la altura y el peso.

## Pruebas y cobertura

La suite unitaria registró **148 pruebas aprobadas, 0 fallidas y 0 omitidas**.

| Métrica | Líneas cubiertas / totales | Cobertura |
|---|---:|---:|
| Alcance lógico completo auditado | 1.213 / 1.495 | **81,14 %** |
| Global JaCoCo | 1.489 / 3.546 | **41,99 %** |

El alcance lógico conserva las decisiones auditadas en navegación, pantallas y componentes. La cobertura se calcula por líneas ejecutables de las entradas `sourcefile` de JaCoCo, sumando cubiertas y totales antes de dividir.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:jacocoDebugUnitTestReport --offline
```

Los informes se generan en `app/build/reports/tests/testDebugUnitTest/` y `app/build/reports/jacoco/debugUnitTest/`.

## APK académico firmado

La variante `academic` es no depurable y usa el identificador `com.movix.app.academic`. Puede coexistir con `com.movix.app` y tiene su propia base Room. El APK se verificó con `apksigner` y se comprobó en un Samsung SM-A505G con Android 11. Se validaron apertura, inicio de sesión como administradora, catálogo y gestión de usuarios. La instalación en paralelo conservó el inventario original de la app debug.

### Compilar y verificar en Windows

Se requiere JBR 21.0.11 como `JAVA_HOME`, Android SDK 36, Build Tools y la caché local de Gradle para la compilación offline. El dispositivo debe usar Android API 24 o superior.

1. Si necesitas reconstruir el APK, obtén `practica-curso.jks` por el canal restringido de la entrega y ubícalo localmente en `llaves/practica-curso.jks`. El APK ya firmado se instala directamente.
2. Configura `app/keystore.properties`, ignorado por Git, con `storeFile=llaves/practica-curso.jks` y los valores locales de `storePassword`, `keyAlias` y `keyPassword`.
3. Compila e inspecciona la firma. Ejecuta `apksigner` desde las herramientas del SDK.

```powershell
.\gradlew.bat :app:assembleAcademic --offline
apksigner verify --verbose --print-certs .\app\build\outputs\apk\academic\app-academic.apk
```

El APK queda en `app/build/outputs/apk/academic/app-academic.apk`. La compilación de entrega usó `-x :app:lintVitalAcademic` porque faltaba una dependencia de Lint en la caché offline. Lint quedó pendiente en esa ejecución. El certificado verificado coincide con el del APK académico anterior.

### Instalar y conectar para la demostración

1. Abre en el PC el túnel SSH autorizado hacia el backend, con escucha local en `127.0.0.1:8080`. Verifica que el backend responda desde el PC.
2. Conecta el teléfono por USB, activa y autoriza la depuración USB, y consulta el serial con `adb devices`.
3. Desde la carpeta donde se recibió el APK, ejecuta los comandos y reemplaza `<SERIAL>` por el identificador del equipo.

```powershell
adb -s <SERIAL> reverse tcp:8080 tcp:8080
adb -s <SERIAL> reverse --list
adb -s <SERIAL> install .\app-academic.apk
```

4. Abre Hello Kaiju e inicia sesión manualmente con una cuenta autorizada.

La conexión al backend depende del túnel activo y del reenvío USB. Si se pierde el reenvío, vuelve a ejecutar `adb reverse`. `academic` permite HTTP únicamente hacia `127.0.0.1` y usa el puerto `8080`. La variante de producción `release` exige una URL HTTPS.

### Evidencias de firma

| APK firmado | Ubicación local del almacén |
|---|---|
| [Verificación del APK académico](docs/evidencias/apk-academic-firmado.png) | [Ubicación de practica-curso.jks](docs/evidencias/ubicacion-keystore-academico.png) |

## Diseño y planificación

- [Sketch, wireframes y mockups](https://drive.google.com/drive/folders/1xR_uXHBmCtapYyAKesBxrgiL0XQPg-tE?usp=drive_link)
- [Documentación del Easter Egg](https://docs.google.com/document/d/1TCpySGTrho_xuEusXpnL3jl4OUy-alwqnfyMTL82FHQ/edit?usp=drive_link)
- [Tablero de planificación en Trello](https://trello.com/b/wayHibfA/movixapp)

## Presentación 
- [Presentación EFT](https://drive.google.com/drive/folders/1HheCLgKxsONNQYbrDfwHs_BQdm_zB_ds?usp=sharing)
