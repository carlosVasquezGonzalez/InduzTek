package com.example.induztek.repository

import android.content.Context
import com.example.induztek.repository.data.ClienteDao
import com.example.induztek.repository.models.Cliente
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.ClienteDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import android.util.Log
/**
 * Room es la fuente principal. El servidor se actualiza después (si hay internet).
 * Las claves numéricas de "prefs" guardan: id local -> id en el servidor.
 */
class ClienteRepository(
    context: Context,
    private val dao: ClienteDao,
    private val api: ApiService
) {
    private val prefs = context.applicationContext
        .getSharedPreferences("remote_ids_clientes", Context.MODE_PRIVATE)

    // ---------------- Lectura (siempre desde Room) ----------------
    fun getAll(): Flow<List<Cliente>> = dao.getAll()

    // ---------------- Escritura: primero local, después servidor ----------------
    suspend fun crear(nombre: String) {
        val idLocal = dao.insert(Cliente(nombre = nombre)).toInt()
        enviar(Cliente(id = idLocal, nombre = nombre))
    }

    suspend fun actualizar(cliente: Cliente) {
        dao.update(cliente)
        enviar(cliente)
    }

    suspend fun eliminar(cliente: Cliente) {
        dao.delete(cliente) // si está en uso lanza SQLiteConstraintException, igual que antes
        val remoto = idRemoto(cliente.id)
        prefs.edit().remove(cliente.id.toString()).apply()
        if (remoto != null) borrarEnServidor(remoto)
    }

    // ---------------- Sincronización completa ----------------
    suspend fun sincronizar() {
        try {
            // 1) Borrados que quedaron pendientes por falta de internet
            pendientesBorrar().forEach { borrarEnServidor(it) }

            // 2) Subir: crea lo que falta en el servidor y actualiza el resto
            val locales = dao.getAll().first()
            locales.forEach { enviar(it) }

            // 3) Bajar: lo que solo existe en el servidor
            val respuesta = api.getClientes()
            if (respuesta.isSuccessful) {
                for (remoto in respuesta.body().orEmpty()) {
                    val idRemoto = remoto.id ?: continue
                    if (idLocalDe(idRemoto) != null) continue
                    val igual = locales.firstOrNull { it.nombre.equals(remoto.nombre, ignoreCase = true) }
                    if (igual != null) {
                        guardarIdRemoto(igual.id, idRemoto)
                    } else {
                        try {
                            val idNuevo = dao.insert(Cliente(nombre = remoto.nombre)).toInt()
                            guardarIdRemoto(idNuevo, idRemoto)
                        } catch (e: Exception) {
                            // nombre repetido localmente: se ignora
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Sin conexión: se reintenta la próxima vez
        }
    }

    // ---------------- Envío de un cliente ----------------
    private suspend fun enviar(cliente: Cliente) {
        try {
            val remoto = idRemoto(cliente.id)
            val dto = ClienteDto(nombre = cliente.nombre)
            Log.d("SYNC", "enviar ${cliente.nombre} localId=${cliente.id} remotoId=$remoto")
            if (remoto == null) {
                val r = api.crearCliente(dto)
                Log.d("SYNC", "POST -> ${r.code()} ${r.errorBody()?.string()}")
                when {
                    r.isSuccessful -> r.body()?.id?.let { guardarIdRemoto(cliente.id, it) }
                    r.code() == 409 -> vincularPorNombre(cliente)
                }
            } else {
                val r = api.actualizarCliente(remoto, dto)
                Log.d("SYNC", "PUT -> ${r.code()} ${r.errorBody()?.string()}")
                if (r.code() == 404) {
                    prefs.edit().remove(cliente.id.toString()).apply()
                    enviar(cliente)
                }
            }
        } catch (e: Exception) {
            Log.e("SYNC", "falló el envío", e)
        }
    }

    private suspend fun vincularPorNombre(cliente: Cliente) {
        val r = api.getClientes()
        if (!r.isSuccessful) return
        val remoto = r.body().orEmpty()
            .firstOrNull { it.nombre.equals(cliente.nombre, ignoreCase = true) }
        remoto?.id?.let { guardarIdRemoto(cliente.id, it) }
    }

    private suspend fun borrarEnServidor(idRemoto: Int) {
        try {
            val r = api.eliminarCliente(idRemoto)
            if (r.isSuccessful || r.code() == 404 || r.code() == 409) quitarPendienteBorrar(idRemoto)
            else marcarPendienteBorrar(idRemoto)
        } catch (e: Exception) {
            marcarPendienteBorrar(idRemoto)
        }
    }

    // ---------------- Relación id local <-> id remoto (SharedPreferences) ----------------
    private fun idRemoto(idLocal: Int): Int? =
        prefs.getInt(idLocal.toString(), -1).takeIf { it != -1 }

    private fun guardarIdRemoto(idLocal: Int, idRemoto: Int) {
        prefs.edit().putInt(idLocal.toString(), idRemoto).apply()
    }

    private fun idLocalDe(idRemoto: Int): Int? =
        prefs.all.entries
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
