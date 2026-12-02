package com.example.induztek.repository.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "clientes", indices = [Index(value = ["nombre"], unique = true)])
data class Cliente(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String
) {
    companion object {
        const val MAX_LARGO = 50
    }
}
