package com.example.trabajo_desarrollo_aplicaciones_moviles

import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Almacen
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Cita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.ClimaRepositorio
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.ErrorServidor
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroservicios
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Profesional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FraseDelDia
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FraseRepositorio
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroserviciosNula
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroserviciosRetrofit
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.MensajeChat
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OperacionPendiente
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.TipoOperacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RegistroEmocional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RepositorioLocal
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.AgendaApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.CambioEstadoDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.CitaDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.ClimaActualDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.FraseDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.OpenMeteoApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.ProfesionalDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.RegistroDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.RegistrosApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.RespuestaClima
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.ZenQuotesApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.aDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.aModelo
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/** Almacén en memoria para probar la persistencia sin Android. */
class AlmacenMemoria : Almacen {
    val textos = mutableMapOf<String, String>()
    val booleanos = mutableMapOf<String, Boolean>()

    override fun contiene(clave: String) = textos.containsKey(clave) || booleanos.containsKey(clave)
    override fun texto(clave: String): String? = textos[clave]
    override fun booleano(clave: String, defecto: Boolean) = booleanos[clave] ?: defecto
    override fun guardar(textos: Map<String, String>, booleanos: Map<String, Boolean>) {
        this.textos.putAll(textos)
        this.booleanos.putAll(booleanos)
    }
    override fun limpiar() {
        textos.clear()
        booleanos.clear()
    }
}

const val DATASET_PRUEBA = """
{
  "aviso": "datos ficticios",
  "profesionales": [ { "id": "p1", "nombre": "Prof. Ficticia", "especialidad": "Psicología (simulado)" } ],
  "citas": [ { "id": "c1", "profesionalId": "p1", "diasDesde": 1, "hora": 10, "estado": "DISPONIBLE" } ],
  "registros": [
    { "id": "r1", "diasAtras": 2, "animo": 4, "dominio": "SUENO", "nota": "Dormí bien" },
    { "id": "r2", "diasAtras": 1, "animo": 2, "dominio": "ESTRES" }
  ],
  "recursos": [ { "id": "rec1", "titulo": "Respiración", "descripcion": "Ejercicio", "contenido": "Inhala", "url": "" } ]
}
"""

class RepositorioLocalTest {
    private val ahora = 1_700_000_000_000L
    private val almacen = AlmacenMemoria()
    private val repo = RepositorioLocal(almacen, { DATASET_PRUEBA }, { ahora })

    @Test
    fun cargar_primeraVezSiembraDatosDelDataset() {
        val s = repo.cargar()
        assertTrue(s.cargado)
        assertEquals(2, s.registros.size)
        assertEquals(Area.SUENO, s.registros.first { it.id == "r1" }.area)
        assertEquals("", s.registros.first { it.id == "r2" }.nota)
        assertEquals(ahora - 2L * 24 * 60 * 60 * 1000, s.registros.first { it.id == "r1" }.marcaTiempo)
        assertEquals(1, s.citas.size)
        assertEquals(EstadoCita.DISPONIBLE, s.citas.first().estado)
        assertEquals(1, s.profesionales.size)
        assertEquals("Respiración", s.recursos.first().title)
        assertTrue(s.chat.isEmpty())
        assertFalse(s.bienvenidaCompletada)
        assertFalse(s.recordatoriosActivos)
    }

    @Test
    fun cargar_noVuelveASembrarSiYaHayDatos() {
        val s = repo.cargar()
        repo.guardar(s.copy(registros = s.registros.take(1)))
        assertEquals(1, repo.cargar().registros.size)
    }

    @Test
    fun guardarYCargar_conservaRegistrosCitasChatYAjustes() {
        val s = repo.cargar()
        val nuevo = s.copy(
            bienvenidaCompletada = true,
            recordatoriosActivos = true,
            registros = s.registros + RegistroEmocional("r9", 123L, 5, Area.ENERGIA, "Todo bien"),
            citas = s.citas.map { it.copy(estado = EstadoCita.SOLICITADA) },
            chat = listOf(
                MensajeChat("m1", true, "hola", 1L),
                MensajeChat("m2", false, "te escucho", 2L, false, "registro", "Hacer un registro")
            )
        )
        repo.guardar(nuevo)
        val leido = repo.cargar()
        assertTrue(leido.bienvenidaCompletada)
        assertTrue(leido.recordatoriosActivos)
        assertEquals(3, leido.registros.size)
        assertEquals(RegistroEmocional("r9", 123L, 5, Area.ENERGIA, "Todo bien"), leido.registros.last())
        assertEquals(EstadoCita.SOLICITADA, leido.citas.first().estado)
        assertEquals(2, leido.chat.size)
        assertEquals("registro", leido.chat[1].rutaSugerida)
        assertEquals("Hacer un registro", leido.chat[1].etiquetaSugerida)
        assertNull(leido.chat[0].rutaSugerida)
    }

