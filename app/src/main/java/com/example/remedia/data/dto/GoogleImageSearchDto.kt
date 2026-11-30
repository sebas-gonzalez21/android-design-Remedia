package com.example.remedia.data.dto

/** Respuesta de Google Custom Search (`searchType=image`): solo nos interesa el link. */
data class GoogleImageSearchRespuesta(
    val items: List<GoogleImageItem>? = null
)

data class GoogleImageItem(
    val link: String? = null
)
