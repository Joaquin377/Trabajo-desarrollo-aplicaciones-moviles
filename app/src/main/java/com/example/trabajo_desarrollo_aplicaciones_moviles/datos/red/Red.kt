package com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** Construcción de los clientes Retrofit (microservicios propios y APIs externas). */
object Red {
    const val URL_OPEN_METEO = "https://api.open-meteo.com/"
    const val URL_ZENQUOTES = "https://zenquotes.io/"

    private val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private fun retrofit(urlBase: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(urlBase)
            .client(cliente)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    fun registrosApi(urlBase: String): RegistrosApi = retrofit(urlBase).create(RegistrosApi::class.java)
    fun agendaApi(urlBase: String): AgendaApi = retrofit(urlBase).create(AgendaApi::class.java)
    fun openMeteoApi(): OpenMeteoApi = retrofit(URL_OPEN_METEO).create(OpenMeteoApi::class.java)
    fun zenQuotesApi(): ZenQuotesApi = retrofit(URL_ZENQUOTES).create(ZenQuotesApi::class.java)
}