    @Test
    fun guardarYCargar_conservaLasOperacionesPendientes() {
        val pendientes = listOf(
            OperacionPendiente(TipoOperacion.REGISTRO_CREAR, "loc-a"),
            OperacionPendiente(TipoOperacion.CITA_ESTADO, "3", "SOLICITADA")
        )
        repo.guardar(repo.cargar().copy(pendientes = pendientes))
        assertEquals(pendientes, repo.cargar().pendientes)
    }

    @Test
    fun cargar_ignoraOperacionesPendientesDeTipoDesconocido() {
        repo.cargar()
        almacen.textos["pendientes"] = """[{"tipo":"XXX","id":"1"},{"tipo":"CITA_ELIMINAR","id":"2"}]"""
        assertEquals(listOf(OperacionPendiente(TipoOperacion.CITA_ELIMINAR, "2")), repo.cargar().pendientes)
    }

    @Test
    fun restablecer_vuelveAlDatasetPeroConservaLaBienvenida() {
        val s = repo.cargar()
        repo.guardar(s.copy(bienvenidaCompletada = true, recordatoriosActivos = true, registros = emptyList()))
        val limpio = repo.restablecer()
        assertEquals(2, limpio.registros.size)
        assertTrue(limpio.bienvenidaCompletada)
        assertFalse(limpio.recordatoriosActivos)
    }
}

class MicroserviciosPruebas {
    private val registrosApi = mockk<RegistrosApi>()
    private val agendaApi = mockk<AgendaApi>()
    private val fuente = FuenteMicroserviciosRetrofit(registrosApi, agendaApi)
    private val registro = RegistroEmocional("7", 100L, 4, Area.ESTRES, "nota")

    private fun http(codigo: Int) = HttpException(Response.error<Any>(codigo, "".toResponseBody(null)))

    @Test
    fun mapeos_registro() {
        assertEquals(RegistroDto(7L, 100L, 4, "ESTRES", "nota"), registro.aDto())
        assertNull(registro.copy(id = "loc-ab").aDto().id)
        assertEquals(
            RegistroEmocional("3", 5L, 2, Area.ANIMO, ""),
            RegistroDto(id = 3L, marcaTiempo = 5L, animo = 2, area = "XXX", nota = null).aModelo()
        )
    }

    @Test
    fun mapeos_profesionalYCita() {
        assertEquals(Profesional("1", "N", "E"), ProfesionalDto(1L, "N", "E").aModelo())
        assertEquals(
            Cita("1", "2", 9L, EstadoCita.CONFIRMADA),
            CitaDto(id = 1L, profesionalId = 2L, fechaHoraMillis = 9L, estado = "CONFIRMADA").aModelo()
        )
        assertEquals(EstadoCita.DISPONIBLE, CitaDto().aModelo().estado)
    }

    @Test
    fun listarRegistros_conviertePorModelo() = runBlocking {
        coEvery { registrosApi.listar() } returns listOf(registro.aDto())
        assertEquals(listOf(registro), fuente.listarRegistros())
    }

    @Test
    fun crearRegistro_devuelveLaVersionConElIdDelServidor() = runBlocking {
        coEvery { registrosApi.crear(any()) } returns RegistroDto(55L, 100L, 4, "ESTRES", "nota")
        val creado = fuente.crearRegistro(registro.copy(id = "loc-1"))
        assertEquals("55", creado.id)
        coVerify { registrosApi.crear(match { it.id == null && it.nota == "nota" && it.area == "ESTRES" }) }
    }

    @Test
    fun actualizarYEliminarRegistro_usanElIdNumerico() = runBlocking {
        coEvery { registrosApi.actualizar(any(), any()) } returns RegistroDto()
        coEvery { registrosApi.eliminar(any()) } just Runs
        fuente.actualizarRegistro(registro)
        fuente.eliminarRegistro("7")
        coVerify { registrosApi.actualizar(7L, registro.aDto()) }
        coVerify { registrosApi.eliminar(7L) }
    }

