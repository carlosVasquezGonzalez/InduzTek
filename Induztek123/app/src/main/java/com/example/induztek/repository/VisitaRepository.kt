package com.example.induztek.repository

import android.content.Context
import com.example.induztek.repository.data.VisitaDao
import com.example.induztek.repository.models.EquipoPrueba
import com.example.induztek.repository.models.Visita
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.EquipoPruebaDto
import com.example.induztek.repository.remote.VisitaDto
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Room es la fuente principal. Una visita se guarda en Room y después se envía al servidor
 * junto con sus equipos. Los ids de cliente, dirección y tipos se traducen al id del servidor.
 */
class VisitaRepository(
    context: Context,
    private val dao: VisitaDao,
    private val api: ApiService
) {
    // Traducción de ids: local <-> servidor
    private val clientes = RemoteIds(context, "clientes")
    private val direcciones = RemoteIds(context, "direcciones")
    private val tiposEquipo = RemoteIds(context, "tipos_equipo")
    private val tiposPrueba = RemoteIds(context, "tipos_prueba")
    private val visitas = RemoteIds(context, "visitas")
    private val equipos = RemoteIds(context, "equipos")

    // Evita que dos envíos corran a la vez (duplicarían visitas en el servidor)
    private val mutex = Mutex()

    // ---------------- Escritura local (rápida) ----------------
    suspend fun guardarVisita(visita: Visita, equipos: List<EquipoPrueba>): Int =
        dao.guardarVisita(visita, equipos)

    suspend fun actualizarVisita(
        visitaId: Int, clienteId: Int, direccionId: Int, equipos: List<EquipoPrueba>
    ) = dao.actualizarVisita(visitaId, clienteId, direccionId, equipos)

    suspend fun eliminarVisita(visitaId: Int) {
        val remoto = visitas.remoto(visitaId)
        dao.deleteVisita(visitaId) // sus equipos se borran en cascada
        visitas.quitar(visitaId)
        if (remoto != null) mutex.withLock { borrarEnServidor(remoto) }
    }

    // ---------------- Envío al servidor ----------------
    /** Envía (crea o actualiza) una visita con sus equipos. */
    suspend fun enviar(visitaId: Int) {
        mutex.withLock { enviarVisita(visitaId) }
    }

    /** Sincronización completa: borrados pendientes, subir lo local y bajar lo nuevo. */
    suspend fun sincronizar() {
        mutex.withLock {
            try {
                visitas.pendientes().forEach { borrarEnServidor(it) }
                dao.getTodas().forEach { enviarVisita(it.id) }
                bajar()
            } catch (e: Exception) {
                // Sin conexión: se reintenta la próxima vez
            }
        }
    }

    private suspend fun enviarVisita(visitaId: Int) {
        try {
            val visita = dao.getVisita(visitaId) ?: return
            // Si el cliente o la dirección todavía no están en el servidor, la visita espera
            val clienteRemoto = clientes.remoto(visita.clienteId) ?: return
            val direccionRemota = direcciones.remoto(visita.direccionId) ?: return

            val dto = VisitaDto(
                clienteId = clienteRemoto,
                direccionId = direccionRemota,
                tecnicoId = visita.tecnicoId,
                fecha = visita.fecha
            )

            val existente = visitas.remoto(visitaId)
            val visitaRemota: Int
            if (existente == null) {
                val r = api.crearVisita(dto)
                val nuevo = r.body()?.id
                if (!r.isSuccessful || nuevo == null) return // queda pendiente
                visitas.guardar(visitaId, nuevo)
                visitaRemota = nuevo
            } else {
                val r = api.actualizarVisita(existente, dto)
                if (r.code() == 404) { // ya no existe en el servidor: se vuelve a crear
                    visitas.quitar(visitaId)
                    enviarVisita(visitaId)
                    return
                }
                if (!r.isSuccessful) return
                visitaRemota = existente
            }

            enviarEquipos(visitaId, visitaRemota)
        } catch (e: Exception) {
            // Sin conexión: queda pendiente
        }
    }

    private suspend fun enviarEquipos(visitaId: Int, visitaRemota: Int) {
        // Ids del servidor que deben quedar en esa visita
        val vigentes = mutableSetOf<Int>()

        for (e in dao.getEquiposPrueba(visitaId)) {
            val existente = equipos.remoto(e.id)
            if (existente != null) vigentes += existente

            val tipoEquipoRemoto = tiposEquipo.remoto(e.tipoEquipoId) ?: continue
            val tipoPruebaRemoto = tiposPrueba.remoto(e.tipoPruebaId) ?: continue
            val dto = EquipoPruebaDto(
                visitaId = visitaRemota,
                codigoEquipo = e.codigoEquipo,
                tipoEquipoId = tipoEquipoRemoto,
                tipoPruebaId = tipoPruebaRemoto,
                resultado = e.resultado,
                observaciones = e.observaciones,
                imageUri = e.imageUri
            )

            if (existente == null) {
                val r = api.crearEquipo(dto)
                val nuevo = if (r.isSuccessful) r.body()?.id
                else if (r.code() == 409) buscarEquipoRemoto(visitaRemota, dto)
                else null
                if (nuevo != null) {
                    equipos.guardar(e.id, nuevo)
                    vigentes += nuevo
                }
            } else {
                val r = api.actualizarEquipo(existente, dto)
                if (r.code() == 404) equipos.quitar(e.id) // se vuelve a crear en la próxima sincronización
            }
        }

        // Equipos que se quitaron en la app: también se borran del servidor
        val r = api.getEquipos(visitaRemota)
        if (r.isSuccessful) {
            for (remoto in r.body().orEmpty()) {
                val id = remoto.id ?: continue
                if (id !in vigentes) api.eliminarEquipo(id)
            }
        }
    }

    private suspend fun buscarEquipoRemoto(visitaRemota: Int, dto: EquipoPruebaDto): Int? {
        val r = api.getEquipos(visitaRemota)
        if (!r.isSuccessful) return null
        return r.body().orEmpty().firstOrNull {
            it.codigoEquipo.equals(dto.codigoEquipo, ignoreCase = true) &&
                    it.tipoEquipoId == dto.tipoEquipoId &&
                    it.tipoPruebaId == dto.tipoPruebaId
        }?.id
    }

    private suspend fun borrarEnServidor(idRemoto: Int) {
        try {
            val r = api.eliminarVisita(idRemoto)
            if (r.isSuccessful || r.code() == 404) visitas.quitarPendiente(idRemoto)
            else visitas.marcarPendiente(idRemoto)
        } catch (e: Exception) {
            visitas.marcarPendiente(idRemoto)
        }
    }

    // ---------------- Bajar del servidor lo que no está en este teléfono ----------------
    private suspend fun bajar() {
        val respuesta = api.getVisitas(null)
        if (!respuesta.isSuccessful) return

        for (remota in respuesta.body().orEmpty()) {
            val idRemoto = remota.id ?: continue
            if (visitas.local(idRemoto) != null) continue

            val clienteLocal = clientes.local(remota.clienteId) ?: continue
            val direccionLocal = direcciones.local(remota.direccionId) ?: continue

            val rEquipos = api.getEquipos(idRemoto)
            if (!rEquipos.isSuccessful) continue
            val equiposRemotos = rEquipos.body().orEmpty()

            val equiposLocales = equiposRemotos.mapNotNull { e ->
                val tipoEquipo = tiposEquipo.local(e.tipoEquipoId) ?: return@mapNotNull null
                val tipoPrueba = tiposPrueba.local(e.tipoPruebaId) ?: return@mapNotNull null
                EquipoPrueba(
                    visitaId = 0,
                    codigoEquipo = e.codigoEquipo,
                    tipoEquipoNombre = e.tipoEquipoNombre ?: "",
                    tipoPruebaNombre = e.tipoPruebaNombre ?: "",
                    resultado = e.resultado,
                    observaciones = e.observaciones ?: "",
                    imageUri = e.imageUri,
                    tipoEquipoId = tipoEquipo,
                    tipoPruebaId = tipoPrueba
                )
            }
            // Si falta algún tipo en este teléfono, se espera a la próxima sincronización
            if (equiposLocales.size != equiposRemotos.size) continue

            try {
                val idLocal = dao.guardarVisita(
                    Visita(
                        clienteId = clienteLocal,
                        direccionId = direccionLocal,
                        tecnicoId = remota.tecnicoId,
                        fecha = remota.fecha ?: System.currentTimeMillis()
                    ),
                    equiposLocales
                )
                visitas.guardar(idLocal, idRemoto)
                // Se insertaron en el mismo orden: se vinculan de a pares
                dao.getEquiposPrueba(idLocal).zip(equiposRemotos).forEach { (local, remoto) ->
                    remoto.id?.let { equipos.guardar(local.id, it) }
                }
            } catch (e: Exception) {
                // Por ejemplo, el técnico de esa visita no existe en este teléfono: se omite
            }
        }
    }
}
