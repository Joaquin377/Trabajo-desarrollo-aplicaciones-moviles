package com.example.trabajo_desarrollo_aplicaciones_moviles.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.trabajo_desarrollo_aplicaciones_moviles.BuildConfig
import com.example.trabajo_desarrollo_aplicaciones_moviles.R
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.AlmacenPreferencias
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.ClimaRepositorio
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FraseRepositorio
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroservicios
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroserviciosNula
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.FuenteMicroserviciosRetrofit
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RepositorioLocal
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.normalizarUrlBase
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red.Red
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Arma las dependencias reales (repositorio local, microservicios y APIs externas). */
class FabricaModeloVista(private val app: Application) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val repo = RepositorioLocal(
            almacen = AlmacenPreferencias(app),
            datasetJson = {
                app.resources.openRawResource(R.raw.dataset_sintetico).bufferedReader().use { it.readText() }
            }
        )
        // registros-service y agenda-service son dos servicios distintos (puertos 8081 y 8082).
        val urlRegistros = normalizarUrlBase(BuildConfig.REGISTROS_URL)
        val urlAgenda = normalizarUrlBase(BuildConfig.AGENDA_URL)
        val remota: FuenteMicroservicios =
            if (urlRegistros == null || urlAgenda == null) FuenteMicroserviciosNula
            else runCatching {
                FuenteMicroserviciosRetrofit(Red.registrosApi(urlRegistros), Red.agendaApi(urlAgenda))
            }.getOrDefault(FuenteMicroserviciosNula)

        val clima = ClimaRepositorio(Red.openMeteoApi())
        val frases = FraseRepositorio(
            api = Red.zenQuotesApi(),
            almacen = AlmacenPreferencias(app, "vitairos_m_cache"),
            hoy = { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        )
        return ModeloVistaApp(repo, remota, clima, frases) as T
    }
}
