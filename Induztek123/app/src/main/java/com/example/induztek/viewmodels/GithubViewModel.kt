package com.example.induztek.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek.repository.remote.GithubClient
import com.example.induztek.repository.remote.GithubUserDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class GithubUiState(
    val usuario: String = "octocat",
    val cargando: Boolean = false,
    val resultado: GithubUserDto? = null,
    val error: String? = null
)

class GithubViewModel : ViewModel() {

    private val _estado = MutableStateFlow(GithubUiState())
    val estado: StateFlow<GithubUiState> = _estado.asStateFlow()

    init { buscar() }

    fun onUsuarioChange(valor: String) = _estado.update { it.copy(usuario = valor, error = null) }

    fun buscar() {
        val nombre = _estado.value.usuario.trim()
        if (nombre.isEmpty()) {
            _estado.update { it.copy(error = "Escribe un usuario de GitHub") }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(cargando = true, error = null) }
            try {
                val respuesta = GithubClient.instance.obtenerUsuario(nombre)
                _estado.update {
                    when {
                        respuesta.isSuccessful ->
                            it.copy(cargando = false, resultado = respuesta.body())
                        respuesta.code() == 404 ->
                            it.copy(cargando = false, resultado = null, error = "Usuario no encontrado")
                        respuesta.code() == 403 || respuesta.code() == 429 ->
                            it.copy(cargando = false, error = "GitHub limitó las consultas, intenta más tarde")
                        else ->
                            it.copy(cargando = false, error = "Error ${respuesta.code()}")
                    }
                }
            } catch (e: IOException) {
                _estado.update { it.copy(cargando = false, error = "Sin conexión a internet") }
            }
        }
    }
}
