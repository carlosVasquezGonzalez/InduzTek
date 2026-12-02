package com.example.induztek.repository

import com.example.induztek.repository.data.UserDao
import com.example.induztek.repository.models.User
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.LoginRequestDto
import java.io.IOException

sealed interface LoginResult {
    data class Ok(val user: User, val desdeServidor: Boolean) : LoginResult
    object Invalido : LoginResult
}

class AuthRepository(
    private val api: ApiService,
    private val userDao: UserDao
) {

    suspend fun login(usuario: String, password: String): LoginResult {
        try {
            val respuesta = api.login(LoginRequestDto(usuario, password))
            val dto = respuesta.body()

            if (respuesta.isSuccessful && dto != null) {
                // El servidor no devuelve la contraseña: se guarda la que escribió el usuario
                val user = User(
                    id = dto.id,
                    nombre = dto.nombre,
                    usuario = dto.usuario,
                    password = password,
                    tipoUsuarioId = dto.tipoUsuarioId
                )
                guardarLocal(user)
                return LoginResult.Ok(user, desdeServidor = true)
            }
            // El servidor respondió y dijo que no: no se prueba con Room
            if (respuesta.code() == 401) return LoginResult.Invalido
        } catch (e: IOException) {
            // Sin conexión o servidor apagado: se sigue con la base local
        }

        val local = userDao.login(usuario, password)
        return if (local != null) LoginResult.Ok(local, desdeServidor = false)
        else LoginResult.Invalido
    }

    // Deja el usuario en Room (las visitas lo necesitan como clave foránea)
    private suspend fun guardarLocal(user: User) {
        try {
            if (userDao.getUserById(user.id) == null) userDao.insertUser(user)
            else userDao.updateUser(user)
        } catch (e: Exception) {
            // No impide entrar a la app
        }
    }
}
