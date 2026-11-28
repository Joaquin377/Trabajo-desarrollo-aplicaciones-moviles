package com.example.trabajo_desarrollo_aplicaciones_moviles.datos.red

import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Area
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Cita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.EstadoCita
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.Profesional
import com.example.trabajo_desarrollo_aplicaciones_moviles.datos.RegistroEmocional


/** El id local solo se envía si ya es el id numérico del servidor. */
fun RegistroEmocional.aDto() = RegistroDto(id.toLongOrNull(), marcaTiempo, animo, area.name, nota)


fun RegistroDto.aModelo() = RegistroEmocional(
    id = (id ?: 0L).toString(),
    marcaTiempo = marcaTiempo ?: 0L,
    animo = animo,
    area = Area.desdeNombre(area),
    nota = nota ?: ""
)


fun ProfesionalDto.aModelo() = Profesional((id ?: 0L).toString(), nombre, especialidad)


fun CitaDto.aModelo() = Cita(
    id = (id ?: 0L).toString(),
    profesionalId = (profesionalId ?: 0L).toString(),
    fechaHoraMillis = fechaHoraMillis ?: 0L,
    estado = EstadoCita.desdeNombre(estado ?: "DISPONIBLE")
)
