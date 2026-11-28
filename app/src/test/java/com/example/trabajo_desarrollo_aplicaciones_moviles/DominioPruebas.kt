package com.example.trabajo_desarrollo_aplicaciones_moviles

import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OperacionPendiente
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.TipoOperacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.animoDe
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.normalizarUrlBase
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.Bienestar
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.DetectorSeguridad
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.MotorOrientacion
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.Rutas
import com.example.trabajo_desarrollo_aplicaciones_moviles.dominio.Sincronizacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test


class DetectorSeguridadTest {
    @Test
    fun normalizar_quitaTildesYMayusculas() {
        assertEquals("animo nandu", DetectorSeguridad.normalizar("ÁNIMO Ñandú"))
    }


    @Test
    fun limpiar_quitaSignosYEspaciosRepetidos() {
        assertEquals("no quiero vivir", DetectorSeguridad.limpiar("  No,  quiero... vivir!! "))
    }


    @Test
    fun hayRiesgo_detectaFrasesDeRiesgo() {
        assertTrue(DetectorSeguridad.hayRiesgo("Quiero quitarme la vida"))
        assertTrue(DetectorSeguridad.hayRiesgo("NO QUIERO VIVIR"))
        assertTrue(DetectorSeguridad.hayRiesgo("pienso en hacerme daño"))
        assertTrue(DetectorSeguridad.hayRiesgo("ya no aguanto más, no aguanto mas"))
        assertTrue(DetectorSeguridad.hayRiesgo("no quiero... seguir así"))
    }


    @Test
    fun hayRiesgo_noSeActivaConTextoNormal() {
        assertFalse(DetectorSeguridad.hayRiesgo("Hoy fue un buen día"))
        assertFalse(DetectorSeguridad.hayRiesgo("Estoy cansado del trabajo"))
        assertFalse(DetectorSeguridad.hayRiesgo(""))
    }
}


class MotorOrientacionTest {
    @Test
    fun responder_conRiesgoDevuelveMensajeDeSeguridad() {
        val r = MotorOrientacion.responder("quiero morir")
        assertTrue(r.seguridad)
        assertEquals(MotorOrientacion.TEXTO_SEGURIDAD, r.text)
        assertNull(r.rutaSugerida)
    }


    @Test
    fun responder_citaLlevaALaAgenda() {
        val r = MotorOrientacion.responder("Quiero agendar una cita")
        assertEquals(Rutas.AGENDA, r.rutaSugerida)
        assertEquals("Ver agenda", r.etiquetaSugerida)
        assertFalse(r.seguridad)
    }


    @Test
    fun responder_profesionalLlevaALaAgenda() {
        assertEquals(Rutas.AGENDA, MotorOrientacion.responder("necesito un psicólogo").rutaSugerida)
        assertEquals(Rutas.AGENDA, MotorOrientacion.responder("busco un profesional").rutaSugerida)
    }


    @Test
    fun responder_suenoLlevaAlRegistro() {
        val r = MotorOrientacion.responder("No puedo dormir")
        assertEquals(Rutas.REGISTRO, r.rutaSugerida)
        assertTrue(r.text.startsWith("Dormir poco"))
    }


    @Test
    fun responder_estresYAnsiedadLlevanARecursos() {
        assertEquals(Rutas.RECURSOS, MotorOrientacion.responder("tengo mucho estrés").rutaSugerida)
        assertEquals(Rutas.RECURSOS, MotorOrientacion.responder("siento ansiedad").rutaSugerida)
    }


    @Test
    fun responder_tristezaLlevaAlRegistro() {
        val r = MotorOrientacion.responder("me siento triste y solo")
        assertEquals(Rutas.REGISTRO, r.rutaSugerida)
        assertTrue(r.text.startsWith("Gracias por compartirlo"))
    }


    @Test
    fun responder_agradecimientoNoSugiereRuta() {
        val r = MotorOrientacion.responder("gracias")
        assertNull(r.rutaSugerida)
        assertTrue(r.text.startsWith("¡Con gusto!"))
    }


    @Test
    fun responder_textoDesconocidoUsaRespuestaPorDefecto() {
        val r = MotorOrientacion.responder("hola")
        assertTrue(r.text.startsWith("Te escucho"))
        assertEquals(Rutas.REGISTRO, r.rutaSugerida)
    }


    @Test
    fun responder_noActivaReglasPorSubcadenas() {
        // "cita" dentro de "excitado" y "ok" dentro de "token" no deben activar reglas
        assertTrue(MotorOrientacion.responder("estoy excitado por el viaje").text.startsWith("Te escucho"))
        assertTrue(MotorOrientacion.responder("perdí mi token").text.startsWith("Te escucho"))
    }
}


class BienestarTest {
    @Test
    fun describir_cubreLosCodigosPrincipales() {
        assertEquals("Despejado", Bienestar.describir(0).texto)
        assertEquals("Parcialmente nublado", Bienestar.describir(2).texto)
        assertEquals("Nublado", Bienestar.describir(3).texto)
        assertEquals("Neblina", Bienestar.describir(45).texto)
        assertEquals("Llovizna", Bienestar.describir(53).texto)
        assertEquals("Lluvia", Bienestar.describir(63).texto)
        assertEquals("Lluvia", Bienestar.describir(81).texto)
        assertEquals("Nieve", Bienestar.describir(73).texto)
        assertEquals("Nieve", Bienestar.describir(85).texto)
        assertEquals("Tormenta", Bienestar.describir(95).texto)
        assertEquals("Condición variable", Bienestar.describir(999).texto)
    }


