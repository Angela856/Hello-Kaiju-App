# Kaiju — Sistema de Gestión de Inventario

Aplicación móvil Android diseñada para facilitar la gestión de inventarios, el control de stock y la administración de usuarios en pequeños negocios y almacenes.

---

## 1. Integrantes del equipo

| Nombre | Correo institucional |
|---|---|
| Angela Anhuaman Solon | an.anhuaman@duocuc.cl |
| Almendra González Aedo | alm.gonzaleza@duocuc.cl |

**Institución:** Duoc UC.

## 2. Descripción del proyecto

Kaiju es una aplicación móvil desarrollada con Kotlin y Jetpack Compose que permite administrar productos, controlar existencias, registrar movimientos de inventario y gestionar usuarios mediante la conexión con un backend REST.

La aplicación incorpora almacenamiento local, autenticación mediante JWT, escaneo de códigos de barras y consumo de una API externa.

### Funcionalidades

- Inicio de sesión y autenticación de usuarios.
- Administración de usuarios según roles.
- Creación, listado, edición y desactivación de usuarios.
- Registro y consulta de productos.
- Control de entradas y salidas de inventario.
- Alertas de stock bajo.
- Escaneo de códigos de barras mediante la cámara.
- Persistencia local de productos y movimientos.
- Consulta de Pokémon mediante PokéAPI.
- Easter Egg interactivo.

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
| Compose UI Testing | Pruebas de interfaz |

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
6. Presionar Run para ejecutar la aplicación.
7. Iniciar sesión con un usuario autorizado.

### Estructura del proyecto

```text
app/src/
├── main/
│   ├── java/com/movix/app/
│   │   ├── database/
│   │   ├── model/
│   │   ├── navigation/
│   │   ├── remote/
│   │   ├── repository/
│   │   ├── ui/
│   │   │   ├── components/
│   │   │   ├── screen/
│   │   │   ├── theme/
│   │   │   └── utils/
│   │   └── viewmodel/
│   └── res/
├── test/
└── androidTest/
```

La arquitectura MVVM permite separar la interfaz gráfica, la lógica de presentación y el acceso a los datos, facilitando el mantenimiento y las pruebas del sistema.

## 4. Integración con el backend y API externa

### Backend REST

La aplicación utiliza Retrofit para comunicarse con el backend encargado de la autenticación y administración de usuarios.

La configuración de conexión se encuentra en:

```text
app/src/main/java/com/movix/app/remote/RetrofitClient.kt
```

El backend se administra en un repositorio independiente.

