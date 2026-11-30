package com.example.remedia.data.api

import com.example.remedia.data.dto.SerperImagenesPeticion
import com.example.remedia.data.dto.SerperImagenesRespuesta
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Serper (https://serper.dev): resultados de Google Imágenes por API.
 * Reemplaza a Google Custom Search, que Google cerró a proyectos nuevos
 * ("This project does not have the access to Custom Search JSON API").
 */
interface SerperImageSearchApi {
    @POST("images")
    suspend fun buscarImagenes(
        @Header("X-API-KEY") key: String,
        @Body peticion: SerperImagenesPeticion
    ): SerperImagenesRespuesta
}
