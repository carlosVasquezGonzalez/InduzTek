# Induztek

App Android (Kotlin + Jetpack Compose) para registrar **visitas técnicas con pruebas a equipos**.
Funciona con una base local (**Room**) y se conecta a un **backend Spring Boot + MySQL** mediante **Retrofit**.

**Arquitectura:** MVVM · **Persistencia local:** Room (SQLite) · **Red:** Retrofit + Gson + OkHttp · **Otros:** corrutinas, CameraX, Navigation con menú lateral y 3 animaciones.

## Cómo ejecutar

### 1. Backend (Spring Boot + MySQL)
1. Levantar MySQL y la base de datos del proyecto.
2. Ejecutar el proyecto Spring Boot (puerto **8080**).

### 2. App Android
1. Android Studio → *Open* → carpeta del proyecto y esperar el *Gradle Sync*.
2. Iniciar un emulador (con cámara) con el backend corriendo en el puerto 8080.
   - Conectar el emulador con el backend: `adb reverse tcp:8080 tcp:8080` (la app usa `http://localhost:8080/`).
   - Si el backend no responde, al guardar un usuario aparece *"Sin conexión con el servidor"*.
3. Ejecutar la app.

### Nota sobre `10.0.2.2`
Se pidió que la app usara `http://10.0.2.2:8080/`. Lo intentamos muchas veces, pero en nuestro emulador la conexión terminaba en *timeout* (`SocketTimeoutException`) aunque el backend respondía bien en `localhost:8080`; ni siquiera Chrome dentro del emulador cargaba `http://10.0.2.2:8080`. No logramos resolverlo, por eso la app usa `http://localhost:8080/` junto con `adb reverse tcp:8080 tcp:8080`. Con esa configuración sí comprobamos que la app se conecta al backend (guarda y sincroniza datos).

### Usuarios de prueba (se crean al instalar vía `RoomDatabase.Callback`)
| Usuario | Clave | Acceso |
|---|---|---|
| `gerente` | `1234` | Todo el menú (administración + visitas) |
| `tecnico` | `1234` | Ingresar servicios, ver su historial y usar la cámara |

## Retrofit (conexión con el backend)
- **Manifest:** permiso `INTERNET` y `usesCleartextTraffic` (HTTP sin SSL en desarrollo).
- **Dependencias** (`app/build.gradle.kts`): `retrofit`, `converter-gson` y `logging-interceptor`.
- **Modelos (DTO):** `repository/remote/Dtos.kt` — las plantillas JSON que viajan entre la app y el servidor.
- **ApiService:** `repository/remote/ApiService.kt` — interfaz con los endpoints (`@GET`, `@POST`, `@PUT`, `@DELETE`).
- **RetrofitClient:** `repository/remote/RetrofitClient.kt` — `object` con `BASE_URL` y la instancia `api` (`by lazy`).
- **Repositorios:** `UserRepository`, `ClienteRepository`, `DireccionRepository`, `TipoEquipoRepository`, `TipoPruebaRepository`, `TipoUsuarioRepository`, `VisitaRepository`, `AuthRepository`.

### Cómo se guarda un dato
1. **Room es la fuente de verdad:** el dato se guarda primero en la base local.
2. Luego se envía al servidor en segundo plano (`viewModelScope.launch` + `Dispatchers.IO`).
3. `RemoteIds` (SharedPreferences) relaciona el id local con el id del servidor.
4. Los **usuarios** se guardan primero en el servidor (login y validación de usuario único).
5. La sincronización sigue este orden: usuarios → clientes → tipos → direcciones → visitas.

### Endpoints usados
| Recurso | Ruta base |
|---|---|
| Login | `POST api/users/login` |
| Usuarios | `api/users` |
| Clientes | `api/clientes` |
| Tipos de equipo | `api/tipos-equipo` |
| Tipos de prueba | `api/tipos-prueba` |
| Direcciones | `api/direcciones` |
| Visitas | `api/visitas` |
| Equipos de prueba | `api/equipos-prueba` |

(Cada recurso tiene `GET`, `POST`, `PUT /{id}` y `DELETE /{id}`.)

