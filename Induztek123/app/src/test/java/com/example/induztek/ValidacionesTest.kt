package com.example.induztek

import com.example.induztek.viewmodels.Validaciones
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidacionesTest {

    @Test
    fun nombres_validos_son_aceptados() {
        assertTrue(Validaciones.esSoloLetras("Juan Pérez"))
        assertTrue(Validaciones.esSoloLetras("Gerente"))
        assertTrue(Validaciones.esSoloLetras("Ñandú"))
    }

    @Test
    fun nombres_invalidos_son_rechazados() {
        assertFalse(Validaciones.esSoloLetras(""))
        assertFalse(Validaciones.esSoloLetras("Juan3"))
        assertFalse(Validaciones.esSoloLetras(" Juan"))
        assertFalse(Validaciones.esSoloLetras("Juan  Pérez"))
        assertFalse(Validaciones.esSoloLetras("Jefe-Ventas"))
    }
}
