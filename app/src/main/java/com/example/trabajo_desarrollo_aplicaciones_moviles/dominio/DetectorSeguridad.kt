package com.example.trabajo_desarrollo_aplicaciones_moviles.dominio


import java.text.Normalizer

/**
 * Detector simple por reglas de expresiones que sugieren riesgo.
 * NO es un diagnóstico ni un sistema clínico: solo activa el mensaje de seguridad
 * y muestra alternativas de ayuda inmediata.
 */
object DetectorSeguridad {
    private val riskPhrases = listOf(
        "suicid", "quitarme la vida", "quitarse la vida", "matarme", "no quiero vivir",
        "ya no quiero estar aqui", "hacerme dano", "autolesion", "cortarme",
        "acabar con todo", "terminar con mi vida", "quiero morir", "morirme",
        "no quiero seguir", "no aguanto mas", "ya no quiero vivir", "no vale la pena vivir",
        "mejor sin mi", "quiero desaparecer", "desaparecer para siempre", "no quiero despertar",
        "pienso en morir", "hacerme mal"
    )

    private val noAlfanumerico = Regex("[^a-z0-9]+")

    fun normalizar(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    /** Minúsculas, sin tildes ni signos, con espacios simples. */
    fun limpiar(text: String): String =
        normalizar(text).replace(noAlfanumerico, " ").trim()

    fun hayRiesgo(text: String): Boolean {
        val t = limpiar(text)
        return riskPhrases.any { t.contains(it) }
    }
}
