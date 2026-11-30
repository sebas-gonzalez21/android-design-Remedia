package com.example.remedia.data.api

import com.example.remedia.data.dto.GoogleImageSearchRespuesta
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Google Custom Search JSON API, acotado a imágenes (`searchType=image`).
 * Documentación: https://developers.google.com/custom-search/v1/reference/rest/v1/cse/list
 */
interface GoogleImageSearchApi {
    @GET("customsearch/v1")
    suspend fun buscarImagenes(
        @Query("key") key: String,
        @Query("cx") cx: String,
        @Query("q") consulta: String,
        @Query("searchType") searchType: String = "image",
        @Query("num") num: Int = 3,
        @Query("safe") safe: String = "active"
    ): GoogleImageSearchRespuesta
}
