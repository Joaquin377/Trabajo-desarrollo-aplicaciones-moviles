@file:OptIn(ExperimentalMaterial3Api::class)


package com.example.trabajo_desarrollo_aplicaciones_moviles.ui.pantallas


import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoApp
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.OPCIONES_ANIMO
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RegistroEmocional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.animoDe
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.DialogoAyuda
import com.example.trabajo_desarrollo_aplicaciones_moviles.ui.formatearFechaHora


@Composable
fun PantallaHistorial(
    state: EstadoApp,
    alEditar: (id: String, animo: Int, area: Area, nota: String) -> Boolean,
    alEliminar: (String) -> Unit
) {
    val sorted = state.registros.sortedByDescending { it.marcaTiempo }
    val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val recent = state.registros.filter { it.marcaTiempo >= weekAgo }


    var editando by remember { mutableStateOf<RegistroEmocional?>(null) }
    var eliminando by remember { mutableStateOf<RegistroEmocional?>(null) }
    var mostrarAyuda by remember { mutableStateOf(false) }


    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Últimos 7 días", style = MaterialTheme.typography.titleMedium)
                    if (recent.isEmpty()) {
                        Text("Sin registros recientes.")
                    } else {
                        val avg = recent.map { it.animo }.average()
                        Text("${recent.size} registros · promedio de ánimo %.1f / 5".format(avg))
                    }
                    Text("Resumen informativo: no es un diagnóstico.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (sorted.isEmpty()) item { Text("Aún no hay registros. Haz tu primer registro en la pestaña Registro.") }
        items(sorted, key = { it.id }) { e ->
            val m = animoDe(e.animo)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${m.emoji} ${m.label} · ${e.area.label}", style = MaterialTheme.typography.titleSmall)
                    Text(formatearFechaHora(e.marcaTiempo), style = MaterialTheme.typography.bodySmall)
                    if (e.nota.isNotBlank()) Text(e.nota)
                    Text("Ref. #${e.id}", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { editando = e }) { Text("Editar") }
                        TextButton(onClick = { eliminando = e }) { Text("Eliminar") }
                    }
                }
            }
        }
    }


    editando?.let { r ->
        DialogoEditarRegistro(
            registro = r,
            alGuardar = { animo, area, nota ->
                val riesgo = alEditar(r.id, animo, area, nota)
                editando = null
                if (riesgo) mostrarAyuda = true
            },
            alCancelar = { editando = null }
        )
    }


    eliminando?.let { r ->
        AlertDialog(
            onDismissRequest = { eliminando = null },
            title = { Text("Eliminar registro") },
            text = { Text("Se eliminará el registro #${r.id}. Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { alEliminar(r.id); eliminando = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { eliminando = null }) { Text("Cancelar") } }
        )
    }


    if (mostrarAyuda) {
        DialogoAyuda(
            alCerrar = { mostrarAyuda = false },
            message = "Gracias por registrarlo. Si te sientes en riesgo o muy mal, busca apoyo ahora: " +
                    "habla con alguien de confianza o contacta estos servicios. Esta app no es atención de emergencia."
        )
    }
}


@Composable
private fun DialogoEditarRegistro(
    registro: RegistroEmocional,
    alGuardar: (Int, Area, String) -> Unit,
    alCancelar: () -> Unit
) {
    var animo by remember { mutableStateOf(registro.animo) }
    var area by remember { mutableStateOf(registro.area) }
    var nota by remember { mutableStateOf(registro.nota) }


    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("Editar registro") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Ánimo", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OPCIONES_ANIMO.forEach { o ->
                        FilterChip(
                            selected = animo == o.value,
                            onClick = { animo = o.value },
                            label = { Text("${o.emoji} ${o.label}") }
                        )
                    }
                }
                Text("Área", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Area.entries.forEach { a ->
                        FilterChip(selected = area == a, onClick = { area = a }, label = { Text(a.label) })
                    }
                }
                OutlinedTextField(
                    value = nota,
                    onValueChange = { if (it.length <= 200) nota = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    label = { Text("Nota (opcional)") },
                    supportingText = { Text("${nota.length}/200") }
                )
            }
        },
        confirmButton = { TextButton(onClick = { alGuardar(animo, area, nota) }) { Text("Guardar cambios") } },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } }
    )
}



