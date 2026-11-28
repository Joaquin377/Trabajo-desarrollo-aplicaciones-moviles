package com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red

import com.google.gson.annotations.SerializedName


// ---------- Microservicios propios (Spring Boot) ----------
// Los nombres de campo coinciden con las entidades de registros-service y agenda-service.
// El `id` lo asigna el servidor (número); en la app se maneja como texto.


/** Entidad `Registro` de registros-service (puerto 8081). */
data class RegistroDto(
    val id: Long? = null,
    val marcaTiempo: Long? = null,
    val animo: Int = 3,
    val area: String = "ANIMO",
    val nota: String? = null
)


/** Entidad `Profesional` de agenda-service (puerto 8082). */
data class ProfesionalDto(
    val id: Long? = null,
    val nombre: String = "",
    val especialidad: String = ""
)


/** Entidad `Cita` de agenda-service (puerto 8082). */
data class CitaDto(
    val id: Long? = null,
    val profesionalId: Long? = null,
    val fechaHoraMillis: Long? = null,
    val estado: String? = null
)


/** Cuerpo de `PATCH /api/citas/{id}/estado`. */
data class CambioEstadoDto(val estado: String)


// ---------- API externa: Open-Meteo ----------


data class RespuestaClima(val current: ClimaActualDto? = null)


data class ClimaActualDto(
    @SerializedName("temperature_2m") val temperatura: Double? = null,
    @SerializedName("weather_code") val codigo: Int? = null
)


// ---------- API externa: ZenQuotes ----------


/** q = texto de la frase, a = autor (nombres definidos por ZenQuotes). */
data class FraseDto(val q: String = "", val a: String = "")
