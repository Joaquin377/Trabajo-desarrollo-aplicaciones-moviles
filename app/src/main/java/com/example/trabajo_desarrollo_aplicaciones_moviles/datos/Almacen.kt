package com.example.trabajo_desarrollo_aplicaciones_moviles.datos


import android.content.Context


/**
 * Almacén clave-valor mínimo. Separa el repositorio de SharedPreferences
 * para poder probar la lógica de persistencia con una implementación en memoria.
 */
interface Almacen {
    fun contiene(clave: String): Boolean
    fun texto(clave: String): String?
    fun booleano(clave: String, defecto: Boolean): Boolean
    fun guardar(textos: Map<String, String> = emptyMap(), booleanos: Map<String, Boolean> = emptyMap())
    fun limpiar()
}


/** Implementación real sobre SharedPreferences. */
class AlmacenPreferencias(context: Context, nombre: String = "vitairos_m_mvp") : Almacen {
    private val prefs = context.getSharedPreferences(nombre, Context.MODE_PRIVATE)


    override fun contiene(clave: String) = prefs.contains(clave)
    override fun texto(clave: String): String? = prefs.getString(clave, null)
    override fun booleano(clave: String, defecto: Boolean) = prefs.getBoolean(clave, defecto)


    override fun guardar(textos: Map<String, String>, booleanos: Map<String, Boolean>) {
        prefs.edit().apply {
            textos.forEach { (k, v) -> putString(k, v) }
            booleanos.forEach { (k, v) -> putBoolean(k, v) }
        }.apply()
    }


    override fun limpiar() {
        prefs.edit().clear().apply()
    }
}