## Estructura
```
app/src/main/java/com/example/induztek/
├── MainActivity.kt
├── repository/                    (Model)
│   ├── data/    AppDatabase.kt, UserDao, TipoUsuarioDao, ClienteDao, DireccionDao,
│   │            TipoEquipoDao, TipoPruebaDao, VisitaDao                       (Room)
│   ├── models/  User, TipoUsuario, Cliente, Direccion, TipoEquipo, TipoPrueba,
│   │            Visita (+ EquipoPrueba)                                       (Entidades)
│   ├── remote/  ApiService, RetrofitClient, Dtos                              (Retrofit)
│   └── *Repository.kt, RemoteIds.kt                                           (Room + API)
├── viewmodels/  LoginViewModel, UserViewModel, TipoUsuarioViewModel, ClienteViewModel,
│                TipoEquipoViewModel, TipoPruebaViewModel, DireccionViewModel,
│                VisitaViewModel, GithubViewModel, Validaciones
├── navegations/ AppNavigation.kt (Routes, menú lateral por rol, NavHost)
└── view/
    ├── theme/   Theme.kt, Color.kt, Type.kt
    ├── utils/   CameraCapture, PhotoBox, SelectorDesplegable, Animations
    └── ui/      LoginScreen, HomeScreen, NuevaVisitaScreen, HistorialScreen,
                 ClienteScreen, TipoEquipoScreen, TipoPruebaScreen, DireccionScreen,
                 UserListScreen, UserFormScreen, TipoUsuarioScreen, CameraScreen
```

## Pruebas unitarias
Ubicación: `app/src/test/java/com/example/induztek/`

| Archivo | Qué prueba |
|---|---|
| `ValidacionesTest` | `Validaciones.esSoloLetras`: acepta nombres válidos (tildes, ñ) y rechaza vacío, números, espacios dobles o al inicio y guiones |
| `ClienteTest` | El modelo `Cliente`: parte con `id = 0` y `MAX_LARGO` es 50 |
| `ClienteRepositoryTest` | `ClienteRepository` con Room y API simulados (MockK): crear, editar (PUT y 404), eliminar, 409, sincronizar y fallos sin internet |
| `TipoUsuarioRepositoryTest` | `TipoUsuarioRepository`: crear, 409, eliminar y fallo sin internet |

Para ejecutarlas: clic derecho en la carpeta `test` → *Run Tests*.
Librerías: JUnit4, MockK y kotlinx-coroutines-test.

## Planificación (Trello)
Tablero del proyecto, con las tareas repartidas entre Andrés Salgado (app) y Carlos Vázquez (backend):
https://trello.com/b/iYn9yIsA/induztek-dsy1105

Repositorios: app en este repositorio y backend en https://github.com/carlosVasquezGonzalez/induztek-api

## Generar el APK firmado
1. *Build → Generate Signed App Bundle / APK…* → **APK**.
2. *Create new…* para crear el keystore (`.jks`), con alias y contraseña.
3. Elegir la variante **release** y finalizar.
4. El APK firmado queda en `app/release/` (en la entrega se llama `Induztek_app.apk`).

## Requisitos cubiertos
| Requisito | Dónde |
|---|---|
| Consumo de API REST | `ApiService`, `RetrofitClient`, `Dtos` y repositorios |
| CRUD de catálogos (nombre único) | `ClienteScreen`, `TipoEquipoScreen`, `TipoPruebaScreen` + ViewModels, DAOs y repositorios |
| CRUD de direcciones (FK a cliente) | `DireccionScreen`, `DireccionViewModel`, `DireccionDao` |
| CRUD de usuarios + usuario único + foto de perfil | `UserListScreen`, `UserFormScreen`, `UserViewModel`, `UserRepository` |
| Tipos de usuario (FK en User) | `TipoUsuarioScreen`, `TipoUsuarioViewModel` |
| Visitas: crear (visita + equipos), listar con JOIN, eliminar | `VisitaDao`, `VisitaViewModel`, `NuevaVisitaScreen`, `HistorialScreen` |
| Login | `AuthRepository`, `LoginViewModel`, `LoginScreen` |
| Corrutinas | DAOs `suspend` + `Flow`; `viewModelScope.launch(Dispatchers.IO)`, `withContext`, `LaunchedEffect` |
| CameraX | `CameraCapture.kt`: foto de cada equipo, foto de perfil y pantalla Cámara |
| Menú y navegación | `ModalNavigationDrawer` + `TopAppBar` + `NavHost` con argumentos |
| Animaciones | `AnimacionEntradaFormulario`, `pulsoYRotacion()` en el logo y transiciones del `NavHost` |
| Pruebas unitarias | `ValidacionesTest`, `ClienteTest`, `ClienteRepositoryTest`, `TipoUsuarioRepositoryTest` |
| Permisos | `AndroidManifest.xml`: `INTERNET` y `CAMERA` (con permiso en tiempo de ejecución) |

## Notas
- Las fotos se guardan en almacenamiento interno privado: `files/fotos/{equipos|usuarios|camara}/img_<timestamp>.jpg`
  y se excluyen del respaldo (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- BD Room versión 7 con `fallbackToDestructiveMigration()`.
- Los catálogos parten vacíos: el gerente los registra antes de que el técnico ingrese servicios.
- Contraseñas en texto plano: solo con fines académicos.
