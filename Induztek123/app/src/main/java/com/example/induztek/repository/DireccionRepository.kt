package com.example.induztek.repository

import android.content.Context
import com.example.induztek.repository.data.DireccionDao
import com.example.induztek.repository.models.Direccion
import com.example.induztek.repository.models.DireccionConCliente
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.DireccionDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Igual que ClienteRepository, pero una dirección pertenece a un cliente:
 * antes de enviarla hay que traducir el id LOCAL del cliente al id del SERVIDOR.
 */
class DireccionRepository(
    context: Context,
    private val dao: DireccionDao,
    private val api: ApiService
) {
    private val appContext = context.applicationContext

    // id local de la dirección -> id en el servidor
    private val prefs = appContext
        .getSharedPreferences("remote_ids_direcciones", Context.MODE_PRIVATE)

    // id local del cliente -> id en el servidor (solo se LEE; lo escribe ClienteRepository)
    private val prefsClientes = appContext
        .getSharedPreferences("remote_ids_clientes", Context.MODE_PRIVATE)

    // ---------------- Lectura (siempre desde Room) ----------------
    fun getAll(): Flow<List<DireccionConCliente>> = dao.getAll()

    // ---------------- Escritura: primero local, después servidor ----------------
    suspend fun crear(clienteId: Int, texto: String) {
        val idLocal = dao.insert(Direccion(clienteId = clienteId, texto = texto)).toInt()
        enviar(Direccion(id = idLocal, clienteId = clienteId, texto = texto))
    }

    suspend fun actualizar(direccion: Direccion) {
        dao.update(direccion)
        enviar(direccion)
    }

    suspend fun eliminar(direccion: Direccion) {
        dao.delete(direccion) // si hay visitas en esa dirección lanza SQLiteConstraintException
        val remoto = idRemoto(direccion.id)
        prefs.edit().remove(direccion.id.toString()).apply()
        if (remoto != null) borrarEnServidor(remoto)
    }

    // ---------------- Sincronización completa ----------------
    suspend fun sincronizar() {
        try {
            // 1) Borrados que quedaron pendientes por falta de internet
            pendientesBorrar().forEach { borrarEnServidor(it) }

            // 2) Subir: crea lo que falta en el servidor y actualiza el resto
            val locales = dao.getAll().first().map { Direccion(it.id, it.clienteId, it.texto) }
            locales.forEach { enviar(it) }

            // 3) Bajar: lo que solo existe en el servidor
            val respuesta = api.getDirecciones(null)
            if (respuesta.isSuccessful) {
                for (remoto in respuesta.body().orEmpty()) {
                    val idRemoto = remoto.id ?: continue
                    if (idLocalDe(idRemoto) != null) continue
                    // Si el cliente todavía no existe en este teléfono, se salta
                    val clienteLocal = idLocalCliente(remoto.clienteId) ?: continue
                    val igual = locales.firstOrNull {
                        it.clienteId == clienteLocal && it.texto.equals(remoto.texto, ignoreCase = true)
                    }
                    if (igual != null) {
                        guardarIdRemoto(igual.id, idRemoto)
                    } else {
                        try {
                            val idNuevo = dao.insert(Direccion(clienteId = clienteLocal, texto = remoto.texto)).toInt()
                            guardarIdRemoto(idNuevo, idRemoto)
                        } catch (e: Exception) {
                            // repetida localmente: se ignora
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Sin conexión: se reintenta la próxima vez
        }
    }

    // ---------------- Envío de una dirección ----------------
    private suspend fun enviar(d: Direccion) {
        try {
            // Si el cliente todavía no está en el servidor, la dirección espera su turno
            val clienteRemoto = idRemotoCliente(d.clienteId) ?: return
            val remoto = idRemoto(d.id)
            val dto = DireccionDto(clienteId = clienteRemoto, texto = d.texto)
            if (remoto == null) {
                val r = api.crearDireccion(dto)
                when {
                    r.isSuccessful -> r.body()?.id?.let { guardarIdRemoto(d.id, it) }
                    r.code() == 409 -> vincularPorTexto(d, clienteRemoto) // ya existía en el servidor
                }
            } else {
                val r = api.actualizarDireccion(remoto, dto)
                if (r.code() == 404) { // ya no existe en el servidor: se vuelve a crear
                    prefs.edit().remove(d.id.toString()).apply()
                    enviar(d)
                }
            }
        } catch (e: Exception) {
            // Sin conexión: queda pendiente (sin id remoto) hasta la próxima sincronización
        }
    }

    private suspend fun vincularPorTexto(d: Direccion, clienteRemoto: Int) {
        val r = api.getDirecciones(clienteRemoto)
        if (!r.isSuccessful) return
        val remoto = r.body().orEmpty()
            .firstOrNull { it.texto.equals(d.texto, ignoreCase = true) }
        remoto?.id?.let { guardarIdRemoto(d.id, it) }
    }

    private suspend fun borrarEnServidor(idRemoto: Int) {
        try {
            val r = api.eliminarDireccion(idRemoto)
            if (r.isSuccessful || r.code() == 404 || r.code() == 409) quitarPendienteBorrar(idRemoto)
            else marcarPendienteBorrar(idRemoto)
        } catch (e: Exception) {
            marcarPendienteBorrar(idRemoto)
        }
    }

    // ---------------- Ids de las direcciones (local <-> servidor) ----------------
    private fun idRemoto(idLocal: Int): Int? =
        prefs.getInt(idLocal.toString(), -1).takeIf { it != -1 }

    private fun guardarIdRemoto(idLocal: Int, idRemoto: Int) {
        prefs.edit().putInt(idLocal.toString(), idRemoto).apply()
    }

    private fun idLocalDe(idRemoto: Int): Int? =
        prefs.all.entries
            .firstOrNull { it.key.toIntOrNull() != null && it.value == idRemoto }
            ?.key?.toInt()

    // ---------------- Ids de los clientes (solo lectura) ----------------
    private fun idRemotoCliente(idLocal: Int): Int? =
        prefsClientes.getInt(idLocal.toString(), -1).takeIf { it != -1 }

    private fun idLocalCliente(idRemoto: Int): Int? =
        prefsClientes.all.entries
            .firstOrNull { it.key.toIntOrNull() != null && it.value == idRemoto }
            ?.key?.toInt()

    // ---------------- Borrados pendientes ----------------
    private fun pendientesBorrar(): Set<Int> =
        (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }.toSet()

    private fun marcarPendienteBorrar(idRemoto: Int) {
        val nuevo = (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet()).toMutableSet()
        nuevo.add(idRemoto.toString())
        prefs.edit().putStringSet(KEY_BORRAR, nuevo).apply()
    }

    private fun quitarPendienteBorrar(idRemoto: Int) {
        val nuevo = (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet()).toMutableSet()
        nuevo.remove(idRemoto.toString())
        prefs.edit().putStringSet(KEY_BORRAR, nuevo).apply()
    }

    private companion object {
        const val KEY_BORRAR = "borrar"
    }
}
