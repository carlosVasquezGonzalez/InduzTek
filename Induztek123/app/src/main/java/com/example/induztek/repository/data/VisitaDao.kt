package com.example.induztek.repository.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.induztek.repository.models.EquipoDetalle
import com.example.induztek.repository.models.EquipoPrueba
import com.example.induztek.repository.models.Visita
import com.example.induztek.repository.models.VisitaResumen
import kotlinx.coroutines.flow.Flow

private const val SELECT_RESUMEN =
    "SELECT v.id AS id, v.fecha AS fecha, c.nombre AS clienteNombre, d.texto AS direccionTexto, " +
            "u.nombre AS tecnicoNombre, " +
            "(SELECT COUNT(*) FROM equipos_prueba e WHERE e.visitaId = v.id) AS cantidadEquipos " +
            "FROM visitas v " +
            "INNER JOIN clientes c ON c.id = v.clienteId " +
            "INNER JOIN direcciones d ON d.id = v.direccionId " +
            "INNER JOIN users u ON u.id = v.tecnicoId "

/** Clase abstracta (no interfaz) para poder tener métodos @Transaction con cuerpo. */
@Dao
abstract class VisitaDao {

    @Insert
    abstract suspend fun insertVisita(visita: Visita): Long

    @Insert
    abstract suspend fun insertEquipos(equipos: List<EquipoPrueba>)

    @Update
    abstract suspend fun updateVisita(visita: Visita)

    @Update
    abstract suspend fun updateEquipos(equipos: List<EquipoPrueba>)

    @Query("DELETE FROM equipos_prueba WHERE visitaId = :visitaId")
    abstract suspend fun deleteEquiposDeVisita(visitaId: Int)

    // Borra los equipos que el usuario quitó (los que ya no están en la lista)
    @Query("DELETE FROM equipos_prueba WHERE visitaId = :visitaId AND id NOT IN (:idsConservar)")
    abstract suspend fun deleteEquiposExcepto(visitaId: Int, idsConservar: List<Int>)

    // Para guardar el texto legible junto a los ids
    @Query("SELECT nombre FROM clientes WHERE id = :id")
    abstract suspend fun nombreCliente(id: Int): String?

    @Query("SELECT texto FROM direcciones WHERE id = :id")
    abstract suspend fun textoDireccion(id: Int): String?

    @Query("SELECT nombre FROM users WHERE id = :id")
    abstract suspend fun nombreTecnico(id: Int): String?

    /** CREATE: guarda la visita y todos sus equipos en una sola transacción. */
    /** CREATE: guarda la visita y todos sus equipos en una sola transacción. Devuelve el id nuevo. */
    @Transaction
    open suspend fun guardarVisita(visita: Visita, equipos: List<EquipoPrueba>): Int {
        val completa = visita.copy(
            clienteNombre = nombreCliente(visita.clienteId) ?: "",
            direccionTexto = textoDireccion(visita.direccionId) ?: "",
            tecnicoNombre = nombreTecnico(visita.tecnicoId) ?: "",
            fechaTexto = Visita.formatearFecha(visita.fecha)
        )
        val visitaId = insertVisita(completa).toInt()
        insertEquipos(equipos.map { it.copy(visitaId = visitaId) })
        return visitaId
    }

    /** UPDATE: cambia cliente/dirección y actualiza los equipos en su misma fila. */
    @Transaction
    open suspend fun actualizarVisita(
        visitaId: Int, clienteId: Int, direccionId: Int, equipos: List<EquipoPrueba>
    ) {
        val actual = getVisita(visitaId) ?: return
        updateVisita(
            actual.copy(
                clienteId = clienteId,
                direccionId = direccionId,
                clienteNombre = nombreCliente(clienteId) ?: "",
                direccionTexto = textoDireccion(direccionId) ?: ""
            )
        )

        val existentes = equipos.filter { it.id > 0 }
        val nuevos = equipos.filter { it.id == 0 }

        // 1) borra los que se quitaron
        if (existentes.isEmpty()) {
            deleteEquiposDeVisita(visitaId)
        } else {
            deleteEquiposExcepto(visitaId, existentes.map { it.id })
        }
        // 2) los que ya existían se modifican en su misma fila (conservan su id)
        updateEquipos(existentes.map { it.copy(visitaId = visitaId) })
        // 3) los agregados durante la edición se insertan
        insertEquipos(nuevos.map { it.copy(visitaId = visitaId) })
    }

    // Para cargar la visita en el formulario de edición
    @Query("SELECT * FROM visitas WHERE id = :id")
    abstract suspend fun getVisita(id: Int): Visita?

    @Query("SELECT * FROM visitas")
    abstract suspend fun getTodas(): List<Visita>
    @Query("SELECT * FROM equipos_prueba WHERE visitaId = :visitaId ORDER BY id ASC")
    abstract suspend fun getEquiposPrueba(visitaId: Int): List<EquipoPrueba>

    // READ: historial general (gerente)
    @Query(SELECT_RESUMEN + "ORDER BY v.fecha DESC")
    abstract fun getResumenes(): Flow<List<VisitaResumen>>

    // READ: historial de un técnico
    @Query(SELECT_RESUMEN + "WHERE v.tecnicoId = :tecnicoId ORDER BY v.fecha DESC")
    abstract fun getResumenesPorTecnico(tecnicoId: Int): Flow<List<VisitaResumen>>

    // READ: equipos de una visita
    @Query(
        "SELECT e.id AS id, e.codigoEquipo AS codigoEquipo, te.nombre AS tipoEquipo, tp.nombre AS tipoPrueba, " +
                "e.resultado AS resultado, e.observaciones AS observaciones, e.imageUri AS imageUri " +
                "FROM equipos_prueba e " +
                "INNER JOIN tipos_equipo te ON te.id = e.tipoEquipoId " +
                "INNER JOIN tipos_prueba tp ON tp.id = e.tipoPruebaId " +
                "WHERE e.visitaId = :visitaId ORDER BY e.id ASC"
    )
    abstract suspend fun getEquipos(visitaId: Int): List<EquipoDetalle>

    // DELETE (los equipos se borran en cascada)
    @Query("DELETE FROM visitas WHERE id = :visitaId")
    abstract suspend fun deleteVisita(visitaId: Int)
}