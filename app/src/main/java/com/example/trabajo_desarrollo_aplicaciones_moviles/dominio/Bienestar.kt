package com.example.trabajo_desarrollo_aplicaciones_moviles.dominio


data class DescripcionClima(val texto: String, val emoji: String)


/**
 * Lógica pura que traduce el clima (códigos WMO de Open-Meteo) a una descripción
 * y a un mensaje de bienestar general. No es una recomendación médica.
 */
object Bienestar {


    const val AVISO = "Sugerencia general de autocuidado, no es una recomendación médica."


    fun describir(codigo: Int): DescripcionClima = when (codigo) {
        0 -> DescripcionClima("Despejado", "☀️")
        1, 2 -> DescripcionClima("Parcialmente nublado", "🌤️")
        3 -> DescripcionClima("Nublado", "☁️")
        45, 48 -> DescripcionClima("Neblina", "🌫️")
        in 51..57 -> DescripcionClima("Llovizna", "🌦️")
        in 61..67, in 80..82 -> DescripcionClima("Lluvia", "🌧️")
        in 71..77, 85, 86 -> DescripcionClima("Nieve", "❄️")
        in 95..99 -> DescripcionClima("Tormenta", "⛈️")
        else -> DescripcionClima("Condición variable", "🌡️")
    }


    /** true si hay precipitación o tormenta. */
    fun hayPrecipitacion(codigo: Int): Boolean =
        codigo in 51..67 || codigo in 71..77 || codigo in 80..86 || codigo in 95..99


    fun mensaje(codigo: Int, temperaturaC: Double): String = when {
        hayPrecipitacion(codigo) ->
            "Día para abrigarse y hacer una pausa: una infusión, música tranquila o unos minutos de respiración pueden ayudarte."
        temperaturaC >= 28.0 ->
            "Hace calor: hidrátate y busca un lugar fresco para descansar un momento."
        temperaturaC <= 8.0 ->
            "Hace frío: abrígate y, si puedes, toma algo tibio. Cuidar el cuerpo también cuida el ánimo."
        codigo in 0..2 ->
            "Buen día para una caminata corta y un poco de luz natural."
        else ->
            "Buen momento para una pausa breve: respira lento unas cuantas veces y estira el cuerpo."
    }
}
