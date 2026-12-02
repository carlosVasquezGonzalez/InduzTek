package com.example.induztek

import com.example.induztek.repository.models.Cliente
import org.junit.Assert.assertEquals
import org.junit.Test

class ClienteTest {

    @Test
    fun cliente_nuevo_parte_con_id_cero() {
        val cliente = Cliente(nombre = "Coca Cola")
        assertEquals(0, cliente.id)
        assertEquals("Coca Cola", cliente.nombre)
    }

    @Test
    fun largo_maximo_del_nombre_es_50() {
        assertEquals(50, Cliente.MAX_LARGO)
    }
}
