package com.example.induztek.repository

import android.content.Context

/** Relación entre el id LOCAL (Room) y el id del SERVIDOR de una tabla. */
class RemoteIds(context: Context, nombre: String) {

    private val prefs = context.applicationContext
        .getSharedPreferences("remote_ids_$nombre", Context.MODE_PRIVATE)

    fun remoto(local: Int): Int? =
        prefs.getInt(local.toString(), -1).takeIf { it != -1 }

    fun local(remoto: Int): Int? =
        prefs.all.entries
            .firstOrNull { it.key.toIntOrNull() != null && it.value == remoto }
            ?.key?.toInt()

    fun guardar(local: Int, remoto: Int) {
        prefs.edit().putInt(local.toString(), remoto).apply()
    }

    fun quitar(local: Int) {
        prefs.edit().remove(local.toString()).apply()
    }

    // Borrados que quedaron pendientes por falta de internet (ids del servidor)
    fun pendientes(): Set<Int> =
        (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }.toSet()

    fun marcarPendiente(remoto: Int) {
        val nuevo = (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet()).toMutableSet()
        nuevo.add(remoto.toString())
        prefs.edit().putStringSet(KEY_BORRAR, nuevo).apply()
    }

    fun quitarPendiente(remoto: Int) {
        val nuevo = (prefs.getStringSet(KEY_BORRAR, emptySet()) ?: emptySet()).toMutableSet()
        nuevo.remove(remoto.toString())
        prefs.edit().putStringSet(KEY_BORRAR, nuevo).apply()
    }

    private companion object {
        const val KEY_BORRAR = "borrar"
    }
}
