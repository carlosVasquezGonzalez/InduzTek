package com.example.induztek.repository.remote

// ---------------- Login ----------------
data class LoginRequestDto(
    val usuario: String,
    val password: String
)

data class UserDto(
    val id: Int,
    val nombre: String,
    val usuario: String,
    val profileImageUri: String?,
    val tipoUsuarioId: Int
)

// ---------------- Catálogos ----------------
data class ClienteDto(
    val id: Int? = null,
    val nombre: String
)

data class TipoEquipoDto(
    val id: Int? = null,
    val nombre: String
)

data class TipoPruebaDto(
    val id: Int? = null,
    val nombre: String
)

data class TipoUsuarioDto(
    val id: Int? = null,
    val tipoUsuario: String
)

// ---------------- Direcciones ----------------
data class DireccionDto(
    val id: Int? = null,
    val clienteId: Int,      // id del SERVIDOR
    val texto: String
)

// ---------------- Visitas y equipos ----------------
data class VisitaDto(
    val id: Int? = null,
    val clienteId: Int,      // id del SERVIDOR
    val direccionId: Int,    // id del SERVIDOR
    val tecnicoId: Int,
    val fecha: Long? = null
)

data class EquipoPruebaDto(
    val id: Int? = null,
    val visitaId: Int,       // id del SERVIDOR
    val codigoEquipo: String,
    val tipoEquipoId: Int,   // id del SERVIDOR
    val tipoPruebaId: Int,   // id del SERVIDOR
    val resultado: String,
    val observaciones: String? = null,
    val imageUri: String? = null,
    // Solo vienen en las respuestas (el servidor los calcula)
    val tipoEquipoNombre: String? = null,
    val tipoPruebaNombre: String? = null
)
// Cuerpo para crear o modificar un usuario (incluye la contraseña, que el servidor nunca devuelve)
data class UserRequestDto(
    val nombre: String,
    val usuario: String,
    val password: String,
    val tipoUsuarioId: Int
)
