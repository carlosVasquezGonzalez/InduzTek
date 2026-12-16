package com.example.induztek

import android.content.Context
import android.content.SharedPreferences
import com.example.induztek.repository.ClienteRepository
import com.example.induztek.repository.data.ClienteDao
import com.example.induztek.repository.models.Cliente
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.ClienteDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class ClienteRepositoryTest {

    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val dao = mockk<ClienteDao>(relaxed = true)
    private val api = mockk<ApiService>()
    private lateinit var repo: ClienteRepository

    @Before
    fun setUp() {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.getSharedPreferences(any(), any()) } returns prefs
        // Por defecto ningún cliente tiene id en el servidor
        every { prefs.getInt(any(), any()) } returns -1
        every { prefs.getStringSet(any(), any()) } returns mutableSetOf()
        every { prefs.all } returns emptyMap()
        repo = ClienteRepository(context, dao, api)
    }

    private fun error(code: Int) = Response.error<ClienteDto>(code, "".toResponseBody(null))

    @Test
    fun crear_guarda_en_room_y_envia_al_servidor() = runTest {
        coEvery { dao.insert(any()) } returns 3L
        coEvery { api.crearCliente(any()) } returns Response.success(ClienteDto(id = 40, nombre = "Alfa"))

        repo.crear("Alfa")

        coVerify { dao.insert(Cliente(nombre = "Alfa")) }
        coVerify { api.crearCliente(ClienteDto(nombre = "Alfa")) }
    }

    @Test
    fun crear_sin_internet_no_falla_y_queda_en_room() = runTest {
        coEvery { dao.insert(any()) } returns 3L
        coEvery { api.crearCliente(any()) } throws IOException("sin conexión")

        repo.crear("Alfa")

        coVerify { dao.insert(Cliente(nombre = "Alfa")) }
    }

    @Test
    fun crear_con_409_busca_el_cliente_en_el_servidor() = runTest {
        coEvery { dao.insert(any()) } returns 3L
        coEvery { api.crearCliente(any()) } returns error(409)
        coEvery { api.getClientes() } returns Response.success(listOf(ClienteDto(id = 77, nombre = "alfa")))

        repo.crear("Alfa")

        coVerify { api.getClientes() }
    }

    @Test
    fun actualizar_con_id_remoto_hace_PUT() = runTest {
        every { prefs.getInt("3", -1) } returns 40
        coEvery { api.actualizarCliente(40, any()) } returns Response.success(ClienteDto(id = 40, nombre = "Beta"))

        repo.actualizar(Cliente(id = 3, nombre = "Beta"))

        coVerify { dao.update(Cliente(id = 3, nombre = "Beta")) }
        coVerify { api.actualizarCliente(40, ClienteDto(nombre = "Beta")) }
    }

    @Test
    fun actualizar_con_404_vuelve_a_crear_el_cliente() = runTest {
        every { prefs.getInt("3", -1) } returnsMany listOf(40, -1)
        coEvery { api.actualizarCliente(40, any()) } returns error(404)
        coEvery { api.crearCliente(any()) } returns Response.success(ClienteDto(id = 55, nombre = "Beta"))

        repo.actualizar(Cliente(id = 3, nombre = "Beta"))

        coVerify { api.crearCliente(ClienteDto(nombre = "Beta")) }
    }

    @Test
    fun eliminar_borra_en_room_y_en_el_servidor() = runTest {
        every { prefs.getInt("3", -1) } returns 40
        coEvery { api.eliminarCliente(40) } returns Response.success(Unit)

        repo.eliminar(Cliente(id = 3, nombre = "Alfa"))

        coVerify { dao.delete(Cliente(id = 3, nombre = "Alfa")) }
        coVerify { api.eliminarCliente(40) }
    }

    @Test
    fun eliminar_sin_internet_no_falla() = runTest {
        every { prefs.getInt("3", -1) } returns 40
        coEvery { api.eliminarCliente(40) } throws IOException("sin conexión")

        repo.eliminar(Cliente(id = 3, nombre = "Alfa"))

        coVerify { dao.delete(Cliente(id = 3, nombre = "Alfa")) }
    }

    @Test
    fun sincronizar_descarga_los_clientes_que_solo_existen_en_el_servidor() = runTest {
        coEvery { dao.getAll() } returns flowOf(emptyList())
        coEvery { api.getClientes() } returns Response.success(listOf(ClienteDto(id = 90, nombre = "Remoto")))
        coEvery { dao.insert(any()) } returns 8L

        repo.sincronizar()

        coVerify { dao.insert(Cliente(nombre = "Remoto")) }
    }

    @Test
    fun sincronizar_sin_internet_no_lanza_excepcion() = runTest {
        coEvery { dao.getAll() } returns flowOf(emptyList())
        coEvery { api.getClientes() } throws IOException("sin conexión")

        repo.sincronizar()
    }
}
