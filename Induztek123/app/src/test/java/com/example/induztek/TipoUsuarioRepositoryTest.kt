package com.example.induztek

import android.content.Context
import android.content.SharedPreferences
import com.example.induztek.repository.TipoUsuarioRepository
import com.example.induztek.repository.data.TipoUsuarioDao
import com.example.induztek.repository.models.TipoUsuario
import com.example.induztek.repository.remote.ApiService
import com.example.induztek.repository.remote.TipoUsuarioDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class TipoUsuarioRepositoryTest {

    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val dao = mockk<TipoUsuarioDao>(relaxed = true)
    private val api = mockk<ApiService>()
    private lateinit var repo: TipoUsuarioRepository

    @Before
    fun setUp() {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.getSharedPreferences(any(), any()) } returns prefs
        every { prefs.getInt(any(), any()) } returns -1
        every { prefs.getStringSet(any(), any()) } returns mutableSetOf()
        every { prefs.all } returns emptyMap()
        repo = TipoUsuarioRepository(context, dao, api)
    }

    @Test
    fun crear_guarda_en_room_y_envia_al_servidor() = runTest {
        coEvery { dao.insert(any()) } returns 5L
        coEvery { api.crearTipoUsuario(any()) } returns
            Response.success(TipoUsuarioDto(id = 12, tipoUsuario = "Supervisor"))

        repo.crear("Supervisor")

        coVerify { dao.insert(TipoUsuario(tipoUsuario = "Supervisor")) }
        coVerify { api.crearTipoUsuario(TipoUsuarioDto(tipoUsuario = "Supervisor")) }
    }

    @Test
    fun crear_con_409_busca_el_tipo_en_el_servidor() = runTest {
        coEvery { dao.insert(any()) } returns 5L
        coEvery { api.crearTipoUsuario(any()) } returns Response.error(409, "".toResponseBody(null))
        coEvery { api.getTiposUsuario() } returns
            Response.success(listOf(TipoUsuarioDto(id = 2, tipoUsuario = "supervisor")))

        repo.crear("Supervisor")

        coVerify { api.getTiposUsuario() }
    }

    @Test
    fun eliminar_con_id_remoto_borra_en_el_servidor() = runTest {
        every { prefs.getInt("5", -1) } returns 12
        coEvery { api.eliminarTipoUsuario(12) } returns Response.success(Unit)

        repo.eliminar(TipoUsuario(id = 5, tipoUsuario = "Supervisor"))

        coVerify { dao.delete(TipoUsuario(id = 5, tipoUsuario = "Supervisor")) }
        coVerify { api.eliminarTipoUsuario(12) }
    }

    @Test
    fun eliminar_sin_internet_no_falla() = runTest {
        every { prefs.getInt("5", -1) } returns 12
        coEvery { api.eliminarTipoUsuario(12) } throws IOException("sin conexión")

        repo.eliminar(TipoUsuario(id = 5, tipoUsuario = "Supervisor"))

        coVerify { dao.delete(TipoUsuario(id = 5, tipoUsuario = "Supervisor")) }
    }
}