    @Test
    fun agenda_listaYCambiaEstadoYEliminaCitas() = runBlocking {
        coEvery { agendaApi.profesionales() } returns listOf(ProfesionalDto(1L, "N", "E"))
        coEvery { agendaApi.citas() } returns listOf(CitaDto(3L, 1L, 500L, "DISPONIBLE"))
        coEvery { agendaApi.cambiarEstado(any(), any()) } returns CitaDto(3L, 1L, 500L, "SOLICITADA")
        coEvery { agendaApi.eliminarCita(any()) } just Runs

        assertEquals(listOf(Profesional("1", "N", "E")), fuente.listarProfesionales())
        assertEquals(listOf(Cita("3", "1", 500L, EstadoCita.DISPONIBLE)), fuente.listarCitas())
        fuente.cambiarEstadoCita("3", EstadoCita.SOLICITADA)
        fuente.eliminarCita("3")
        coVerify { agendaApi.cambiarEstado(3L, CambioEstadoDto("SOLICITADA")) }
        coVerify { agendaApi.eliminarCita(3L) }
    }

    @Test
    fun idLocalNoSePuedeEnviarYSeRechazaComoErrorDelServidor() {
        for (operacion in listOf<suspend () -> Unit>(
            { fuente.eliminarRegistro("loc-1") },
            { fuente.actualizarRegistro(registro.copy(id = "loc-1")) },
            { fuente.cambiarEstadoCita("c-x", EstadoCita.SOLICITADA) },
            { fuente.eliminarCita("c-x") }
        )) {
            try {
                runBlocking { operacion() }
                fail("Debía lanzar ErrorServidor")
            } catch (e: ErrorServidor) {
                assertEquals(404, e.codigo)
            }
        }
    }

    @Test
    fun error4xxSeConvierteEnErrorServidor() {
        coEvery { agendaApi.cambiarEstado(any(), any()) } throws http(409)
        try {
            runBlocking { fuente.cambiarEstadoCita("3", EstadoCita.CONFIRMADA) }
            fail("Debía lanzar ErrorServidor")
        } catch (e: ErrorServidor) {
            assertEquals(409, e.codigo)
        }
    }

    @Test
    fun error5xxSeConvierteEnIOException() {
        coEvery { registrosApi.listar() } throws http(500)
        try {
            runBlocking { fuente.listarRegistros() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("500"))
        }
    }

    @Test
    fun errorDeRedSePropaga() {
        coEvery { registrosApi.listar() } throws IOException("sin servidor")
        try {
            runBlocking { fuente.listarRegistros() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertEquals("sin servidor", e.message)
        }
    }

    @Test
    fun fuenteNula_noHaceNadaYNoEstaHabilitada() = runBlocking {
        assertFalse(FuenteMicroserviciosNula.habilitada)
        assertTrue(fuente.habilitada)
        assertTrue(FuenteMicroserviciosNula.listarRegistros().isEmpty())
        assertTrue(FuenteMicroserviciosNula.listarCitas().isEmpty())
        assertTrue(FuenteMicroserviciosNula.listarProfesionales().isEmpty())
        assertEquals(registro, FuenteMicroserviciosNula.crearRegistro(registro))
        FuenteMicroserviciosNula.actualizarRegistro(registro)
        FuenteMicroserviciosNula.eliminarRegistro("7")
        FuenteMicroserviciosNula.cambiarEstadoCita("3", EstadoCita.SOLICITADA)
        FuenteMicroserviciosNula.eliminarCita("3")
    }
}

/** Servidor en memoria que imita registros-service y agenda-service (ids numéricos, transiciones, 404/409). */
class ServidorFalso(
    val registros: MutableList<RegistroEmocional>,
    val citas: MutableList<Cita>,
    val profesionales: MutableList<Profesional>
) : FuenteMicroservicios {
    override val habilitada = true
    var caido = false
    var agendaCaida = false
    var siguienteId = 100
    val llamadas = mutableListOf<String>()

    private fun verificarRegistros() { if (caido) throw IOException("registros-service caído") }
    private fun verificarAgenda() { if (caido || agendaCaida) throw IOException("agenda-service caído") }

    override suspend fun listarRegistros(): List<RegistroEmocional> {
        verificarRegistros(); llamadas += "listarRegistros"; return registros.toList()
    }

    override suspend fun crearRegistro(registro: RegistroEmocional): RegistroEmocional {
        verificarRegistros()
        val creado = registro.copy(id = (siguienteId++).toString())
        registros.add(creado); llamadas += "crear:${registro.id}"
        return creado
    }

    override suspend fun actualizarRegistro(registro: RegistroEmocional) {
        verificarRegistros()
        val i = registros.indexOfFirst { it.id == registro.id }
        if (i < 0) throw ErrorServidor(404, "Registro no encontrado")
        registros[i] = registro; llamadas += "actualizar:${registro.id}"
    }

    override suspend fun eliminarRegistro(id: String) {
        verificarRegistros()
        if (!registros.removeIf { it.id == id }) throw ErrorServidor(404, "Registro no encontrado")
        llamadas += "eliminar:$id"
    }

    override suspend fun listarProfesionales(): List<Profesional> {
        verificarAgenda(); return profesionales.toList()
    }

    override suspend fun listarCitas(): List<Cita> {
        verificarAgenda(); llamadas += "listarCitas"; return citas.toList()
    }

    override suspend fun cambiarEstadoCita(id: String, estado: EstadoCita) {
        verificarAgenda()
        val i = citas.indexOfFirst { it.id == id }
        if (i < 0) throw ErrorServidor(404, "Cita no encontrada")
        val actual = citas[i]
        val permitido = when (actual.estado) {
            EstadoCita.DISPONIBLE -> estado == EstadoCita.SOLICITADA
            EstadoCita.SOLICITADA -> estado == EstadoCita.CONFIRMADA || estado == EstadoCita.CANCELADA
            EstadoCita.CONFIRMADA -> estado == EstadoCita.CANCELADA
            EstadoCita.CANCELADA -> false
        }
        if (!permitido) throw ErrorServidor(409, "Transición no permitida")
        citas[i] = actual.copy(estado = estado); llamadas += "estado:$id:${estado.name}"
    }

    override suspend fun eliminarCita(id: String) {
        verificarAgenda()
        if (!citas.removeIf { it.id == id }) throw ErrorServidor(404, "Cita no encontrada")
        llamadas += "eliminarCita:$id"
    }
}

class ClimaRepositorioTest {
    private val api = mockk<OpenMeteoApi>()
    private val repo = ClimaRepositorio(api)

