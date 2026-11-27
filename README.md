# Kaiju — Sistema de Gestión de Inventario

Aplicación móvil Android diseñada para facilitar la gestión de inventarios, el control de stock y la administración de usuarios en pequeños negocios y almacenes.

---

## 1. Integrantes del equipo

| Nombre | Correo institucional |
|---|---|
| Angela Anhuaman Solon | an.anhuaman@duocuc.cl |
| Almendra González Aedo | alm.gonzaleza@duocuc.cl |

**Institución:** Duoc UC.

---

## 2. Descripción del proyecto

Kaiju es una aplicación móvil desarrollada con Kotlin y Jetpack Compose que permite administrar productos, controlar existencias, registrar movimientos de inventario y gestionar usuarios mediante la conexión con un backend REST.

La aplicación incorpora almacenamiento local, autenticación mediante JWT, escaneo de códigos de barras y consumo de una API externa.

### Funcionalidades principales

- Inicio de sesión mediante un backend REST.
- Autenticación utilizando tokens JWT.
- Administración de usuarios según perfiles.
- Creación, listado, edición y desactivación de usuarios.
- Buscador de usuarios por nombre, correo e identificador.
- Filtros de usuarios por perfil y estado.
- Contadores de usuarios activos e inactivos.
- Registro y consulta de productos.
- Búsqueda de productos y filtros por categorías.
- Control de entradas y salidas de inventario.
- Alertas de stock bajo.
- Escaneo de códigos de barras mediante la cámara.
- Persistencia local de productos y movimientos.
- Consulta de Pokémon mediante PokéAPI.
- Easter Egg interactivo.

### Perfiles de usuario

| Perfil | Descripción |
|---|---|
| Administrador | Acceso al módulo de gestión de usuarios y funcionalidades de inventario. |
| Vendedor | Perfil orientado a las operaciones de venta. |
| Encargado de inventario | Perfil orientado al control de productos y existencias. |

La gestión de usuarios está reservada al perfil administrador.

### Tecnologías utilizadas

| Tecnología | Propósito |
|---|---|
| Kotlin | Lenguaje de programación |
| Jetpack Compose | Interfaz de usuario |
| Material Design 3 | Componentes visuales |
| MVVM | Arquitectura de la aplicación |
| Room Database | Persistencia local |
| Retrofit | Consumo de servicios REST |
| OkHttp | Comunicación HTTP |
| Gson | Procesamiento de datos JSON |
| JWT | Autenticación |
| CameraX | Acceso a la cámara |
| ML Kit | Escaneo de códigos de barras |
| Coil | Carga de imágenes remotas |
| JUnit | Pruebas unitarias |
| Coroutines | Operaciones asíncronas |
| Compose UI Testing | Pruebas de interfaz |

---

## 3. Instalación y ejecución

### Requisitos previos

- Android Studio compatible con Android SDK 36.
- JDK 17.
- Android SDK 36.
- Dispositivo físico o emulador con Android API 24 o superior.
- Conexión a Internet.
- Backend disponible y en ejecución.

### Clonar el repositorio

```bash
git clone https://github.com/Angela856/Hello-Kaiju-App.git
cd Hello-Kaiju-App
```

### Ejecutar la aplicación

1. Abrir el proyecto en Android Studio.
2. Esperar la sincronización de Gradle.
3. Instalar las dependencias requeridas.
4. Configurar un emulador o conectar un dispositivo Android.
5. Verificar la disponibilidad del backend.
6. Seleccionar la variante debug.
7. Presionar Run para ejecutar la aplicación.
8. Iniciar sesión con un usuario autorizado.

### Estructura del proyecto

```text
Hello-Kaiju-App/
├── app/
│   ├── release/
│   │   └── app-release.apk
│   └── src/
│       ├── main/
│       │   ├── java/com/movix/app/
│       │   │   ├── database/
│       │   │   ├── model/
│       │   │   ├── navigation/
│       │   │   ├── remote/
│       │   │   ├── repository/
│       │   │   ├── ui/
│       │   │   │   ├── components/
│       │   │   │   ├── screen/
│       │   │   │   ├── theme/
│       │   │   │   └── utils/
│       │   │   └── viewmodel/
│       │   └── res/
│       ├── test/
│       └── androidTest/
├── llaves/
│   └── practica-curso.jks
├── gradle/
├── .gitignore
└── README.md
```

### Arquitectura MVVM

La aplicación utiliza el patrón Model-View-ViewModel para separar las responsabilidades de cada capa.

| Capa | Responsabilidad |
|---|---|
| Model | Representación de los datos de la aplicación. |
| View | Presentación de la interfaz gráfica mediante Jetpack Compose. |
| ViewModel | Administración de estados, validaciones y operaciones de la aplicación. |
| Repository | Acceso a datos locales y remotos. |
| Remote | Configuración y comunicación con servicios REST. |
| Database | Persistencia local mediante Room. |

Las pantallas se encargan de representar la información y comunicar las acciones del usuario al ViewModel, manteniendo las validaciones y operaciones fuera de la interfaz gráfica.

---

## 4. Integración con el backend y API externa

