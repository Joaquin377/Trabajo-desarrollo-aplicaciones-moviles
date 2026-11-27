package com.example.trabajo_desarrollo_aplicaciones_moviles.datos

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Persistencia local de la app (datos sintéticos + almacén clave-valor).
 * Los microservicios se acceden por separado mediante [FuenteMicroservicios];
 * la app siempre funciona con esta copia local, incluso sin servidor.
 */
interface RepositorioVitairos {
    fun cargar(): EstadoApp
    fun guardar(state: EstadoApp)
    fun restablecer(): EstadoApp
}

class RepositorioLocal(
    private val almacen: Almacen,
    private val datasetJson: () -> String,
    private val ahora: () -> Long = { System.currentTimeMillis() }
) : RepositorioVitairos {

    override fun cargar(): EstadoApp {
        val ds = JSONObject(datasetJson())
        if (!almacen.contiene(K_ENTRIES)) sembrar(ds)
        return EstadoApp(
            cargado = true,
            bienvenidaCompletada = almacen.booleano(K_ONBOARDING, false),
            recordatoriosActivos = almacen.booleano(K_REMINDERS, false),
            registros = leerRegistros(almacen.texto(K_ENTRIES) ?: "[]"),
            citas = leerCitas(almacen.texto(K_APPTS) ?: "[]"),
            chat = leerChat(almacen.texto(K_CHAT) ?: "[]"),
            pendientes = leerPendientes(almacen.texto(K_PENDING) ?: "[]"),
            profesionales = leerProfesionales(ds),
            recursos = leerRecursos(ds)
        )
    }

    override fun guardar(state: EstadoApp) {
        almacen.guardar(
            textos = mapOf(
                K_ENTRIES to registrosJson(state.registros),
                K_APPTS to citasJson(state.citas),
                K_CHAT to chatJson(state.chat),
                K_PENDING to pendientesJson(state.pendientes)
            ),
            booleanos = mapOf(
                K_ONBOARDING to state.bienvenidaCompletada,
                K_REMINDERS to state.recordatoriosActivos
            )
        )
    }

    override fun restablecer(): EstadoApp {
        val onboarding = almacen.booleano(K_ONBOARDING, false)
        almacen.limpiar()
        almacen.guardar(booleanos = mapOf(K_ONBOARDING to onboarding))
        return cargar()
    }

    // ---------- sembrar ----------
    private fun sembrar(ds: JSONObject) {
        val now = ahora()
        val dayMs = 24L * 60 * 60 * 1000
        val midnight = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val registros = ds.getJSONArray("registros").let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
                RegistroEmocional(
                    id = o.getString("id"),
                    marcaTiempo = now - o.getInt("diasAtras") * dayMs,
                    animo = o.getInt("animo"),
                    area = Area.desdeNombre(o.getString("dominio")),
                    nota = o.optString("nota", "")
                )
            }
        }
        val appts = ds.getJSONArray("citas").let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
                Cita(
                    id = o.getString("id"),
                    profesionalId = o.getString("profesionalId"),
                    fechaHoraMillis = midnight + o.getInt("diasDesde") * dayMs + o.getInt("hora") * 3_600_000L,
                    estado = EstadoCita.desdeNombre(o.getString("estado"))
                )
            }
        }
        almacen.guardar(
            textos = mapOf(
                K_ENTRIES to registrosJson(registros),
                K_APPTS to citasJson(appts),
                K_CHAT to "[]"
            )
        )
    }

    // ---------- JSON ----------
    private fun registrosJson(list: List<RegistroEmocional>) = JSONArray().also { a ->
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("ts", it.marcaTiempo).put("animo", it.animo)
                .put("area", it.area.name).put("nota", it.nota))
        }
    }.toString()

    private fun leerRegistros(s: String): List<RegistroEmocional> = JSONArray(s).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            RegistroEmocional(it.getString("id"), it.getLong("ts"), it.getInt("animo"),
                Area.desdeNombre(it.getString("area")), it.optString("nota", ""))
        }
    }

    private fun citasJson(list: List<Cita>) = JSONArray().also { a ->
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("prof", it.profesionalId)
                .put("slot", it.fechaHoraMillis).put("estado", it.estado.name))
        }
    }.toString()

    private fun leerCitas(s: String): List<Cita> = JSONArray(s).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Cita(it.getString("id"), it.getString("prof"), it.getLong("slot"),
                EstadoCita.desdeNombre(it.getString("estado")))
        }
    }

    private fun chatJson(list: List<MensajeChat>) = JSONArray().also { a ->
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("user", it.delUsuario).put("text", it.text)
                .put("ts", it.marcaTiempo).put("seguridad", it.seguridad)
                .put("route", it.rutaSugerida ?: "").put("label", it.etiquetaSugerida ?: ""))
        }
    }.toString()

    private fun leerChat(s: String): List<MensajeChat> = JSONArray(s).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            MensajeChat(it.getString("id"), it.getBoolean("user"), it.getString("text"),
                it.getLong("ts"), it.optBoolean("seguridad", false),
                it.optString("route", "").ifEmpty { null }, it.optString("label", "").ifEmpty { null })
        }
    }

    private fun pendientesJson(list: List<OperacionPendiente>) = JSONArray().also { a ->
        list.forEach {
            a.put(JSONObject().put("tipo", it.tipo.name).put("id", it.id).put("dato", it.dato))
        }
    }.toString()

    private fun leerPendientes(s: String): List<OperacionPendiente> = JSONArray(s).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull {
            val tipo = TipoOperacion.entries.firstOrNull { t -> t.name == it.optString("tipo") }
            tipo?.let { t -> OperacionPendiente(t, it.getString("id"), it.optString("dato", "")) }
        }
    }

    private fun leerProfesionales(ds: JSONObject): List<Profesional> =
        ds.getJSONArray("profesionales").let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                Profesional(it.getString("id"), it.getString("nombre"), it.getString("especialidad"))
            }
        }

    private fun leerRecursos(ds: JSONObject): List<Recurso> =
        ds.getJSONArray("recursos").let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                Recurso(it.getString("id"), it.getString("titulo"), it.getString("descripcion"),
                    it.optString("contenido", ""), it.optString("url", ""))
            }
        }

    private companion object {
        const val K_ENTRIES = "registros"
        const val K_APPTS = "citas"
        const val K_CHAT = "chat"
        const val K_ONBOARDING = "onboarding"
        const val K_REMINDERS = "reminders"
        const val K_PENDING = "pendientes"
    }
}
