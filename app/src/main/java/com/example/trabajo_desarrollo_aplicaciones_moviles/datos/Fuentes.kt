package com.example.trabajo_desarrollo_aplicaciones_moviles.datos


import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.AgendaApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.CambioEstadoDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.OpenMeteoApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.RegistrosApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.ZenQuotesApi
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.aDto
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.aModelo
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException


// =====================================================================
//  Microservicios propios (Spring Boot):
//    registros-service (8081) y agenda-service (8082)
// =====================================================================


/** El servidor respondió con un error 4xx: la operación fue rechazada y reintentarla no sirve. */
class ErrorServidor(val codigo: Int, mensaje: String) : Exception(mensaje)


interface FuenteMicroservicios {
    /** false cuando no hay servidor configurado (modo solo local). */
    val habilitada: Boolean


    suspend fun listarRegistros(): List<RegistroEmocional>


    /** Crea el registro y devuelve la versión guardada, con el id asignado por el servidor. */
    suspend fun crearRegistro(registro: RegistroEmocional): RegistroEmocional
    suspend fun actualizarRegistro(registro: RegistroEmocional)
    suspend fun eliminarRegistro(id: String)


    suspend fun listarProfesionales(): List<Profesional>
    suspend fun listarCitas(): List<Cita>
    suspend fun cambiarEstadoCita(id: String, estado: EstadoCita)
    suspend fun eliminarCita(id: String)
}


class FuenteMicroserviciosRetrofit(
    private val registros: RegistrosApi,
    private val agenda: AgendaApi
) : FuenteMicroservicios {
    override val habilitada: Boolean = true


    /** Traduce los errores HTTP: 4xx = rechazada (ErrorServidor), 5xx = servidor caído (IOException). */
    private suspend fun <T> llamar(bloque: suspend () -> T): T = try {
        bloque()
    } catch (e: HttpException) {
        if (e.code() in 400..499) throw ErrorServidor(e.code(), "El servidor rechazó la operación (${e.code()})")
        throw IOException("El servidor respondió ${e.code()}")
    }


    /** Solo los ids numéricos existen en el servidor. */
    private fun idServidor(id: String): Long =
        id.toLongOrNull() ?: throw ErrorServidor(404, "El elemento $id aún no existe en el servidor")


    override suspend fun listarRegistros() = llamar { registros.listar() }.map { it.aModelo() }


    override suspend fun crearRegistro(registro: RegistroEmocional): RegistroEmocional =
        llamar { registros.crear(registro.aDto().copy(id = null)) }.aModelo()


    override suspend fun actualizarRegistro(registro: RegistroEmocional) {
        val id = idServidor(registro.id)
        llamar { registros.actualizar(id, registro.aDto()) }
    }


    override suspend fun eliminarRegistro(id: String) {
        val idNumerico = idServidor(id)
        llamar { registros.eliminar(idNumerico) }
    }


    override suspend fun listarProfesionales() = llamar { agenda.profesionales() }.map { it.aModelo() }


    override suspend fun listarCitas() = llamar { agenda.citas() }.map { it.aModelo() }


    override suspend fun cambiarEstadoCita(id: String, estado: EstadoCita) {
        val idNumerico = idServidor(id)
        llamar { agenda.cambiarEstado(idNumerico, CambioEstadoDto(estado.name)) }
    }


    override suspend fun eliminarCita(id: String) {
        val idNumerico = idServidor(id)
        llamar { agenda.eliminarCita(idNumerico) }
    }
}


/** Implementación nula: se usa cuando no hay URL de servidor válida. */
object FuenteMicroserviciosNula : FuenteMicroservicios {
    override val habilitada: Boolean = false
    override suspend fun listarRegistros() = emptyList<RegistroEmocional>()
    override suspend fun crearRegistro(registro: RegistroEmocional) = registro
    override suspend fun actualizarRegistro(registro: RegistroEmocional) = Unit
    override suspend fun eliminarRegistro(id: String) = Unit
    override suspend fun listarProfesionales() = emptyList<Profesional>()
    override suspend fun listarCitas() = emptyList<Cita>()
    override suspend fun cambiarEstadoCita(id: String, estado: EstadoCita) = Unit
    override suspend fun eliminarCita(id: String) = Unit
}


// =====================================================================
//  API externa 1: clima (Open-Meteo)
// =====================================================================


interface FuenteClima {
    /** Lanza una excepción si no se puede obtener el clima. */
    suspend fun obtener(): Clima
}


class ClimaRepositorio(
    private val api: OpenMeteoApi,
    private val ciudad: String = "Valparaíso",
    private val latitud: Double = -33.0472,
    private val longitud: Double = -71.6127
) : FuenteClima {
    override suspend fun obtener(): Clima {
        val actual = api.climaActual(latitud, longitud, "temperature_2m,weather_code", "auto").current
        val temperatura = actual?.temperatura
        val codigo = actual?.codigo
        if (temperatura == null || codigo == null) throw IOException("Respuesta de clima incompleta")
        return Clima(ciudad, temperatura, codigo)
    }
}


// =====================================================================
//  API externa 2: frase del día (ZenQuotes) con caché local
// =====================================================================


interface FuenteFrases {
    /** Lanza una excepción si no hay frase disponible (ni en caché). */
    suspend fun obtener(): FraseDelDia
}


class FraseRepositorio(
    private val api: ZenQuotesApi,
    private val almacen: Almacen,
    private val hoy: () -> String
) : FuenteFrases {


    override suspend fun obtener(): FraseDelDia {
        val cache = leerCache()
        if (cache != null && almacen.texto(K_FECHA) == hoy()) return cache
        return try {
            val dto = api.frasesDelDia().firstOrNull() ?: throw IOException("Sin frase")
            // ZenQuotes responde con un "autor" especial cuando se supera el límite de peticiones.
            if (dto.q.isBlank() || dto.a.equals(AUTOR_LIMITE, ignoreCase = true)) {
                throw IOException("Frase no disponible (límite de la API)")
            }
            val frase = FraseDelDia(dto.q.trim(), dto.a.trim())
            almacen.guardar(textos = mapOf(K_TEXTO to frase.texto, K_AUTOR to frase.autor, K_FECHA to hoy()))
            frase
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cache ?: throw e
        }
    }


    private fun leerCache(): FraseDelDia? {
        val texto = almacen.texto(K_TEXTO) ?: return null
        return FraseDelDia(texto, almacen.texto(K_AUTOR) ?: "")
    }


    private companion object {
        const val K_TEXTO = "frase_texto"
        const val K_AUTOR = "frase_autor"
        const val K_FECHA = "frase_fecha"
        const val AUTOR_LIMITE = "zenquotes.io"
    }
}

