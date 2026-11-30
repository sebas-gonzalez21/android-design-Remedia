package com.example.remedia.data.api

import com.example.remedia.data.dto.EventoCalendarioDto
import com.example.remedia.data.dto.EventoRespuestaDto
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** Endpoint REST de Google Calendar usado para crear los recordatorios de entrega. */
interface CalendarApi {

    /** [autorizacion] llega ya formada: "Bearer <token de acceso>". */
    @POST("calendar/v3/calendars/primary/events")
    suspend fun crearEvento(
        @Header("Authorization") autorizacion: String,
        @Body evento: EventoCalendarioDto
    ): EventoRespuestaDto
}
