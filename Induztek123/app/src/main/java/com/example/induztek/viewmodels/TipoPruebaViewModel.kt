package com.example.induztek.viewmodels

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek.repository.TipoPruebaRepository
import com.example.induztek.repository.data.AppDatabase
import com.example.induztek.repository.models.TipoPrueba
import com.example.induztek.repository.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TipoPruebaViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = TipoPruebaRepository(
        context = application,
        dao = AppDatabase.getDatabase(application).tipoPruebaDao(),
        api = RetrofitClient.api
    )

    // READ (siempre desde Room)
    val tipos: StateFlow<List<TipoPrueba>> = repo.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Mensajes de error para la vista
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    init {
        // Al abrir la app: sube lo pendiente y baja lo nuevo del servidor
        viewModelScope.launch(Dispatchers.IO) { repo.sincronizar() }
    }

    /** CREATE (id = 0) o UPDATE (id > 0). */
    fun save(id: Int, nombre: String, onSuccess: () -> Unit = {}) {
        val valor = nombre.trim()
        if (valor.isEmpty() || valor.length > TipoPrueba.MAX_LARGO) {
            _message.value = "El nombre debe tener entre 1 y ${TipoPrueba.MAX_LARGO} caracteres"
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (id == 0) repo.crear(valor) else repo.actualizar(TipoPrueba(id = id, nombre = valor))
                }
                _message.value = null
                onSuccess()
            } catch (e: SQLiteConstraintException) {
                _message.value = "Ya existe un tipo de prueba llamado \"$valor\""
            }
        }
    }

    /** DELETE. Falla si el registro está en uso (FK RESTRICT). */
    fun delete(item: TipoPrueba) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repo.eliminar(item) }
            } catch (e: SQLiteConstraintException) {
                _message.value = "No se puede eliminar \"${item.nombre}\": está en uso en alguna visita"
            }
        }
    }
}