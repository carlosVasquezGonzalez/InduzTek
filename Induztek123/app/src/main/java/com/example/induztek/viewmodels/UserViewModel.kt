package com.example.induztek.viewmodels

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek.repository.UserRepository
import com.example.induztek.repository.data.AppDatabase
import com.example.induztek.repository.models.User
import com.example.induztek.repository.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UserViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = UserRepository(
        dao = AppDatabase.getDatabase(application).userDao(),
        api = RetrofitClient.api
    )

    // READ (siempre desde Room)
    val users: StateFlow<List<User>> = repo.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Mensajes de error para la vista (ej: usuario duplicado, sin conexión)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    init {
        // Al abrir la app: baja los usuarios nuevos del servidor
        viewModelScope.launch(Dispatchers.IO) { repo.sincronizar() }
    }

    suspend fun getUser(id: Int): User? = withContext(Dispatchers.IO) {
        repo.getById(id)
    }

    // CREATE / UPDATE. onSuccess se ejecuta en el hilo principal.
    fun saveUser(
        id: Int,
        nombre: String,
        usuario: String,
        password: String,
        imageUri: String?,
        tipoUsuarioId: Int,
        onSuccess: () -> Unit
    ) {
        // Validación: User.nombre solo admite letras (mayúsculas/minúsculas) y espacios entre palabras
        if (!Validaciones.esSoloLetras(nombre)) {
            _message.value = "El nombre solo puede contener letras y un espacio entre palabras (sin números ni símbolos)"
            return
        }
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) {
                    if (id == 0) repo.crear(nombre, usuario, password, tipoUsuarioId, imageUri)
                    else repo.actualizar(id, nombre, usuario, password, tipoUsuarioId, imageUri)
                }
                if (error == null) {
                    _message.value = null
                    onSuccess()
                } else {
                    _message.value = error
                }
            } catch (e: SQLiteConstraintException) {
                _message.value = "Ya existe un usuario con el nombre de usuario \"$usuario\""
            }
        }
    }

    // DELETE (falla si el usuario tiene visitas registradas: FK RESTRICT)
    fun deleteUser(user: User) {
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) { repo.eliminar(user) }
                if (error != null) _message.value = error
            } catch (e: SQLiteConstraintException) {
                _message.value = "No se puede eliminar a \"${user.nombre}\": tiene visitas registradas"
            }
        }
    }
}
