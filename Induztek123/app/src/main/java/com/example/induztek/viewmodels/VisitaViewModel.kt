package com.example.induztek.viewmodels

import com.example.induztek.repository.ClienteRepository
import com.example.induztek.repository.DireccionRepository
import com.example.induztek.repository.TipoEquipoRepository
import com.example.induztek.repository.TipoPruebaRepository
import com.example.induztek.repository.TipoUsuarioRepository
import com.example.induztek.repository.UserRepository
import com.example.induztek.repository.VisitaRepository
import com.example.induztek.repository.remote.RetrofitClient
import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek.repository.data.AppDatabase
import com.example.induztek.repository.models.Direccion
import com.example.induztek.repository.models.EquipoDetalle
import com.example.induztek.repository.models.EquipoPrueba
import com.example.induztek.repository.models.Visita
import com.example.induztek.repository.models.VisitaResumen
import com.example.induztek.view.utils.VisitaPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Equipo agregado en el formulario. id = 0 si aún no está en la BD, id > 0 si ya existe. */
data class EquipoBorrador(
    val tipoEquipoId: Int,
    val tipoEquipoNombre: String,
    val codigoEquipo: String,
    val tipoPruebaId: Int,
    val tipoPruebaNombre: String,
    val resultado: String,
    val observaciones: String,
    val imageUri: String?,
    val id: Int = 0
)

data class NuevaVisitaErrores(
    val cliente: String? = null,
    val direccion: String? = null,
    val tipoEquipo: String? = null,
    val codigoEquipo: String? = null,
    val tipoPrueba: String? = null,
    val resultado: String? = null,
    val equipos: String? = null
)

data class NuevaVisitaUiState(
    val clienteId: Int = 0,
    val direccionId: Int = 0,
    val tipoEquipoId: Int = 0,
    val tipoEquipoNombre: String = "",
    val codigoEquipo: String = "",
    val tipoPruebaId: Int = 0,
    val tipoPruebaNombre: String = "",
    val resultado: String = "",
    val observaciones: String = "",
    val imageUri: String? = null,
    val equipos: List<EquipoBorrador> = emptyList(),
    val errores: NuevaVisitaErrores = NuevaVisitaErrores(),
    val guardada: Boolean = false,
    val editandoId: Int = 0,        // 0 = visita nueva, >0 = editando esa visita
    val indiceEditando: Int = -1    // posición del equipo cargado en el formulario (-1 = ninguno)
)

class VisitaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val db = AppDatabase.getDatabase(application)
    private val visitaDao = db.visitaDao()
    private val direccionDao = db.direccionDao()
    private val repo = VisitaRepository(application, visitaDao, RetrofitClient.api)

    init {
        // Orden: primero lo que las visitas necesitan (clientes, tipos, direcciones) y al final las visitas
        viewModelScope.launch(Dispatchers.IO) {
            TipoUsuarioRepository(application, db.tipoUsuarioDao(), RetrofitClient.api).sincronizar()
            UserRepository(db.userDao(), RetrofitClient.api).sincronizar()
            ClienteRepository(application, db.clienteDao(), RetrofitClient.api).sincronizar()
            TipoEquipoRepository(application, db.tipoEquipoDao(), RetrofitClient.api).sincronizar()
            TipoPruebaRepository(application, db.tipoPruebaDao(), RetrofitClient.api).sincronizar()
            DireccionRepository(application, db.direccionDao(), RetrofitClient.api).sincronizar()
            repo.sincronizar()
        }
    }

    // ---------------------------------------------------------------- Formulario "Nueva visita"
    private val _estado = MutableStateFlow(NuevaVisitaUiState())
    val estado: StateFlow<NuevaVisitaUiState> = _estado.asStateFlow()

    // Direcciones del cliente seleccionado (cambian al elegir otro cliente)
    @OptIn(ExperimentalCoroutinesApi::class)
    val direccionesDelCliente: StateFlow<List<Direccion>> = _estado
        .map { it.clienteId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == 0) flowOf(emptyList()) else direccionDao.getByCliente(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onClienteChange(id: Int) = _estado.update {
        it.copy(clienteId = id, direccionId = 0, errores = it.errores.copy(cliente = null, direccion = null))
    }

    fun onDireccionChange(id: Int) = _estado.update {
        it.copy(direccionId = id, errores = it.errores.copy(direccion = null))
    }

    fun onTipoEquipoChange(id: Int, nombre: String) = _estado.update {
        it.copy(tipoEquipoId = id, tipoEquipoNombre = nombre, errores = it.errores.copy(tipoEquipo = null))
    }

    fun onCodigoEquipoChange(valor: String) = _estado.update {
        it.copy(codigoEquipo = valor, errores = it.errores.copy(codigoEquipo = null))
    }

    fun onTipoPruebaChange(id: Int, nombre: String) = _estado.update {
        it.copy(tipoPruebaId = id, tipoPruebaNombre = nombre, errores = it.errores.copy(tipoPrueba = null))
    }

    fun onResultadoChange(valor: String) = _estado.update {
        it.copy(resultado = valor, errores = it.errores.copy(resultado = null))
    }

    fun onObservacionesChange(valor: String) = _estado.update { it.copy(observaciones = valor) }

    fun onFotoChange(uri: String?) = _estado.update { it.copy(imageUri = uri) }

    // Valida solo los campos del equipo. Si se está editando uno, lo reemplaza en su misma posición
    // (conserva su id); si no, lo agrega como equipo nuevo.
    // Valida solo los campos del equipo. Si ya existe en la lista (por "Editar" o porque tiene el
    // mismo código, tipo de equipo y tipo de prueba), lo actualiza en su misma fila; si no, lo agrega.
    fun agregarEquipo(): Boolean {
        val a = _estado.value
        val errorTipo = if (a.tipoEquipoId == 0) "Indique el tipo de equipo" else null
        val errorCodigo = when {
            a.codigoEquipo.isBlank() -> "El código es obligatorio"
            a.codigoEquipo.trim().length < 3 -> "El código debe tener al menos 3 caracteres"
            else -> null
        }
        val errorPrueba = if (a.tipoPruebaId == 0) "Indique el tipo de prueba" else null
        val errorResultado = if (a.resultado.isBlank()) "Ingrese el resultado" else null

        if (errorTipo != null || errorCodigo != null || errorPrueba != null || errorResultado != null) {
            _estado.update {
                it.copy(
                    errores = it.errores.copy(
                        tipoEquipo = errorTipo, codigoEquipo = errorCodigo,
                        tipoPrueba = errorPrueba, resultado = errorResultado
                    )
                )
            }
            return false
        }

        val codigo = a.codigoEquipo.trim()

        // Posición del equipo en la lista:
        //  1) el que se cargó con "Editar"
        //  2) o uno con el MISMO código, tipo de equipo y tipo de prueba (es el mismo equipo)
        //  3) si no hay ninguno, queda -1 y se agrega como nuevo
        val posicion = if (a.indiceEditando in a.equipos.indices) {
            a.indiceEditando
        } else {
            a.equipos.indexOfFirst {
                it.codigoEquipo.equals(codigo, ignoreCase = true) &&
                        it.tipoEquipoId == a.tipoEquipoId &&
                        it.tipoPruebaId == a.tipoPruebaId
            }
        }
        val existente = a.equipos.getOrNull(posicion)

        val nuevo = EquipoBorrador(
            id = existente?.id ?: 0, // conserva el id: así se actualiza la misma fila
            tipoEquipoId = a.tipoEquipoId, tipoEquipoNombre = a.tipoEquipoNombre,
            codigoEquipo = codigo,
            tipoPruebaId = a.tipoPruebaId, tipoPruebaNombre = a.tipoPruebaNombre,
            resultado = a.resultado.trim(), observaciones = a.observaciones.trim(),
            // si no sacó una foto nueva, conserva la que ya tenía
            imageUri = a.imageUri ?: existente?.imageUri
        )
        _estado.update {
            val lista = if (posicion >= 0) {
                it.equipos.mapIndexed { i, e -> if (i == posicion) nuevo else e }
            } else {
                it.equipos + nuevo
            }
            it.copy(
                equipos = lista,
                tipoEquipoId = 0, tipoEquipoNombre = "", codigoEquipo = "",
                tipoPruebaId = 0, tipoPruebaNombre = "", resultado = "",
                observaciones = "", imageUri = null,
                indiceEditando = -1,
                errores = it.errores.copy(
                    tipoEquipo = null, codigoEquipo = null, tipoPrueba = null,
                    resultado = null, equipos = null
                )
            )
        }
        return true
    }
    // Carga el equipo de la lista en el formulario para editarlo
    fun editarEquipo(indice: Int) = _estado.update {
        val e = it.equipos.getOrNull(indice) ?: return@update it
        it.copy(
            tipoEquipoId = e.tipoEquipoId,
            tipoEquipoNombre = e.tipoEquipoNombre,
            codigoEquipo = e.codigoEquipo,
            tipoPruebaId = e.tipoPruebaId,
            tipoPruebaNombre = e.tipoPruebaNombre,
            resultado = e.resultado,
            observaciones = e.observaciones,
            imageUri = e.imageUri,
            indiceEditando = indice,
            errores = it.errores.copy(
                tipoEquipo = null, codigoEquipo = null, tipoPrueba = null, resultado = null
            )
        )
    }
    // Deja el formulario del equipo vacío sin cambiar nada de la lista
    fun cancelarEdicionEquipo() = _estado.update {
        it.copy(
            tipoEquipoId = 0, tipoEquipoNombre = "", codigoEquipo = "",
            tipoPruebaId = 0, tipoPruebaNombre = "", resultado = "",
            observaciones = "", imageUri = null, indiceEditando = -1,
            errores = it.errores.copy(
                tipoEquipo = null, codigoEquipo = null, tipoPrueba = null, resultado = null
            )
        )
    }

    fun quitarEquipo(indice: Int) = _estado.update {
        val eraElEditado = it.indiceEditando == indice
        val nuevoIndice = when {
            eraElEditado -> -1
            it.indiceEditando > indice -> it.indiceEditando - 1
            else -> it.indiceEditando
        }
        val sinEquipo = it.copy(
            equipos = it.equipos.filterIndexed { i, _ -> i != indice },
            indiceEditando = nuevoIndice
        )
        // Si quitó justo el equipo que estaba en el formulario, se vacía el formulario
        if (eraElEditado) {
            sinEquipo.copy(
                tipoEquipoId = 0, tipoEquipoNombre = "", codigoEquipo = "",
                tipoPruebaId = 0, tipoPruebaNombre = "", resultado = "",
                observaciones = "", imageUri = null
            )
        } else sinEquipo
    }

    // Valida la visita completa y la guarda (crea una nueva o actualiza la que se está editando)
    fun guardarVisita(tecnicoId: Int) {
        val e = _estado.value
        // Si dejó un equipo a medio llenar (o en edición), se intenta agregar antes de guardar
        val pendiente = e.tipoEquipoId != 0 || e.codigoEquipo.isNotBlank() || e.tipoPruebaId != 0 ||
                e.resultado.isNotBlank() || e.observaciones.isNotBlank()
        val equipoOk = if (pendiente) agregarEquipo() else true

        val a = _estado.value
        val errorCliente = if (a.clienteId == 0) "Seleccione un cliente" else null
        val errorDireccion = if (a.direccionId == 0) "Seleccione la dirección o instalación" else null
        val errorEquipos = if (a.equipos.isEmpty()) "Agregue al menos un equipo" else null
        _estado.update {
            it.copy(errores = it.errores.copy(cliente = errorCliente, direccion = errorDireccion, equipos = errorEquipos))
        }
        if (!equipoOk || errorCliente != null || errorDireccion != null || errorEquipos != null) return

        viewModelScope.launch {
            try {
                val idLocal = withContext(Dispatchers.IO) {
                    val visita = Visita(clienteId = a.clienteId, direccionId = a.direccionId, tecnicoId = tecnicoId)
                    val equipos = a.equipos.map {
                        EquipoPrueba(
                            id = it.id,
                            visitaId = 0,
                            tipoEquipoId = it.tipoEquipoId, tipoEquipoNombre = it.tipoEquipoNombre,
                            tipoPruebaId = it.tipoPruebaId, tipoPruebaNombre = it.tipoPruebaNombre,
                            codigoEquipo = it.codigoEquipo, resultado = it.resultado,
                            observaciones = it.observaciones, imageUri = it.imageUri
                        )
                    }
                    if (a.editandoId > 0) {
                        repo.actualizarVisita(a.editandoId, a.clienteId, a.direccionId, equipos)
                        a.editandoId
                    } else {
                        repo.guardarVisita(visita, equipos)
                    }
                }
                _estado.value = NuevaVisitaUiState(guardada = true)
                // El envío al servidor va en segundo plano: el usuario no espera la red
                viewModelScope.launch(Dispatchers.IO) { repo.enviar(idLocal) }
            } catch (ex: SQLiteConstraintException) {
                _estado.update {
                    it.copy(errores = it.errores.copy(equipos = "No se pudo guardar: algún dato ya no existe"))
                }
            }
        }
    }

    // Carga una visita ya guardada en el formulario para editarla
    fun cargarParaEditar(visitaId: Int) {
        viewModelScope.launch {
            val (visita, equipos) = withContext(Dispatchers.IO) {
                visitaDao.getVisita(visitaId) to visitaDao.getEquiposPrueba(visitaId)
            }
            if (visita == null) return@launch
            _estado.value = NuevaVisitaUiState(
                editandoId = visitaId,
                clienteId = visita.clienteId,
                direccionId = visita.direccionId,
                equipos = equipos.map {
                    EquipoBorrador(
                        id = it.id,
                        tipoEquipoId = it.tipoEquipoId, tipoEquipoNombre = it.tipoEquipoNombre,
                        codigoEquipo = it.codigoEquipo,
                        tipoPruebaId = it.tipoPruebaId, tipoPruebaNombre = it.tipoPruebaNombre,
                        resultado = it.resultado, observaciones = it.observaciones,
                        imageUri = it.imageUri
                    )
                }
            )
        }
    }

    fun limpiarFormulario() { _estado.value = NuevaVisitaUiState() }

    // ---------------------------------------------------------------- Historial
    // READ: el gerente ve todas las visitas; el técnico solo las suyas
    fun historial(tecnicoId: Int?): StateFlow<List<VisitaResumen>> {
        val flujo = if (tecnicoId == null) visitaDao.getResumenes() else visitaDao.getResumenesPorTecnico(tecnicoId)
        return flujo.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    suspend fun getEquipos(visitaId: Int): List<EquipoDetalle> = withContext(Dispatchers.IO) {
        visitaDao.getEquipos(visitaId)
    }

    // DELETE (los equipos se borran en cascada)
    fun eliminarVisita(visitaId: Int) {
        viewModelScope.launch(Dispatchers.IO) { repo.eliminarVisita(visitaId) }
    }
    // PDF de la visita: se arma en segundo plano y se guarda en Descargas
    fun generarPdf(visita: VisitaResumen, onListo: (Uri?) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                VisitaPdf.generar(app, visita, visitaDao.getEquipos(visita.id))
            }
            onListo(uri)
        }
    }
}
