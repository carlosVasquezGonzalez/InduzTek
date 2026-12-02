package com.example.induztek.repository.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tipos_prueba", indices = [Index(value = ["nombre"], unique = true)])
data class TipoPrueba(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String
) {
    companion object {
        const val MAX_LARGO = 50
    }
}
