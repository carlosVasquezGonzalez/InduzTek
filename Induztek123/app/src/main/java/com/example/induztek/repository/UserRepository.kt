package com.example.induztek.repository

import com.example.induztek.repository.data.UserDao
import com.example.induztek.repository.models.User
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.UserRequestDto
import kotlinx.coroutines.flow.Flow
import java.io.IOException

/**
 * Usuarios: PRIMERO EL SERVIDOR. El id del usuario en Room es el mismo que en el servidor
 * (las visitas lo usan como técnico). Las funciones devuelven null si todo salió bien,
 * o el mensaje de error para mostrar en pantalla.
 */
class UserRepository(
    private val dao: UserDao,
    private val api: ApiService
) {
    // ---------------- Lectura (siempre desde Room) ----------------
    fun getAll(): Flow<List<User>> = dao.getAllUsers()

    suspend fun getById(id: Int): User? = dao.getUserById(id)

    // ---------------- Escritura: primero el servidor, después Room ----------------
    suspend fun crear(nombre: String, usuario: String, password: String, tipoUsuarioId: Int, imageUri: String? = null): String? {
        return try {
            val r = api.crearUser(UserRequestDto(nombre, usuario, password, tipoUsuarioId))
            val dto = r.body()
            if (r.isSuccessful && dto != null) {
                // El servidor devuelve el id definitivo: ese mismo id se usa en Room
                dao.insertUser(
                    User(
                        id = dto.id, nombre = dto.nombre, usuario = dto.usuario,
                        password = password, profileImageUri = imageUri, tipoUsuarioId = dto.tipoUsuarioId
                    )
                )
                null
            } else {
                mensajeDeError(r.code())
            }
        } catch (e: IOException) {
            SIN_CONEXION
        }
    }

    suspend fun actualizar(id: Int, nombre: String, usuario: String, password: String, tipoUsuarioId: Int, imageUri: String? = null): String? {
        return try {
            val r = api.actualizarUser(id, UserRequestDto(nombre, usuario, password, tipoUsuarioId))
            if (r.isSuccessful) {
                dao.updateUser(
                    User(id = id, nombre = nombre, usuario = usuario, password = password, profileImageUri = imageUri, tipoUsuarioId = tipoUsuarioId)
                )
                null
            } else {
                mensajeDeError(r.code())
            }
        } catch (e: IOException) {
            SIN_CONEXION
        }
    }

    suspend fun eliminar(user: User): String? {
        return try {
            val r = api.eliminarUser(user.id)
            if (r.isSuccessful || r.code() == 404) {
                dao.deleteUser(user) // si tiene visitas locales lanza SQLiteConstraintException
                null
            } else {
                mensajeDeError(r.code(), eliminando = true)
            }
        } catch (e: IOException) {
            SIN_CONEXION
        }
    }

    // ---------------- Bajar del servidor los usuarios que faltan en este teléfono ----------------
    suspend fun sincronizar() {
        try {
            val respuesta = api.getUsers()
            if (!respuesta.isSuccessful) return
            for (remoto in respuesta.body().orEmpty()) {
                try {
                    val local = dao.getUserById(remoto.id)
                    when {
                        // No existe aquí: se crea SIN contraseña (el servidor nunca la entrega).
                        // Podrá entrar con internet, y ahí se guarda la que escriba.
                        local == null -> dao.insertUser(
                            User(
                                id = remoto.id, nombre = remoto.nombre, usuario = remoto.usuario,
                                password = "", tipoUsuarioId = remoto.tipoUsuarioId
                            )
                        )
                        // Ya existe: se actualizan los datos y se conserva su contraseña
                        local.usuario.equals(remoto.usuario, ignoreCase = true) -> dao.updateUser(
                            local.copy(
                                nombre = remoto.nombre, usuario = remoto.usuario,
                                tipoUsuarioId = remoto.tipoUsuarioId
                            )
                        )
                    }
                } catch (e: Exception) {
                    // Choque con otro usuario local: se omite
                }
            }
        } catch (e: Exception) {
            // Sin conexión: se reintenta la próxima vez
        }
    }

    private fun mensajeDeError(codigo: Int, eliminando: Boolean = false): String = when (codigo) {
        409 -> if (eliminando) "No se puede eliminar: el usuario tiene visitas registradas"
        else "Ya existe un usuario con ese nombre de usuario"
        404 -> "El usuario o su tipo no existe en el servidor"
        400 -> "Datos inválidos (usuario de 3 a 30 caracteres y contraseña de al menos 4)"
        else -> "Error del servidor ($codigo)"
    }

    private companion object {
        const val SIN_CONEXION = "Sin conexión con el servidor: los usuarios se guardan primero allí"
    }
}
