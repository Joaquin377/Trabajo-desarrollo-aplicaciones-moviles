package com.example.trabajo_desarrollo_aplicaciones_moviles.dominio


import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OperacionPendiente
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.TipoOperacion


/**
 * Reglas de sincronización con los microservicios.
 *
 *  - El servidor es la fuente de la verdad: los ids numéricos ("1", "2"…) son los que asigna el servidor.
 *  - Un elemento creado en el teléfono recibe un id local ("loc-xxxx") hasta que se envía; el servidor
 *    responde con su id numérico y el id local se reemplaza.
 */
object Sincronizacion {
    const val PREFIJO_LOCAL = "loc-"


    fun esLocal(id: String): Boolean = id.startsWith(PREFIJO_LOCAL)


    /** Lista final tras consultar al servidor: lo del servidor más lo creado en local que aún no se envió. */
    fun <T> fusionarConServidor(locales: List<T>, remotos: List<T>, id: (T) -> String): List<T> =
        remotos + locales.filter { esLocal(id(it)) }


    /** Agrega una operación pendiente. */
    fun agregar(pendientes: List<OperacionPendiente>, op: OperacionPendiente): List<OperacionPendiente> =
        pendientes + op


    /** Agrega una actualización de registro, evitando duplicarla (se enviará la versión más reciente). */
    fun agregarActualizacionRegistro(pendientes: List<OperacionPendiente>, id: String): List<OperacionPendiente> {
        val op = OperacionPendiente(TipoOperacion.REGISTRO_ACTUALIZAR, id)
        return if (op in pendientes) pendientes else pendientes + op
    }


    /** Quita todo lo pendiente de un registro (al eliminarlo antes de enviarlo o de actualizarlo). */
    fun sinPendientesDeRegistro(pendientes: List<OperacionPendiente>, id: String): List<OperacionPendiente> =
        pendientes.filterNot {
            it.id == id && (it.tipo == TipoOperacion.REGISTRO_CREAR || it.tipo == TipoOperacion.REGISTRO_ACTUALIZAR)
        }


    /** Quita los cambios de estado pendientes de una cita (al eliminarla). */
    fun sinPendientesDeCita(pendientes: List<OperacionPendiente>, id: String): List<OperacionPendiente> =
        pendientes.filterNot { it.id == id && it.tipo == TipoOperacion.CITA_ESTADO }
}
