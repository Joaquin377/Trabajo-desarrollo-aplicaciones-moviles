package com.example.trabajo_desarrollo_aplicaciones_moviles

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.trabajo_desarrollo_aplicaciones_moviles.notificaciones.Recordatorios
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.AppVitairos
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.FabricaModeloVista
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.ModeloVistaApp
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.tema.TemaVitairos

class MainActivity : ComponentActivity() {

    private val vm: ModeloVistaApp by viewModels { FabricaModeloVista(application) }

    // Cuando el usuario responde al permiso de red local, se reintenta la sincronización.
    private val pedirRedLocal =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            vm.reintentarSincronizacion()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Recordatorios.ensureChannel(this)
        pedirPermisoRedLocalSiHaceFalta()
        setContent {
            TemaVitairos {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AppVitairos(vm)
                }
            }
        }
    }

    /**
     * Desde Android 17 (API 37), las apps con targetSdk 37 no pueden conectarse a la red local
     * (incluida la dirección 10.0.2.2 del emulador o la IP del PC) sin este permiso.
     */
    private fun pedirPermisoRedLocalSiHaceFalta() {
        if (Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(PERMISO_RED_LOCAL) != PackageManager.PERMISSION_GRANTED
        ) {
            pedirRedLocal.launch(PERMISO_RED_LOCAL)
        }
    }

    private companion object {
        const val PERMISO_RED_LOCAL = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}