    @Test
    fun hayPrecipitacion_distingueLluviaDeCieloDespejado() {
        assertTrue(Bienestar.hayPrecipitacion(61))
        assertTrue(Bienestar.hayPrecipitacion(95))
        assertFalse(Bienestar.hayPrecipitacion(0))
        assertFalse(Bienestar.hayPrecipitacion(3))
    }


    @Test
    fun mensaje_dependeDelClimaYLaTemperatura() {
        assertTrue(Bienestar.mensaje(63, 15.0).startsWith("Día para abrigarse"))
        assertTrue(Bienestar.mensaje(0, 30.0).startsWith("Hace calor"))
        assertTrue(Bienestar.mensaje(3, 5.0).startsWith("Hace frío"))
        assertTrue(Bienestar.mensaje(0, 18.0).startsWith("Buen día para una caminata"))
        assertTrue(Bienestar.mensaje(3, 18.0).startsWith("Buen momento para una pausa"))
    }
}


class SincronizacionYUtilidadesTest {
    @Test
    fun esLocal_distingueIdsLocalesDeIdsDelServidor() {
        assertTrue(Sincronizacion.esLocal("loc-ab12"))
        assertFalse(Sincronizacion.esLocal("15"))
    }


    @Test
    fun fusionarConServidor_elServidorMandaYSeConservanLosLocalesNoEnviados() {
        val locales = listOf("1" to "viejo", "2" to "borrado en servidor", "loc-a" to "nuevo")
        val remotos = listOf("1" to "del servidor", "3" to "otro")
        val r = Sincronizacion.fusionarConServidor(locales, remotos) { it.first }
        assertEquals(listOf("1" to "del servidor", "3" to "otro", "loc-a" to "nuevo"), r)
    }


    @Test
    fun fusionarConServidor_listasVacias() {
        assertTrue(Sincronizacion.fusionarConServidor(emptyList<String>(), emptyList()) { it }.isEmpty())
    }


    @Test
    fun pendientes_agregarYEvitarDuplicadosDeActualizacion() {
        val base = emptyList<OperacionPendiente>()
        val conCrear = Sincronizacion.agregar(base, OperacionPendiente(TipoOperacion.REGISTRO_CREAR, "loc-a"))
        assertEquals(1, conCrear.size)
        val una = Sincronizacion.agregarActualizacionRegistro(conCrear, "5")
        val dos = Sincronizacion.agregarActualizacionRegistro(una, "5")
        assertEquals(2, dos.size)
    }


    @Test
    fun pendientes_sinPendientesDeRegistroYDeCita() {
        val lista = listOf(
            OperacionPendiente(TipoOperacion.REGISTRO_CREAR, "loc-a"),
            OperacionPendiente(TipoOperacion.REGISTRO_ACTUALIZAR, "5"),
            OperacionPendiente(TipoOperacion.REGISTRO_ELIMINAR, "5"),
            OperacionPendiente(TipoOperacion.CITA_ESTADO, "7", "SOLICITADA"),
            OperacionPendiente(TipoOperacion.CITA_ESTADO, "8", "SOLICITADA")
        )
        val sinReg = Sincronizacion.sinPendientesDeRegistro(lista, "5")
        assertEquals(4, sinReg.size)
        assertTrue(sinReg.none { it.tipo == TipoOperacion.REGISTRO_ACTUALIZAR })
        assertEquals(1, Sincronizacion.sinPendientesDeRegistro(lista, "loc-a").let { lista.size - it.size })
        val sinCita = Sincronizacion.sinPendientesDeCita(lista, "7")
        assertEquals(4, sinCita.size)
        assertTrue(sinCita.none { it.id == "7" })
    }


    @Test
    fun normalizarUrlBase_agregaBarraFinal() {
        assertEquals("http://10.0.2.2:8080/", normalizarUrlBase("http://10.0.2.2:8080"))
        assertEquals("https://api.ejemplo.cl/", normalizarUrlBase("  https://api.ejemplo.cl/ "))
    }


    @Test
    fun normalizarUrlBase_rechazaValoresInvalidos() {
        assertNull(normalizarUrlBase(""))
        assertNull(normalizarUrlBase("   "))
        assertNull(normalizarUrlBase("localhost:8080"))
    }


    @Test
    fun enumsYModelos_resuelvenValoresPorNombre() {
        assertEquals(Area.SUENO, Area.desdeNombre("SUENO"))
        assertEquals(Area.ANIMO, Area.desdeNombre("NO_EXISTE"))
        assertEquals(EstadoCita.CONFIRMADA, EstadoCita.desdeNombre("CONFIRMADA"))
        assertEquals(EstadoCita.DISPONIBLE, EstadoCita.desdeNombre("???"))
        assertEquals("Muy bien", animoDe(5).label)
        assertNotNull(animoDe(99))
        assertEquals("Neutro", animoDe(99).label)
    }
}
