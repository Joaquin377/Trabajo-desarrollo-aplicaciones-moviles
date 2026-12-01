package com.example.trabajo_desarrollo_aplicaciones_moviles.datos


/**
 * Normaliza la URL base de los microservicios para Retrofit (debe terminar en "/").
 * Devuelve null si está vacía o no es http/https: en ese caso la app queda en modo local.
 */
fun normalizarUrlBase(url: String): String? {
    val limpia = url.trim()
    if (limpia.isEmpty()) return null
    if (!limpia.startsWith("http://") && !limpia.startsWith("https://")) return null
    return if (limpia.endsWith("/")) limpia else "$limpia/"
}