**Repositorio del backend:** [https://github.com/DavidMiranda816/Caso-DSY1104-Fullstack-Veterinaria-San-Marco-Backend.git]

### Endpoints utilizados

| Método | Endpoint | Funcionalidad |
|---|---|---|
| POST | `/api/auth/login` | Iniciar sesión |
| POST | `/api/auth/registro` | Registrar cliente |
| POST | `/api/auth/admin/registro` | Registrar administrador |
| GET | `/api/usuarios` | Listar usuarios |
| PUT | `/api/usuarios/{id}` | Actualizar usuario |
| PATCH | `/api/usuarios/{id}/desactivar` | Desactivar usuario |

### CRUD de usuarios

| Operación | Descripción |
|---|---|
| Create | Registrar un nuevo usuario |
| Read | Consultar usuarios activos |
| Update | Modificar nombre y correo |
| Delete | Desactivar un usuario mediante eliminación lógica |

La eliminación lógica permite desactivar usuarios sin borrar físicamente sus registros.

### Autenticación

Después de un inicio de sesión exitoso, la aplicación recibe un token JWT que utiliza para autenticar las solicitudes correspondientes al backend.

La gestión de usuarios está disponible para el rol administrador desde la navegación de la aplicación.

### API externa — PokéAPI

Kaiju integra PokéAPI, un servicio REST público que proporciona información sobre Pokémon.

- **Sitio oficial:** https://pokeapi.co/
- **URL base:** https://pokeapi.co/api/v2/
- **Método:** GET
- **Endpoint:** `/pokemon/{nombre_o_id}`

La pantalla Pokédex permite buscar Pokémon mediante su nombre o número y visualizar:

- Nombre.
- Número de identificación.
- Imagen.
- Tipos.
- Altura.
- Peso.

También incorpora estados de carga, mensajes de error y la opción de reintentar una consulta.

### Easter Egg

La pantalla Pokédex incluye una interacción oculta que se activa al presionar tres veces su título.

## 5. Pruebas y calidad del software

El proyecto incorpora pruebas unitarias e instrumentadas para verificar el comportamiento de sus componentes.

### Pruebas unitarias

| N.º | Prueba | Objetivo |
|---|---|---|
| 1 | Campos de login vacíos | Validar campos obligatorios |
| 2 | Correo electrónico inválido | Verificar el formato del correo |
| 3 | Inicio y cierre de sesión | Comprobar la gestión de sesión |
| 4 | Autenticación exitosa | Verificar el almacenamiento del token JWT |
| 5 | Autenticación rechazada | Comprobar el manejo de errores HTTP 401 |
| 6 | Listado de usuarios | Verificar el filtrado de inactivos y mapeo de roles |

Archivos principales:

```text
LoginViewModelTest.kt
UsuarioRepositoryTest.kt
```

### Pruebas instrumentadas

| Prueba | Resultado |
|---|---|
| Verificación del contexto de la aplicación | Aprobada |
| Visualización de los elementos del login | Aprobada |
| Validación de campos vacíos | Aprobada |
| Validación de correo electrónico inválido | Aprobada |

### Resultados de las pruebas

- Pruebas unitarias: 7 de 7 aprobadas.
- Pruebas instrumentadas: 4 de 4 aprobadas.
- Total: 11 pruebas aprobadas.
- Pruebas fallidas: 0.
- Porcentaje de éxito: 100 %.
- Emulador: Medium Phone API 37.0.
- Resultado de compilación: BUILD SUCCESSFUL.


### Ejecutar pruebas unitarias

En Windows:

```bash
gradlew.bat testDebugUnitTest
```

En Linux o macOS:

```bash
./gradlew testDebugUnitTest
```

### Ejecutar pruebas instrumentadas

Con un emulador o dispositivo Android conectado:

```bash
gradlew.bat connectedDebugAndroidTest
```

Los resultados deben verificarse antes de la entrega final.

## 6. Distribución y documentación

### Generación del APK firmado

Para generar una versión firmada de la aplicación:

1. Abrir Android Studio.
2. Seleccionar Build.
3. Seleccionar Generate Signed Bundle / APK.
4. Elegir APK.
5. Crear o seleccionar un archivo KeyStore.
6. Configurar el alias y las credenciales de firma.
7. Seleccionar la variante release.
8. Generar el APK firmado.

**APK firmado:** Pendiente de generación y verificación.

**KeyStore:** Pendiente de preparación para la entrega académica.

Las contraseñas y claves de producción no deben publicarse en el repositorio.

### Diseño y planificación

El proyecto cuenta con material de diseño y planificación elaborado por el equipo.

- [Sketch, wireframes y mockups](https://drive.google.com/drive/folders/1xR_uXHBmCtapYyAKesBxrgiL0XQPg-tE?usp=drive_link)
- [Documentación del Easter Egg](https://docs.google.com/document/d/1TCpySGTrho_xuEusXpnL3jl4OUy-alwqnfyMTL82FHQ/edit?usp=drive_link)
- [Tablero de planificación en Trello](https://trello.com/b/wayHibfA/movixapp)

### Repositorios

- [Aplicación Android — Hello-Kaiju-App](https://github.com/Angela856/Hello-Kaiju-App)
- [Backend REST](https://github.com/DavidMiranda816/Caso-DSY1104-Fullstack-Veterinaria-San-Marco-Backend.git)

**Kaiju — Gestión inteligente de inventarios.**

Proyecto académico desarrollado por estudiantes de Duoc UC.
