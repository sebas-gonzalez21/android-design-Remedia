package com.example.remedia.data.calendar

import com.example.remedia.data.dto.AvisoDto
import com.example.remedia.data.dto.EventoCalendarioDto
import com.example.remedia.data.dto.FechaEventoDto
import com.example.remedia.data.dto.RecordatoriosEventoDto
import com.example.remedia.data.model.Recordatorio
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Convierte un [Recordatorio] en el JSON que espera Google Calendar y concentra las
 * cuentas de fechas. Son funciones puras (sin Android) para poder probarlas en la JVM.
 *
 * Usa java.util.Calendar y no java.time porque minSdk = 24 y java.time necesita API 26.
 */
object ConstructorEventoCalendario {

    const val DURACION_MINUTOS = 30
    private const val MAX_AVISOS = 5            // límite de Calendar por evento
    private const val MAX_MINUTOS_AVISO = 40320 // 4 semanas, límite de Calendar
    private const val MAX_REPETICIONES = 60

    fun construir(
        recordatorio: Recordatorio,
        zona: TimeZone = TimeZone.getDefault()
    ): EventoCalendarioDto {
        val fin = recordatorio.inicioMillis + DURACION_MINUTOS * 60_000L
        return EventoCalendarioDto(
            summary = "Reclamar medicamento: ${recordatorio.medicamento}",
            description = descripcion(recordatorio),
            start = FechaEventoDto(formatoRfc3339(recordatorio.inicioMillis, zona), zona.id),
            end = FechaEventoDto(formatoRfc3339(fin, zona), zona.id),
            recurrence = reglaRepeticion(recordatorio),
            reminders = avisos(recordatorio.avisosMinutos)
        )
    }

    private fun descripcion(r: Recordatorio): String = buildString {
        append("Recordatorio de Remedia para reclamar este medicamento.")
        append("\n\nMedicamento: ").append(r.medicamento)
        if (r.laboratorio.isNotBlank()) append("\nLaboratorio: ").append(r.laboratorio)
        if (r.presentacion.isNotBlank()) append("\nPresentación: ").append(r.presentacion)
        append("\nExpediente INVIMA: ").append(r.expediente)
    }

    private fun reglaRepeticion(r: Recordatorio): List<String>? {
        val cada = r.repetirCadaDias?.takeIf { it > 0 } ?: return null
        val veces = r.repeticiones.coerceIn(1, MAX_REPETICIONES)
        return listOf("RRULE:FREQ=DAILY;INTERVAL=$cada;COUNT=$veces")
    }

    private fun avisos(minutos: List<Int>): RecordatoriosEventoDto {
        val lista = minutos
            .map { it.coerceIn(0, MAX_MINUTOS_AVISO) }
            .distinct()
            .sortedDescending()
            .take(MAX_AVISOS)
        // Sin avisos elegidos se usan los que la persona ya tiene en su calendario.
        return if (lista.isEmpty()) {
            RecordatoriosEventoDto(useDefault = true)
        } else {
            RecordatoriosEventoDto(
                useDefault = false,
                overrides = lista.map { AvisoDto(minutes = it) }
            )
        }
    }

    /** 2026-12-05T09:00:00-05:00 */
    fun formatoRfc3339(millis: Long, zona: TimeZone): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            .apply { timeZone = zona }
            .format(millis)

    /**
     * El selector de fecha de Material 3 entrega la fecha elegida como medianoche UTC.
     * Se toma ese año/mes/día y se combina con la hora elegida en la zona de la persona.
     */
    fun combinar(fechaUtcMillis: Long, hora: Int, minuto: Int, zona: TimeZone): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = fechaUtcMillis }
        return Calendar.getInstance(zona).apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), hora, minuto, 0)
        }.timeInMillis
    }

    /** Medianoche UTC del día local de [ahoraMillis] + [diasExtra]; es el formato del selector de fecha. */
    fun diaComoUtc(ahoraMillis: Long, zona: TimeZone, diasExtra: Int = 0): Long {
        val local = Calendar.getInstance(zona).apply {
            timeInMillis = ahoraMillis
            add(Calendar.DAY_OF_MONTH, diasExtra)
        }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
    }
}