### Backend REST

Kaiju utiliza Retrofit para comunicarse con un backend REST encargado de la autenticación y administración de usuarios.

El backend está desarrollado utilizando:

- Java.
- Spring Boot.
- Spring Security.
- MySQL.
- JWT.
- BCrypt.
- Flyway.
- Maven.

La conexión con el backend se configura en:

```text
app/src/main/java/com/movix/app/remote/RetrofitClient.kt
```

El backend se administra en un repositorio independiente.

**Repositorio:**

[Caso DSY1104 Fullstack Veterinaria San Marco Backend](https://github.com/DavidMiranda816/Caso-DSY1104-Fullstack-Veterinaria-San-Marco-Backend)

La aplicación requiere que el backend esté disponible para realizar las operaciones de autenticación y gestión de usuarios.

Los productos y movimientos de inventario utilizan almacenamiento local mediante Room.

### Endpoints integrados

| Método HTTP | Endpoint | Operación |
|---|---|---|
| POST | `/api/auth/login` | Inicio de sesión |
| POST | `/api/auth/admin/registro` | Registrar administrador |
| GET | `/api/usuarios` | Listar usuarios |
| PUT | `/api/usuarios/{id}` | Actualizar usuario |
| PATCH | `/api/usuarios/{id}/desactivar` | Desactivar usuario |

### CRUD de usuarios

| Operación | Método HTTP | Descripción |
|---|---|---|
| Create | POST | Registrar un nuevo administrador. |
| Read | GET | Consultar usuarios activos e inactivos pertenecientes a Kaiju. |
| Update | PUT | Modificar el nombre y correo de un usuario. |
| Delete | PATCH | Desactivar la cuenta mediante eliminación lógica. |

La eliminación lógica permite conservar los registros en la base de datos, impidiendo que los usuarios desactivados puedan iniciar sesión.

El módulo de gestión de usuarios incorpora:

- Registro de administradores.
- Edición de nombre y correo electrónico.
- Confirmación antes de desactivar una cuenta.
- Búsqueda de usuarios.
- Filtros por perfil.
- Filtros por estado.
- Contadores de usuarios.
- Actualización del listado.
- Validación de formularios.
- Manejo de errores de conexión.
- Indicadores de carga.

### Compatibilidad de perfiles

El backend es compartido con otro sistema y utiliza las siguientes equivalencias:

| Rol del backend | Perfil en Kaiju |
|---|---|
| ADMIN | ADMINISTRADOR |
| VENDEDOR | VENDEDOR |
| ENCARGADO | ENCARGADO_INVENTARIO |

El rol CLIENTE pertenece al sistema veterinario y no tiene acceso a Kaiju.

Actualmente, el backend permite registrar administradores mediante un endpoint protegido. Los perfiles vendedor y encargado de inventario pueden autenticarse con cuentas previamente habilitadas, pero su creación desde la aplicación no está disponible debido a las limitaciones actuales de la API.

### Autenticación mediante JWT

El proceso de autenticación funciona de la siguiente manera:

1. El usuario ingresa su correo y contraseña.
2. El ViewModel valida los datos ingresados.
3. El repositorio realiza la solicitud de autenticación.
4. El backend verifica las credenciales.
5. El backend devuelve un token JWT y los datos del usuario.
6. La aplicación verifica que el perfil tenga acceso a Kaiju.
7. Retrofit incorpora el token en las solicitudes autenticadas.
8. La aplicación habilita las funcionalidades correspondientes al perfil.

Al cerrar sesión, se elimina el token de autenticación y se limpia la sesión activa.

### API externa — PokéAPI

Kaiju integra PokéAPI, un servicio REST público que proporciona información sobre Pokémon.

- Sitio oficial: https://pokeapi.co/
- URL base: https://pokeapi.co/api/v2/
- Método HTTP: GET
- Endpoint: `/pokemon/{nombre_o_id}`

La pantalla Pokédex permite buscar Pokémon mediante su nombre o número y visualizar:

- Nombre.
- Número de identificación.
- Imagen.
- Tipos.
- Altura.
- Peso.

La integración incorpora estados de carga, manejo de errores y opciones para reintentar una consulta.

### Easter Egg

La pantalla Pokédex incluye una interacción oculta que se activa al presionar tres veces su título.

Esta funcionalidad complementa la experiencia del usuario mediante un elemento interactivo adicional.

---

## 5. Pruebas y calidad del software

El proyecto incorpora pruebas unitarias e instrumentadas para verificar el comportamiento de la aplicación.

### Pruebas unitarias

Las pruebas unitarias permiten comprobar las validaciones, los estados y el comportamiento de los ViewModels y repositorios.

| Archivo | Cantidad de pruebas |
|---|---:|
| ExampleUnitTest.kt | 1 |
| LoginViewModelTest.kt | 3 |
| UsuarioRepositoryTest.kt | 3 |
| GestionUsuariosViewModelTest.kt | 2 |
| **Total** | **9** |

Las pruebas incluyen escenarios relacionados con:

- Validación de campos obligatorios.
- Validación del formato del correo electrónico.
- Inicio y cierre de sesión.
- Almacenamiento del token JWT.
- Manejo de credenciales incorrectas.
- Procesamiento del listado de usuarios y perfiles.
- Validaciones del formulario de gestión de usuarios.
- Manejo de operaciones de registro.

### Pruebas instrumentadas

Las pruebas instrumentadas permiten verificar funcionalidades de la interfaz gráfica utilizando un emulador o dispositivo Android.

| Archivo | Cantidad de pruebas |
|---|---:|
| ExampleInstrumentedTest.kt | 1 |
| LoginInstrumentedTest.kt | 5 |
| **Total** | **6** |

Las pruebas instrumentadas verifican:

- Contexto de la aplicación.
- Visualización de los elementos del login.
- Validación de campos vacíos.
- Validación de correo electrónico inválido.
- Visualización y ocultamiento de contraseña.
- Validación del inicio de sesión con un nombre de usuario en lugar de un correo.

### Resumen de pruebas

| Tipo de prueba | Implementadas | Mínimo requerido |
|---|---:|---:|
| Unitarias | 9 | 5 |
| Instrumentadas | 6 | 2 |
| **Total** | **15** | **7** |

El proyecto cumple con la cantidad mínima de pruebas implementadas solicitadas para la evaluación.

Los resultados finales deben verificarse mediante la ejecución de las pruebas sobre la versión actual del proyecto.

### Ejecutar pruebas unitarias

En Windows, utilizando PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest
```

En Linux o macOS:

```bash
./gradlew testDebugUnitTest
```

### Ejecutar pruebas instrumentadas

Con un emulador o dispositivo Android conectado:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

### Reportes de pruebas

Los reportes generados pueden consultarse en:

```text
app/build/reports/tests/testDebugUnitTest/
app/build/reports/androidTests/connected/
```

### Compilación del proyecto

```powershell
.\gradlew.bat assembleDebug
```

Para compilar la variante release con la configuración de firma disponible:

```powershell
.\gradlew.bat assembleRelease
```

---

## 6. Distribución y documentación

### APK de entrega

El APK correspondiente a la variante release se encuentra disponible dentro del repositorio.

**Archivo:**

[Descargar APK de Kaiju](https://github.com/Angela856/Hello-Kaiju-App/raw/main/app/release/app-release.apk)

**Ubicación:**

```text
app/release/app-release.apk
```

### Instalación del APK

1. Descargar el archivo app-release.apk.
2. Transferirlo a un dispositivo Android compatible.
3. Autorizar la instalación desde la fuente correspondiente.
4. Instalar la aplicación.
5. Abrir Kaiju.
6. Iniciar sesión con un usuario autorizado.

### KeyStore académico

El proyecto incluye un archivo KeyStore destinado exclusivamente a la evaluación académica.

**Archivo:**

[practica-curso.jks](https://github.com/Angela856/Hello-Kaiju-App/blob/main/llaves/practica-curso.jks)

**Ubicación:**

```text
llaves/practica-curso.jks
```

### Configuración de firma

La configuración de firma de la variante release utiliza un archivo local denominado:

```text
app/keystore.properties
```

Este archivo debe contener las propiedades:

```properties
storeFile=llaves/practica-curso.jks
storePassword=<contrasenia-del-keystore>
keyAlias=<alias-de-la-clave>
keyPassword=<contrasenia-de-la-clave>
```

Las credenciales deben configurarse localmente con los valores correspondientes.

El archivo keystore.properties está excluido del repositorio mediante .gitignore para evitar la publicación de contraseñas.

El KeyStore publicado corresponde únicamente al contexto académico y no debe utilizarse para aplicaciones de producción.

### Generar APK firmado

1. Abrir Android Studio.
2. Seleccionar Build.
3. Seleccionar Generate Signed Bundle / APK.
4. Elegir APK.
5. Seleccionar el archivo KeyStore académico.
6. Introducir el alias y las credenciales correspondientes.
7. Seleccionar la variante release.
8. Generar el APK.
9. Verificar la firma e instalación del archivo generado.

### Diseño y planificación

El proyecto cuenta con material de diseño y planificación elaborado por el equipo.

- [Sketch, wireframes y mockups](https://drive.google.com/drive/folders/1xR_uXHBmCtapYyAKesBxrgiL0XQPg-tE?usp=drive_link)
- [Documentación del Easter Egg](https://docs.google.com/document/d/1TCpySGTrho_xuEusXpnL3jl4OUy-alwqnfyMTL82FHQ/edit?usp=drive_link)
- [Tablero de planificación en Trello](https://trello.com/b/wayHibfA/movixapp)

### Repositorios del proyecto

| Componente | Repositorio |
|---|---|
| Aplicación Android | [Hello-Kaiju-App](https://github.com/Angela856/Hello-Kaiju-App) |
| Backend REST | [Veterinaria San Marco Backend](https://github.com/DavidMiranda816/Caso-DSY1104-Fullstack-Veterinaria-San-Marco-Backend) |

---

**Kaiju — Gestión inteligente de inventarios.**

Proyecto académico desarrollado por estudiantes de Duoc UC.
