package com.example.induztek.repository.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("api/users/login")
    suspend fun login(@Body request: LoginRequestDto): Response<UserDto>

    // CLIENTES
    @GET("api/clientes")
    suspend fun getClientes(): Response<List<ClienteDto>>

    @POST("api/clientes")
    suspend fun crearCliente(@Body cliente: ClienteDto): Response<ClienteDto>

    @PUT("api/clientes/{id}")
    suspend fun actualizarCliente(@Path("id") id: Int, @Body cliente: ClienteDto): Response<ClienteDto>

    @DELETE("api/clientes/{id}")
    suspend fun eliminarCliente(@Path("id") id: Int): Response<Unit>

    // TIPOS DE USUARIO
    @GET("api/tipo-usuarios")
    suspend fun getTiposUsuario(): Response<List<TipoUsuarioDto>>

    @POST("api/tipo-usuarios")
    suspend fun crearTipoUsuario(@Body item: TipoUsuarioDto): Response<TipoUsuarioDto>

    @PUT("api/tipo-usuarios/{id}")
    suspend fun actualizarTipoUsuario(@Path("id") id: Int, @Body item: TipoUsuarioDto): Response<TipoUsuarioDto>

    @DELETE("api/tipo-usuarios/{id}")
    suspend fun eliminarTipoUsuario(@Path("id") id: Int): Response<Unit>

    // TIPOS DE EQUIPO
    @GET("api/tipos-equipo")
    suspend fun getTiposEquipo(): Response<List<TipoEquipoDto>>

    @POST("api/tipos-equipo")
    suspend fun crearTipoEquipo(@Body item: TipoEquipoDto): Response<TipoEquipoDto>

    @PUT("api/tipos-equipo/{id}")
    suspend fun actualizarTipoEquipo(@Path("id") id: Int, @Body item: TipoEquipoDto): Response<TipoEquipoDto>

    @DELETE("api/tipos-equipo/{id}")
    suspend fun eliminarTipoEquipo(@Path("id") id: Int): Response<Unit>

    // TIPOS DE PRUEBA
    @GET("api/tipos-prueba")
    suspend fun getTiposPrueba(): Response<List<TipoPruebaDto>>

    @POST("api/tipos-prueba")
    suspend fun crearTipoPrueba(@Body item: TipoPruebaDto): Response<TipoPruebaDto>

    @PUT("api/tipos-prueba/{id}")
    suspend fun actualizarTipoPrueba(@Path("id") id: Int, @Body item: TipoPruebaDto): Response<TipoPruebaDto>

    @DELETE("api/tipos-prueba/{id}")
    suspend fun eliminarTipoPrueba(@Path("id") id: Int): Response<Unit>

    // DIRECCIONES (clienteId opcional: si va null trae todas)
    @GET("api/direcciones")
    suspend fun getDirecciones(@Query("clienteId") clienteId: Int?): Response<List<DireccionDto>>

    @POST("api/direcciones")
    suspend fun crearDireccion(@Body item: DireccionDto): Response<DireccionDto>

    @PUT("api/direcciones/{id}")
    suspend fun actualizarDireccion(@Path("id") id: Int, @Body item: DireccionDto): Response<DireccionDto>

    @DELETE("api/direcciones/{id}")
    suspend fun eliminarDireccion(@Path("id") id: Int): Response<Unit>
    // VISITAS (tecnicoId opcional: si va null trae todas)
    @GET("api/visitas")
    suspend fun getVisitas(@Query("tecnicoId") tecnicoId: Int?): Response<List<VisitaDto>>

    @POST("api/visitas")
    suspend fun crearVisita(@Body item: VisitaDto): Response<VisitaDto>

    @PUT("api/visitas/{id}")
    suspend fun actualizarVisita(@Path("id") id: Int, @Body item: VisitaDto): Response<VisitaDto>

    @DELETE("api/visitas/{id}")
    suspend fun eliminarVisita(@Path("id") id: Int): Response<Unit>

    // EQUIPOS DE UNA VISITA (visitaId opcional)
    @GET("api/equipos-prueba")
    suspend fun getEquipos(@Query("visitaId") visitaId: Int?): Response<List<EquipoPruebaDto>>

    @POST("api/equipos-prueba")
    suspend fun crearEquipo(@Body item: EquipoPruebaDto): Response<EquipoPruebaDto>

    @PUT("api/equipos-prueba/{id}")
    suspend fun actualizarEquipo(@Path("id") id: Int, @Body item: EquipoPruebaDto): Response<EquipoPruebaDto>

    @DELETE("api/equipos-prueba/{id}")
    suspend fun eliminarEquipo(@Path("id") id: Int): Response<Unit>
    // USUARIOS
    @GET("api/users")
    suspend fun getUsers(): Response<List<UserDto>>

    @POST("api/users")
    suspend fun crearUser(@Body item: UserRequestDto): Response<UserDto>

    @PUT("api/users/{id}")
    suspend fun actualizarUser(@Path("id") id: Int, @Body item: UserRequestDto): Response<UserDto>

    @DELETE("api/users/{id}")
    suspend fun eliminarUser(@Path("id") id: Int): Response<Unit>
}
