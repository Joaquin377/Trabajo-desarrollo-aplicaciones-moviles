package com.example.trabajo_desarrollo_aplicaciones_moviles

import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Cita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Clima
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoApp
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCarga
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoSincronizacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FraseDelDia
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteClima
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteFrases
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroservicios
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroserviciosNula
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OperacionPendiente
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Profesional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RegistroEmocional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RepositorioVitairos
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.TipoOperacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.MotorOrientacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.ModeloVistaApp
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ModeloVistaAppTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = mockk<RepositorioVitairos>(relaxed = true)
    private val clima = mockk<FuenteClima>()
    private val frases = mockk<FuenteFrases>()
    private var contador = 0

    private val r1 = RegistroEmocional("1", 1_000L, 4, Area.SUENO, "bien")
    private val r2 = RegistroEmocional("2", 2_000L, 3, Area.ESTRES, "")
    private val prof = Profesional("1", "Prof. Ficticia", "Psicología")
    private val libre = Cita("1", "1", 9_000L, EstadoCita.DISPONIBLE)
    private val estadoInicial = EstadoApp(
        cargado = true,
        registros = listOf(r1, r2),
        citas = listOf(libre),
        profesionales = listOf(prof)
    )

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
        every { repo.cargar() } returns estadoInicial
        every { repo.restablecer() } returns estadoInicial.copy(registros = listOf(r1))
        coEvery { clima.obtener() } returns Clima("Valparaíso", 17.0, 3)
        coEvery { frases.obtener() } returns FraseDelDia("Be kind.", "Autor")
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun crearVm(remota: FuenteMicroservicios = FuenteMicroserviciosNula) = ModeloVistaApp(
        repo, remota, clima, frases,
        io = dispatcher, ahora = { 5_000L }, nuevoId = { "id${contador++}" }
    )

    /** Servidor en memoria con los mismos datos que el teléfono. */
    private fun servidor() = ServidorFalso(
        registros = mutableListOf(r1, r2),
        citas = mutableListOf(libre),
        profesionales = mutableListOf(prof)
    )

    // =================== sin servidor (modo local) ===================

    @Test
    fun alIniciar_cargaLosDatosLocalesYQuedaEnModoLocal() {
        val vm = crearVm()
        val s = vm.state.value
        assertTrue(s.cargado)
        assertEquals(2, s.registros.size)
        assertEquals(EstadoSincronizacion.LOCAL, s.sincronizacion)
    }

    @Test
    fun agregarRegistro_loAgregaConIdLocalYLoGuarda() {
        val vm = crearVm()
        val riesgo = vm.agregarRegistro(4, Area.ANIMO, "  buen día ")
        assertFalse(riesgo)
        val nuevo = vm.state.value.registros.last()
        assertEquals("loc-id0", nuevo.id)
        assertEquals("buen día", nuevo.nota)
        assertEquals(5_000L, nuevo.marcaTiempo)
        verify { repo.guardar(match { s -> s.registros.any { it.id == "loc-id0" } }) }
    }

    @Test
    fun sinServidor_noSeAcumulanOperacionesPendientes() {
        val vm = crearVm()
        vm.agregarRegistro(3, Area.ANIMO, "local")
        vm.editarRegistro("1", 2, Area.ANIMO, "x")
        vm.eliminarRegistro("2")
        vm.solicitarCita(libre)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertEquals(EstadoSincronizacion.LOCAL, vm.state.value.sincronizacion)
    }

    @Test
    fun agregarRegistro_animoMuyBajoOTextoDeRiesgoActivaSeguridad() {
        val vm = crearVm()
        assertTrue(vm.agregarRegistro(1, Area.ANIMO, ""))
        assertTrue(vm.agregarRegistro(4, Area.ANIMO, "quiero quitarme la vida"))
    }

    @Test
    fun agregarRegistro_limitaElAnimoEntre1Y5() {
        val vm = crearVm()
        vm.agregarRegistro(9, Area.ANIMO, "")
        vm.agregarRegistro(-3, Area.ANIMO, "")
        assertEquals(listOf(5, 1), vm.state.value.registros.takeLast(2).map { it.animo })
    }

    @Test
    fun editarRegistro_actualizaLosCamposYConservaLaFecha() {
        val vm = crearVm()
        val riesgo = vm.editarRegistro("1", 5, Area.ENERGIA, " nueva ")
        assertFalse(riesgo)
        val editado = vm.state.value.registros.first { it.id == "1" }
        assertEquals(5, editado.animo)
        assertEquals(Area.ENERGIA, editado.area)
        assertEquals("nueva", editado.nota)
        assertEquals(1_000L, editado.marcaTiempo)
        assertEquals(2, vm.state.value.registros.size)
    }

    @Test
    fun editarRegistro_conTextoDeRiesgoActivaSeguridad() {
        assertTrue(crearVm().editarRegistro("1", 4, Area.ANIMO, "no quiero vivir"))
    }

    @Test
    fun editarRegistro_idInexistenteNoCambiaNada() {
        val vm = crearVm()
        assertFalse(vm.editarRegistro("zzz", 2, Area.ANIMO, "x"))
        assertEquals(estadoInicial.registros, vm.state.value.registros)
    }

    @Test
    fun eliminarRegistro_loQuitaYUnIdInexistenteNoHaceNada() {
        val vm = crearVm()
        vm.eliminarRegistro("zzz")
        assertEquals(2, vm.state.value.registros.size)
        vm.eliminarRegistro("1")
        assertEquals(listOf("2"), vm.state.value.registros.map { it.id })
    }

    @Test
    fun enviarMensaje_vacioSeIgnora() {
        val vm = crearVm()
        vm.enviarMensaje("   ")
        assertTrue(vm.state.value.chat.isEmpty())
    }

    @Test
    fun enviarMensaje_agregaMensajeDelUsuarioYRespuesta() {
        val vm = crearVm()
        vm.enviarMensaje(" Quiero agendar una cita ")
        val chat = vm.state.value.chat
        assertEquals(2, chat.size)
        assertTrue(chat[0].delUsuario)
        assertEquals("Quiero agendar una cita", chat[0].text)
        assertFalse(chat[1].delUsuario)
        assertEquals("agenda", chat[1].rutaSugerida)
    }

    @Test
    fun enviarMensaje_conRiesgoMarcaLaRespuestaDeSeguridad() {
        val vm = crearVm()
        vm.enviarMensaje("quiero morir")
        val respuesta = vm.state.value.chat.last()
        assertTrue(respuesta.seguridad)
        assertEquals(MotorOrientacion.TEXTO_SEGURIDAD, respuesta.text)
    }

    @Test
    fun citas_flujoCompletoSolicitarConfirmarCancelarEliminar() {
        val vm = crearVm()
        fun estado() = vm.state.value.citas.first { it.id == "1" }.estado

        vm.solicitarCita(libre)
        assertEquals(EstadoCita.SOLICITADA, estado())
        vm.simularConfirmacion(libre)
        assertEquals(EstadoCita.CONFIRMADA, estado())
        vm.cancelarCita(libre)
        assertEquals(EstadoCita.CANCELADA, estado())
        vm.eliminarCita(libre)
        assertTrue(vm.state.value.citas.isEmpty())
    }

    @Test
    fun citas_transicionesInvalidasNoHacenNada() {
        val vm = crearVm()
        vm.simularConfirmacion(libre)      // no está solicitada
        vm.cancelarCita(libre)             // no está solicitada ni confirmada
        vm.eliminarCita(libre)             // no está cancelada
        assertEquals(EstadoCita.DISPONIBLE, vm.state.value.citas.first().estado)
        vm.solicitarCita(libre)
        vm.solicitarCita(libre)            // ya no está disponible
        assertEquals(EstadoCita.SOLICITADA, vm.state.value.citas.first().estado)
    }

    @Test
    fun completarBienvenidaYRecordatorios_actualizanElEstado() {
        val vm = crearVm()
        vm.completarBienvenida()
        vm.activarRecordatorios(true)
        assertTrue(vm.state.value.bienvenidaCompletada)
        assertTrue(vm.state.value.recordatoriosActivos)
        vm.activarRecordatorios(false)
        assertFalse(vm.state.value.recordatoriosActivos)
    }

    @Test
    fun restablecerDatosPrueba_cargaElEstadoRestablecido() {
        val vm = crearVm()
        vm.restablecerDatosPrueba()
        assertEquals(1, vm.state.value.registros.size)
        verify { repo.restablecer() }
    }

    // =================== APIs externas ===================

    @Test
    fun clima_seCargaAlIniciar() {
        val c = crearVm().state.value.clima
        assertTrue(c is EstadoCarga.Exito<*>)
        assertEquals(17.0, (c as EstadoCarga.Exito<Clima>).dato.temperaturaC, 0.001)
    }

    @Test
    fun clima_conErrorMuestraMensajeYSePuedeReintentar() {
        coEvery { clima.obtener() } throws IOException("sin red")
        val vm = crearVm()
        assertTrue(vm.state.value.clima is EstadoCarga.Error)

        coEvery { clima.obtener() } returns Clima("Valparaíso", 20.0, 0)
        vm.cargarClima()
        assertTrue(vm.state.value.clima is EstadoCarga.Exito<*>)
    }

    @Test
    fun frase_seCargaYTambienManejaErrores() {
        val vm = crearVm()
        assertEquals(EstadoCarga.Exito(FraseDelDia("Be kind.", "Autor")), vm.state.value.frase)

        coEvery { frases.obtener() } throws IOException("sin red")
        vm.cargarFrase()
        assertTrue(vm.state.value.frase is EstadoCarga.Error)
    }

    // =================== con microservicios ===================

    @Test
    fun conServidor_alIniciarDescargaLosDatosDelServidor() {
        val srv = servidor()
        srv.registros.clear()
        srv.registros.add(RegistroEmocional("9", 3_000L, 5, Area.RELACIONES, "del servidor"))
        srv.profesionales.add(Profesional("2", "Otro prof", "Esp"))
        val vm = crearVm(srv)
        val s = vm.state.value
        assertEquals(EstadoSincronizacion.SINCRONIZADO, s.sincronizacion)
        // el servidor manda: los registros del teléfono que ya no existen allá desaparecen
        assertEquals(listOf("9"), s.registros.map { it.id })
        assertEquals(2, s.profesionales.size)
        assertEquals(1, s.citas.size)
    }

    @Test
    fun conServidor_crearRegistroLoEnviaYAdoptaElIdDelServidor() {
        val srv = servidor()
        val vm = crearVm(srv)
        vm.agregarRegistro(4, Area.ANIMO, "hola")
        val ids = vm.state.value.registros.map { it.id }
        assertTrue("100" in ids)
        assertTrue(ids.none { it.startsWith("loc-") })
        assertEquals("hola", srv.registros.first { it.id == "100" }.nota)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertEquals(EstadoSincronizacion.SINCRONIZADO, vm.state.value.sincronizacion)
    }

    @Test
    fun conServidor_editarYEliminarRegistroSeReplicanEnElServidor() {
        val srv = servidor()
        val vm = crearVm(srv)
        vm.editarRegistro("1", 2, Area.ESTRES, "cambio")
        vm.eliminarRegistro("2")
        assertEquals(2, srv.registros.first { it.id == "1" }.animo)
        assertEquals("cambio", srv.registros.first { it.id == "1" }.nota)
        assertTrue(srv.registros.none { it.id == "2" })
        assertEquals(srv.registros.map { it.id }, vm.state.value.registros.map { it.id })
        assertTrue(vm.state.value.pendientes.isEmpty())
    }

    @Test
    fun conServidor_citasSolicitarConfirmarCancelarEliminar() {
        val srv = servidor()
        val vm = crearVm(srv)
        vm.solicitarCita(libre)
        assertEquals(EstadoCita.SOLICITADA, srv.citas.first().estado)
        vm.simularConfirmacion(libre)
        assertEquals(EstadoCita.CONFIRMADA, srv.citas.first().estado)
        vm.cancelarCita(libre)
        assertEquals(EstadoCita.CANCELADA, srv.citas.first().estado)
        vm.eliminarCita(libre)
        assertTrue(srv.citas.isEmpty())
        assertTrue(vm.state.value.citas.isEmpty())
        assertEquals(EstadoSincronizacion.SINCRONIZADO, vm.state.value.sincronizacion)
    }

    @Test
    fun conServidor_siEstaCaidoAlIniciarSeUsanLosDatosLocales() {
        val srv = servidor().also { it.caido = true }
        val vm = crearVm(srv)
        assertEquals(EstadoSincronizacion.SIN_SERVIDOR, vm.state.value.sincronizacion)
        assertEquals(2, vm.state.value.registros.size)
    }

    @Test
    fun sinConexion_losCambiosQuedanPendientesYSeEnvianAlVolver() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.caido = true

        vm.agregarRegistro(4, Area.ANIMO, "offline")
        vm.editarRegistro("1", 1, Area.ANIMO, "editado offline")
        vm.eliminarRegistro("2")
        vm.solicitarCita(libre)

        assertEquals(EstadoSincronizacion.SIN_SERVIDOR, vm.state.value.sincronizacion)
        assertEquals(4, vm.state.value.pendientes.size)
        assertTrue(vm.state.value.registros.any { it.id == "loc-id0" })
        verify { repo.guardar(match { it.pendientes.size == 4 }) } // se guardan en el teléfono

        srv.caido = false
        vm.reintentarSincronizacion()

        assertEquals(EstadoSincronizacion.SINCRONIZADO, vm.state.value.sincronizacion)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertEquals("offline", srv.registros.first { it.id == "100" }.nota)
        assertEquals("editado offline", srv.registros.first { it.id == "1" }.nota)
        assertTrue(srv.registros.none { it.id == "2" })
        assertEquals(EstadoCita.SOLICITADA, srv.citas.first().estado)
        assertEquals(srv.registros.map { it.id }.toSet(), vm.state.value.registros.map { it.id }.toSet())
    }

    @Test
    fun sinConexion_editarVariasVecesUnRegistroGeneraUnaSolaActualizacion() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.caido = true
        vm.editarRegistro("1", 2, Area.ANIMO, "a")
        vm.editarRegistro("1", 3, Area.ANIMO, "b")
        assertEquals(1, vm.state.value.pendientes.size)
        srv.caido = false
        vm.reintentarSincronizacion()
        assertEquals("b", srv.registros.first { it.id == "1" }.nota)
        assertEquals(1, srv.llamadas.count { it == "actualizar:1" })
    }

    @Test
    fun sinConexion_unRegistroCreadoYEliminadoAntesDeEnviarseNuncaLlegaAlServidor() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.caido = true
        vm.agregarRegistro(3, Area.ANIMO, "efímero")
        vm.eliminarRegistro("loc-id0")
        assertTrue(vm.state.value.pendientes.isEmpty())
        srv.caido = false
        vm.reintentarSincronizacion()
        assertEquals(2, srv.registros.size)
        assertTrue(srv.llamadas.none { it.startsWith("crear:") })
    }

    @Test
    fun sinConexion_editarUnRegistroNoEnviadoNoAgregaOtraOperacion() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.caido = true
        vm.agregarRegistro(3, Area.ANIMO, "original")
        vm.editarRegistro("loc-id0", 5, Area.ESTRES, "corregido")
        assertEquals(1, vm.state.value.pendientes.size)
        srv.caido = false
        vm.reintentarSincronizacion()
        val enServidor = srv.registros.first { it.id == "100" }
        assertEquals("corregido", enServidor.nota)
        assertEquals(5, enServidor.animo)
    }

    @Test
    fun conServidor_unaOperacionRechazadaPorElServidorSeDescartaYSeReconcilia() {
        val srv = servidor()
        val vm = crearVm(srv)
        // otra persona ya tomó el horario: el servidor lo tiene SOLICITADA y rechaza con 409
        srv.citas[0] = libre.copy(estado = EstadoCita.SOLICITADA)
        vm.solicitarCita(libre)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertEquals(EstadoSincronizacion.SINCRONIZADO, vm.state.value.sincronizacion)
        assertEquals(EstadoCita.SOLICITADA, vm.state.value.citas.first().estado)
    }

    @Test
    fun conServidor_citaInexistenteEnElServidorSeDescartaConUn404() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.citas.clear()
        vm.solicitarCita(libre)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertTrue(vm.state.value.citas.isEmpty())
    }

    @Test
    fun conServidor_siSoloCaeLaAgendaLosRegistrosIgualSeSincronizan() {
        val srv = servidor()
        val vm = crearVm(srv)
        srv.agendaCaida = true
        vm.agregarRegistro(4, Area.ANIMO, "con agenda caída")
        assertEquals(EstadoSincronizacion.SIN_SERVIDOR, vm.state.value.sincronizacion)
        assertTrue(srv.registros.any { it.nota == "con agenda caída" })
        assertEquals(1, vm.state.value.citas.size) // la agenda local se conserva
    }

    @Test
    fun conServidor_reintentarRecuperaLaConexion() {
        val srv = servidor().also { it.caido = true }
        val vm = crearVm(srv)
        assertEquals(EstadoSincronizacion.SIN_SERVIDOR, vm.state.value.sincronizacion)
        srv.caido = false
        vm.reintentarSincronizacion()
        assertEquals(EstadoSincronizacion.SINCRONIZADO, vm.state.value.sincronizacion)
    }

    @Test
    fun conServidor_losPendientesGuardadosSeEnvianAlAbrirLaApp() {
        // la app se cerró con un registro sin enviar
        val pendiente = RegistroEmocional("loc-abc", 4_000L, 3, Area.ANIMO, "guardado")
        every { repo.cargar() } returns estadoInicial.copy(
            registros = estadoInicial.registros + pendiente,
            pendientes = listOf(
                OperacionPendiente(TipoOperacion.REGISTRO_CREAR, "loc-abc")
            )
        )
        val srv = servidor()
        val vm = crearVm(srv)
        assertEquals("guardado", srv.registros.first { it.id == "100" }.nota)
        assertTrue(vm.state.value.pendientes.isEmpty())
        assertTrue(vm.state.value.registros.none { it.id == "loc-abc" })
    }
}