    @Test
    fun obtener_devuelveClimaActual() = runBlocking {
        coEvery { api.climaActual(any(), any(), any(), any()) } returns
                RespuestaClima(ClimaActualDto(temperatura = 17.5, codigo = 3))
        val clima = repo.obtener()
        assertEquals("Valparaíso", clima.ciudad)
        assertEquals(17.5, clima.temperaturaC, 0.001)
        assertEquals(3, clima.codigo)
    }

    @Test
    fun obtener_respuestaIncompletaLanzaIOException() {
        coEvery { api.climaActual(any(), any(), any(), any()) } returns RespuestaClima(null)
        try {
            runBlocking { repo.obtener() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("incompleta"))
        }
    }

    @Test
    fun obtener_propagaErroresDeRed() {
        coEvery { api.climaActual(any(), any(), any(), any()) } throws IOException("timeout")
        try {
            runBlocking { repo.obtener() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertEquals("timeout", e.message)
        }
    }
}

class FraseRepositorioTest {
    private val api = mockk<ZenQuotesApi>()
    private val almacen = AlmacenMemoria()
    private var fecha = "2026-11-25"
    private val repo = FraseRepositorio(api, almacen) { fecha }

    @Test
    fun obtener_pideLaFraseYLaGuardaEnCache() = runBlocking {
        coEvery { api.frasesDelDia() } returns listOf(FraseDto("Be kind.", "Autor"))
        assertEquals(FraseDelDia("Be kind.", "Autor"), repo.obtener())
        assertEquals("Be kind.", almacen.texto("frase_texto"))
        assertEquals("2026-11-25", almacen.texto("frase_fecha"))
    }

    @Test
    fun obtener_elMismoDiaUsaLaCacheSinLlamarALaApi() = runBlocking {
        coEvery { api.frasesDelDia() } returns listOf(FraseDto("Be kind.", "Autor"))
        repo.obtener()
        repo.obtener()
        coVerify(exactly = 1) { api.frasesDelDia() }
    }

    @Test
    fun obtener_siFallaUsaLaCacheAntigua() = runBlocking {
        coEvery { api.frasesDelDia() } returns listOf(FraseDto("Vieja frase", "Autor"))
        repo.obtener()
        fecha = "2026-11-26"
        coEvery { api.frasesDelDia() } throws IOException("sin internet")
        assertEquals("Vieja frase", repo.obtener().texto)
    }

    @Test
    fun obtener_siFallaYNoHayCacheLanzaError() {
        coEvery { api.frasesDelDia() } throws IOException("sin internet")
        try {
            runBlocking { repo.obtener() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertEquals("sin internet", e.message)
        }
    }

    @Test
    fun obtener_rechazaLaRespuestaDeLimiteDeLaApi() {
        coEvery { api.frasesDelDia() } returns
                listOf(FraseDto("Too many requests. Obtain an auth key for unlimited access.", "zenquotes.io"))
        try {
            runBlocking { repo.obtener() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertNull(almacen.texto("frase_texto"))
        }
    }

    @Test
    fun obtener_listaVaciaLanzaError() {
        coEvery { api.frasesDelDia() } returns emptyList()
        try {
            runBlocking { repo.obtener() }
            fail("Debía lanzar IOException")
        } catch (e: IOException) {
            assertTrue(true)
        }
    }
}
