package com.example.trabajo_desarrollo_aplicaciones_moviles.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Cita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Clima
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoApp
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCarga
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.ErrorServidor
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoSincronizacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FraseDelDia
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteClima
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteFrases
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroservicios
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.MensajeChat
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OperacionPendiente
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RegistroEmocional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RepositorioVitairos
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.TipoOperacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.DetectorSeguridad
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.MotorOrientacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.Sincronizacion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Estado de la app (offline-first): la copia local siempre manda en la interfaz y cada cambio
 * se replica, en orden y sin bloquear la UI, hacia los microservicios cuando hay servidor.
 */
class ModeloVistaApp(
    private val repo: RepositorioVitairos,
    private val remota: FuenteMicroservicios,
    private val fuenteClima: FuenteClima,
    private val fuenteFrases: FuenteFrases,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val ahora: () -> Long = { System.currentTimeMillis() },
    private val nuevoId: () -> String = { UUID.randomUUID().toString().take(6) }
) : ViewModel() {

    private val _state = MutableStateFlow(
        EstadoApp(
            sincronizacion = if (remota.habilitada) EstadoSincronizacion.SINCRONIZANDO
            else EstadoSincronizacion.LOCAL
        )
    )
    val state: StateFlow<EstadoApp> = _state.asStateFlow()

    private val candadoGuardado = Mutex()
    /** Pide una sincronización; varias peticiones seguidas se funden en una sola (CONFLATED). */
    private val senalSincronizacion = Channel<Unit>(Channel.CONFLATED)

    init {
        // Un único trabajador ejecuta las sincronizaciones, una a una y en orden.
        viewModelScope.launch(io) {
            for (senal in senalSincronizacion) ejecutarSincronizacion()
        }
        viewModelScope.launch {
            val cargado = withContext(io) { repo.cargar() }
            _state.update { conservarRemoto(cargado, it) }
            solicitarSincronizacion()
        }
        cargarClima()
        cargarFrase()
    }

    // ------------------------------------------------------------------
    //  Utilidades internas
    // ------------------------------------------------------------------

    /** Mantiene lo que no persiste el repositorio local (sincronización y APIs externas). */
    private fun conservarRemoto(nuevo: EstadoApp, previo: EstadoApp) = nuevo.copy(
        sincronizacion = previo.sincronizacion, clima = previo.clima, frase = previo.frase
    )

    private fun marcarSincronizacion(estado: EstadoSincronizacion) {
        _state.update { it.copy(sincronizacion = estado) }
    }

    private fun guardarLocal() {
        viewModelScope.launch(io) { candadoGuardado.withLock { repo.guardar(_state.value) } }
    }

    private fun modificar(block: (EstadoApp) -> EstadoApp) {
        _state.update(block)
        guardarLocal()
    }

    /** Registra un cambio para enviarlo al servidor (solo si hay servidor configurado). */
    private fun EstadoApp.conPendiente(op: OperacionPendiente): EstadoApp =
        if (remota.habilitada) copy(pendientes = Sincronizacion.agregar(pendientes, op)) else this

    private fun solicitarSincronizacion() {
        if (remota.habilitada) senalSincronizacion.trySend(Unit)
    }

    // ------------------------------------------------------------------
    //  Sincronización con los microservicios
    // ------------------------------------------------------------------

    fun reintentarSincronizacion() = solicitarSincronizacion()

    /**
     * 1) Envía, en orden, los cambios pendientes. 2) Descarga el estado del servidor (que manda).
     * Si no hay conexión, los cambios siguen guardados como pendientes y se reintentan después.
     */
    private suspend fun ejecutarSincronizacion() {
        if (!remota.habilitada) return
        marcarSincronizacion(EstadoSincronizacion.SINCRONIZANDO)
        try {
            vaciarPendientes()
            refrescarDesdeServidor()
            marcarSincronizacion(EstadoSincronizacion.SINCRONIZADO)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            marcarSincronizacion(EstadoSincronizacion.SIN_SERVIDOR)
        }
    }

    private suspend fun vaciarPendientes() {
        while (true) {
            val op = _state.value.pendientes.firstOrNull() ?: return
            try {
                withContext(io) { aplicar(op) }
            } catch (e: ErrorServidor) {
                // El servidor rechazó la operación (4xx): no tiene sentido reintentarla, se descarta.
            }
            _state.update { it.copy(pendientes = it.pendientes - op) }
            guardarLocal()
        }
    }

    private suspend fun aplicar(op: OperacionPendiente) {
        when (op.tipo) {
            TipoOperacion.REGISTRO_CREAR -> {
                val local = _state.value.registros.firstOrNull { it.id == op.id } ?: return
                val creado = remota.crearRegistro(local)
                // El servidor asigna el id definitivo: reemplaza al id local.
                _state.update { s ->
                    s.copy(registros = s.registros.map { if (it.id == op.id) creado else it })
                }
            }
            TipoOperacion.REGISTRO_ACTUALIZAR -> {
                val registro = _state.value.registros.firstOrNull { it.id == op.id } ?: return
                remota.actualizarRegistro(registro)
            }
            TipoOperacion.REGISTRO_ELIMINAR -> remota.eliminarRegistro(op.id)
            TipoOperacion.CITA_ESTADO -> remota.cambiarEstadoCita(op.id, EstadoCita.desdeNombre(op.dato))
            TipoOperacion.CITA_ELIMINAR -> remota.eliminarCita(op.id)
        }
    }

    /** Reemplaza los datos locales por los del servidor; cada servicio se consulta por separado. */
    private suspend fun refrescarDesdeServidor() {
        var completo = true
        suspend fun <T> consultar(bloque: suspend () -> T): T? = try {
            withContext(io) { bloque() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            completo = false
            null
        }

        val registros = consultar { remota.listarRegistros() }
        val profesionales = consultar { remota.listarProfesionales() }
        val citas = consultar { remota.listarCitas() }

        _state.update { s ->
            s.copy(
                registros = registros?.let { Sincronizacion.fusionarConServidor(s.registros, it) { r -> r.id } }
                    ?: s.registros,
                profesionales = if (profesionales.isNullOrEmpty()) s.profesionales else profesionales,
                citas = citas ?: s.citas
            )
        }
        guardarLocal()
        if (!completo) throw IOException("Algún microservicio no respondió")
    }

    // ------------------------------------------------------------------
    //  Ajustes
    // ------------------------------------------------------------------

    fun completarBienvenida() = modificar { it.copy(bienvenidaCompletada = true) }

    fun activarRecordatorios(on: Boolean) = modificar { it.copy(recordatoriosActivos = on) }

    fun restablecerDatosPrueba() {
        viewModelScope.launch {
            val nuevo = withContext(io) { repo.restablecer() }
            _state.update { conservarRemoto(nuevo, it) }
        }
    }

    // ------------------------------------------------------------------
    //  Registros emocionales (CRUD)
    // ------------------------------------------------------------------

    private fun hayRiesgo(animo: Int, nota: String) = animo <= 1 || DetectorSeguridad.hayRiesgo(nota)

    /** Crea un registro. Devuelve true si se debe mostrar el mensaje de seguridad. */
    fun agregarRegistro(animo: Int, area: Area, nota: String): Boolean {
        val valor = animo.coerceIn(1, 5)
        val registro = RegistroEmocional(
            id = Sincronizacion.PREFIJO_LOCAL + nuevoId(),
            marcaTiempo = ahora(),
            animo = valor, area = area, nota = nota.trim()
        )
        modificar {
            it.copy(registros = it.registros + registro)
                .conPendiente(OperacionPendiente(TipoOperacion.REGISTRO_CREAR, registro.id))
        }
        solicitarSincronizacion()
        return hayRiesgo(valor, nota)
    }

    /** Edita un registro existente. Devuelve true si se debe mostrar el mensaje de seguridad. */
    fun editarRegistro(id: String, animo: Int, area: Area, nota: String): Boolean {
        val actual = _state.value.registros.firstOrNull { it.id == id } ?: return false
        val valor = animo.coerceIn(1, 5)
        val editado = actual.copy(animo = valor, area = area, nota = nota.trim())
        modificar { s ->
            val conCambio = s.copy(registros = s.registros.map { if (it.id == id) editado else it })
            // Un registro que aún no se envió se enviará completo y actualizado: no necesita otra operación.
            if (!remota.habilitada || Sincronizacion.esLocal(id)) conCambio
            else conCambio.copy(pendientes = Sincronizacion.agregarActualizacionRegistro(conCambio.pendientes, id))
        }
        solicitarSincronizacion()
        return hayRiesgo(valor, nota)
    }

    fun eliminarRegistro(id: String) {
        if (_state.value.registros.none { it.id == id }) return
        modificar { s ->
            val sinRegistro = s.copy(
                registros = s.registros.filterNot { it.id == id },
                pendientes = Sincronizacion.sinPendientesDeRegistro(s.pendientes, id)
            )
            // Si nunca llegó al servidor, basta con quitarlo del teléfono.
            if (Sincronizacion.esLocal(id)) sinRegistro
            else sinRegistro.conPendiente(OperacionPendiente(TipoOperacion.REGISTRO_ELIMINAR, id))
        }
        solicitarSincronizacion()
    }

    // ------------------------------------------------------------------
    //  Chat de orientación
    // ------------------------------------------------------------------

    fun enviarMensaje(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val now = ahora()
        val respuesta = MotorOrientacion.responder(clean)
        val userMsg = MensajeChat("m" + nuevoId(), true, clean, now)
        val botMsg = MensajeChat(
            "m" + nuevoId(), false, respuesta.text, now + 1,
            respuesta.seguridad, respuesta.rutaSugerida, respuesta.etiquetaSugerida
        )
        modificar { it.copy(chat = it.chat + userMsg + botMsg) }
    }

    // ------------------------------------------------------------------
    //  Citas (el estado lo valida el servidor con PATCH /api/citas/{id}/estado)
    // ------------------------------------------------------------------

    private fun transicionar(id: String, desde: Set<EstadoCita>, hacia: EstadoCita) {
        val actual = _state.value.citas.firstOrNull { it.id == id && it.estado in desde } ?: return
        val nueva = actual.copy(estado = hacia)
        modificar { s ->
            s.copy(citas = s.citas.map { if (it.id == id) nueva else it })
                .conPendiente(OperacionPendiente(TipoOperacion.CITA_ESTADO, id, hacia.name))
        }
        solicitarSincronizacion()
    }

    /** Solicita un horario disponible: DISPONIBLE → SOLICITADA. */
    fun solicitarCita(a: Cita) = transicionar(a.id, setOf(EstadoCita.DISPONIBLE), EstadoCita.SOLICITADA)

    /** Solo para la demo: simula la respuesta del profesional (SOLICITADA → CONFIRMADA). */
    fun simularConfirmacion(a: Cita) = transicionar(a.id, setOf(EstadoCita.SOLICITADA), EstadoCita.CONFIRMADA)

    fun cancelarCita(a: Cita) =
        transicionar(a.id, setOf(EstadoCita.SOLICITADA, EstadoCita.CONFIRMADA), EstadoCita.CANCELADA)

    /** Elimina una cita cancelada (DELETE /api/citas/{id}); desaparece de la agenda. */
    fun eliminarCita(a: Cita) {
        _state.value.citas.firstOrNull { it.id == a.id && it.estado == EstadoCita.CANCELADA } ?: return
        modificar { s ->
            s.copy(
                citas = s.citas.filterNot { it.id == a.id },
                pendientes = Sincronizacion.sinPendientesDeCita(s.pendientes, a.id)
            ).conPendiente(OperacionPendiente(TipoOperacion.CITA_ELIMINAR, a.id))
        }
        solicitarSincronizacion()
    }

    // ------------------------------------------------------------------
    //  APIs externas (Open-Meteo y ZenQuotes)
    // ------------------------------------------------------------------

    fun cargarClima() {
        _state.update { it.copy(clima = EstadoCarga.Cargando) }
        viewModelScope.launch {
            val resultado: EstadoCarga<Clima> = try {
                EstadoCarga.Exito(withContext(io) { fuenteClima.obtener() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EstadoCarga.Error("No se pudo obtener el clima. Revisa tu conexión.")
            }
            _state.update { it.copy(clima = resultado) }
        }
    }

    fun cargarFrase() {
        _state.update { it.copy(frase = EstadoCarga.Cargando) }
        viewModelScope.launch {
            val resultado: EstadoCarga<FraseDelDia> = try {
                EstadoCarga.Exito(withContext(io) { fuenteFrases.obtener() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EstadoCarga.Error("No se pudo obtener la frase del día.")
            }
            _state.update { it.copy(frase = resultado) }
        }
    }
}
