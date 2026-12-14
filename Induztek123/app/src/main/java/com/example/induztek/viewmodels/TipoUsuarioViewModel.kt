package com.example.induztek.viewmodels

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek.repository.TipoUsuarioRepository
import com.example.induztek.repository.data.AppDatabase
import com.example.induztek.repository.models.TipoUsuario
import com.example.induztek.repository.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TipoUsuarioViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = TipoUsuarioRepository(
        context = application,
        dao = AppDatabase.getDatabase(application).tipoUsuarioDao(),
        api = RetrofitClient.api
    )

    val tipos: StateFlow<List<TipoUsuario>> = repo.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    init {
        // Al abrir la pantalla: sube lo pendiente y baja lo nuevo del servidor
        viewModelScope.launch(Dispatchers.IO) { repo.sincronizar() }
    }

    /** CREATE (id = 0) o UPDATE (id > 0). */
    fun save(id: Int, nombre: String, onSuccess: () -> Unit = {}) {
        val valor = nombre.trim()
        if (valor.isEmpty() || valor.length > TipoUsuario.MAX_LARGO) {
            _message.value = "El tipo debe tener entre 1 y ${TipoUsuario.MAX_LARGO} caracteres"
            return
        }
        if (!Validaciones.esSoloLetras(valor)) {
            _message.value = "El tipo solo puede contener letras y un espacio entre palabras (sin números ni símbolos)"
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (id == 0) repo.crear(valor) else repo.actualizar(TipoUsuario(id = id, tipoUsuario = valor))
                }
                _message.value = null
                onSuccess()
            } catch (e: SQLiteConstraintException) {
                _message.value = "El tipo \"$valor\" ya existe"
            }
        }
    }

    /** DELETE. Falla si algún usuario usa el tipo (FK RESTRICT). */
    fun delete(tipo: TipoUsuario) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repo.eliminar(tipo) }
            } catch (e: SQLiteConstraintException) {
                _message.value = "No se puede eliminar \"${tipo.tipoUsuario}\": hay usuarios con ese tipo"
            }
        }
    }
}
