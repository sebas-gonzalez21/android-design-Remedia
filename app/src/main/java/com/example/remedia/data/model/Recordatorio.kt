package com.example.remedia.data.model

/**
 * Un recordatorio para reclamar un medicamento, listo para convertirse en un
 * evento de Google Calendar. Solo contiene datos propios del medicamento y de la
 * fecha elegida por la persona; nada de credenciales.
 */
data class Recordatorio(
    val medicamento: String,
    val laboratorio: String,
    val presentacion: String,
    val expediente: String,
    /** Fecha y hora (epoch en milisegundos) en la que hay que ir a reclamar. */
    val inicioMillis: Long,
    /** Cada cuántos días se repite la entrega; null = solo una vez. */
    val repetirCadaDias: Int? = null,
    /** Total de entregas (incluida la primera) cuando [repetirCadaDias] no es null. */
    val repeticiones: Int = 1,
    /** Avisos (notificaciones) en minutos antes del evento. Vacío = avisos por defecto del calendario. */
    val avisosMinutos: List<Int> = listOf(1440, 60)
)

/** Resultado de crear el evento: id en Calendar y enlace para abrirlo. */
data class EventoCreado(
    val id: String,
    val enlace: String?
)
