package com.example.remedia.data.dto

/**
 * DTO mínimos de Google Calendar API v3 (events.insert). Gson omite los nulos,
 * así que `recurrence` solo viaja cuando el recordatorio se repite.
 */

data class EventoCalendarioDto(
    val summary: String,
    val description: String,
    val start: FechaEventoDto,
    val end: FechaEventoDto,
    val recurrence: List<String>? = null,
    val reminders: RecordatoriosEventoDto
)

data class FechaEventoDto(
    /** RFC 3339 con desfase, ej. 2026-12-05T09:00:00-05:00 */
    val dateTime: String,
    /** Zona IANA; obligatoria cuando hay recurrencia. */
    val timeZone: String
)

data class RecordatoriosEventoDto(
    val useDefault: Boolean,
    val overrides: List<AvisoDto>? = null
)

data class AvisoDto(
    /** "popup" = notificación en el teléfono. */
    val method: String = "popup",
    val minutes: Int
)

data class EventoRespuestaDto(
    val id: String? = null,
    val htmlLink: String? = null
)
