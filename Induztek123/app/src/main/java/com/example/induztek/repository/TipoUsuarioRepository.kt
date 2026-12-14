package com.example.induztek.repository

import android.content.Context
import com.example.induztek.repository.data.TipoUsuarioDao
import com.example.induztek.repository.models.TipoUsuario
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.TipoUsuarioDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Room es la fuente principal. El servidor se actualiza después (si hay internet).
 * Las claves numéricas de "prefs" guardan: id local -> id en el servidor.
 */
class TipoUsuarioRepository(
    context: Context,
    private val dao: TipoUsuarioDao,
    private val api: ApiService
) {
    private val prefs = context.applicationContext
        .getSharedPreferences("remote_ids_tipo_usuarios", Context.MODE_PRIVATE)

    // ---------------- Lectura (siempre desde Room) ----------------
    fun getAll(): Flow<List<TipoUsuario>> = dao.getAll()

    // ---------------- Escritura: primero local, después servidor ----------------
    suspend fun crear(nombre: String) {
        val idLocal = dao.insert(TipoUsuario(tipoUsuario = nombre)).toInt()
        enviar(TipoUsuario(id = idLocal, tipoUsuario = nombre))
    }

    suspend fun actualizar(item: TipoUsuario) {
        dao.update(item)
        enviar(item)
    }

    suspend fun eliminar(item: TipoUsuario) {
        dao.delete(item) // si está en uso lanza SQLiteConstraintException, igual que antes
        val remoto = idRemoto(item.id)
        prefs.edit().remove(item.id.toString()).apply()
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
            val respuesta = api.getTiposUsuario()
            if (respuesta.isSuccessful) {
                for (remoto in respuesta.body().orEmpty()) {
                    val idRemoto = remoto.id ?: continue
                    if (idLocalDe(idRemoto) != null) continue
                    val igual = locales.firstOrNull { it.tipoUsuario.equals(remoto.tipoUsuario, ignoreCase = true) }
                    if (igual != null) {
                        guardarIdRemoto(igual.id, idRemoto)
                    } else {
                        try {
                            val idNuevo = dao.insert(TipoUsuario(tipoUsuario = remoto.tipoUsuario)).toInt()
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

    // ---------------- Envío de un registro ----------------
    private suspend fun enviar(item: TipoUsuario) {
        try {
            val remoto = idRemoto(item.id)
            val dto = TipoUsuarioDto(tipoUsuario = item.tipoUsuario)
            if (remoto == null) {
                val r = api.crearTipoUsuario(dto)
                when {
                    r.isSuccessful -> r.body()?.id?.let { guardarIdRemoto(item.id, it) }
                    r.code() == 409 -> vincularPorNombre(item) // ya existía en el servidor
                }
            } else {
                val r = api.actualizarTipoUsuario(remoto, dto)
                if (r.code() == 404) { // ya no existe en el servidor: se vuelve a crear
                    prefs.edit().remove(item.id.toString()).apply()
                    enviar(item)
                }
            }
        } catch (e: Exception) {
            // Sin conexión: queda pendiente (sin id remoto) hasta la próxima sincronización
        }
    }

    private suspend fun vincularPorNombre(item: TipoUsuario) {
        val r = api.getTiposUsuario()
        if (!r.isSuccessful) return
        val remoto = r.body().orEmpty()
            .firstOrNull { it.tipoUsuario.equals(item.tipoUsuario, ignoreCase = true) }
        remoto?.id?.let { guardarIdRemoto(item.id, it) }
    }

    private suspend fun borrarEnServidor(idRemoto: Int) {
        try {
            val r = api.eliminarTipoUsuario(idRemoto)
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
