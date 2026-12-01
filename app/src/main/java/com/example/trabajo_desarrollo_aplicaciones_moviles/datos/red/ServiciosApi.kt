package com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** registros-service (puerto 8081): CRUD de registros emocionales. */
interface RegistrosApi {
    @GET("api/registros")
    suspend fun listar(): List<RegistroDto>

    @POST("api/registros")
    suspend fun crear(@Body registro: RegistroDto): RegistroDto

    @PUT("api/registros/{id}")
    suspend fun actualizar(@Path("id") id: Long, @Body registro: RegistroDto): RegistroDto

    @DELETE("api/registros/{id}")
    suspend fun eliminar(@Path("id") id: Long)
}

/** agenda-service (puerto 8082): profesionales y citas. */
interface AgendaApi {
    @GET("api/profesionales")
    suspend fun profesionales(): List<ProfesionalDto>

    @GET("api/citas")
    suspend fun citas(): List<CitaDto>

    @PATCH("api/citas/{id}/estado")
    suspend fun cambiarEstado(@Path("id") id: Long, @Body cambio: CambioEstadoDto): CitaDto

    @DELETE("api/citas/{id}")
    suspend fun eliminarCita(@Path("id") id: Long)
}

/** API externa: clima actual (https://open-meteo.com). No requiere API key. */
interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun climaActual(
        @Query("latitude") latitud: Double,
        @Query("longitude") longitud: Double,
        @Query("current") campos: String,
        @Query("timezone") zonaHoraria: String
    ): RespuestaClima
}

/** API externa: frase del día (https://zenquotes.io). Capa gratuita sin API key. */
interface ZenQuotesApi {
    @GET("api/today")
    suspend fun frasesDelDia(): List<FraseDto>
}
